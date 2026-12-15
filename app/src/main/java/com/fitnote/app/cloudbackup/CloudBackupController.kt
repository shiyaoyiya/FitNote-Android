package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.ParsedBackup
import com.fitnote.app.backup.PreparedBackup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import java.util.concurrent.atomic.AtomicLong

class CloudBackupController(
    private val api: CloudBackupApi,
    private val exportBackup: suspend () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pageSize: Int = 10,
    private val listTimeoutMillis: Int = 10_000,
    private val uploadTimeoutMillis: Int = 30_000,
    private val onSessionExpired: suspend (AccountSession, String) -> Unit = { _, _ -> },
    private val previewBackup: suspend (String) -> ParsedBackup = BackupFormat::parse,
    private val restoreBackup: suspend (ParsedBackup, Boolean) -> Unit = { _, _ -> },
    private val downloadTimeoutMillis: Int = 30_000,
    private val exportIncrementalBackup: suspend () -> PreparedBackup = {
        error("此环境未配置增量备份生成器")
    },
    private val onBackupSucceeded: suspend (String) -> Unit = {}
) {
    private data class Credential(
        val serverUrl: String,
        val session: AccountSession
    )

    private data class UploadSnapshot(
        val credential: Credential,
        val generation: Long,
        val startedAtMillis: Long,
        val fileName: String,
        val content: String,
        val note: String,
        val snapshotToCommit: String,
        val incremental: Boolean
    )

    private data class PendingRestore(
        val credential: Credential,
        val generation: Long,
        val record: CloudBackupRecord,
        val parsed: ParsedBackup,
        val preview: CloudBackupPreview,
        val requestId: Long
    )

    private val _state = MutableStateFlow(CloudBackupUiState())
    val state: StateFlow<CloudBackupUiState> = _state.asStateFlow()

    @Volatile
    private var credential: Credential? = null
    private val generation = AtomicLong()
    private val listRequestId = AtomicLong()
    private val uploadMutex = Mutex()
    private val restoreMutex = Mutex()
    private val downloadRequestId = AtomicLong()
    private val deleteRequestId = AtomicLong()
    @Volatile
    private var pendingUpload: UploadSnapshot? = null
    @Volatile
    private var lastUploadNote = ""
    @Volatile
    private var lastUploadIncremental = false
    @Volatile
    private var pendingRestore: PendingRestore? = null

    /**
     * Returns true only when a newly authenticated account should trigger an initial list request.
     * Tokens stay in private controller state and never enter UI state, Room or a backup.
     */
    @Synchronized
    fun updateAccount(serverUrl: String, session: SessionState): Boolean {
        val normalized = serverUrl.trim().trimEnd('/')
        val authenticated = session as? SessionState.Authenticated
        val next = authenticated?.let {
            Credential(normalized, it.session)
        }
        if (next == credential && normalized == _state.value.serverUrl) {
            return false
        }
        generation.incrementAndGet()
        listRequestId.incrementAndGet()
        downloadRequestId.incrementAndGet()
        deleteRequestId.incrementAndGet()
        credential = next
        pendingUpload = null
        lastUploadNote = ""
        lastUploadIncremental = false
        pendingRestore = null
        _state.value = CloudBackupUiState(
            serverUrl = normalized,
            list = if (next == null) CloudListState.SignedOut else CloudListState.Loading
        )
        return next != null
    }

    suspend fun refresh() {
        loadPage(page = 1, query = _state.value.query)
    }

    suspend fun search(query: String) {
        val cleaned = query.trim()
        _state.update { it.copy(query = cleaned) }
        if (credential == null) return
        loadPage(page = 1, query = cleaned)
    }

    suspend fun nextPage() {
        val current = _state.value.list
        val next = when (current) {
            is CloudListState.Content -> if (current.hasNext) current.page + 1 else return
            is CloudListState.Offline -> current.page + 1
            is CloudListState.Error -> current.page + 1
            else -> return
        }
        loadPage(next, _state.value.query)
    }

    suspend fun previousPage() {
        val current = _state.value.list
        val previous = when (current) {
            is CloudListState.Content -> if (current.hasPrevious) current.page - 1 else return
            is CloudListState.Offline -> (current.page - 1).coerceAtLeast(1)
            is CloudListState.Error -> (current.page - 1).coerceAtLeast(1)
            else -> return
        }
        loadPage(previous, _state.value.query)
    }

    suspend fun download(record: CloudBackupRecord) {
        val cred = credential
        val expectedGeneration = generation.get()
        val expectedRequestId = downloadRequestId.incrementAndGet()
        pendingRestore = null
        if (cred == null) {
            _state.update {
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
        _state.update { it.copy(download = CloudDownloadState.Downloading(record, 0)) }
        val result = try {
            api.download(
                serverUrl = cred.serverUrl,
                accessToken = cred.session.accessToken,
                id = requireNotNull(record.id) { "云端备份记录缺少 id" },
                timeoutMillis = downloadTimeoutMillis
            ) { progress ->
                if (isCurrentDownload(cred, expectedGeneration, expectedRequestId)) {
                    _state.update { current ->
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
            if (isCurrentDownload(cred, expectedGeneration, expectedRequestId)) {
                _state.update {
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
        if (!isCurrentDownload(cred, expectedGeneration, expectedRequestId)) return
        when (result) {
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        download = CloudDownloadState.Failure(
                            record = record,
                            message = downloadFailureMessage(result),
                            kind = result.kind,
                            canRetry = result.kind != ApiFailureKind.UNAUTHORIZED && !isMissingTarget(result)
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
                    _state.update {
                        it.copy(
                            download = CloudDownloadState.Failure(
                                record = record,
                                message = "备份无法预览：${
                                    error.message?.takeIf { value -> value.isNotBlank() } ?: "格式校验失败"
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
                _state.update { current ->
                    if (isCurrentDownload(cred, expectedGeneration, expectedRequestId)) {
                        current.copy(download = CloudDownloadState.Preview(record, preview))
                    } else {
                        current
                    }
                }
            }
        }
    }

    fun cancelRestore() {
        if (_state.value.download is CloudDownloadState.Restoring) return
        downloadRequestId.incrementAndGet()
        pendingRestore = null
        _state.update { current ->
            if (current.download is CloudDownloadState.Restoring) {
                current
            } else {
                current.copy(download = CloudDownloadState.Idle)
            }
        }
    }

    suspend fun confirmRestore(overwrite: Boolean) {
        if (_state.value.download !is CloudDownloadState.Preview) return
        performRestore(overwrite)
    }

    suspend fun retryRestore() {
        val failure = _state.value.download as? CloudDownloadState.Failure ?: return
        if (failure.preview == null || failure.overwrite == null || !failure.canRetry) return
        performRestore(failure.overwrite)
    }

    private suspend fun performRestore(overwrite: Boolean) {
        if (!restoreMutex.tryLock()) return
        try {
            val pending = pendingRestore ?: return
            if (!isCurrent(pending.credential, pending.generation) ||
                pending.requestId != downloadRequestId.get()
            ) {
                return
            }
            _state.update { current ->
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
                if (isCurrent(pending.credential, pending.generation) &&
                    pending.requestId == downloadRequestId.get()
                ) {
                    pendingRestore = null
                    _state.update {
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
                if (isCurrent(pending.credential, pending.generation) &&
                    pending.requestId == downloadRequestId.get()
                ) {
                    pendingRestore = null
                    _state.update {
                        if (it.download is CloudDownloadState.Restoring) {
                            it.copy(download = CloudDownloadState.Idle)
                        } else {
                            it
                        }
                    }
                }
                throw error
            } catch (error: Throwable) {
                if (isCurrent(pending.credential, pending.generation) &&
                    pending.requestId == downloadRequestId.get()
                ) {
                    _state.update {
                        it.copy(
                            download = CloudDownloadState.Failure(
                                record = pending.record,
                                message = "恢复失败：${
                                    error.message?.takeIf { value -> value.isNotBlank() } ?: "事务提交失败"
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

    fun requestDelete(record: CloudBackupRecord) {
        if (_state.value.delete is CloudDeleteState.Deleting) return
        _state.update { it.copy(delete = CloudDeleteState.Confirmation(record)) }
    }

    fun cancelDelete() {
        if (_state.value.delete is CloudDeleteState.Deleting) return
        deleteRequestId.incrementAndGet()
        _state.update { it.copy(delete = CloudDeleteState.Idle) }
    }

    suspend fun confirmDelete() {
        val confirmation = _state.value.delete as? CloudDeleteState.Confirmation ?: return
        performDelete(confirmation.record)
    }

    suspend fun retryDelete() {
        val failure = _state.value.delete as? CloudDeleteState.Failure ?: return
        if (!failure.canRetry) return
        performDelete(failure.record)
    }

    private suspend fun performDelete(record: CloudBackupRecord) {
        val cred = credential
        val expectedGeneration = generation.get()
        val expectedRequestId = deleteRequestId.incrementAndGet()
        if (cred == null) {
            _state.update {
                it.copy(
                    delete = CloudDeleteState.Failure(
                        record,
                        "请先登录账号再删除云端备份；本地训练和本地备份未改变。",
                        ApiFailureKind.UNAUTHORIZED,
                        canRetry = false
                    )
                )
            }
            return
        }
        _state.update { it.copy(delete = CloudDeleteState.Deleting(record)) }
        val result = try {
            api.delete(
                serverUrl = cred.serverUrl,
                accessToken = cred.session.accessToken,
                id = requireNotNull(record.id) { "云端备份记录缺少 id" },
                timeoutMillis = downloadTimeoutMillis
            )
        } catch (error: CancellationException) {
            if (isCurrentDelete(cred, expectedGeneration, expectedRequestId)) {
                _state.update {
                    if (it.delete is CloudDeleteState.Deleting) {
                        it.copy(delete = CloudDeleteState.Idle)
                    } else {
                        it
                    }
                }
            }
            throw error
        } catch (error: Throwable) {
            ApiResult.Failure(
                ApiFailureKind.SERVER,
                error.message?.takeIf { it.isNotBlank() } ?: "删除请求失败"
            )
        }
        if (!isCurrentDelete(cred, expectedGeneration, expectedRequestId)) return
        when (result) {
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        delete = CloudDeleteState.Failure(
                            record = record,
                            message = deleteFailureMessage(result),
                            kind = result.kind,
                            canRetry = result.kind != ApiFailureKind.UNAUTHORIZED && !isMissingTarget(result)
                        )
                    )
                }
                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                    expireCredential(cred, expectedGeneration)
                }
            }
            is ApiResult.Success -> {
                var refreshPage = 1
                _state.update { current ->
                    val content = current.list as? CloudListState.Content
                    val remaining = content?.records?.filterNot { it.id == record.id }
                    if (content != null && remaining != null) {
                        val updated = content.copy(
                            records = remaining,
                            total = (content.total - 1).coerceAtLeast(remaining.size)
                        )
                        refreshPage = if (updated.records.isEmpty() && updated.page > 1) {
                            updated.page - 1
                        } else {
                            updated.page
                        }
                        current.copy(list = updated, delete = CloudDeleteState.Success(record))
                    } else {
                        current.copy(delete = CloudDeleteState.Success(record))
                    }
                }
                loadPage(refreshPage, _state.value.query)
            }
        }
    }

    private fun isCurrentDownload(cred: Credential, expectedGeneration: Long, requestId: Long): Boolean =
        isCurrent(cred, expectedGeneration) && downloadRequestId.get() == requestId

    private fun isCurrentDelete(cred: Credential, expectedGeneration: Long, requestId: Long): Boolean =
        isCurrent(cred, expectedGeneration) && deleteRequestId.get() == requestId

    private suspend fun loadPage(page: Int, query: String) {
        val cred = credential
        if (cred == null) {
            _state.update { it.copy(list = CloudListState.SignedOut, query = query) }
            return
        }
        val expectedGeneration = generation.get()
        val expectedRequestId = listRequestId.incrementAndGet()
        val current = _state.value.list
        val samePage = (current as? CloudListState.Content)?.takeIf { it.page == page }
        _state.update {
            it.copy(
                query = query,
                list = if (samePage != null) samePage.copy(refreshing = true) else CloudListState.Loading
            )
        }
        val result = api.list(
            serverUrl = cred.serverUrl,
            accessToken = cred.session.accessToken,
            page = page,
            size = pageSize,
            keyword = query,
            timeoutMillis = listTimeoutMillis
        )
        if (!isCurrent(cred, expectedGeneration) || expectedRequestId != listRequestId.get()) return
        when (result) {
            is ApiResult.Success -> {
                val value = result.value
                _state.update {
                    it.copy(
                        list = if (value.records.isEmpty()) {
                            CloudListState.Empty
                        } else {
                            CloudListState.Content(
                                records = value.records,
                                page = page,
                                pageSize = pageSize,
                                total = maxOf(value.total, value.records.size)
                            )
                        }
                    )
                }
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        list = when (result.kind) {
                            ApiFailureKind.NETWORK,
                            ApiFailureKind.TIMEOUT,
                            ApiFailureKind.INVALID_ADDRESS -> CloudListState.Offline(
                                message = result.message,
                                page = page,
                                pageSize = pageSize,
                                query = query
                            )
                            ApiFailureKind.UNAUTHORIZED -> CloudListState.Error(
                                message = "登录状态已失效，请在页面上方重新登录账号",
                                needsLogin = true,
                                page = page,
                                pageSize = pageSize,
                                query = query
                            )
                            else -> CloudListState.Error(
                                message = result.message,
                                needsLogin = false,
                                page = page,
                                pageSize = pageSize,
                                query = query
                            )
                        }
                    )
                }
                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                    expireCredential(cred, expectedGeneration)
                }
            }
        }
    }

    /**
     * A retry sends the exact snapshot that failed, including the same filename and note.
     * A new explicit upload always creates a fresh full snapshot from local facts.
     */
    suspend fun upload(note: String) {
        if (!uploadMutex.tryLock()) return
        val refreshAfterSuccess = try {
            lastUploadIncremental = false
            performUpload(note.trim(), reuseFailedSnapshot = false, incremental = false)
        } finally {
            uploadMutex.unlock()
        }
        if (refreshAfterSuccess) loadPage(page = 1, query = _state.value.query)
    }

    /**
     * Uploads a version 1.0 incremental document containing only dates added
     * or changed since the last successful backup.
     */
    suspend fun uploadIncremental(note: String) {
        if (!uploadMutex.tryLock()) return
        val refreshAfterSuccess = try {
            lastUploadIncremental = true
            performUpload(note.trim(), reuseFailedSnapshot = false, incremental = true)
        } finally {
            uploadMutex.unlock()
        }
        if (refreshAfterSuccess) loadPage(page = 1, query = _state.value.query)
    }

    suspend fun retryUpload() {
        if (!uploadMutex.tryLock()) return
        val refreshAfterSuccess = try {
            performUpload(lastUploadNote, reuseFailedSnapshot = true, incremental = lastUploadIncremental)
        } finally {
            uploadMutex.unlock()
        }
        if (refreshAfterSuccess) loadPage(page = 1, query = _state.value.query)
    }

    private suspend fun performUpload(note: String, reuseFailedSnapshot: Boolean, incremental: Boolean): Boolean {
        val cred = credential
        if (cred == null) {
            pendingUpload = null
            _state.update {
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
        val expectedGeneration = generation.get()
        lastUploadNote = note
        var snapshot = pendingUpload?.takeIf {
            reuseFailedSnapshot && it.credential == cred && it.generation == expectedGeneration
        }
        if (snapshot == null) {
            _state.update { it.copy(upload = CloudUploadState.Uploading(0), message = null) }
            val prepared = try {
                if (incremental) exportIncrementalBackup() else {
                    val content = exportBackup()
                    PreparedBackup(content, content, incremental = false)
                }
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (isCurrent(cred, expectedGeneration)) {
                    pendingUpload = null
                    _state.update {
                        it.copy(
                            upload = CloudUploadState.Failure(
                                message = "生成本地${if (incremental) "增量" else "完整"}备份失败：${
                                    error.message?.takeIf { value -> value.isNotBlank() } ?: "未知错误"
                                }；本地数据未改变。",
                                kind = ApiFailureKind.SERVER,
                                canRetry = true
                            )
                        )
                    }
                }
                return false
            }
            if (!isCurrent(cred, expectedGeneration)) return false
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
            _state.update { it.copy(upload = CloudUploadState.Uploading(0), message = null) }
        }
        val active = snapshot
        val result = api.upload(
            serverUrl = active.credential.serverUrl,
            accessToken = active.credential.session.accessToken,
            fileName = active.fileName,
            content = active.content,
            note = active.note,
            timeoutMillis = uploadTimeoutMillis
        ) { progress ->
            if (isCurrent(active.credential, active.generation)) {
                _state.update { current ->
                    if (current.upload is CloudUploadState.Uploading) {
                        current.copy(upload = CloudUploadState.Uploading(progress.coerceIn(0, 100)))
                    } else {
                        current
                    }
                }
            }
        }
        if (!isCurrent(active.credential, active.generation)) return false
        return when (result) {
            is ApiResult.Success -> {
                pendingUpload = null
                try {
                    onBackupSucceeded(active.snapshotToCommit)
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (_: Throwable) {
                    // The server already owns the backup. A failed local
                    // baseline update can only make the next incremental
                    // export repeat dates, which is idempotent.
                }
                _state.update {
                    it.copy(
                        upload = CloudUploadState.Success(
                            record = result.value,
                            completedAtMillis = clock()
                        )
                    )
                }
                true
            }
            is ApiResult.Failure -> {
                if (result.kind == ApiFailureKind.UNAUTHORIZED) pendingUpload = null
                _state.update {
                    it.copy(
                        upload = CloudUploadState.Failure(
                            message = uploadFailureMessage(result),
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

    private fun isCurrent(cred: Credential, expectedGeneration: Long): Boolean =
        generation.get() == expectedGeneration && credential == cred

    private suspend fun expireCredential(cred: Credential, expectedGeneration: Long) {
        if (isCurrent(cred, expectedGeneration)) {
            onSessionExpired(
                cred.session,
                "云端请求发现账号会话已失效，请重新登录；本地训练和本地备份未改变"
            )
        }
    }

    private fun downloadFailureMessage(failure: ApiResult.Failure): String = when {
        failure.kind == ApiFailureKind.UNAUTHORIZED ->
            "下载失败：登录状态已失效，请重新登录后再试；本地数据未改变。"
        isMissingTarget(failure) ->
            "下载失败：这份云端备份不存在或已被清理，无需继续重试；本地数据未改变。"
        failure.kind == ApiFailureKind.NETWORK || failure.kind == ApiFailureKind.TIMEOUT ->
            "下载失败：${failure.message}。请检查网络、服务器状态或页面上方的服务器地址；本地数据未改变，可重试。"
        failure.kind == ApiFailureKind.INVALID_ADDRESS ->
            "下载失败：服务器地址不可用（${failure.message}）；本地数据未改变。"
        else ->
            "下载失败：${failure.message}。本地数据未改变，可重试或刷新列表。"
    }

    private fun deleteFailureMessage(failure: ApiResult.Failure): String = when {
        failure.kind == ApiFailureKind.UNAUTHORIZED ->
            "删除失败：登录状态已失效，请重新登录后再试；本地训练和本地备份未改变。"
        isMissingTarget(failure) ->
            "删除失败：这份云端备份已不存在或已被清理，本地训练和本地备份未改变。"
        else ->
            "删除失败：${failure.message}。云端记录可能仍存在，请重试或稍后刷新列表；本地训练和本地备份未改变。"
    }

    private fun isMissingTarget(failure: ApiResult.Failure): Boolean =
        failure.httpStatus == 404 ||
            failure.message.contains("不存在或已被清理") ||
            failure.message.contains("备份记录不存在")

    private fun uploadFailureMessage(failure: ApiResult.Failure): String = when (failure.kind) {
        ApiFailureKind.UNAUTHORIZED ->
            "上传失败：登录状态已失效，请重新登录后再上传；本地数据未改变。"
        ApiFailureKind.NETWORK, ApiFailureKind.TIMEOUT ->
            "上传失败：${failure.message}。请检查网络、服务器状态或页面上方的服务器地址；本地数据未改变，可重试。"
        ApiFailureKind.INVALID_ADDRESS ->
            "上传失败：自定义服务器地址不可用（${failure.message}）。请在页面上方检查并保存可用地址；本地数据未改变。"
        else ->
            "上传失败：${failure.message}。请稍后重试或检查服务器；本地数据未改变。"
    }
}
