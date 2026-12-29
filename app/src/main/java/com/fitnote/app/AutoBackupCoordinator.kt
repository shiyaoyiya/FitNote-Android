package com.fitnote.app

import android.app.Application
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.AutoBackupOutcome
import com.fitnote.app.backup.AutoBackupState
import com.fitnote.app.backup.AutoBackupStore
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
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * 每日自动备份（每天首次进入软件时执行一次，按通道各自判断是否已完成）：
 *  - 云端：已登录时上传一份新的完整快照（fitnote-auto_时间.json，备注“每日自动备份”）；
 *    未登录则跳过并提示。
 *  - 本地：已选择备份目录且有写权限时写入一份完整快照（fitnote-auto-时间.json），
 *    写成功后只清理超出 10 份的最旧自动文件；未选目录/只读则跳过并说明原因。
 *  - 跳过规则：当天该通道已有成功备份（手动或自动）即跳过；手动删掉今天的自动文件后当天不补传。
 *  - 任一侧成功落地一份完整文件即视为一次成功备份并推进增量基线；全失败不推进。
 *  - 不弹通知不弹窗；当天失败则在之后每次回到前台重试，直到当天成功一次。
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
    private val today: () -> String = { java.time.LocalDate.now().toString() }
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
        // 触发器串行消费：每次「回到前台 / 开启开关 / 登录 / 选好目录 / 手动流程结束 / 手动重试」
        // 都往 conflated channel 里投一个延迟提示，由同一个协程依次判断是否需要真正执行。
        scope.launch {
            for (delayMillis in triggers) {
                if (delayMillis > 0L) delay(delayMillis)
                try {
                    runIfNeeded()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Exception) {
                    // 自动备份失败不打扰用户，失败原因已记录在状态里。
                }
            }
        }
        scope.launch {
            AppForegroundTracker.isForeground.collect { foreground ->
                if (foreground) triggers.trySend(FOREGROUND_DELAY_MILLIS)
            }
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
            backupExchange.busy.collect { busy ->
                // 只在「手动流程」结束（自动备份自身写入时 running=true）后补一次检查。
                if (wasBusy && !busy && !_state.value.running) {
                    triggers.trySend(YIELD_RETRY_DELAY_MILLIS)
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
        // 令牌续期后账号身份键不变但 accessToken 会变：若当天云端还没备份成功，
        // 需要立刻用新令牌重试一次，而不是等到下一次回到前台。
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

    /** 设置弹窗里的“立即重试”：只补跑今天还没成功的通道。 */
    fun retryNow() {
        triggers.trySend(0L)
    }

    private suspend fun runIfNeeded() = mutex.withLock {
        val snapshot = store.current()
        if (!snapshot.enabled) return@withLock
        if (!AppForegroundTracker.isForegroundNow()) return@withLock
        if (backupExchange.busy.value) return@withLock

        val day = today()
        val now = clock()
        val bound = account
        val cloudDoneToday = bound != null &&
            snapshot.cloud.successDay == day &&
            snapshot.cloud.successAccountKey == bound.key
        val localDoneToday = snapshot.local.successDay == day
        if (cloudDoneToday && localDoneToday) return@withLock

        _state.update { it.copy(running = true) }
        try {
            var prepared: PreparedBackup? = null
            var anySuccess = false

            suspend fun ensurePrepared(): PreparedBackup {
                prepared?.let { return it }
                val full = withContext(Dispatchers.IO) { localBackups.prepareFull() }
                prepared = full
                return full
            }

            // ---------- 云端 ----------
            if (!cloudDoneToday) {
                when {
                    bound == null -> {
                        store.recordCloudOutcome(
                            AutoBackupOutcome.SKIPPED, day, now, CLOUD_SKIPPED_SIGNED_OUT
                        )
                    }
                    else -> {
                        val content = try {
                            ensurePrepared().content
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Exception) {
                            null.also {
                                store.recordCloudOutcome(
                                    AutoBackupOutcome.FAILED, day, now,
                                    "生成备份失败：${error.message ?: "读取数据错误"}"
                                )
                            }
                        }
                        if (content != null) {
                            try {
                                val result = cloudApi.upload(
                                    serverUrl = bound.serverUrl,
                                    accessToken = bound.session.accessToken,
                                    fileName = "fitnote-auto_$now.json",
                                    content = content,
                                    note = AUTO_BACKUP_REMARK,
                                    timeoutMillis = CLOUD_UPLOAD_TIMEOUT_MILLIS
                                )
                                when (result) {
                                    is ApiResult.Success -> {
                                        store.markCloudSuccess(day, now, bound.key, manual = false)
                                        anySuccess = true
                                    }
                                    is ApiResult.Failure -> {
                                        store.recordCloudOutcome(
                                            AutoBackupOutcome.FAILED, day, now,
                                            cloudFailureText(result)
                                        )
                                        if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                                            runCatching { onSessionExpired(bound.session, result.message) }
                                        }
                                    }
                                }
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (error: Exception) {
                                store.recordCloudOutcome(
                                    AutoBackupOutcome.FAILED, day, now,
                                    error.message ?: "上传失败"
                                )
                            }
                        }
                    }
                }
            }

            // ---------- 本地 ----------
            if (!localDoneToday) {
                val directory = backupExchange.backupDirectory.value
                when {
                    directory.treeUri.isNullOrBlank() -> {
                        store.recordLocalOutcome(
                            AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_NO_DIRECTORY
                        )
                    }
                    !directory.writable -> {
                        store.recordLocalOutcome(
                            AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_READ_ONLY
                        )
                    }
                    else -> {
                        val content = try {
                            ensurePrepared().content
                        } catch (cancel: CancellationException) {
                            throw cancel
                        } catch (error: Exception) {
                            null.also {
                                store.recordLocalOutcome(
                                    AutoBackupOutcome.FAILED, day, now,
                                    "生成备份失败：${error.message ?: "读取数据错误"}"
                                )
                            }
                        }
                        if (content != null) {
                            when (val write = backupExchange.writeAutoBackupSnapshot(content, now)) {
                                is AutoLocalBackupResult.Success -> {
                                    store.markLocalSuccess(day, now, manual = false)
                                    anySuccess = true
                                }
                                is AutoLocalBackupResult.NoDirectory -> store.recordLocalOutcome(
                                    AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_NO_DIRECTORY
                                )
                                is AutoLocalBackupResult.ReadOnly -> store.recordLocalOutcome(
                                    AutoBackupOutcome.SKIPPED, day, now, LOCAL_SKIPPED_READ_ONLY
                                )
                                is AutoLocalBackupResult.Failure -> store.recordLocalOutcome(
                                    AutoBackupOutcome.FAILED, day, now, write.message
                                )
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
        const val FOREGROUND_DELAY_MILLIS = 1_500L
        const val YIELD_RETRY_DELAY_MILLIS = 200L
        const val CLOUD_UPLOAD_TIMEOUT_MILLIS = 30_000
        const val AUTO_BACKUP_REMARK = "每日自动备份"
        const val CLOUD_SKIPPED_SIGNED_OUT = "未登录，登录后自动上传"
        const val LOCAL_SKIPPED_NO_DIRECTORY = "未选择备份目录"
        const val LOCAL_SKIPPED_READ_ONLY = "备份目录仅只读"
    }
}