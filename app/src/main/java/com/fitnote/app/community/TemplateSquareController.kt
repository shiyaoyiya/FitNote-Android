package com.fitnote.app.community

import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Owns only remote browsing state. It deliberately has no dependency on the Room template
 * repository, so discovery, detail loading, failures and caching cannot edit local plans.
 */
class TemplateSquareController(
    private val api: TemplateSquareApi,
    private val cache: TemplateSquareCache,
    serverUrl: String,
    bearerToken: String? = null,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val community: TemplateCommunityOperations? = null,
    private val now: () -> Long = System::currentTimeMillis
) {
    private var serverUrl: String = serverUrl
    private var bearerToken: String? = bearerToken?.takeIf { it.isNotBlank() }
    private var userId: String? = null
    private val _state = MutableStateFlow(TemplateSquareUiState())
    val state: StateFlow<TemplateSquareUiState> = _state.asStateFlow()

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

    suspend fun selectSort(sort: SquareSort) {
        reload(
            _state.value.query.copy(sort = sort, page = 1),
            keepCurrent = false,
            forceTags = false
        )
    }

    suspend fun refresh() {
        reload(_state.value.query.copy(page = 1), keepCurrent = true, forceTags = true)
    }

    /**
     * 切回模板广场时的后台静默刷新：重拉当前查询的第一页，不清空当前列表、不进入 loading 态。
     * 成功则用最新第一页替换并刷新缓存（离线缓存横幅随之消失）；失败完全保留现有状态，
     * 在线列表照常显示、离线缓存横幅继续保留，不额外提示。
     * 已加载多页（loadedPage > 1）时跳过，避免列表长度变化导致滚动位置跳动。
     */
    suspend fun silentRefresh() {
        val current = _state.value
        if (current.loading || current.loadingMore || current.loadedPage > 1) return
        val query = current.query.copy(page = 1)
        val generation = listGeneration
        val result = api.list(serverUrl, query, timeoutMillis)
        if (result !is ApiResult.Success || generation != listGeneration) return
        val latest = _state.value
        if (latest.query != current.query || latest.loading || latest.loadedPage > 1) return
        val rows = uniqueTemplates(result.value.templates)
        val total = maxOf(result.value.total, rows.size.toLong())
        cache.writeList(
            CachedSquareList(
                serverUrl = serverUrl,
                query = cacheQuery(query),
                templates = rows,
                total = total,
                cachedAtMillis = now()
            )
        )
        _state.value = latest.copy(
            query = query,
            templates = rows,
            total = total,
            loadedPage = 1,
            loading = false,
            loadingMore = false,
            loadError = null,
            loadMoreError = null,
            fromCache = false,
            cachedAtMillis = null,
            endReached = result.value.templates.isEmpty() || rows.size.toLong() >= result.value.total
        )
    }

    suspend fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        val generation = listGeneration
        val nextPage = current.loadedPage + 1
        _state.value = current.copy(loadingMore = true, loadMoreError = null)
        when (
            val result = api.list(
                serverUrl,
                current.query.copy(page = nextPage),
                timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                if (generation != listGeneration) return
                val latest = _state.value
                val merged = appendUniqueTemplates(latest.templates, result.value.templates)
                val added = merged.size - latest.templates.size
                val total = maxOf(latest.total, result.value.total, merged.size.toLong())
                val completed = result.value.templates.isEmpty() || added == 0 || merged.size.toLong() >= total
                val timestamp = now()
                cache.writeList(
                    CachedSquareList(
                        serverUrl = serverUrl,
                        query = cacheQuery(latest.query),
                        templates = merged,
                        total = total,
                        cachedAtMillis = timestamp
                    )
                )
                _state.value = latest.copy(
                    templates = merged,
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
                _state.value = _state.value.copy(
                    loadingMore = false,
                    loadMoreError = result.message
                )
            }
        }
    }

    suspend fun retryTags() {
        fetchTags(force = true)
    }

    suspend fun openDetail(id: Long) {
        val current = _state.value
        val summary = current.templates.firstOrNull { it.id == id }
            ?: current.favorites.firstOrNull { it.template.id == id }?.template
            ?: return
        if (current.detail?.loading == true && current.detail.summary.id == id) return
        val generation = ++detailGeneration
        val listAtStart = listGeneration
        _state.value = current.copy(
            detail = TemplateSquareDetailState(
                summary = summary,
                loading = true,
                fromCache = false,
                error = null
            )
        )
        when (val result = api.detail(serverUrl, id, bearerToken, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != detailGeneration || listAtStart != listGeneration) return
                val latest = _state.value
                val existing = latest.templates.firstOrNull { it.id == id } ?: summary
                val freshSummary = result.value.summary.copy(
                    viewCount = maxOf(existing.viewCount, result.value.summary.viewCount)
                )
                val fresh = result.value.copy(summary = freshSummary)
                val updatedRows = latest.templates.map { item ->
                    if (item.id == id) freshSummary else item
                }
                val timestamp = now()
                cache.writeDetail(
                    CachedTemplateDetail(
                        serverUrl = serverUrl,
                        templateId = id,
                        detail = fresh.copy(collected = false),
                        cachedAtMillis = timestamp
                    )
                )
                cache.writeList(
                    CachedSquareList(
                        serverUrl = serverUrl,
                        query = cacheQuery(latest.query),
                        templates = updatedRows,
                        total = updatedRows.size.toLong(),
                        cachedAtMillis = if (latest.fromCache) latest.cachedAtMillis ?: timestamp else timestamp
                    )
                )
                val signedInUserId = userId
                val nextFavorites = when {
                    signedInUserId == null -> latest.favorites.map {
                        if (it.template.id == id) it.copy(template = freshSummary) else it
                    }

                    fresh.collected -> {
                        latest.favorites.filterNot { it.template.id == id } +
                            CommunityFavorite(
                                serverUrl = serverUrl,
                                userId = signedInUserId,
                                template = freshSummary,
                                confirmedAtMillis = timestamp
                            )
                    }

                    else -> latest.favorites.filterNot { it.template.id == id }
                }.sortedByDescending { it.confirmedAtMillis }
                _state.value = latest.copy(
                    templates = updatedRows,
                    favorites = nextFavorites,
                    detail = TemplateSquareDetailState(
                        summary = freshSummary,
                        actions = fresh.actions,
                        totalSets = fresh.totalSets,
                        templateData = fresh.templateData,
                        collected = fresh.collected,
                        loading = false,
                        fromCache = false,
                        error = null
                    )
                )
                if (signedInUserId != null) {
                    community?.recordAuthoritativeDetail(serverUrl, signedInUserId, fresh)
                }
            }

            is ApiResult.Failure -> {
                if (generation != detailGeneration || listAtStart != listGeneration) return
                val latest = _state.value
                val row = latest.templates.firstOrNull { it.id == id } ?: summary
                val cached = cache.readDetail(serverUrl, id)
                _state.value = latest.copy(
                    detail = if (cached != null) {
                        val cachedSummary = cached.detail.summary.copy(
                            viewCount = maxOf(row.viewCount, cached.detail.summary.viewCount)
                        )
                        TemplateSquareDetailState(
                            summary = cachedSummary,
                            actions = cached.detail.actions,
                            totalSets = cached.detail.totalSets,
                            templateData = cached.detail.templateData,
                            collected = false,
                            loading = false,
                            fromCache = true,
                            error = result.message
                        )
                    } else {
                        TemplateSquareDetailState(
                            summary = row,
                            totalSets = row.totalSets,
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

    /** 通过分享码打开模板详情（私链无需登录也能看；导入仍要求登录）。 */
    suspend fun openDetailByCode(shareCode: String) {
        val code = shareCode.trim()
        if (code.isEmpty()) return
        val generation = ++detailGeneration
        val placeholder = SquareTemplate(
            id = 0L,
            name = "分享的模板",
            description = "",
            coverColor = "",
            actionCount = 0,
            totalSets = 0,
            isOfficial = 0,
            sortWeight = 0,
            viewCount = 0,
            collectCount = 0,
            downloadCount = 0,
            createTime = null,
            userName = null,
            tags = emptyList()
        )
        _state.value = _state.value.copy(
            shareLinkError = null,
            reportMessage = null,
            detail = TemplateSquareDetailState(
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
                    detail = TemplateSquareDetailState(
                        summary = fresh.summary,
                        actions = fresh.actions,
                        totalSets = fresh.totalSets,
                        templateData = fresh.templateData,
                        collected = fresh.collected,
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
        when (val result = api.report(serverUrl, token, targetId, reason, detail.trim().take(200), timeoutMillis)) {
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

    /**
     * Replaces the local fallback cache with the complete server-confirmed favorite list.
     * Responses from a previous account or server are ignored.
     */
    suspend fun refreshFavorites() {
        val token = bearerToken ?: return
        val signedInUserId = userId ?: return
        val operations = community ?: return
        val sourceAtStart = serverUrl
        val generation = communityGeneration
        when (val result = operations.refreshFavorites(
            sourceAtStart, token, signedInUserId, timeoutMillis
        )) {
            is ApiResult.Success -> {
                if (generation != communityGeneration || sourceAtStart != serverUrl ||
                    signedInUserId != userId || token != bearerToken
                ) return
                _state.value = _state.value.copy(
                    favorites = result.value.sortedByDescending { it.confirmedAtMillis },
                    collectionError = null
                )
            }

            is ApiResult.Failure -> {
                if (generation != communityGeneration) return
                _state.value = _state.value.copy(collectionError = result.message)
            }
        }
    }

    fun closeDetail() {
        detailGeneration++
        _state.value = _state.value.copy(
            detail = null,
            importPreview = null,
            importError = null,
            importMessage = null,
            collectionError = null,
            collectionBusy = false
        )
    }

    suspend fun requestImport() {
        val current = _state.value
        val detail = current.detail ?: return
        if (current.importing) return
        if (bearerToken == null || userId == null) {
            _state.value = current.copy(
                importPreview = null,
                importError = "登录后才能导入社区模板",
                importMessage = null
            )
            return
        }
        val operations = community ?: return
        _state.value = current.copy(importError = null, importMessage = null)
        when (val result = operations.previewImport(serverUrl, detail.toDetail())) {
            is ApiResult.Success -> {
                _state.value = _state.value.copy(
                    importPreview = result.value,
                    importError = null
                )
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    importPreview = null,
                    importError = result.message,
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
        val signedInUserId = userId
        if (token == null || signedInUserId == null) {
            _state.value = current.copy(importError = "登录后才能导入社区模板", importPreview = null)
            return
        }
        val operations = community ?: return
        val sourceAtStart = serverUrl
        val generation = communityGeneration
        _state.value = current.copy(importing = true, importError = null, importMessage = null)
        val result = try {
            operations.confirmImport(
                serverUrl = sourceAtStart,
                accessToken = token,
                userId = signedInUserId,
                detail = detail.toDetail(),
                preview = preview
            )
        } catch (cancelled: CancellationException) {
            if (generation == communityGeneration) {
                _state.value = _state.value.copy(importing = false)
            }
            throw cancelled
        }
        if (generation != communityGeneration) return
        when (result) {
            is ApiResult.Success -> {
                val latest = _state.value
                val latestDetail = latest.detail
                val updatedSummary = latestDetail?.summary?.copy(
                    downloadCount = result.value.downloadCount
                        ?: (latestDetail.summary.downloadCount + 1)
                )
                _state.value = latest.copy(
                    templates = latest.templates.map {
                        if (it.id == updatedSummary?.id) updatedSummary else it
                    },
                    favorites = latest.favorites.map {
                        if (it.template.id == updatedSummary?.id) {
                            it.copy(template = updatedSummary)
                        } else {
                            it
                        }
                    },
                    detail = if (latestDetail != null && updatedSummary != null) {
                        latestDetail.copy(summary = updatedSummary)
                    } else {
                        latestDetail
                    },
                    importPreview = null,
                    importing = false,
                    importError = null,
                    importMessage = "已导入本地模板「${result.value.templateName}」"
                )
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    importing = false,
                    importError = result.message
                )
            }
        }
    }

    fun cancelImport() {
        _state.value = _state.value.copy(importPreview = null, importError = null)
    }

    fun clearImportMessage() {
        _state.value = _state.value.copy(importMessage = null)
    }

    suspend fun toggleCollection() {
        val current = _state.value
        val detail = current.detail ?: return
        if (current.collectionBusy) return
        val token = bearerToken
        val signedInUserId = userId
        if (token == null || signedInUserId == null) {
            _state.value = current.copy(collectionError = "登录后才能收藏模板")
            return
        }
        val operations = community ?: return
        val sourceAtStart = serverUrl
        val generation = communityGeneration
        val collect = !detail.collected
        _state.value = current.copy(collectionBusy = true, collectionError = null)
        val result = try {
            operations.setCollected(
                serverUrl = sourceAtStart,
                accessToken = token,
                userId = signedInUserId,
                template = detail.summary,
                collect = collect
            )
        } catch (cancelled: CancellationException) {
            if (generation == communityGeneration) {
                _state.value = _state.value.copy(collectionBusy = false)
            }
            throw cancelled
        }
        if (generation != communityGeneration) return
        when (result) {
            is ApiResult.Success -> {
                val latest = _state.value
                val latestDetail = latest.detail ?: return
                val updatedSummary = latestDetail.summary.copy(
                    collectCount = result.value.collectCount.coerceAtLeast(0)
                )
                val nextFavorites = when {
                    !result.value.collected -> latest.favorites.filterNot {
                        it.template.id == updatedSummary.id
                    }

                    result.value.favorite != null -> {
                        latest.favorites.filterNot { it.template.id == updatedSummary.id } +
                            result.value.favorite.copy(
                                template = result.value.favorite.template.copy(
                                    collectCount = result.value.collectCount
                                )
                            )
                    }

                    else -> latest.favorites.filterNot {
                        it.template.id == updatedSummary.id
                    } + CommunityFavorite(
                        serverUrl = sourceAtStart,
                        userId = signedInUserId,
                        template = updatedSummary,
                        confirmedAtMillis = now()
                    )
                }.sortedByDescending { it.confirmedAtMillis }
                _state.value = latest.copy(
                    templates = latest.templates.map {
                        if (it.id == updatedSummary.id) updatedSummary else it
                    },
                    favorites = nextFavorites,
                    detail = latestDetail.copy(
                        summary = updatedSummary,
                        collected = result.value.collected
                    ),
                    collectionBusy = false,
                    collectionError = null
                )
            }

            is ApiResult.Failure -> {
                _state.value = _state.value.copy(
                    collectionBusy = false,
                    collectionError = result.message
                )
            }
        }
    }

    /**
     * A changed server invalidates every in-flight response and all visible data. Changing
     * only the token keeps the current public list; the next detail call uses the new session.
     */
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
            _state.value = TemplateSquareUiState(
                favorites = community?.favorites(serverUrl, safeUser.orEmpty()).orEmpty()
            )
        } else {
            bearerToken = safeToken
            userId = safeUser
            val current = _state.value
            _state.value = current.copy(
                favorites = if (safeUser != null) {
                    community?.favorites(serverUrl, safeUser).orEmpty()
                } else {
                    emptyList()
                },
                detail = if (safeUser == null) {
                    current.detail?.copy(collected = false)
                } else {
                    current.detail
                },
                collectionError = null
            )
        }
    }

    private suspend fun reload(query: SquareQuery, keepCurrent: Boolean, forceTags: Boolean) {
        val normalized = query.copy(keyword = query.keyword.trim(), page = 1)
        val current = _state.value
        val sameQuery = current.query.copy(page = 1) == normalized
        val retain = keepCurrent && sameQuery
        val generation = ++listGeneration
        detailGeneration++
        _state.value = current.copy(
            query = normalized,
            templates = if (retain) current.templates else emptyList(),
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
            collectionBusy = false,
            collectionError = null,
            endReached = if (retain) current.endReached else false
        )
        val loaded = loadFirstPage(normalized, generation) ?: return
        applyLoadResult(normalized, loaded, generation)
        fetchTags(force = forceTags)
    }

    private suspend fun loadFirstPage(query: SquareQuery, generation: Long): LoadResult? {
        return when (val result = api.list(serverUrl, query.copy(page = 1), timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != listGeneration) return null
                val rows = uniqueTemplates(result.value.templates)
                LoadResult.Fresh(
                    templates = rows,
                    total = maxOf(result.value.total, rows.size.toLong()),
                    loadedPage = 1,
                    endReached = result.value.templates.isEmpty() || rows.size.toLong() >= result.value.total
                )
            }

            is ApiResult.Failure -> {
                if (generation != listGeneration) return null
                LoadResult.Failed(result.message)
            }
        }
    }

    private fun applyLoadResult(query: SquareQuery, loaded: LoadResult, generation: Long) {
        if (generation != listGeneration) return
        val current = _state.value
        when (loaded) {
            is LoadResult.Fresh -> {
                val preserved = loaded.templates.map { next ->
                    val existing = current.templates.firstOrNull { it.id == next.id }
                    if (existing != null && existing.viewCount > next.viewCount) {
                        next.copy(viewCount = existing.viewCount)
                    } else {
                        next
                    }
                }
                val timestamp = now()
                cache.writeList(
                    CachedSquareList(
                        serverUrl = serverUrl,
                        query = cacheQuery(query),
                        templates = preserved,
                        total = preserved.size.toLong(),
                        cachedAtMillis = timestamp
                    )
                )
                _state.value = current.copy(
                    query = query,
                    templates = preserved,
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
                val visible = cached?.templates.orEmpty().take(query.size.coerceAtLeast(1))
                _state.value = current.copy(
                    query = query,
                    templates = visible,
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
                val timestamp = now()
                cache.writeTags(CachedTemplateTags(serverUrl, result.value, timestamp))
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

    private fun uniqueTemplates(items: List<SquareTemplate>): List<SquareTemplate> =
        appendUniqueTemplates(emptyList(), items)

    private fun appendUniqueTemplates(
        existing: List<SquareTemplate>,
        incoming: List<SquareTemplate>
    ): List<SquareTemplate> {
        val result = existing.toMutableList()
        val ids = existing.mapTo(mutableSetOf()) { it.id }
        incoming.forEach { item ->
            if (ids.add(item.id)) result += item
        }
        return result
    }

    private fun cacheQuery(query: SquareQuery): SquareQuery = query.copy(page = 1)

    private fun TemplateSquareDetailState.toDetail() = SquareTemplateDetail(
        summary = summary,
        actions = actions,
        totalSets = totalSets,
        collected = collected,
        templateData = templateData,
        // 保留分享码：通过链接打开的详情导入时必须走 /share/{code}/download，不能用广场 id 下载
        shareCode = shareCode
    )

    private sealed interface LoadResult {
        data class Fresh(
            val templates: List<SquareTemplate>,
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
