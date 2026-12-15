package com.fitnote.app.community

import com.fitnote.app.account.ApiResult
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
    private val now: () -> Long = System::currentTimeMillis
) {
    private var serverUrl: String = serverUrl
    private var bearerToken: String? = bearerToken?.takeIf { it.isNotBlank() }
    private val _state = MutableStateFlow(TemplateSquareUiState())
    val state: StateFlow<TemplateSquareUiState> = _state.asStateFlow()

    private var listGeneration = 0L
    private var tagsGeneration = 0L
    private var detailGeneration = 0L
    private var searchMatches: List<SquareTemplate>? = null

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

    suspend fun loadMore() {
        val current = _state.value
        if (current.loading || current.loadingMore || !current.hasMore) return
        val generation = listGeneration
        val matches = searchMatches
        if (current.isSearching && matches != null) {
            val nextPage = current.loadedPage + 1
            val visible = matches.take(nextPage * current.query.size.coerceAtLeast(1))
            val latest = _state.value
            val timestamp = now()
            cache.writeList(
                CachedSquareList(
                    serverUrl = serverUrl,
                    query = cacheQuery(latest.query),
                    templates = matches,
                    total = matches.size.toLong(),
                    cachedAtMillis = timestamp
                )
            )
            _state.value = latest.copy(
                templates = visible,
                total = matches.size.toLong(),
                loadedPage = nextPage,
                loadingMore = false,
                loadMoreError = null,
                endReached = visible.size >= matches.size
            )
            return
        }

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
        val summary = current.templates.firstOrNull { it.id == id } ?: return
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
                searchMatches = searchMatches?.map { item ->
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
                val cacheRows = if (latest.isSearching && searchMatches != null) {
                    searchMatches.orEmpty()
                } else {
                    updatedRows
                }
                cache.writeList(
                    CachedSquareList(
                        serverUrl = serverUrl,
                        query = cacheQuery(latest.query),
                        templates = cacheRows,
                        total = cacheRows.size.toLong(),
                        cachedAtMillis = if (latest.fromCache) latest.cachedAtMillis ?: timestamp else timestamp
                    )
                )
                _state.value = latest.copy(
                    templates = updatedRows,
                    detail = TemplateSquareDetailState(
                        summary = freshSummary,
                        actions = fresh.actions,
                        totalSets = fresh.totalSets,
                        loading = false,
                        fromCache = false,
                        error = null
                    )
                )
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
        openDetail(detail.summary.id)
    }

    fun closeDetail() {
        detailGeneration++
        _state.value = _state.value.copy(detail = null)
    }

    /**
     * A changed server invalidates every in-flight response and all visible data. Changing
     * only the token keeps the current public list; the next detail call uses the new session.
     */
    fun updateSource(newServerUrl: String, newBearerToken: String?) {
        val safeToken = newBearerToken?.takeIf { it.isNotBlank() }
        if (newServerUrl != serverUrl) {
            serverUrl = newServerUrl
            bearerToken = safeToken
            listGeneration++
            tagsGeneration++
            detailGeneration++
            searchMatches = null
            _state.value = TemplateSquareUiState()
        } else {
            bearerToken = safeToken
        }
    }

    private suspend fun reload(query: SquareQuery, keepCurrent: Boolean, forceTags: Boolean) {
        val normalized = query.copy(keyword = query.keyword.trim(), page = 1)
        val current = _state.value
        val sameQuery = current.query.copy(page = 1) == normalized
        val retain = keepCurrent && sameQuery
        val generation = ++listGeneration
        detailGeneration++
        searchMatches = null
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
            endReached = if (retain) current.endReached else false
        )
        val loaded = if (normalized.keyword.isBlank()) {
            loadFirstPage(normalized, generation)
        } else {
            scanSearch(normalized, generation)
        } ?: return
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

    private suspend fun scanSearch(query: SquareQuery, generation: Long): LoadResult? {
        val scanned = mutableListOf<SquareTemplate>()
        val seen = mutableSetOf<Long>()
        var serverPage = 1
        var consumed = 0L
        var serverTotal = 0L
        while (true) {
            val scanQuery = query.copy(
                page = serverPage,
                size = SEARCH_SCAN_PAGE_SIZE,
                keyword = ""
            )
            when (val result = api.list(serverUrl, scanQuery, timeoutMillis)) {
                is ApiResult.Success -> {
                    if (generation != listGeneration) return null
                    serverTotal = result.value.total
                    result.value.templates.forEach { item ->
                        if (seen.add(item.id)) scanned += item
                    }
                    consumed += result.value.templates.size
                    val done = result.value.templates.isEmpty() ||
                        consumed >= serverTotal
                    if (done) break
                    serverPage++
                    if (serverPage > MAX_SEARCH_PAGES) {
                        return LoadResult.Failed("模板数量过多，暂时无法完成搜索")
                    }
                }

                is ApiResult.Failure -> {
                    if (generation != listGeneration) return null
                    return LoadResult.Failed(result.message)
                }
            }
        }

        val matches = mutableListOf<SquareTemplate>()
        scanned.forEach { item ->
            if (matchesNameOrTag(item, query.keyword)) {
                matches += item
            } else {
                when (val detail = api.detail(serverUrl, item.id, bearerToken, timeoutMillis)) {
                    is ApiResult.Success -> {
                        if (generation != listGeneration) return null
                        if (detail.value.actions.any { it.name.contains(query.keyword, ignoreCase = true) }) {
                            matches += item
                        }
                    }

                    is ApiResult.Failure -> {
                        if (generation != listGeneration) return null
                        return LoadResult.Failed("搜索动作失败：${detail.message}")
                    }
                }
            }
        }
        val visible = matches.take(query.size.coerceAtLeast(1))
        return LoadResult.Fresh(
            templates = visible,
            total = matches.size.toLong(),
            loadedPage = 1,
            endReached = visible.size >= matches.size,
            allMatches = matches
        )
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
                searchMatches = loaded.allMatches
                val timestamp = now()
                val cachedRows = loaded.allMatches ?: preserved
                cache.writeList(
                    CachedSquareList(
                        serverUrl = serverUrl,
                        query = cacheQuery(query),
                        templates = cachedRows,
                        total = cachedRows.size.toLong(),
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
                if (query.keyword.isNotBlank() && cached != null) {
                    val all = cached.templates
                    val visible = all.take(query.size.coerceAtLeast(1))
                    searchMatches = all
                    _state.value = current.copy(
                        query = query,
                        templates = visible,
                        total = all.size.toLong(),
                        loadedPage = 1,
                        loading = false,
                        loadingMore = false,
                        loadError = loaded.message,
                        loadMoreError = null,
                        fromCache = true,
                        cachedAtMillis = cached.cachedAtMillis,
                        endReached = visible.size >= all.size
                    )
                } else {
                    _state.value = current.copy(
                        query = query,
                        templates = cached?.templates.orEmpty(),
                        total = cached?.templates?.size?.toLong() ?: 0,
                        loadedPage = 0,
                        loading = false,
                        loadingMore = false,
                        loadError = loaded.message,
                        loadMoreError = null,
                        fromCache = cached != null,
                        cachedAtMillis = cached?.cachedAtMillis,
                        endReached = true
                    )
                }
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

    private fun matchesNameOrTag(template: SquareTemplate, keyword: String): Boolean =
        template.name.contains(keyword, ignoreCase = true) ||
            template.tags.any { it.name.contains(keyword, ignoreCase = true) }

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

    private sealed interface LoadResult {
        data class Fresh(
            val templates: List<SquareTemplate>,
            val total: Long,
            val loadedPage: Int,
            val endReached: Boolean,
            val allMatches: List<SquareTemplate>? = null
        ) : LoadResult

        data class Failed(val message: String) : LoadResult
    }

    companion object {
        const val DEFAULT_PAGE_SIZE = 20
        const val SEARCH_SCAN_PAGE_SIZE = 50
        const val DEFAULT_TIMEOUT_MILLIS = 6_000
        private const val MAX_SEARCH_PAGES = 200
    }
}
