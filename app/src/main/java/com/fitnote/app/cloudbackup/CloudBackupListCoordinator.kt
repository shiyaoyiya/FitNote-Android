package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

/** Owns paging, searching, refreshing and stale-response rejection for backup history. */
internal class CloudBackupListCoordinator(
    private val api: CloudBackupApi,
    private val state: MutableStateFlow<CloudBackupUiState>,
    private val credentials: CloudCredentialGuard,
    private val pageSize: Int,
    private val timeoutMillis: Int,
    private val expireCredential: suspend (CloudCredential, Long) -> Unit
) {
    private val requestId = AtomicLong()

    fun invalidate() {
        requestId.incrementAndGet()
    }

    suspend fun refresh() {
        loadPage(page = 1, query = state.value.query)
    }

    suspend fun search(query: String) {
        val cleaned = query.trim()
        state.update { it.copy(query = cleaned) }
        if (credentials.current() == null) return
        loadPage(page = 1, query = cleaned)
    }

    suspend fun nextPage() {
        val next = when (val current = state.value.list) {
            is CloudListState.Content -> if (current.hasNext) current.page + 1 else return
            is CloudListState.Offline -> current.page + 1
            is CloudListState.Error -> current.page + 1
            else -> return
        }
        loadPage(next, state.value.query)
    }

    suspend fun previousPage() {
        val previous = when (val current = state.value.list) {
            is CloudListState.Content -> if (current.hasPrevious) current.page - 1 else return
            is CloudListState.Offline -> (current.page - 1).coerceAtLeast(1)
            is CloudListState.Error -> (current.page - 1).coerceAtLeast(1)
            else -> return
        }
        loadPage(previous, state.value.query)
    }

    internal suspend fun loadPage(page: Int, query: String) {
        val cred = credentials.current()
        if (cred == null) {
            state.update { it.copy(list = CloudListState.SignedOut, query = query) }
            return
        }
        val expectedGeneration = credentials.generation()
        val expectedRequestId = requestId.incrementAndGet()
        val current = state.value.list
        val samePage = (current as? CloudListState.Content)?.takeIf { it.page == page }
        state.update {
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
            timeoutMillis = timeoutMillis
        )
        if (!credentials.isCurrent(cred, expectedGeneration) || expectedRequestId != requestId.get()) return
        when (result) {
            is ApiResult.Success -> {
                val value = result.value
                state.update {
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
                state.update {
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
}
