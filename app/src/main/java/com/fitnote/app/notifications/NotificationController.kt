package com.fitnote.app.notifications

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.concurrent.atomic.AtomicLong

data class NotificationInboxUiState(
    val serverUrl: String = "",
    val signedIn: Boolean = false,
    val items: List<NotificationItem> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val hasMore: Boolean = false,
    val unreadCount: Long = 0,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val refreshing: Boolean = false,
    val stale: Boolean = false,
    val listError: String? = null,
    val needsLogin: Boolean = false,
    val busyItemId: Long? = null,
    val markingAll: Boolean = false,
    val actionError: String? = null,
    val selected: NotificationItem? = null,
    val navigation: NotificationNavigation? = null
)

class NotificationController(
    private val api: NotificationApi,
    private val resolver: NotificationTargetResolver,
    private val pageSize: Int = 20,
    private val timeoutMillis: Int = 10_000,
    private val onSessionExpired: suspend (AccountSession, String) -> Unit = { _, _ -> }
) {
    private data class Credential(
        val serverUrl: String,
        val session: AccountSession
    )

    private val _state = MutableStateFlow(NotificationInboxUiState())
    val state: StateFlow<NotificationInboxUiState> = _state.asStateFlow()
    private val mutex = Mutex()
    private val generation = AtomicLong()
    private val navigationSerial = AtomicLong()

    @Volatile
    private var credential: Credential? = null

    @Synchronized
    fun updateAccount(serverUrl: String, session: SessionState): Boolean {
        val normalized = serverUrl.trim().trimEnd('/')
        val next = (session as? SessionState.Authenticated)?.let { Credential(normalized, it.session) }
        if (next == credential && normalized == _state.value.serverUrl) return false
        generation.incrementAndGet()
        credential = next
        _state.value = NotificationInboxUiState(
            serverUrl = normalized,
            signedIn = next != null,
            loading = next != null
        )
        return next != null
    }

    suspend fun refresh() = mutex.withLock {
        val cred = credential
        if (cred == null) {
            _state.value = NotificationInboxUiState(
                serverUrl = _state.value.serverUrl,
                signedIn = false
            )
            return@withLock
        }
        val activeGeneration = generation.get()
        val current = _state.value
        _state.value = current.copy(
            loading = current.items.isEmpty(),
            refreshing = current.items.isNotEmpty(),
            listError = null,
            needsLogin = false
        )
        val listed = api.list(cred.serverUrl, cred.session.accessToken, 1, pageSize, timeoutMillis)
        if (!isCurrent(cred, activeGeneration)) return@withLock
        when (listed) {
            is ApiResult.Failure -> failLoad(cred, listed, initial = true)
            is ApiResult.Success -> {
                val counts = api.unreadCounts(cred.serverUrl, cred.session.accessToken, timeoutMillis)
                if (!isCurrent(cred, activeGeneration)) return@withLock
                when (counts) {
                    is ApiResult.Success -> {
                        val items = listed.value.records.distinctBy { it.id }
                        val unread = counts.value.total
                        _state.value = _state.value.copy(
                            items = items,
                            total = listed.value.total,
                            loadedPage = 1,
                            hasMore = listed.value.records.isNotEmpty() && items.size.toLong() < listed.value.total,
                            unreadCount = unread,
                            loading = false,
                            refreshing = false,
                            stale = false,
                            listError = null,
                            needsLogin = false
                        )
                    }
                    is ApiResult.Failure -> {
                        if (counts.kind == ApiFailureKind.UNAUTHORIZED) {
                            expire(cred, activeGeneration, counts.message)
                        } else {
                            val items = listed.value.records.distinctBy { it.id }
                            _state.value = _state.value.copy(
                                items = items,
                                total = listed.value.total,
                                loadedPage = 1,
                                hasMore = listed.value.records.isNotEmpty() && items.size.toLong() < listed.value.total,
                                loading = false,
                                refreshing = false,
                                stale = true,
                                listError = "通知列表已加载，但未读数读取失败：${counts.message}"
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun loadMore() = mutex.withLock {
        val cred = credential ?: return@withLock
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore || current.loadedPage < 1) {
            return@withLock
        }
        val activeGeneration = generation.get()
        val requestedPage = current.loadedPage + 1
        _state.value = current.copy(loadingMore = true, listError = null)
        val result = api.list(
            cred.serverUrl,
            cred.session.accessToken,
            requestedPage,
            pageSize,
            timeoutMillis
        )
        if (!isCurrent(cred, activeGeneration)) return@withLock
        when (result) {
            is ApiResult.Success -> {
                val merged = (_state.value.items + result.value.records).distinctBy { it.id }
                _state.value = _state.value.copy(
                    items = merged,
                    total = result.value.total,
                    loadedPage = requestedPage,
                    hasMore = result.value.records.isNotEmpty() && merged.size.toLong() < result.value.total,
                    loadingMore = false,
                    stale = false,
                    listError = null
                )
            }
            is ApiResult.Failure -> {
                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                    expire(cred, activeGeneration, result.message)
                } else {
                    _state.value = _state.value.copy(
                        loadingMore = false,
                        stale = _state.value.items.isNotEmpty(),
                        listError = "加载更多通知失败：${result.message}。已有内容保持不变，可重试。"
                    )
                }
            }
        }
    }

    suspend fun markAllRead() = mutex.withLock {
        val cred = credential
        if (cred == null) {
            _state.value = _state.value.copy(actionError = "请先登录账号后管理通知")
            return@withLock
        }
        if (_state.value.markingAll) return@withLock
        val activeGeneration = generation.get()
        _state.value = _state.value.copy(markingAll = true, actionError = null)
        val result = api.markAllRead(cred.serverUrl, cred.session.accessToken, timeoutMillis)
        if (!isCurrent(cred, activeGeneration)) return@withLock
        when (result) {
            is ApiResult.Success -> _state.value = _state.value.copy(
                items = _state.value.items.map { it.copy(isRead = true) },
                unreadCount = 0,
                markingAll = false,
                actionError = null,
                stale = false
            )
            is ApiResult.Failure -> {
                if (result.kind == ApiFailureKind.UNAUTHORIZED) {
                    expire(cred, activeGeneration, result.message)
                } else {
                    _state.value = _state.value.copy(
                        markingAll = false,
                        actionError = "全部已读失败：${result.message}。未读状态保持不变，可重试。"
                    )
                }
            }
        }
    }

    suspend fun open(item: NotificationItem) = mutex.withLock {
        val cred = credential
        if (cred == null) {
            _state.value = _state.value.copy(actionError = "请先登录账号后打开通知")
            return@withLock
        }
        if (_state.value.busyItemId != null || _state.value.markingAll) return@withLock
        val activeGeneration = generation.get()
        val latest = _state.value.items.firstOrNull { it.id == item.id } ?: item
        val planned = NotificationDestinations.plan(latest)
        _state.value = _state.value.copy(busyItemId = latest.id, actionError = null)
        val resolution = if (planned is NotificationTarget.InboxFallback) {
            TargetResolution.Available(planned)
        } else {
            resolver.resolve(cred.serverUrl, cred.session.accessToken, planned)
        }
        if (!isCurrent(cred, activeGeneration)) return@withLock
        when (resolution) {
            is TargetResolution.Missing -> {
                _state.value = _state.value.copy(
                    busyItemId = null,
                    selected = latest,
                    actionError = resolution.message
                )
            }
            is TargetResolution.Failed -> {
                _state.value = _state.value.copy(busyItemId = null)
                if (resolution.kind == ApiFailureKind.UNAUTHORIZED) {
                    expire(cred, activeGeneration, resolution.message)
                } else {
                    _state.value = _state.value.copy(
                        actionError = "无法打开关联对象：${resolution.message}。通知保持未读，可重试。"
                    )
                }
            }
            is TargetResolution.Available -> openAvailable(cred, activeGeneration, latest, resolution.target)
        }
    }

    private suspend fun openAvailable(
        cred: Credential,
        activeGeneration: Long,
        latest: NotificationItem,
        target: NotificationTarget
    ) {
        var shown = latest
        if (!latest.isRead) {
            val marked = api.markRead(
                cred.serverUrl,
                cred.session.accessToken,
                latest.id,
                timeoutMillis
            )
            if (!isCurrent(cred, activeGeneration)) return
            when (marked) {
                is ApiResult.Failure -> {
                    _state.value = _state.value.copy(busyItemId = null)
                    if (marked.kind == ApiFailureKind.UNAUTHORIZED) {
                        expire(cred, activeGeneration, marked.message)
                    } else {
                        _state.value = _state.value.copy(
                            actionError = "标记已读失败：${marked.message}。通知保持未读，可重试。"
                        )
                    }
                    return
                }
                is ApiResult.Success -> {
                    shown = latest.copy(isRead = true)
                    _state.value = _state.value.copy(
                        items = _state.value.items.map { if (it.id == latest.id) shown else it },
                        unreadCount = (_state.value.unreadCount - 1L).coerceAtLeast(0L)
                    )
                }
            }
        }
        if (target is NotificationTarget.InboxFallback) {
            _state.value = _state.value.copy(
                busyItemId = null,
                selected = shown,
                actionError = null,
                navigation = null
            )
        } else {
            _state.value = _state.value.copy(
                busyItemId = null,
                selected = null,
                actionError = null,
                navigation = NotificationNavigation(navigationSerial.incrementAndGet(), target)
            )
        }
    }

    fun dismissDetail() {
        _state.value = _state.value.copy(selected = null, actionError = null)
    }

    fun navigationConsumed(serial: Long) {
        if (_state.value.navigation?.serial == serial) {
            _state.value = _state.value.copy(navigation = null)
        }
    }

    private suspend fun failLoad(
        cred: Credential,
        failure: ApiResult.Failure,
        initial: Boolean
    ) {
        if (failure.kind == ApiFailureKind.UNAUTHORIZED) {
            expire(cred, generation.get(), failure.message)
            return
        }
        val current = _state.value
        _state.value = current.copy(
            loading = false,
            refreshing = false,
            loadingMore = false,
            stale = current.items.isNotEmpty(),
            needsLogin = false,
            listError = if (initial) {
                "通知加载失败：${failure.message}。未显示缓存，也不会改动任何通知的已读状态。"
            } else {
                "刷新通知失败：${failure.message}。当前显示的是上次成功加载的内容，并非实时状态。"
            }
        )
    }

    private suspend fun expire(cred: Credential, activeGeneration: Long, reason: String) {
        if (!isCurrent(cred, activeGeneration)) return
        _state.value = NotificationInboxUiState(
            serverUrl = _state.value.serverUrl,
            signedIn = true,
            needsLogin = true,
            listError = "登录状态已失效，请到账号与连接重新登录。$reason"
        )
        onSessionExpired(cred.session, "通知登录状态已失效，请重新登录；本地训练与备份未改变")
    }

    private fun isCurrent(cred: Credential, activeGeneration: Long): Boolean =
        credential == cred && generation.get() == activeGeneration
}
