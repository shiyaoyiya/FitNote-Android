package com.fitnote.app.planshare

import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 计划广场浏览状态控制器。与模板广场完全独立：自己的查询、标签缓存、详情缓存与导入状态，
 * 不引用模板广场的 Controller / 状态 / 标签词表。
 */
class PlanSquareController(
    private val api: PlanSquareApi,
    private val community: PlanCommunityApi,
    private val operations: PlanImportOperations,
    private val cache: PlanSquareCache,
    serverUrl: String,
    bearerToken: String? = null,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val now: () -> Long = System::currentTimeMillis
) {
    private var serverUrl: String = serverUrl
    private var bearerToken: String? = bearerToken?.takeIf { it.isNotBlank() }
    private var userId: String? = null
    private val _state = MutableStateFlow(PlanSquareUiState())
    val state: StateFlow<PlanSquareUiState> = _state.asStateFlow()

    private var listGeneration = 0L
    private var tagsGeneration = 0L
    private var detailGeneration = 0L
    private var communityGeneration = 0L

    suspend fun load() {
        reload(_state.value.query.copy(page = 1), keepCurrent = false, forceTags = false)
    }

    suspend fun search(keyword: String) {
        reload(
            _state.value.query.copy(keyword = keyword.trim(), page = 1),
            keepCurrent = false,
            forceTags = false
        )
    }

    suspend fun selectTag(tagId: Long?) {
        reload(
            _state.value.query.copy(tagId = tagId, page = 1),
            keepCurrent = false,
            forceTags = false
        )
    }

    suspend fun refresh() {
        reload(_state.value.query.copy(page = 1), keepCurrent = true, forceTags = true)
    }

    /** 切回计划广场时的后台静默刷新：不清空列表、不进入 loading 态。 */
    suspend fun silentRefresh() {
        val current = _state.value
        if (current.loading || current.loadingMore || current.loadedPage > 1) return
        val query = current.query.copy(page = 1)
        val generation = listGeneration
        val result = api.list(serverUrl, query, timeoutMillis)
        if (result !is ApiResult.Success || generation != listGeneration) return
        val latest = _state.value
        if (latest.query != current.query || latest.loading || latest.loadedPage > 1) return
        val rows = uniquePlans(result.value.plans)
        val total = maxOf(result.value.total, rows.size.toLong())
        cache.writeList(
            CachedPlanList(serverUrl, cacheQuery(query), rows, total, now())
        )
        _state.value = latest.copy(
            query = query,
            plans = rows,
            total = total,
            loadedPage = 1,
            loading = false,
            loadingMore = false,
            loadError = null,
            loadMoreError = null,
            fromCache = false,
            cachedAtMillis = null,
            endReached = result.value.plans.isEmpty() || rows.size.toLong() >= result.value.total
        )
    }

    suspend fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        val generation = listGeneration
        val nextPage = current.loadedPage + 1
        _state.value = current.copy(loadingMore = true, loadMoreError = null)
        when (val result = api.list(serverUrl, current.query.copy(page = nextPage), timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != listGeneration) return
                val latest = _state.value
                val merged = appendUnique(latest.plans, result.value.plans)
                val added = merged.size - latest.plans.size
                val total = maxOf(latest.total, result.value.total, merged.size.toLong())
                val completed = result.value.plans.isEmpty() || added == 0 || merged.size.toLong() >= total
                cache.writeList(
                    CachedPlanList(serverUrl, cacheQuery(latest.query), merged, total, now())
                )
                _state.value = latest.copy(
                    plans = merged,
                    total = total,
                    loadedPage = nextPage,
                    loadingMore = false,
                    loadMoreError = null,
                    fromCache = false,
                    cachedAtMillis = null,
                    endReached = completed
                )
            }

            is ApiResult.Failure -> {
                if (generation != listGeneration) return
                _state.value = _state.value.copy(loadingMore = false, loadMoreError = result.message)
            }
        }
    }

    suspend fun retryTags() = fetchTags(force = true)

    suspend fun openDetail(id: Long) {
        val current = _state.value
        val summary = current.plans.firstOrNull { it.id == id } ?: return
        if (current.detail?.loading == true && current.detail.summary.id == id) return
        val generation = ++detailGeneration
        val listAtStart = listGeneration
        _state.value = current.copy(
            detail = PlanSquareDetailState(summary = summary, loading = true, fromCache = false, error = null)
        )
        when (val result = api.detail(serverUrl, id, bearerToken, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != detailGeneration || listAtStart != listGeneration) return
                val latest = _state.value
                val existing = latest.plans.firstOrNull { it.id == id } ?: summary
                val freshSummary = result.value.summary.copy(
                    viewCount = maxOf(existing.viewCount, result.value.summary.viewCount)
                )
                val fresh = result.value.copy(summary = freshSummary)
                val updatedRows = latest.plans.map { if (it.id == id) freshSummary else it }
                cache.writeDetail(
                    CachedPlanDetail(serverUrl, id, fresh, now())
                )
                cache.writeList(
                    CachedPlanList(
                        serverUrl, cacheQuery(latest.query), updatedRows,
                        updatedRows.size.toLong(),
                        if (latest.fromCache) latest.cachedAtMillis ?: now() else now()
                    )
                )
                _state.value = latest.copy(
                    plans = updatedRows,
                    detail = PlanSquareDetailState(
                        summary = freshSummary,
                        days = fresh.days,
                        loading = false,
                        fromCache = false,
                        error = null
                    )
                )
            }

            is ApiResult.Failure -> {
                if (generation != detailGeneration || listAtStart != listGeneration) return
                val latest = _state.value
                val row = latest.plans.firstOrNull { it.id == id } ?: summary
                val cached = cache.readDetail(serverUrl, id)
                _state.value = latest.copy(
                    detail = if (cached != null) {
                        val cachedSummary = cached.detail.summary.copy(
                            viewCount = maxOf(row.viewCount, cached.detail.summary.viewCount)
                        )
                        PlanSquareDetailState(
                            summary = cachedSummary,
                            days = cached.detail.days,
                            loading = false,
                            fromCache = true,
                            error = result.message
                        )
                    } else {
                        PlanSquareDetailState(
                            summary = row,
                            loading = false,
                            fromCache = false,
                            error = result.message
                        )
                    }
                )
            }
        }
    }

    suspend fun retryDetail() {
        val detail = _state.value.detail ?: return
        if (detail.loading) return
        val code = detail.shareCode
        if (code != null && detail.summary.id <= 0L) openDetailByCode(code) else openDetail(detail.summary.id)
    }

    /** 通过分享码打开计划详情（私链无需登录也能看；导入仍要求登录）。 */
    suspend fun openDetailByCode(shareCode: String) {
        val code = shareCode.trim()
        if (code.isEmpty()) return
        val generation = ++detailGeneration
        val placeholder = PlanSummary(
            id = 0L,
            name = "分享的计划",
            description = "",
            coverColor = "",
            mode = "weekly",
            length = 7,
            trainingDayCount = 0,
            templateCount = 0,
            actionCount = 0,
            totalSets = 0,
            dayStrip = emptyList(),
            viewCount = 0,
            downloadCount = 0,
            createTime = null,
            userName = null,
            tags = emptyList()
        )
        _state.value = _state.value.copy(
            shareLinkError = null,
            reportMessage = null,
            detail = PlanSquareDetailState(
                summary = placeholder,
                loading = true,
                fromCache = false,
                error = null,
                shareCode = code
            )
        )
        when (val result = api.detailByCode(serverUrl, code, bearerToken, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != detailGeneration) return
                val fresh = result.value.copy(shareCode = code)
                _state.value = _state.value.copy(
                    detail = PlanSquareDetailState(
                        summary = fresh.summary,
                        days = fresh.days,
                        loading = false,
                        fromCache = false,
                        error = null,
                        shareCode = code
                    ),
                    shareLinkError = null
                )
            }

            is ApiResult.Failure -> {
                if (generation != detailGeneration) return
                _state.value = _state.value.copy(
                    detail = null,
                    shareLinkError = result.message.ifBlank { "分享已失效" }
                )
            }
        }
    }

    fun clearShareLinkError() {
        _state.value = _state.value.copy(shareLinkError = null)
    }

    fun requestReport(id: Long, name: String) {
        if (id <= 0L) return
        if (bearerToken == null || userId == null) {
            _state.value = _state.value.copy(reportMessage = "请先登录后再举报")
            return
        }
        _state.value = _state.value.copy(
            reportTargetId = id,
            reportTargetName = name,
            reportSubmitting = false,
            reportError = null
        )
    }

    fun cancelReport() {
        _state.value = _state.value.copy(
            reportTargetId = null,
            reportTargetName = "",
            reportSubmitting = false,
            reportError = null
        )
    }

    suspend fun submitReport(reason: Int, detail: String) {
        val current = _state.value
        val targetId = current.reportTargetId ?: return
        if (current.reportSubmitting) return
        val token = bearerToken
        if (token == null || userId == null) {
            _state.value = current.copy(reportError = "请先登录后再举报")
            return
        }
        _state.value = current.copy(reportSubmitting = true, reportError = null)
        when (val result = community.report(serverUrl, token, targetId, reason, detail.trim().take(200), timeoutMillis)) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    reportTargetId = null,
                    reportTargetName = "",
                    reportSubmitting = false,
                    reportError = null,
                    reportMessage = "举报已提交，我们会尽快处理"
                )
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    reportSubmitting = false,
                    reportError = result.message.ifBlank { "举报提交失败，请稍后再试" }
                )
            }
        }
    }

    fun clearReportMessage() {
        _state.value = _state.value.copy(reportMessage = null)
    }

    fun closeDetail() {
        detailGeneration++
        _state.value = _state.value.copy(
            detail = null,
            importPreview = null,
            importError = null,
            importMessage = null
        )
    }

    suspend fun requestImport() {
        val current = _state.value
        val token = bearerToken
        if (token == null || userId == null) {
            _state.value = current.copy(
                importPreview = null,
                importError = "登录后才能使用这份计划",
                importMessage = null
            )
            return
        }
        val detail = current.detail ?: return
        if (current.importing) return
        _state.value = current.copy(importError = null, importMessage = null)
        val shareCode = detail.shareCode?.trim()?.takeIf { it.isNotEmpty() }
        val downloadResult = if (shareCode != null) {
            community.downloadByCode(serverUrl, shareCode, token, timeoutMillis)
        } else {
            community.download(serverUrl, detail.summary.id, token, timeoutMillis)
        }
        when (val result = downloadResult) {
            is ApiResult.Failure -> _state.value = _state.value.copy(
                importPreview = null,
                importError = result.message,
                importMessage = null
            )

            is ApiResult.Success -> {
                val decoded = PlanSnapshotCodec.decode(result.value.planData)
                val snapshot = decoded.getOrElse {
                    _state.value = _state.value.copy(
                        importPreview = null,
                        importError = it.message ?: "服务器返回的计划内容无效，本地未改变",
                        importMessage = null
                    )
                    return
                }
                val planned = operations.planImport(snapshot)
                val repeated = operations.priorImport(serverUrl, detail.summary.id) != null
                _state.value = _state.value.copy(
                    importPreview = PlanImportPreview(snapshot = snapshot, repeated = repeated, planned = planned),
                    importError = null,
                    importMessage = null
                )
            }
        }
    }

    suspend fun confirmImport() {
        val current = _state.value
        val preview = current.importPreview ?: return
        val detail = current.detail ?: return
        if (current.importing) return
        val token = bearerToken
        if (token == null || userId == null) {
            _state.value = current.copy(importError = "登录后才能使用这份计划", importPreview = null)
            return
        }
        val sourceAtStart = serverUrl
        val generation = communityGeneration
        _state.value = current.copy(importing = true, importError = null, importMessage = null)
        val result = try {
            operations.applyImport(
                serverUrl = sourceAtStart,
                remotePlanId = detail.summary.id,
                snapshot = preview.snapshot,
                plan = preview.planned
            )
        } catch (cancelled: CancellationException) {
            if (generation == communityGeneration) _state.value = _state.value.copy(importing = false)
            throw cancelled
        } catch (error: Throwable) {
            if (generation != communityGeneration) return
            _state.value = _state.value.copy(
                importing = false,
                importError = error.message ?: "导入失败，本地计划未改变"
            )
            return
        }
        if (generation != communityGeneration) return
        val latest = _state.value
        val latestDetail = latest.detail
        val updatedSummary = latestDetail?.summary?.copy(
            downloadCount = latestDetail.summary.downloadCount + 1
        )
        _state.value = latest.copy(
            plans = latest.plans.map { existing ->
                if (existing.id == updatedSummary?.id) updatedSummary ?: existing else existing
            },
            detail = if (latestDetail != null && updatedSummary != null) {
                latestDetail.copy(summary = updatedSummary)
            } else latestDetail,
            importPreview = null,
            importing = false,
            importError = null,
            importMessage = "已导入 ${result.mode} 计划，生成 ${result.localTemplateIds.size} 个模板副本"
        )
    }

    fun cancelImport() {
        _state.value = _state.value.copy(importPreview = null, importError = null)
    }

    fun clearImportMessage() {
        _state.value = _state.value.copy(importMessage = null)
    }

    /** 服务器或会话变化：换服务器清空可见数据；同服务器登录态变化只更新可选会话。 */
    fun updateSource(newServerUrl: String, newBearerToken: String?, newUserId: String? = null) {
        val safeToken = newBearerToken?.takeIf { it.isNotBlank() }
        val safeUser = newUserId?.takeIf { it.isNotBlank() && safeToken != null }
        if (newServerUrl != serverUrl || safeToken != bearerToken || safeUser != userId) {
            communityGeneration++
        }
        if (newServerUrl != serverUrl) {
            serverUrl = newServerUrl
            bearerToken = safeToken
            userId = safeUser
            listGeneration++
            tagsGeneration++
            detailGeneration++
            _state.value = PlanSquareUiState()
        } else {
            bearerToken = safeToken
            userId = safeUser
        }
    }

    private suspend fun reload(query: PlanQuery, keepCurrent: Boolean, forceTags: Boolean) {
        val normalized = query.copy(keyword = query.keyword.trim(), page = 1)
        val current = _state.value
        val sameQuery = current.query.copy(page = 1) == normalized
        val retain = keepCurrent && sameQuery
        val generation = ++listGeneration
        detailGeneration++
        _state.value = current.copy(
            query = normalized,
            plans = if (retain) current.plans else emptyList(),
            total = if (retain) current.total else 0,
            loadedPage = if (retain) current.loadedPage else 0,
            loading = true,
            loadingMore = false,
            loadError = null,
            loadMoreError = null,
            fromCache = if (retain) current.fromCache else false,
            cachedAtMillis = if (retain) current.cachedAtMillis else null,
            detail = null,
            importPreview = null,
            importError = null,
            importMessage = null,
            importing = false,
            endReached = if (retain) current.endReached else false
        )
        val loaded = loadFirstPage(normalized, generation) ?: return
        applyLoadResult(normalized, loaded, generation)
        fetchTags(force = forceTags)
    }

    private suspend fun loadFirstPage(query: PlanQuery, generation: Long): LoadResult? {
        return when (val result = api.list(serverUrl, query.copy(page = 1), timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != listGeneration) return null
                val rows = uniquePlans(result.value.plans)
                LoadResult.Fresh(
                    plans = rows,
                    total = maxOf(result.value.total, rows.size.toLong()),
                    loadedPage = 1,
                    endReached = result.value.plans.isEmpty() || rows.size.toLong() >= result.value.total
                )
            }

            is ApiResult.Failure -> {
                if (generation != listGeneration) return null
                LoadResult.Failed(result.message)
            }
        }
    }

    private fun applyLoadResult(query: PlanQuery, loaded: LoadResult, generation: Long) {
        if (generation != listGeneration) return
        val current = _state.value
        when (loaded) {
            is LoadResult.Fresh -> {
                val preserved = loaded.plans.map { next ->
                    val existing = current.plans.firstOrNull { it.id == next.id }
                    if (existing != null && existing.viewCount > next.viewCount) {
                        next.copy(viewCount = existing.viewCount)
                    } else next
                }
                cache.writeList(
                    CachedPlanList(serverUrl, cacheQuery(query), preserved, preserved.size.toLong(), now())
                )
                _state.value = current.copy(
                    query = query,
                    plans = preserved,
                    total = loaded.total,
                    loadedPage = loaded.loadedPage,
                    loading = false,
                    loadingMore = false,
                    loadError = null,
                    loadMoreError = null,
                    fromCache = false,
                    cachedAtMillis = null,
                    endReached = loaded.endReached
                )
            }

            is LoadResult.Failed -> {
                val cached = cache.readList(serverUrl, cacheQuery(query))
                val visible = cached?.plans.orEmpty().take(query.size.coerceAtLeast(1))
                _state.value = current.copy(
                    query = query,
                    plans = visible,
                    total = cached?.total ?: 0,
                    loadedPage = 0,
                    loading = false,
                    loadingMore = false,
                    loadError = loaded.message,
                    loadMoreError = null,
                    fromCache = cached != null,
                    cachedAtMillis = cached?.cachedAtMillis,
                    endReached = visible.size.toLong() >= (cached?.total ?: 0)
                )
            }
        }
    }

    private suspend fun fetchTags(force: Boolean) {
        val current = _state.value
        if (!force && current.tags.isNotEmpty() && current.tagsError == null) return
        val generation = ++tagsGeneration
        _state.value = _state.value.copy(tagsLoading = true, tagsError = null)
        when (val result = api.tags(serverUrl, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != tagsGeneration) return
                cache.writeTags(CachedPlanTags(serverUrl, result.value, now()))
                _state.value = _state.value.copy(
                    tags = result.value,
                    tagsLoading = false,
                    tagsError = null,
                    tagsFromCache = false,
                    tagsCachedAtMillis = null
                )
            }

            is ApiResult.Failure -> {
                if (generation != tagsGeneration) return
                val cached = cache.readTags(serverUrl)
                _state.value = _state.value.copy(
                    tags = cached?.tags ?: _state.value.tags,
                    tagsLoading = false,
                    tagsError = result.message,
                    tagsFromCache = cached != null,
                    tagsCachedAtMillis = cached?.cachedAtMillis
                )
            }
        }
    }

    private fun uniquePlans(items: List<PlanSummary>): List<PlanSummary> = appendUnique(emptyList(), items)

    private fun appendUnique(existing: List<PlanSummary>, incoming: List<PlanSummary>): List<PlanSummary> {
        val result = existing.toMutableList()
        val ids = existing.mapTo(mutableSetOf()) { it.id }
        incoming.forEach { item -> if (ids.add(item.id)) result += item }
        return result
    }

    private fun cacheQuery(query: PlanQuery): PlanQuery = query.copy(page = 1)

    private sealed interface LoadResult {
        data class Fresh(
            val plans: List<PlanSummary>,
            val total: Long,
            val loadedPage: Int,
            val endReached: Boolean
        ) : LoadResult

        data class Failed(val message: String) : LoadResult
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val DEFAULT_TIMEOUT_MILLIS = 6_000
    }
}
