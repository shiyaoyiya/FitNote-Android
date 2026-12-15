package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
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
    private val onSessionExpired: suspend (AccountSession, String) -> Unit = { _, _ -> }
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
        val note: String
    )

    private val _state = MutableStateFlow(CloudBackupUiState())
    val state: StateFlow<CloudBackupUiState> = _state.asStateFlow()

    @Volatile
    private var credential: Credential? = null
    private val generation = AtomicLong()
    private val listRequestId = AtomicLong()
    private val uploadMutex = Mutex()
    @Volatile
    private var pendingUpload: UploadSnapshot? = null
    @Volatile
    private var lastUploadNote = ""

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
        credential = next
        pendingUpload = null
        lastUploadNote = ""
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
            performUpload(note.trim(), reuseFailedSnapshot = false)
        } finally {
            uploadMutex.unlock()
        }
        if (refreshAfterSuccess) loadPage(page = 1, query = _state.value.query)
    }

    suspend fun retryUpload() {
        if (!uploadMutex.tryLock()) return
        val refreshAfterSuccess = try {
            performUpload(lastUploadNote, reuseFailedSnapshot = true)
        } finally {
            uploadMutex.unlock()
        }
        if (refreshAfterSuccess) loadPage(page = 1, query = _state.value.query)
    }

    private suspend fun performUpload(note: String, reuseFailedSnapshot: Boolean): Boolean {
        val cred = credential
        if (cred == null) {
            pendingUpload = null
            _state.update {
                it.copy(
                    upload = CloudUploadState.Failure(
                        message = "请先在页面上方登录账号，再显式上传完整本地备份。",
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
            val content = try {
                exportBackup()
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                if (isCurrent(cred, expectedGeneration)) {
                    pendingUpload = null
                    _state.update {
                        it.copy(
                            upload = CloudUploadState.Failure(
                                message = "生成本地完整备份失败：${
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
                fileName = "fitnote_backup_$startedAt.json",
                content = content,
                note = note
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
