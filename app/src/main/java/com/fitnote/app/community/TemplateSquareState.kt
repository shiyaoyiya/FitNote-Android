package com.fitnote.app.community

data class CachedSquareList(
    val serverUrl: String,
    val query: SquareQuery,
    val templates: List<SquareTemplate>,
    val total: Long,
    val cachedAtMillis: Long
)

data class CachedTemplateTags(
    val serverUrl: String,
    val tags: List<TemplateTag>,
    val cachedAtMillis: Long
)

data class CachedTemplateDetail(
    val serverUrl: String,
    val templateId: Long,
    val detail: SquareTemplateDetail,
    val cachedAtMillis: Long
)

interface TemplateSquareCache {
    fun readList(serverUrl: String, query: SquareQuery): CachedSquareList?
    fun writeList(value: CachedSquareList)
    fun readTags(serverUrl: String): CachedTemplateTags?
    fun writeTags(value: CachedTemplateTags)
    fun readDetail(serverUrl: String, id: Long): CachedTemplateDetail?
    fun writeDetail(value: CachedTemplateDetail)
}

data class TemplateSquareDetailState(
    val summary: SquareTemplate,
    val actions: List<TemplateActionPreview> = emptyList(),
    val totalSets: Int = summary.totalSets,
    val templateData: String = "",
    val collected: Boolean = false,
    val loading: Boolean,
    val fromCache: Boolean,
    val error: String?,
    val shareCode: String? = null
)

data class TemplateSquareUiState(
    val query: SquareQuery = SquareQuery(),
    val templates: List<SquareTemplate> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loadError: String? = null,
    val loadMoreError: String? = null,
    val fromCache: Boolean = false,
    val cachedAtMillis: Long? = null,
    val tags: List<TemplateTag> = emptyList(),
    val tagsLoading: Boolean = false,
    val tagsError: String? = null,
    val tagsFromCache: Boolean = false,
    val tagsCachedAtMillis: Long? = null,
    val detail: TemplateSquareDetailState? = null,
    val favorites: List<CommunityFavorite> = emptyList(),
    val importPreview: CommunityImportPreview? = null,
    val importing: Boolean = false,
    val importError: String? = null,
    val importMessage: String? = null,
    val collectionBusy: Boolean = false,
    val collectionError: String? = null,
    val endReached: Boolean = false,
    /** 举报弹层：目标与提交状态。 */
    val reportTargetId: Long? = null,
    val reportTargetName: String = "",
    val reportSubmitting: Boolean = false,
    val reportError: String? = null,
    val reportMessage: String? = null,
    /** 通过分享链接打开失败时的提示（如已失效 / 复核中）。 */
    val shareLinkError: String? = null
) {
    val hasMore: Boolean
        get() = loadedPage > 0 && !endReached && templates.size.toLong() < total

    val isSearching: Boolean
        get() = query.keyword.isNotBlank()
}
