package com.fitnote.app.feedback

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class FeedbackRepository(
    private val api: FeedbackApi,
    private val serverProvider: () -> String,
    private val sessionProvider: () -> AccountSession?,
    private val pageSize: Int = 10,
    private val now: () -> Long = System::currentTimeMillis,
    private val pendingStore: FeedbackPendingStore? = null
) {
    private val mutex = Mutex()
    private val identityLock = Any()
    private val _state = MutableStateFlow(FeedbackUiState())
    val state: StateFlow<FeedbackUiState> = _state.asStateFlow()

    private var identity: String? = null
    private var generation = 0L
    private var pending: PendingFeedback? = null

    fun onIdentityChanged(next: String?): Boolean = synchronized(identityLock) {
        if (next == identity) return@synchronized false
        identity = next
        generation += 1
        val stored = next?.let { pendingStore?.read(it) }
        if (next == null || stored == null) pendingStore?.clear()
        pending = stored
        _state.value = if (stored == null) {
            FeedbackUiState()
        } else {
            FeedbackUiState(
                form = FeedbackForm(
                    stored.draft.category,
                    stored.draft.title,
                    stored.draft.content
                ),
                submit = FeedbackSubmitState.Unknown(
                    "上次提交结果尚未确认。请先核对反馈列表，避免重复提交。"
                )
            )
        }
        true
    }

    fun updateCategory(code: Int) = editForm { it.copy(category = code) }

    fun updateTitle(value: String) = editForm { it.copy(title = value) }

    fun updateContent(value: String) = editForm { it.copy(content = value) }

    private fun editForm(change: (FeedbackForm) -> FeedbackForm) = synchronized(identityLock) {
        val current = _state.value
        if (
            current.submit is FeedbackSubmitState.Submitting ||
            current.submit is FeedbackSubmitState.Verifying ||
            current.submit is FeedbackSubmitState.Unknown
        ) return@synchronized
        val changed = change(current.form)
        val nextSubmit = when (current.submit) {
            is FeedbackSubmitState.Success,
            is FeedbackSubmitState.Failed,
            is FeedbackSubmitState.Invalid -> FeedbackSubmitState.Idle
            else -> current.submit
        }
        _state.value = current.copy(
            form = changed,
            validationErrors = FeedbackRules.validate(changed),
            submit = nextSubmit
        )
    }

    suspend fun submit() = mutex.withLock {
        val current = _state.value
        when (current.submit) {
            is FeedbackSubmitState.Submitting,
            is FeedbackSubmitState.Verifying,
            is FeedbackSubmitState.Unknown,
            is FeedbackSubmitState.Success -> return@withLock
            else -> Unit
        }
        val errors = FeedbackRules.validate(current.form)
        if (!errors.isValid) {
            _state.value = current.copy(
                validationErrors = errors,
                showValidation = true,
                submit = FeedbackSubmitState.Invalid("请修正表单后再提交")
            )
            return@withLock
        }
        val activeGeneration = synchronized(identityLock) { generation }
        val session = activeSessionOrNull()
        if (session == null) {
            _state.value = current.copy(
                showValidation = true,
                submit = FeedbackSubmitState.Failed(
                    message = "请先登录账号与连接后再提交反馈；本地功能不受影响",
                    canRetry = false,
                    requiresLogin = true
                )
            )
            return@withLock
        }
        val clean = FeedbackRules.normalized(current.form)
        val draft = FeedbackDraft(clean.category, clean.title, clean.content)
        val started = synchronized(identityLock) {
            if (generation != activeGeneration) {
                false
            } else {
                _state.value = current.copy(
                    form = clean,
                    validationErrors = FeedbackRules.validate(clean),
                    showValidation = true,
                    submit = FeedbackSubmitState.Submitting
                )
                true
            }
        }
        if (!started) return@withLock

        val baseline = when (val scan = scanOwnFeedback(session, activeGeneration)) {
            is FeedbackScan.Cancelled -> return@withLock
            is FeedbackScan.Failure -> {
                val failure = scan.failure
                commitIfActive(activeGeneration) {
                    it.copy(
                        submit = FeedbackSubmitState.Failed(
                            message = if (failure.kind == ApiFailureKind.UNAUTHORIZED) {
                                "登录状态已失效，请到账号与连接重新登录"
                            } else {
                                "提交前无法确认已有反馈：${failure.message}"
                            },
                            canRetry = failure.kind != ApiFailureKind.UNAUTHORIZED &&
                                failure.kind != ApiFailureKind.INVALID_ADDRESS,
                            requiresLogin = failure.kind == ApiFailureKind.UNAUTHORIZED
                        )
                    )
                }
                return@withLock
            }
            is FeedbackScan.Success -> scan
        }
        if (!baseline.complete) {
            commitIfActive(activeGeneration) {
                it.copy(
                    submit = FeedbackSubmitState.Failed(
                        "已有反馈过多，暂时无法完成防重复核对，本次没有提交",
                        canRetry = false
                    )
                )
            }
            return@withLock
        }
        val prepared = synchronized(identityLock) {
            if (generation != activeGeneration) {
                false
            } else {
                val value = PendingFeedback(
                    draft = draft,
                    baselineIds = baseline.items.mapTo(linkedSetOf()) { it.id }
                )
                val saved = runCatching {
                    identity?.let { pendingStore?.write(it, value) }
                }.isSuccess
                if (saved) pending = value
                saved
            }
        }
        if (!prepared) {
            commitIfActive(activeGeneration) {
                if (it.submit is FeedbackSubmitState.Submitting) {
                    it.copy(
                        submit = FeedbackSubmitState.Failed(
                            "无法安全保存待确认提交，本次没有发送",
                            canRetry = true
                        )
                    )
                } else it
            }
            return@withLock
        }

        when (val result = api.submit(session.serverUrl, session.accessToken, draft, NETWORK_TIMEOUT_MILLIS)) {
            is ApiResult.Success -> {
                val blank = FeedbackForm()
                val committed = commitIfActive(activeGeneration, clearPending = true) {
                    it.copy(
                        form = blank,
                        validationErrors = FeedbackRules.validate(blank),
                        showValidation = false,
                        submit = FeedbackSubmitState.Success(result.value, "反馈已提交，感谢反馈！")
                    )
                }
                if (!committed) return@withLock
                refreshLocked(session, activeGeneration)
            }
            is ApiResult.Failure -> {
                when {
                    result.kind == ApiFailureKind.UNAUTHORIZED -> {
                        commitIfActive(activeGeneration, clearPending = true) {
                            it.copy(
                                submit = FeedbackSubmitState.Failed(
                                    message = "登录状态已失效，请到账号与连接重新登录",
                                    canRetry = false,
                                    requiresLogin = true
                                )
                            )
                        }
                    }
                    result.kind == ApiFailureKind.INVALID_ADDRESS -> {
                        commitIfActive(activeGeneration, clearPending = true) {
                            it.copy(submit = FeedbackSubmitState.Failed(result.message, canRetry = false))
                        }
                    }
                    result.kind == ApiFailureKind.SERVER &&
                        result.httpStatus != null &&
                        result.httpStatus in 400..499 -> {
                        commitIfActive(activeGeneration, clearPending = true) {
                            it.copy(submit = FeedbackSubmitState.Failed(result.message, canRetry = true))
                        }
                    }
                    else -> {
                        commitIfActive(activeGeneration) {
                            it.copy(
                                submit = FeedbackSubmitState.Unknown(
                                    "提交结果尚未确认：${result.message}。请先刷新核对，避免重复提交。"
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    suspend fun refresh() = mutex.withLock {
        val activeGeneration = synchronized(identityLock) { generation }
        val session = activeSessionOrNull()
        if (session == null) {
            val current = _state.value
            _state.value = current.copy(
                listError = "请先登录账号与连接后查看自己的反馈",
                stale = current.items.isNotEmpty(),
                loading = false,
                loadingMore = false
            )
            return@withLock
        }
        refreshLocked(session, activeGeneration)
    }

    private suspend fun refreshLocked(session: AccountSession, activeGeneration: Long) {
        val started = synchronized(identityLock) {
            val before = _state.value
            if (generation != activeGeneration || before.loading) {
                false
            } else {
                _state.value = before.copy(loading = true, listError = null, loadMoreError = false)
                true
            }
        }
        if (!started) return
        val result = api.mine(
            session.serverUrl,
            session.accessToken,
            page = 1,
            size = pageSize,
            timeoutMillis = NETWORK_TIMEOUT_MILLIS
        )
        when (result) {
            is ApiResult.Success -> {
                val items = result.value.items.distinctBy { it.id }
                commitIfActive(activeGeneration) {
                    it.copy(
                        items = items,
                        total = result.value.total,
                        loadedPage = 1,
                        hasLoaded = true,
                        hasMore = items.size < result.value.total && result.value.items.isNotEmpty(),
                        loading = false,
                        loadingMore = false,
                        listError = null,
                        loadMoreError = false,
                        stale = false,
                        lastUpdatedAtMillis = now()
                    )
                }
            }
            is ApiResult.Failure -> {
                commitIfActive(activeGeneration) {
                    it.copy(
                        loading = false,
                        loadingMore = false,
                        listError = messageOf(result),
                        loadMoreError = false,
                        stale = it.items.isNotEmpty()
                    )
                }
            }
        }
    }

    suspend fun loadMore() = mutex.withLock {
        val start = _state.value
        if (
            start.loading ||
            start.loadingMore ||
            !start.hasLoaded ||
            !start.hasMore ||
            start.loadedPage < 1
        ) return@withLock
        val activeGeneration = synchronized(identityLock) { generation }
        val session = activeSessionOrNull()
        if (session == null) {
            _state.value = start.copy(
                listError = "请先登录账号与连接后查看自己的反馈",
                loadMoreError = true,
                stale = start.items.isNotEmpty()
            )
            return@withLock
        }
        val requestedPage = start.loadedPage + 1
        val started = synchronized(identityLock) {
            if (generation != activeGeneration) {
                false
            } else {
                _state.value = start.copy(loadingMore = true, listError = null, loadMoreError = false)
                true
            }
        }
        if (!started) return@withLock
        val result = api.mine(
            session.serverUrl,
            session.accessToken,
            page = requestedPage,
            size = pageSize,
            timeoutMillis = NETWORK_TIMEOUT_MILLIS
        )
        when (result) {
            is ApiResult.Success -> {
                commitIfActive(activeGeneration) {
                    val merged = (it.items + result.value.items).distinctBy { item -> item.id }
                    it.copy(
                        items = merged,
                        total = result.value.total,
                        loadedPage = requestedPage,
                        hasMore = result.value.items.isNotEmpty() && merged.size < result.value.total,
                        loadingMore = false,
                        listError = null,
                        loadMoreError = false,
                        stale = false,
                        lastUpdatedAtMillis = now()
                    )
                }
            }
            is ApiResult.Failure -> {
                commitIfActive(activeGeneration) {
                    it.copy(
                        loadingMore = false,
                        listError = messageOf(result),
                        loadMoreError = true,
                        stale = it.items.isNotEmpty()
                    )
                }
            }
        }
    }

    suspend fun verifyUncertainSubmission() = mutex.withLock {
        val start = _state.value
        if (start.submit !is FeedbackSubmitState.Unknown) return@withLock
        val activeGeneration = synchronized(identityLock) { generation }
        val session = activeSessionOrNull()
        if (session == null) {
            _state.value = start.copy(
                submit = FeedbackSubmitState.Unknown(
                    "提交结果尚未确认。请重新登录账号后回来刷新核对，避免重复提交。"
                )
            )
            return@withLock
        }
        val checking = pending
        if (checking == null) {
            _state.value = start.copy(
                submit = FeedbackSubmitState.Failed("没有可核对的待确认提交，可以重新填写并提交", canRetry = true)
            )
            return@withLock
        }
        val started = synchronized(identityLock) {
            if (generation != activeGeneration) {
                false
            } else {
                _state.value = start.copy(submit = FeedbackSubmitState.Verifying)
                true
            }
        }
        if (!started) return@withLock

        val scan = when (val result = scanOwnFeedback(session, activeGeneration)) {
            is FeedbackScan.Cancelled -> return@withLock
            is FeedbackScan.Failure -> {
                commitIfActive(activeGeneration) {
                    it.copy(
                        submit = FeedbackSubmitState.Unknown(
                            "提交结果尚未确认。核对失败：${messageOf(result.failure)}。请稍后重试核对，避免重复提交。"
                        )
                    )
                }
                return@withLock
            }
            is FeedbackScan.Success -> result
        }
        if (!scan.complete) {
            commitIfActive(activeGeneration) {
                it.copy(
                    submit = FeedbackSubmitState.Unknown(
                        "提交结果尚未确认。反馈列表尚未完整扫描，请稍后重试核对，避免重复提交。"
                    )
                )
            }
            return@withLock
        }
        val completeItems = scan.items
        val found = completeItems.firstOrNull { item ->
            item.id !in checking.baselineIds &&
                item.categoryCode == checking.draft.category &&
                item.title == checking.draft.title &&
                item.content == checking.draft.content
        }
        if (found != null) {
            val blank = FeedbackForm()
            commitIfActive(activeGeneration, clearPending = true) {
                it.copy(
                    form = blank,
                    validationErrors = FeedbackRules.validate(blank),
                    showValidation = false,
                    submit = FeedbackSubmitState.Success(found.id, "已确认反馈提交成功，感谢反馈！"),
                    items = completeItems,
                    total = scan.total,
                    loadedPage = scan.pages,
                    hasLoaded = true,
                    hasMore = completeItems.size.toLong() < scan.total,
                    loading = false,
                    loadingMore = false,
                    listError = null,
                    loadMoreError = false,
                    stale = false,
                    lastUpdatedAtMillis = now()
                )
            }
        } else {
            commitIfActive(activeGeneration, clearPending = true) {
                it.copy(
                    submit = FeedbackSubmitState.Failed(
                        "刷新后未找到刚提交的记录，可以重新提交",
                        canRetry = true
                    ),
                    items = completeItems,
                    total = scan.total,
                    loadedPage = scan.pages,
                    hasLoaded = true,
                    hasMore = completeItems.size.toLong() < scan.total,
                    loading = false,
                    loadingMore = false,
                    listError = null,
                    loadMoreError = false,
                    stale = false,
                    lastUpdatedAtMillis = now()
                )
            }
        }
    }

    private sealed interface FeedbackScan {
        data object Cancelled : FeedbackScan
        data class Failure(val failure: ApiResult.Failure) : FeedbackScan
        data class Success(
            val items: List<FeedbackItem>,
            val pages: Int,
            val total: Long,
            val complete: Boolean
        ) : FeedbackScan
    }

    private suspend fun scanOwnFeedback(
        session: AccountSession,
        activeGeneration: Long
    ): FeedbackScan {
        val scanned = mutableListOf<FeedbackItem>()
        var rawCount = 0
        var pages = 0
        var latestTotal = 0L
        var complete = false
        while (pages < MAX_VERIFY_PAGES) {
            val pageNumber = pages + 1
            when (
                val result = api.mine(
                    session.serverUrl,
                    session.accessToken,
                    pageNumber,
                    pageSize,
                    NETWORK_TIMEOUT_MILLIS
                )
            ) {
                is ApiResult.Success -> {
                    if (!isActive(activeGeneration)) return FeedbackScan.Cancelled
                    pages = pageNumber
                    latestTotal = result.value.total
                    scanned += result.value.items
                    rawCount += result.value.items.size
                    if (result.value.items.isEmpty() || rawCount >= result.value.total) {
                        complete = true
                        break
                    }
                }
                is ApiResult.Failure -> return FeedbackScan.Failure(result)
            }
        }
        if (!isActive(activeGeneration)) return FeedbackScan.Cancelled
        return FeedbackScan.Success(
            items = scanned.distinctBy { it.id },
            pages = pages,
            total = latestTotal,
            complete = complete
        )
    }

    private fun activeSessionOrNull(): AccountSession? {
        val session = runCatching { sessionProvider() }.getOrNull() ?: return null
        val normalizedServer = runCatching { serverProvider().trimEnd('/') }.getOrNull() ?: return null
        if (session.serverUrl.trimEnd('/') != normalizedServer) return null
        if (session.expiresAtMillis <= now()) return null
        return session
    }

    private fun isActive(expectedGeneration: Long): Boolean =
        synchronized(identityLock) { generation == expectedGeneration }

    private fun commitIfActive(
        expectedGeneration: Long,
        clearPending: Boolean = false,
        transform: (FeedbackUiState) -> FeedbackUiState
    ): Boolean = synchronized(identityLock) {
        if (generation != expectedGeneration) {
            false
        } else {
            if (clearPending) {
                pending = null
                pendingStore?.clear()
            }
            _state.value = transform(_state.value)
            true
        }
    }

    private fun messageOf(failure: ApiResult.Failure): String =
        if (failure.kind == ApiFailureKind.UNAUTHORIZED) {
            "登录状态已失效，请到账号与连接重新登录"
        } else {
            failure.message
        }

    private companion object {
        const val NETWORK_TIMEOUT_MILLIS = 10_000
        const val MAX_VERIFY_PAGES = 1_000
    }
}
