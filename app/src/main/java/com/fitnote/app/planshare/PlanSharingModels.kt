package com.fitnote.app.planshare

enum class ShareField { NAME, DESCRIPTION, COVER_COLOR, TAGS, SOURCE }

enum class ShareFormMode {
    /** 从本地计划发布到广场。 */
    PUBLISH,

    /** 修改已有广场分享的展示信息。 */
    EDIT
}

/** 表单打开时冻结的本地计划快照（只读预览，之后本地计划再改不影响）。 */
data class FrozenLocalPlan(
    val snapshot: PlanSnapshot,
    val mode: String,
    val length: Int
)

/** 文本分享弹层展示的数据（离线文本，复制后由对方粘贴导入）。 */
data class PlanTextShare(
    val name: String,
    val meta: String,
    val text: String
)

data class PlanShareForm(
    val mode: ShareFormMode,
    val recordId: Long?,
    val frozenSnapshot: PlanSnapshot?,
    val sourceName: String,
    val name: String,
    val description: String,
    val coverColor: String,
    val tagIds: List<Long>,
    val fieldErrors: Map<ShareField, String> = emptyMap(),
    val serverError: String? = null,
    val submitting: Boolean = false
)

data class PlanSharingUiState(
    val serverUrl: String = "",
    val signedIn: Boolean = false,
    val localFrozen: FrozenLocalPlan? = null,
    val keyword: String = "",
    val shares: List<MyPlanRecord> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val sharesLoading: Boolean = false,
    val loadingMore: Boolean = false,
    val sharesError: String? = null,
    val loadMoreError: String? = null,
    val tags: List<PlanTag> = emptyList(),
    val tagsError: String? = null,
    val form: PlanShareForm? = null,
    val pendingOffline: MyPlanRecord? = null,
    val busyShareId: Long? = null,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val lastPublished: PublishedPlan? = null,
    /** 非空时展示文本分享弹层（预览离线文本 + 一键复制）。 */
    val textShare: PlanTextShare? = null
) {
    val requiresLogin: Boolean
        get() = !signedIn

    val hasMore: Boolean
        get() = signedIn && loadedPage > 0 && shares.size.toLong() < total
}

/** 本地计划读取与快照冻结来源（Room 实现单独提供，控制器不直接依赖数据库）。 */
interface LocalPlanShareSource {
    /** 读取当前本地计划并冻结快照；不合法时返回可读的失败结果。 */
    suspend fun freeze(): Result<FrozenLocalPlan>

    /** 导出当前已保存计划的离线文本（与「交换分化计划文本」的导出格式一致）。 */
    suspend fun exportText(): Result<String> =
        Result.failure(IllegalStateException("当前版本不支持导出计划文本"))
}
