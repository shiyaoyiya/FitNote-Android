package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

class CloudBackupController(
    private val api: CloudBackupApi,
    private val exportBackup: suspend () -> String,
    private val clock: () -> Long = System::currentTimeMillis,
    private val pageSize: Int = 10,
    private val listTimeoutMillis: Int = 10_000,
    private val uploadTimeoutMillis: Int = 30_000
) {
    private data class Credential(
        val serverUrl: String,
        val accessToken: String,
        val accountKey: String
    )

    private val _state = MutableStateFlow(CloudBackupUiState())
    val state: StateFlow<CloudBackupUiState> = _state.asStateFlow()

    private var credential: Credential? = null
    private var generation = 0L
    private var listRequestId = 0L
    private var lastUploadNote = ""

    /**
     * Returns true only when a newly authenticated account should trigger an initial list request.
     * Credentials stay inside the controller and are never exposed through UI state.
     */
    @Synchronized
    fun updateAccount(serverUrl: String, session: SessionState): Boolean {
        val normalized = serverUrl.trim().trimEnd('/')
        val authenticated = session as? SessionState.Authenticated
        val next = authenticated?.let { authenticatedSession ->
            val user = authenticatedSession.session.user
            Credential(
                serverUrl = normalized,
                accessToken = authenticatedSession.session.accessToken,
                accountKey = listOf(
                    normalized,
                    user.id.orEmpty(),
                    user.username,
                    authenticatedSession.session.accessToken
                ).joinToString("|")
            )
        }
        if (next?.accountKey == credential?.accountKey && normalized == _state.value.serverUrl) {
            return false
        }
        generation++
        listRequestId++
        credential = next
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
        val expectedGeneration = generation
        val expectedRequestId = ++listRequestId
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
            accessToken = cred.accessToken,
            page = page,
            size = pageSize,
            keyword = query,
            timeoutMillis = listTimeoutMillis
        )
        if (expectedGeneration != generation || expectedRequestId != listRequestId || cred != credential) return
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
            }
        }
    }

    suspend fun upload(note: String) {
        val cred = credential
        if (cred == null) {
            _state.update {
                it.copy(
                    upload = CloudUploadState.Failure(
                        message = "请先在页面上方登录账号，再显式上传完整本地备份。",
                        kind = ApiFailureKind.UNAUTHORIZED,
                        canRetry = false
                    )
                )
            }
            return
        }
        val expectedGeneration = generation
        lastUploadNote = note.trim()
        _state.update { it.copy(upload = CloudUploadState.Uploading(0), message = null) }
        val content = try {
            exportBackup()
        } catch (error: Throwable) {
            if (expectedGeneration == generation) {
                _state.update {
                    it.copy(
                        upload = CloudUploadState.Failure(
                            message = "生成本地完整备份失败：${error.message?.takeIf { value -> value.isNotBlank() } ?: "未知错误"}；本地数据未改变。",
                            kind = ApiFailureKind.SERVER,
                            canRetry = true
                        )
                    )
                }
            }
            return
        }
        if (expectedGeneration != generation || cred != credential) return
        val fileName = "fitnote_backup_${clock()}.json"
        val result = api.upload(
            serverUrl = cred.serverUrl,
            accessToken = cred.accessToken,
            fileName = fileName,
            content = content,
            note = lastUploadNote,
            timeoutMillis = uploadTimeoutMillis
        ) { progress ->
            if (expectedGeneration == generation && cred == credential) {
                _state.update { current ->
                    if (current.upload is CloudUploadState.Uploading) {
                        current.copy(upload = CloudUploadState.Uploading(progress.coerceIn(0, 100)))
                    } else {
                        current
                    }
                }
            }
        }
        if (expectedGeneration != generation || cred != credential) return
        when (result) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        upload = CloudUploadState.Success(
                            record = result.value,
                            completedAtMillis = clock()
                        )
                    )
                }
                loadPage(page = 1, query = _state.value.query)
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        upload = CloudUploadState.Failure(
                            message = uploadFailureMessage(result),
                            kind = result.kind,
                            canRetry = result.kind != ApiFailureKind.UNAUTHORIZED
                        )
                    )
                }
            }
        }
    }

    suspend fun retryUpload() {
        upload(lastUploadNote)
    }

    private fun uploadFailureMessage(failure: ApiResult.Failure): String = when (failure.kind) {
        ApiFailureKind.UNAUTHORIZED ->
            "上传失败：登录状态已失效，请重新登录后再上传；本地数据未改变。"
        ApiFailureKind.NETWORK, ApiFailureKind.TIMEOUT ->
            "上传失败：${failure.message}。本地数据未改变，可稍后重试。"
        else ->
            "上传失败：${failure.message}。本地数据未改变，可重试。"
    }
}
