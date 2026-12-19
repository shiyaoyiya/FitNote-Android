package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.backup.PreparedBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** Owns full/incremental upload snapshots and retry of the exact failed payload. */
internal class CloudBackupUploadCoordinator(
    private val api: CloudBackupApi,
    private val state: MutableStateFlow<CloudBackupUiState>,
    private val credentials: CloudCredentialGuard,
    private val exportBackup: suspend () -> String,
    private val exportIncrementalBackup: suspend () -> PreparedBackup,
    private val clock: () -> Long,
    private val timeoutMillis: Int,
    private val onBackupSucceeded: suspend (String) -> Unit,
    private val expireCredential: suspend (CloudCredential, Long) -> Unit,
    private val refreshList: suspend () -> Unit
) {
    private data class UploadSnapshot(
        val credential: CloudCredential,
        val generation: Long,
        val startedAtMillis: Long,
        val fileName: String,
        val content: String,
        val note: String,
        val snapshotToCommit: String,
        val incremental: Boolean
    )

    private val mutex = Mutex()

    @Volatile
    private var pendingUpload: UploadSnapshot? = null

    @Volatile
    private var lastUploadNote = ""

    @Volatile
    private var lastUploadIncremental = false

    fun invalidate() {
        pendingUpload = null
        lastUploadNote = ""
        lastUploadIncremental = false
    }

    suspend fun upload(note: String) {
        if (!mutex.tryLock()) return
        val refreshAfterSuccess = try {
            lastUploadIncremental = false
            performUpload(note.trim(), reuseFailedSnapshot = false, incremental = false)
        } finally {
            mutex.unlock()
        }
        if (refreshAfterSuccess) refreshList()
    }

    suspend fun uploadIncremental(note: String) {
        if (!mutex.tryLock()) return
        val refreshAfterSuccess = try {
            lastUploadIncremental = true
            performUpload(note.trim(), reuseFailedSnapshot = false, incremental = true)
        } finally {
            mutex.unlock()
        }
        if (refreshAfterSuccess) refreshList()
    }

    suspend fun retryUpload() {
        if (!mutex.tryLock()) return
        val refreshAfterSuccess = try {
            performUpload(lastUploadNote, reuseFailedSnapshot = true, incremental = lastUploadIncremental)
        } finally {
            mutex.unlock()
        }
        if (refreshAfterSuccess) refreshList()
    }

    private suspend fun performUpload(
        note: String,
        reuseFailedSnapshot: Boolean,
        incremental: Boolean
    ): Boolean {
        val cred = credentials.current()
        if (cred == null) {
            pendingUpload = null
            state.update {
                it.copy(
                    upload = CloudUploadState.Failure(
                        message = "请先在页面上方登录账号，再显式上传本地备份。",
                        kind = ApiFailureKind.UNAUTHORIZED,
                        canRetry = false
                    )
                )
            }
            return false
        }
        val expectedGeneration = credentials.generation()
        lastUploadNote = note
        var snapshot = pendingUpload?.takeIf {
            reuseFailedSnapshot && it.credential == cred && it.generation == expectedGeneration
        }
        if (snapshot == null) {
            state.update { it.copy(upload = CloudUploadState.Uploading(0), message = null) }
            val prepared = try {
                if (incremental) exportIncrementalBackup() else {
                    val content = exportBackup()
                    PreparedBackup(content, content, incremental = false)
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (credentials.isCurrent(cred, expectedGeneration)) {
                    pendingUpload = null
                    state.update {
                        it.copy(
                            upload = CloudUploadState.Failure(
                                message = "生成本地${if (incremental) "增量" else "完整"}备份失败：${
                                    error.message?.takeIf { value -> value.isNotBlank() }
                                        ?: "未知错误"
                                }；本地数据未改变。",
                                kind = ApiFailureKind.SERVER,
                                canRetry = true
                            )
                        )
                    }
                }
                return false
            }
            if (!credentials.isCurrent(cred, expectedGeneration)) return false
            val startedAt = clock()
            snapshot = UploadSnapshot(
                credential = cred,
                generation = expectedGeneration,
                startedAtMillis = startedAt,
                fileName = "${if (incremental) "fitnote_incremental" else "fitnote_backup"}_$startedAt.json",
                content = prepared.content,
                note = note,
                snapshotToCommit = prepared.snapshotToCommit,
                incremental = incremental
            ).also { pendingUpload = it }
        } else {
            state.update { it.copy(upload = CloudUploadState.Uploading(0), message = null) }
        }
        val active = snapshot
        val result = withContext(Dispatchers.IO) {
            api.upload(
                serverUrl = active.credential.serverUrl,
                accessToken = active.credential.session.accessToken,
                fileName = active.fileName,
                content = active.content,
                note = active.note,
                timeoutMillis = timeoutMillis
            ) { progress ->
                if (credentials.isCurrent(active.credential, active.generation)) {
                    state.update { current ->
                        if (current.upload is CloudUploadState.Uploading) {
                            // 请求体写完 ≠ 服务器已落库；等响应回来才由 Success 显示 100% / 完成，
                            // 上传阶段最高停在 99%，避免“100% 后还停一会”。
                            current.copy(upload = CloudUploadState.Uploading(progress.coerceIn(0, 99)))
                        } else {
                            current
                        }
                    }
                }
            }
        }
        if (!credentials.isCurrent(active.credential, active.generation)) return false
        return when (result) {
            is ApiResult.Success -> {
                pendingUpload = null
                // 先切到成功态，让界面立即显示完成；本地增量基线写入放到其后，
                // 不再让 3~4 MB 快照写盘拖住“上传完成”的呈现。
                state.update {
                    it.copy(
                        upload = CloudUploadState.Success(
                            record = result.value,
                            completedAtMillis = clock()
                        )
                    )
                }
                try {
                    onBackupSucceeded(active.snapshotToCommit)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Throwable) {
                    // A failed local baseline update can only repeat idempotent dates.
                }
                true
            }
            is ApiResult.Failure -> {
                if (result.kind == ApiFailureKind.UNAUTHORIZED) pendingUpload = null
                state.update {
                    it.copy(
                        upload = CloudUploadState.Failure(
                            message = cloudUploadFailureMessage(result),
                            kind = result.kind,
                            canRetry = result.kind != ApiFailureKind.UNAUTHORIZED
                        )
                    )
                }
                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                    expireCredential(active.credential, active.generation)
                }
                false
            }
        }
    }
}
