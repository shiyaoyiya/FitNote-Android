package com.fitnote.app.planshare

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult

/** 计划广场独立标签词表（与模板标签分开维护）。 */
data class PlanTag(
    val id: Long,
    val name: String,
    val color: String = ""
)

data class PlanQuery(
    val page: Int = 1,
    val size: Int = 20,
    val keyword: String = "",
    val tagId: Long? = null
)

/** 广场列表 / 我的分享共用的摘要 VO。收藏功能已随模板广场一起下线，客户端不再保留收藏字段。 */
data class PlanSummary(
    val id: Long,
    val name: String,
    val description: String,
    val coverColor: String,
    val mode: String,
    val length: Int,
    val trainingDayCount: Int,
    val templateCount: Int,
    val actionCount: Int,
    val totalSets: Int,
    val dayStrip: List<PlanStripDay>,
    val viewCount: Int,
    val downloadCount: Int,
    val createTime: String?,
    val userName: String?,
    val tags: List<PlanTag>
) {
    val authorLabel: String
        get() = userName?.takeIf { it.isNotBlank() } ?: "未署名作者"

    val modeLabel: String
        get() = if (mode == "weekly") "周计划" else "循环 ${length} 天"
}

data class PlanDetailAction(
    val name: String,
    val targetSets: Int
)

data class PlanDetailDay(
    val day: Int,
    val kind: String,
    val templateName: String?,
    val color: String?,
    val actions: List<PlanDetailAction>
) {
    val isTraining: Boolean get() = kind == SnapshotDay.KIND_TRAINING
}

data class PlanDetail(
    val summary: PlanSummary,
    val days: List<PlanDetailDay>,
    /** 通过分享码打开时记录分享码，导入走 /share/{code}/download 以支持仅链接可见的分享。 */
    val shareCode: String? = null
)

/** download 响应：摘要 + planData JSON 字符串。 */
data class PlanDownload(
    val summary: PlanSummary,
    val planData: String
)

enum class PlanShareStatus(val code: Int, val label: String) {
    PENDING(0, "待审核"),
    APPROVED(1, "已上架"),
    REJECTED(2, "已驳回"),
    OFFLINE(3, "已下架"),
    HIDDEN(4, "被举报隐藏"),
    UNKNOWN(-1, "状态未知");

    companion object {
        fun fromCode(code: Int): PlanShareStatus =
            entries.firstOrNull { it != UNKNOWN && it.code == code } ?: UNKNOWN
    }
}

/** 我的分享记录（MyPlanVO）。 */
data class MyPlanRecord(
    val id: Long,
    val name: String,
    val description: String,
    val coverColor: String,
    val mode: String,
    val length: Int,
    val trainingDayCount: Int,
    val templateCount: Int,
    val actionCount: Int,
    val totalSets: Int,
    val dayStrip: List<PlanStripDay>,
    val viewCount: Int,
    val downloadCount: Int,
    val createTime: String?,
    val userName: String?,
    val tags: List<PlanTag>,
    val status: PlanShareStatus,
    val rejectReason: String?,
    val rejectDays: List<Int>,
    val auditTime: String?,
    val shareCode: String?,
    val shareUrl: String?,
    /** 1 = 广场可见（需审核）；0 = 仅凭链接查看。 */
    val visibility: Int = 1
) {
    val modeLabel: String
        get() = if (mode == "weekly") "周计划" else "循环 ${length} 天"

    val isLinkOnly: Boolean get() = visibility == 0
}

data class PlanPage(
    val total: Long,
    val page: Int,
    val plans: List<PlanSummary>
)

data class MyPlanPage(
    val total: Long,
    val page: Int,
    val records: List<MyPlanRecord>
)

data class SharePlanRequest(
    val name: String,
    val description: String,
    val coverColor: String,
    val planData: String,
    val tagIds: List<Long>
)

data class SharedPlanUpdate(
    val name: String,
    val description: String,
    val coverColor: String,
    val tagIds: List<Long>
)

data class PublishedPlan(
    val id: Long,
    val shareCode: String? = null,
    val shareUrl: String? = null
)

/** 发布到广场的机审结果：moderation = PASS（秒过上架）/ MANUAL（进人工队列）。 */
data class PlanPublishResult(
    val id: Long,
    val status: Int,
    val moderation: String
)

/** 私链分享弹层展示的数据（提交即生效，无需审核）。 */
data class PrivatePlanLink(
    val id: Long,
    val name: String,
    val shareCode: String,
    val shareUrl: String,
    val length: Int,
    val actionCount: Int,
    val totalSets: Int
)

/** 公开浏览接口（无需登录；带过期 token 的详情请求匿名重试一次）。 */
interface PlanSquareApi {
    suspend fun list(
        serverUrl: String,
        query: PlanQuery,
        timeoutMillis: Int
    ): ApiResult<PlanPage>

    suspend fun tags(serverUrl: String, timeoutMillis: Int): ApiResult<List<PlanTag>>

    suspend fun detail(
        serverUrl: String,
        id: Long,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<PlanDetail>

    /** 按分享码公开读取详情（私链 / 已上架链接通用，无需登录）。 */
    suspend fun detailByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<PlanDetail> =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "当前版本不支持通过分享链接打开计划")
}

/** 下载等需登录接口。收藏接口（/api/plan/collect）已下线，客户端不再定义收藏请求。 */
interface PlanCommunityApi {
    suspend fun download(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<PlanDownload>

    /** 按分享码下载（私链 / 已上架链接通用）。默认失败以兼容旧实现。 */
    suspend fun downloadByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<PlanDownload> =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "服务器未提供分享链接下载接口")

    /** 举报计划（需登录）。reason: 1 广告引流 / 2 垃圾信息 / 3 不良信息 / 4 侵权抄袭 / 5 其他。 */
    suspend fun report(
        serverUrl: String,
        bearerToken: String,
        targetId: Long,
        reason: Int,
        detail: String,
        timeoutMillis: Int
    ): ApiResult<Unit> =
        ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "当前版本不支持举报")
}

/** 我的分享 / 发布 / 改展示信息 / 下架 / 重提 等登录态写接口。 */
interface PlanSharingApi {
    suspend fun share(
        serverUrl: String,
        bearerToken: String,
        request: SharePlanRequest,
        timeoutMillis: Int
    ): ApiResult<PublishedPlan>

    suspend fun mine(
        serverUrl: String,
        bearerToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<MyPlanPage>

    suspend fun update(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedPlanUpdate,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun offline(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun resubmit(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun tags(serverUrl: String, timeoutMillis: Int): ApiResult<List<PlanTag>>

    /** 私密分享（私链）：同步机审通过即刻出码，不进入广场审核队列。 */
    suspend fun sharePrivate(
        serverUrl: String,
        bearerToken: String,
        request: SharePlanRequest,
        timeoutMillis: Int
    ): ApiResult<PrivatePlanLink> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供计划私密分享接口"
    )

    /** 申请上架广场：机审秒过立即上架，存疑进人工队列。 */
    suspend fun publish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedPlanUpdate,
        timeoutMillis: Int
    ): ApiResult<PlanPublishResult> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供计划上架接口"
    )

    /** 从广场撤回，保留分享码。 */
    suspend fun unpublish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供计划撤回接口"
    )

    /** 失效当前分享码（原链接立即停止解析）。 */
    suspend fun revoke(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供计划失效链接接口"
    )

    /** 重新生成分享码（旧码作废）。 */
    suspend fun regenerateLink(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<PrivatePlanLink> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供计划重新生成链接接口"
    )

    /** 举报广场/私链计划。reason：1 广告引流 / 2 垃圾信息 / 3 不良信息 / 4 侵权抄袭 / 5 其他。 */
    suspend fun report(
        serverUrl: String,
        bearerToken: String,
        targetId: Long,
        reason: Int,
        detail: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供举报接口"
    )
}
