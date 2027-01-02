package com.fitnote.app

import android.app.Application
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.AutoBackupOutcome
import com.fitnote.app.backup.AutoBackupState
import com.fitnote.app.backup.AutoBackupStore
import com.fitnote.app.backup.BackupContentFingerprint
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.PreparedBackup
import com.fitnote.app.backup.autoBackupAccountKey
import com.fitnote.app.cloudbackup.CloudBackupApi
import com.fitnote.app.cloudbackup.HttpCloudBackupApi
import com.fitnote.app.platform.AppForegroundTracker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 自动备份（每次打开软件时检查一次 + 训练结束/登录/选目录等条件变化时检查）：
 *  - 云端：已登录时，把当前业务数据与「该账号上一次成功备份」的内容指纹对比，
 *    有变化才上传一份新的完整快照（fitnote-auto_时间.json，备注“自动备份”）；没有变化不生成文件。
 *  - 本地：已选择备份目录且有写权限时同样对比内容指纹，有变化才写入完整快照
 *    （fitnote-auto-时间.json），写成功后只清理超出 10 份的最旧自动文件。
 *  - 内容对比只看业务数据：忽略根节点的 backupTime 等元信息，以及深色模式/液态玻璃等纯外观偏好。
 *  - 每个通道各自记录“上一次成功备份”的内容指纹（云端按账号区分）；手动备份成功也会更新基准。
 *  - 训练中不抓取，检查记为顺延；训练结束（手动/自动/超时）时立即补抓一次。
 *  - 不弹通知不弹窗；失败后不原地循环重试，等下一次打开软件（或设置里的「立即检查并备份」）再试。
 */
internal class AutoBackupCoordinator(
    private val app: Application,
    private val gateway: BackupGateway,
    private val localBackups: LocalBackupUseCases,
    private val backupExchange: BackupExchangeCoordinator,
    private val store: AutoBackupStore,
    private val scope: CoroutineScope,
    private val cloudApi: CloudBackupApi = HttpCloudBackupApi(),
    private val clock: () -> Long = System::currentTimeMillis,
    private val today: () -> String = { java.time.LocalDate.now().toString() },
    private val isTrainingActive: suspend () -> Boolean = { false },
    private val notify: (String) -> Unit = {}
) {
    private data class BoundAccount(
        val serverUrl: String,
        val session: AccountSession,
        val key: String
    )

    private val mutex = Mutex()
    private val triggers = Channel<Long>(Channel.CONFLATED)
    private val _state = MutableStateFlow(AutoBackupState())
    val state: StateFlow<AutoBackupState> = _state.asStateFlow()

    @Volatile
    private var account: BoundAccount? = null
    private var onSessionExpired: suspend (AccountSession, String) -> Unit = { _, _ -> }

    @Volatile
    private var manualPending = false

    init {
        scope.launch {
            store.state.collect { snapshot ->
                _state.update { current ->
                    current.copy(
                        enabled = snapshot.enabled,
                        cloud = snapshot.cloud,
                        local = snapshot.local
                    )
                }
            }
        }
        // 触发器串行消费：冷启动 / 开关 / 登录或续期 / 选好目录 / 手动流程结束 / 训练结束 / 手动按钮
        // 都往 conflated channel 里投一个延迟提示，由同一个协程依次判断是否需要真正执行。
        scope.launch {
            for (delayMillis in triggers) {
                if (delayMillis > 0L) delay(delayMillis)
                val manual = manualPending.also { manualPending = false }
                try {
                    runCheck(manual)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    // 自动备份失败不打扰用户，失败原因已记录在状态里。
                }
            }
        }
        // 只在冷启动后第一次进入前台时检查一次；之后从后台切回前台不再重复检查。
        scope.launch {
            AppForegroundTracker.isForeground.first { it }
            triggers.trySend(COLD_START_DELAY_MILLIS)
        }
        scope.launch {
            backupExchange.backupDirectory
                .map { it.treeUri to it.writable }
                .distinctUntilChanged()
                .collect { (treeUri, _) ->
                    if (!treeUri.isNullOrBlank()) triggers.trySend(0L)
                }
        }
        scope.launch {
            var wasBusy = false
            var busyFromAutoWrite = false
            backupExchange.busy.collect { busy ->
                if (busy && _state.value.running) busyFromAutoWrite = true
                // 只在「手动流程」结束（自动备份自身写入时 running=true）后补一次检查。
                if (wasBusy && !busy) {
                    if (busyFromAutoWrite) {
                        busyFromAutoWrite = false
                    } else if (!_state.value.running) {
                        triggers.trySend(YIELD_RETRY_DELAY_MILLIS)
                    }
                }
                wasBusy = busy
            }
        }
    }

    fun bindAccount(
        serverUrl: String,
        sessionState: SessionState,
        onSessionExpired: suspend (AccountSession, String) -> Unit
    ) {
        this.onSessionExpired = onSessionExpired
        val session = (sessionState as? SessionState.Authenticated)?.session
        val next = session?.let {
            BoundAccount(serverUrl.trimEnd('/'), it, autoBackupAccountKey(serverUrl, it))
        }
        val changed = next?.key != account?.key
        // 令牌续期后账号身份键不变但 accessToken 会变：需要立刻用新令牌重新检查一次。
        val tokenRenewed = next != null && account != null &&
            next.key == account?.key && next.session.accessToken != account?.session?.accessToken
        account = next
        if (next != null && (changed || tokenRenewed)) triggers.trySend(0L)
    }

    fun setEnabled(enabled: Boolean) {
        scope.launch {
            store.setEnabled(enabled)
            if (enabled) triggers.trySend(0L)
        }
    }

    /** 设置弹窗里的「立即检查并备份」：立刻执行一次检查，有变化才抓。 */
    fun retryNow() {
        manualPending = true
        triggers.trySend(0L)
    }

    /** 训练结束（手动结束、收起最后卡片自动结束、超时自动完成）时调用，立即补抓未备份的新内容。 */
    fun onTrainingFinished() {
        triggers.trySend(0L)
    }

    private suspend fun runCheck(manualRequested: Boolean) = mutex.withLock {
        val snapshot = store.current()
        if (!snapshot.enabled) return@withLock
        if (!AppForegroundTracker.isForegroundNow()) return@withLock
        if (backupExchange.busy.value) {
            if (manualRequested) notify("正在处理其他备份任务，请稍候")
            return@withLock
        }

        val day = today()
        val now = clock()
        val bound = account
        val trainingActive = runCatching { isTrainingActive() }.getOrDefault(false)
        if (trainingActive) {
            store.markDeferredByTraining(day, now, DEFERRED_MESSAGE)
            if (manualRequested) notify(DEFERRED_MESSAGE)
            return@withLock
        }

        _state.update { it.copy(running = true) }
        try {
            var prepared: PreparedBackup? = null
            var fingerprint: String? = null
            var prepareError: String? = null
            var anySuccess = false
            var anyNoChange = false
            val issues = mutableListOf<String>()

            suspend fun ensureFingerprint(): String? {
                fingerprint?.let { return it }
                if (prepareError != null) return null
                val full = try {
                    prepared ?: withContext(Dispatchers.IO) { localBackups.prepareFull() }.also { prepared = it }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    prepareError = "生成备份失败：${error.message ?: "读取数据错误"}"
                    return null
                }
                return try {
                    withContext(Dispatchers.Default) { BackupContentFingerprint.of(full.content) }
                        .also { fingerprint = it }
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (error: Exception) {
                    prepareError = "生成备份失败：${error.message ?: "读取数据错误"}"
                    null
                }
            }

            // ---------- 云端 ----------
            if (bound == null) {
                store.recordCloudOutcome(AutoBackupOutcome.SKIPPED, day, now, CLOUD_SKIPPED_SIGNED_OUT)
                issues += "云端${CLOUD_SKIPPED_SIGNED_OUT}"
            } else {
                val currentFingerprint = ensureFingerprint()
                if (currentFingerprint == null) {
                    val message = prepareError ?: "生成备份失败"
                    store.recordCloudOutcome(AutoBackupOutcome.FAILED, day, now, message)
                    issues += "云端$message"
                } else if (store.cloudFingerprint(bound.key) == currentFingerprint) {
                    store.markCloudNoChange(day, now)
                    anyNoChange = true
                } else {
                    try {
                        val result = cloudApi.upload(
                            serverUrl = bound.serverUrl,
                            accessToken = bound.session.accessToken,
                            fileName = "fitnote-auto_$now.json",
                            content = prepared!!.content,
                            note = AUTO_BACKUP_REMARK,
                            timeoutMillis = CLOUD_UPLOAD_TIMEOUT_MILLIS
                        )
                        when (result) {
                            is ApiResult.Success -> {
                                store.markCloudSuccess(
                                    day, now, bound.key, manual = false, fingerprint = currentFingerprint
                                )
                                anySuccess = true
                            }
                            is ApiResult.Failure -> {
                                store.recordCloudOutcome(
                                    AutoBackupOutcome.FAILED, day, now, cloudFailureText(result)
                                )
                                issues += "云端${cloudFailureText(result)}"
                                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                                    runCatching { onSessionExpired(bound.session, result.message) }
                                }
                            }
                        }
                    } catch (cancel: CancellationException) {
                        throw cancel
                    } catch (error: Exception) {
                        val message = error.message ?: "上传失败"
                        store.recordCloudOutcome(AutoBackupOutcome.FAILED, day, now, message)
                        issues += "云端$message"
                    }
                }
            }

            // ---------- 本地 ----------
            val directory = backupExchange.backupDirectory.value
            when {
                directory.treeUri.isNullOrBlank() -> {
                    store.recordLocalOutcome(AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_NO_DIRECTORY)
                    issues += "本地$LOCAL_SKIPPED_NO_DIRECTORY"
                }
                !directory.writable -> {
                    store.recordLocalOutcome(AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_READ_ONLY)
                    issues += "本地$LOCAL_SKIPPED_READ_ONLY"
                }
                else -> {
                    val currentFingerprint = ensureFingerprint()
                    if (currentFingerprint == null) {
                        val message = prepareError ?: "生成备份失败"
                        store.recordLocalOutcome(AutoBackupOutcome.FAILED, day, now, message)
                        issues += "本地$message"
                    } else if (store.localFingerprint() == currentFingerprint) {
                        store.markLocalNoChange(day, now)
                        anyNoChange = true
                    } else {
                        when (val write = backupExchange.writeAutoBackupSnapshot(prepared!!.content, now)) {
                            is AutoLocalBackupResult.Success -> {
                                store.markLocalSuccess(
                                    day, now, manual = false, fingerprint = currentFingerprint
                                )
                                anySuccess = true
                            }
                            is AutoLocalBackupResult.NoDirectory -> {
                                store.recordLocalOutcome(
                                    AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_NO_DIRECTORY
                                )
                                issues += "本地$LOCAL_SKIPPED_NO_DIRECTORY"
                            }
                            is AutoLocalBackupResult.ReadOnly -> {
                                store.recordLocalOutcome(
                                    AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_READ_ONLY
                                )
                                issues += "本地$LOCAL_SKIPPED_READ_ONLY"
                            }
                            is AutoLocalBackupResult.Failure -> {
                                store.recordLocalOutcome(AutoBackupOutcome.FAILED, day, now, write.message)
                                issues += "本地${write.message}"
                            }
                        }
                    }
                }
            }

            // 任一侧成功落地一份完整文件 → 视为一次成功备份，推进增量基线。
            val successful = prepared
            if (anySuccess && successful != null) {
                withContext(Dispatchers.IO) {
                    runCatching { localBackups.recordSuccessfulBackup(successful) }
                }
            }

            if (manualRequested) {
                val message = when {
                    anySuccess && issues.isEmpty() -> "已备份最新内容"
                    anySuccess -> "已备份最新内容（${issues.joinToString("；")}）"
                    anyNoChange && issues.isEmpty() -> "已是最新，无新内容"
                    anyNoChange -> "已是最新，无新内容（${issues.joinToString("；")}）"
                    issues.isNotEmpty() -> "检查未完成：${issues.joinToString("；")}"
                    else -> "已是最新，无新内容"
                }
                notify(message)
            }
        } finally {
            _state.update { it.copy(running = false) }
        }
    }

    private fun cloudFailureText(failure: ApiResult.Failure): String = when (failure.kind) {
        ApiFailureKind.NETWORK -> "网络不可用"
        ApiFailureKind.TIMEOUT -> "连接超时"
        ApiFailureKind.UNAUTHORIZED -> "登录已过期，请重新登录"
        ApiFailureKind.INVALID_ADDRESS -> "服务器地址无效"
        ApiFailureKind.INVALID_RESPONSE -> failure.message.ifBlank { "服务器响应无效" }
        ApiFailureKind.SERVER -> failure.message.ifBlank { "服务器错误" }
    }

    private companion object {
        /** 冷启动后等首屏数据与界面稳定再检查，避免和启动阶段抢资源。 */
        const val COLD_START_DELAY_MILLIS = 3_000L
        const val YIELD_RETRY_DELAY_MILLIS = 200L
        const val CLOUD_UPLOAD_TIMEOUT_MILLIS = 30_000
        const val AUTO_BACKUP_REMARK = "自动备份"
        const val CLOUD_SKIPPED_SIGNED_OUT = "未登录，登录后自动上传"
        const val LOCAL_SKIPPED_NO_DIRECTORY = "未选择备份目录"
        const val LOCAL_SKIPPED_READ_ONLY = "备份目录仅只读"
        const val DEFERRED_MESSAGE = "训练中，结束后自动备份"
    }
}
