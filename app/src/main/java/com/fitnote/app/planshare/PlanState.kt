package com.fitnote.app.planshare

/** 计划广场离线缓存模型（独立于模板广场缓存，不进 Room / 训练备份）。 */
data class CachedPlanList(
    val serverUrl: String,
    val query: PlanQuery,
    val plans: List<PlanSummary>,
    val total: Long,
    val cachedAtMillis: Long
)

data class CachedPlanTags(
    val serverUrl: String,
    val tags: List<PlanTag>,
    val cachedAtMillis: Long
)

data class CachedPlanDetail(
    val serverUrl: String,
    val planId: Long,
    val detail: PlanDetail,
    val cachedAtMillis: Long
)

interface PlanSquareCache {
    fun readList(serverUrl: String, query: PlanQuery): CachedPlanList?
    fun writeList(value: CachedPlanList)
    fun readTags(serverUrl: String): CachedPlanTags?
    fun writeTags(value: CachedPlanTags)
    fun readDetail(serverUrl: String, id: Long): CachedPlanDetail?
    fun writeDetail(value: CachedPlanDetail)
}

data class PlanSquareDetailState(
    val summary: PlanSummary,
    val days: List<PlanDetailDay> = emptyList(),
    val loading: Boolean,
    val fromCache: Boolean,
    val error: String?,
    val shareCode: String? = null
)

data class PlanImportPreview(
    val snapshot: PlanSnapshot,
    val repeated: Boolean,
    val planned: PlanImportPlan
)

data class PlanSquareUiState(
    val query: PlanQuery = PlanQuery(),
    val plans: List<PlanSummary> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val loading: Boolean = false,
    val loadingMore: Boolean = false,
    val loadError: String? = null,
    val loadMoreError: String? = null,
    val fromCache: Boolean = false,
    val cachedAtMillis: Long? = null,
    val tags: List<PlanTag> = emptyList(),
    val tagsLoading: Boolean = false,
    val tagsError: String? = null,
    val tagsFromCache: Boolean = false,
    val tagsCachedAtMillis: Long? = null,
    val detail: PlanSquareDetailState? = null,
    val importPreview: PlanImportPreview? = null,
    val importing: Boolean = false,
    val importError: String? = null,
    val importMessage: String? = null,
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
        get() = loadedPage > 0 && !endReached && plans.size.toLong() < total

    val isSearching: Boolean
        get() = query.keyword.isNotBlank()
}
