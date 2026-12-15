package com.fitnote.app.announcements

import com.fitnote.app.account.ApiResult

enum class AnnouncementCategory(val wireType: Int?, val label: String) {
    ALL(null, "全部"),
    SYSTEM(1, "系统"),
    EVENT(2, "活动"),
    VERSION(3, "版本")
}

data class Announcement(
    val id: Long,
    val title: String,
    val content: String,
    val type: Int?,
    val typeText: String,
    val priority: Int,
    val publishTime: String?,
    val publishAdminName: String?,
    val viewCount: Int,
    val createTime: String? = null
) {
    val pinned: Boolean get() = priority == 1
}

data class AnnouncementPage(
    val total: Long,
    val page: Int,
    val records: List<Announcement>
)

interface AnnouncementApi {
    suspend fun list(
        serverUrl: String,
        page: Int,
        size: Int,
        category: AnnouncementCategory,
        timeoutMillis: Int
    ): ApiResult<AnnouncementPage>

    suspend fun detail(
        serverUrl: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Announcement>
}

data class CachedAnnouncementList(
    val serverUrl: String,
    val category: AnnouncementCategory,
    val records: List<Announcement>,
    val total: Long,
    val cachedAtMillis: Long
)

interface AnnouncementCache {
    fun readList(serverUrl: String, category: AnnouncementCategory): CachedAnnouncementList?
    fun writeList(list: CachedAnnouncementList)
    fun isOpened(serverUrl: String, id: Long): Boolean
    fun markOpened(serverUrl: String, id: Long)
}

data class AnnouncementRow(
    val announcement: Announcement,
    val opened: Boolean
)

data class AnnouncementDetailState(
    val announcement: Announcement,
    val loading: Boolean,
    val fromCache: Boolean,
    val error: String?,
    val opened: Boolean
)

data class AnnouncementUiState(
    val category: AnnouncementCategory = AnnouncementCategory.ALL,
    val rows: List<AnnouncementRow> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loadError: String? = null,
    val loadMoreError: String? = null,
    val fromCache: Boolean = false,
    val cachedAtMillis: Long? = null,
    val detail: AnnouncementDetailState? = null,
    val endReached: Boolean = false
) {
    val hasMore: Boolean
        get() = !fromCache && loadedPage > 0 && !endReached && rows.size.toLong() < total
}
