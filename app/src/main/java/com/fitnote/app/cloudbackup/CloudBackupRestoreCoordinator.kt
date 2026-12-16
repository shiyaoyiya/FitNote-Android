package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.ParsedBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicLong

/** Owns download progress, validated preview, explicit restore and retry semantics. */
internal class CloudBackupRestoreCoordinator(
    private val api: CloudBackupApi,
    private val state: MutableStateFlow<CloudBackupUiState>,
    private val credentials: CloudCredentialGuard,
    private val timeoutMillis: Int,
    private val previewBackup: suspend (String) -> ParsedBackup = BackupFormat::parse,
    private val restoreBackup: suspend (ParsedBackup, Boolean) -> Unit,
    private val expireCredential: suspend (CloudCredential, Long) -> Unit
) {
    private data class PendingRestore(
        val credential: CloudCredential,
        val generation: Long,
        val record: CloudBackupRecord,
        val parsed: ParsedBackup,
        val preview: CloudBackupPreview,
        val requestId: Long
    )

    private val requestId = AtomicLong()
    private val restoreMutex = Mutex()

    @Volatile
    private var pendingRestore: PendingRestore? = null

    fun invalidate() {
        requestId.incrementAndGet()
        pendingRestore = null
    }

    suspend fun download(record: CloudBackupRecord) {
        val cred = credentials.current()
        val expectedGeneration = credentials.generation()
        val expectedRequestId = requestId.incrementAndGet()
        pendingRestore = null
        if (cred == null) {
            state.update {
                it.copy(
                    download = CloudDownloadState.Failure(
                        record = record,
                        message = "请先在页面上方登录账号，再下载云端备份；本地数据未改变。",
                        kind = ApiFailureKind.UNAUTHORIZED,
                        canRetry = false
                    )
                )
            }
            return
        }
        state.update { it.copy(download = CloudDownloadState.Downloading(record, 0)) }
        val result = try {
            api.download(
                serverUrl = cred.serverUrl,
                accessToken = cred.session.accessToken,
                id = requireNotNull(record.id) { "云端备份记录缺少 id" },
                timeoutMillis = timeoutMillis
            ) { progress ->
                if (isCurrent(cred, expectedGeneration, expectedRequestId)) {
                    state.update { current ->
                        if (current.download is CloudDownloadState.Downloading) {
                            current.copy(
                                download = CloudDownloadState.Downloading(
                                    record,
                                    progress.coerceIn(0, 100)
                                )
                            )
                        } else {
                            current
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            if (isCurrent(cred, expectedGeneration, expectedRequestId)) {
                state.update {
                    if (it.download is CloudDownloadState.Downloading) {
                        it.copy(download = CloudDownloadState.Idle)
                    } else {
                        it
                    }
                }
            }
            throw error
        } catch (error: Throwable) {
            ApiResult.Failure(
                ApiFailureKind.SERVER,
                error.message?.takeIf { it.isNotBlank() } ?: "下载请求失败"
            )
        }
        if (!isCurrent(cred, expectedGeneration, expectedRequestId)) return
        when (result) {
            is ApiResult.Failure -> {
                state.update {
                    it.copy(
                        download = CloudDownloadState.Failure(
                            record = record,
                            message = cloudDownloadFailureMessage(result),
                            kind = result.kind,
                            canRetry = result.kind != ApiFailureKind.UNAUTHORIZED &&
                                !isMissingCloudTarget(result)
                        )
                    )
                }
                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                    expireCredential(cred, expectedGeneration)
                }
            }
            is ApiResult.Success -> {
                val parsed = try {
                    previewBackup(result.value)
                } catch (error: Throwable) {
                    if (error is CancellationException) throw error
                    state.update {
                        it.copy(
                            download = CloudDownloadState.Failure(
                                record = record,
                                message = "备份无法预览：${
                                    error.message?.takeIf { value -> value.isNotBlank() }
                                        ?: "格式校验失败"
                                }。只接受完整校验的版本 1.0 备份；本地数据未改变。",
                                kind = ApiFailureKind.INVALID_RESPONSE,
                                canRetry = true
                            )
                        )
                    }
                    return
                }
                val preview = CloudBackupPreview(
                    version = "1.0",
                    isFull = parsed.summary.isFull,
                    summary = parsed.summary
                )
                pendingRestore = PendingRestore(
                    credential = cred,
                    generation = expectedGeneration,
                    record = record,
                    parsed = parsed,
                    preview = preview,
                    requestId = expectedRequestId
                )
                state.update { current ->
                    if (isCurrent(cred, expectedGeneration, expectedRequestId)) {
                        current.copy(download = CloudDownloadState.Preview(record, preview))
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun cancelRestore() {
        if (state.value.download is CloudDownloadState.Restoring) return
        requestId.incrementAndGet()
        pendingRestore = null
        state.update { current ->
            if (current.download is CloudDownloadState.Restoring) {
                current
            } else {
                current.copy(download = CloudDownloadState.Idle)
            }
        }
    }

    suspend fun confirmRestore(overwrite: Boolean) {
        if (state.value.download !is CloudDownloadState.Preview) return
        performRestore(overwrite)
    }

    suspend fun retryRestore() {
        val failure = state.value.download as? CloudDownloadState.Failure ?: return
        if (failure.preview == null || failure.overwrite == null || !failure.canRetry) return
        performRestore(failure.overwrite)
    }

    private suspend fun performRestore(overwrite: Boolean) {
        if (!restoreMutex.tryLock()) return
        try {
            val pending = pendingRestore ?: return
            if (!credentials.isCurrent(pending.credential, pending.generation) ||
                pending.requestId != requestId.get()
            ) {
                return
            }
            state.update { current ->
                if (current.download is CloudDownloadState.Preview ||
                    current.download is CloudDownloadState.Failure
                ) {
                    current.copy(
                        download = CloudDownloadState.Restoring(
                            pending.record,
                            pending.preview,
                            overwrite
                        )
                    )
                } else {
                    current
                }
            }
            try {
                restoreBackup(pending.parsed, overwrite)
                if (credentials.isCurrent(pending.credential, pending.generation) &&
                    pending.requestId == requestId.get()
                ) {
                    pendingRestore = null
                    state.update {
                        it.copy(
                            download = CloudDownloadState.Restored(
                                pending.record,
                                pending.preview,
                                overwrite
                            )
                        )
                    }
                }
            } catch (error: CancellationException) {
                if (credentials.isCurrent(pending.credential, pending.generation) &&
                    pending.requestId == requestId.get()
                ) {
                    pendingRestore = null
                    state.update {
                        if (it.download is CloudDownloadState.Restoring) {
                            it.copy(download = CloudDownloadState.Idle)
                        } else {
                            it
                        }
                    }
                }
                throw error
            } catch (error: Throwable) {
                if (credentials.isCurrent(pending.credential, pending.generation) &&
                    pending.requestId == requestId.get()
                ) {
                    state.update {
                        it.copy(
                            download = CloudDownloadState.Failure(
                                record = pending.record,
                                message = "恢复失败：${
                                    error.message?.takeIf { value -> value.isNotBlank() }
                                        ?: "事务提交失败"
                                }。本地数据未改变（事务已回滚），可重试。",
                                kind = ApiFailureKind.SERVER,
                                canRetry = true,
                                preview = pending.preview,
                                overwrite = overwrite
                            )
                        )
                    }
                }
            }
        } finally {
            restoreMutex.unlock()
        }
    }

    private fun isCurrent(
        credential: CloudCredential,
        expectedGeneration: Long,
        requestId: Long
    ): Boolean =
        credentials.isCurrent(credential, expectedGeneration) && this.requestId.get() == requestId
}
