package com.fitnote.app.announcements

import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class AnnouncementController(
    private val api: AnnouncementApi,
    private val cache: AnnouncementCache,
    private val serverUrl: String,
    private val timeoutMillis: Int = DEFAULT_TIMEOUT_MILLIS,
    private val now: () -> Long = System::currentTimeMillis
) {
    private val _state = MutableStateFlow(AnnouncementUiState())
    val state: StateFlow<AnnouncementUiState> = _state.asStateFlow()
    private var pageGeneration = 0L
    private var detailGeneration = 0L

    suspend fun selectCategory(category: AnnouncementCategory) {
        val generation = ++pageGeneration
        detailGeneration++
        _state.value = AnnouncementUiState(category = category, loading = true)
        loadFirstPage(category, generation)
    }

    suspend fun refresh() {
        val current = _state.value
        if (current.loading) return
        val generation = ++pageGeneration
        detailGeneration++
        _state.value = current.copy(
            loading = true,
            loadError = null,
            loadMoreError = null,
            detail = null
        )
        loadFirstPage(current.category, generation)
    }

    suspend fun loadMore() {
        val current = _state.value
        if (!current.hasMore || current.loading || current.loadingMore) return
        val generation = pageGeneration
        val nextPage = current.loadedPage + 1
        _state.value = current.copy(loadingMore = true, loadMoreError = null)
        when (val result = api.list(serverUrl, nextPage, PAGE_SIZE, current.category, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != pageGeneration) return
                val latest = _state.value
                val merged = mergeAnnouncements(
                    latest.rows.map { it.announcement },
                    result.value.records
                )
                val added = merged.size - latest.rows.size
                val total = result.value.total.coerceAtLeast(merged.size.toLong())
                val rows = merged.map { announcement ->
                    AnnouncementRow(announcement, cache.isOpened(serverUrl, announcement.id))
                }
                val completed = result.value.records.isEmpty() || added == 0
                val timestamp = now()
                cache.writeList(
                    CachedAnnouncementList(
                        serverUrl = serverUrl,
                        category = latest.category,
                        records = merged,
                        total = total,
                        cachedAtMillis = timestamp
                    )
                )
                _state.value = _state.value.copy(
                    rows = rows,
                    total = total,
                    loadedPage = nextPage,
                    loadingMore = false,
                    loadError = null,
                    loadMoreError = null,
                    fromCache = false,
                    cachedAtMillis = null,
                    endReached = completed
                )
            }

            is ApiResult.Failure -> {
                if (generation != pageGeneration) return
                _state.value = _state.value.copy(
                    loadingMore = false,
                    loadMoreError = result.message
                )
            }
        }
    }

    suspend fun openDetail(id: Long) {
        val current = _state.value
        val row = current.rows.firstOrNull { it.announcement.id == id } ?: return
        if (current.detail?.loading == true) return
        val details = ++detailGeneration
        val generation = pageGeneration
        val listWasCache = current.fromCache
        val listCachedAt = current.cachedAtMillis
        _state.value = current.copy(
            detail = AnnouncementDetailState(
                announcement = row.announcement,
                loading = true,
                fromCache = current.fromCache,
                error = null,
                opened = row.opened
            )
        )
        when (val result = api.detail(serverUrl, id, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != pageGeneration || details != detailGeneration) return
                cache.markOpened(serverUrl, id)
                val updatedRows = _state.value.rows.map { item ->
                    if (item.announcement.id == id) {
                        AnnouncementRow(result.value, true)
                    } else {
                        item
                    }
                }
                _state.value = _state.value.copy(
                    rows = updatedRows,
                    fromCache = listWasCache,
                    cachedAtMillis = if (listWasCache) listCachedAt else null,
                    detail = AnnouncementDetailState(
                        announcement = result.value,
                        loading = false,
                        fromCache = false,
                        error = null,
                        opened = true
                    )
                )
                val currentCategory = _state.value.category
                val timestamp = if (listWasCache) listCachedAt ?: now() else now()
                cache.writeList(
                    CachedAnnouncementList(
                        serverUrl = serverUrl,
                        category = currentCategory,
                        records = updatedRows.map { it.announcement },
                        total = _state.value.total.coerceAtLeast(updatedRows.size.toLong()),
                        cachedAtMillis = timestamp
                    )
                )
            }

            is ApiResult.Failure -> {
                if (generation != pageGeneration || details != detailGeneration) return
                val detail = _state.value.detail ?: return
                _state.value = _state.value.copy(
                    detail = detail.copy(
                        loading = false,
                        fromCache = true,
                        error = result.message
                    )
                )
            }
        }
    }

    suspend fun retryDetail() {
        val detail = _state.value.detail ?: return
        if (detail.loading) return
        openDetail(detail.announcement.id)
    }

    fun closeDetail() {
        detailGeneration++
        _state.value = _state.value.copy(detail = null)
    }

    private suspend fun loadFirstPage(category: AnnouncementCategory, generation: Long) {
        when (val result = api.list(serverUrl, 1, PAGE_SIZE, category, timeoutMillis)) {
            is ApiResult.Success -> {
                if (generation != pageGeneration) return
                val records = mergeAnnouncements(emptyList(), result.value.records)
                val total = result.value.total.coerceAtLeast(records.size.toLong())
                val timestamp = now()
                cache.writeList(
                    CachedAnnouncementList(
                        serverUrl = serverUrl,
                        category = category,
                        records = records,
                        total = total,
                        cachedAtMillis = timestamp
                    )
                )
                _state.value = AnnouncementUiState(
                    category = category,
                    rows = records.map {
                        AnnouncementRow(it, cache.isOpened(serverUrl, it.id))
                    },
                    total = total,
                    loadedPage = 1,
                    loading = false,
                    endReached = records.isEmpty() || result.value.records.isEmpty()
                )
            }

            is ApiResult.Failure -> {
                if (generation != pageGeneration) return
                val cached = cache.readList(serverUrl, category)
                _state.value = AnnouncementUiState(
                    category = category,
                    rows = cached?.records.orEmpty().map {
                        AnnouncementRow(it, cache.isOpened(serverUrl, it.id))
                    },
                    total = cached?.total ?: 0,
                    loadedPage = 0,
                    loading = false,
                    loadError = result.message,
                    fromCache = cached != null,
                    cachedAtMillis = cached?.cachedAtMillis,
                    endReached = true
                )
            }
        }
    }

    private fun mergeAnnouncements(
        existing: List<Announcement>,
        incoming: List<Announcement>
    ): List<Announcement> {
        val result = existing.toMutableList()
        incoming.forEach { next ->
            val index = result.indexOfFirst { it.id == next.id }
            if (index >= 0) {
                val previous = result[index]
                result[index] = next.copy(
                    viewCount = maxOf(previous.viewCount, next.viewCount)
                )
            } else {
                result += next
            }
        }
        return result
    }

    companion object {
        const val PAGE_SIZE = 10
        const val DEFAULT_TIMEOUT_MILLIS = 6_000
    }
}
