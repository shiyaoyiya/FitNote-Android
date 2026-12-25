package com.fitnote.app.community

import com.fitnote.app.account.ApiResult

enum class ShareField {
    NAME,
    DESCRIPTION,
    COVER_COLOR,
    TAGS,
    SOURCE
}

enum class ShareFormMode {
    /** 把本地模板首次分享到广场（服务端新建分享并送审）。 */
    PUBLISH,

    /** 把已有私链分享申请上架广场（补齐展示信息后调用 publish，仅链接访问不受影响）。 */
    PUBLISH_RECORD,

    /** 修改已有分享的展示信息（保存后重新送审）。 */
    EDIT
}

enum class SharedTemplateStatus(val code: Int, val label: String) {
    PENDING(0, "待审核"),
    APPROVED(1, "已上架"),
    REJECTED(2, "已驳回"),
    OFFLINE(3, "已下架"),
    HIDDEN(4, "被举报隐藏"),
    UNKNOWN(-1, "状态未知");

    val canCopyShareInfo: Boolean
        get() = this == APPROVED

    val needsReviewAfterChange: Boolean
        get() = this != PENDING

    companion object {
        fun fromCode(code: Int): SharedTemplateStatus =
            entries.firstOrNull { it != UNKNOWN && it.code == code } ?: UNKNOWN
    }
}

data class LocalShareTemplate(
    val id: String,
    val name: String,
    val color: String,
    val actionCount: Int,
    val totalSets: Int,
    val templateData: String
)

data class ShareTemplateRequest(
    val name: String,
    val description: String,
    val coverColor: String,
    val actionCount: Int,
    val totalSets: Int,
    val templateData: String,
    val tagIds: List<Long>
)

data class SharedTemplateUpdate(
    val name: String,
    val description: String,
    val coverColor: String,
    val tagIds: List<Long>
)

data class PublishedTemplate(
    val id: Long,
    val shareCode: String? = null,
    val shareUrl: String? = null
)

/** 发布到广场的机审结果：moderation = PASS（秒过上架）/ MANUAL（进人工队列）。 */
data class TemplatePublishResult(
    val id: Long,
    val status: Int,
    val moderation: String
)

/** 私链分享弹层展示的数据（提交即生效，无需审核）。 */
data class PrivateLinkShare(
    val id: Long,
    val name: String,
    val shareCode: String,
    val shareUrl: String,
    val actionCount: Int,
    val totalSets: Int,
    val days: List<String> = emptyList()
)

data class SharedTemplateRecord(
    val id: Long,
    val name: String,
    val description: String,
    val coverColor: String,
    val actionCount: Int,
    val totalSets: Int,
    val status: SharedTemplateStatus,
    val rejectReason: String?,
    val auditTime: String?,
    val createTime: String?,
    val viewCount: Int,
    val collectCount: Int,
    val downloadCount: Int,
    val tags: List<TemplateTag>,
    val shareCode: String?,
    val shareUrl: String?,
    /** 1 = 广场可见（需审核）；0 = 仅凭链接查看。 */
    val visibility: Int = 1
) {
    val isLinkOnly: Boolean get() = visibility == 0
}

data class SharedTemplatePage(
    val total: Long,
    val page: Int,
    val records: List<SharedTemplateRecord>
)

interface TemplateSharingApi {
    suspend fun share(
        serverUrl: String,
        bearerToken: String,
        request: ShareTemplateRequest,
        timeoutMillis: Int
    ): ApiResult<PublishedTemplate>

    suspend fun mine(
        serverUrl: String,
        bearerToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<SharedTemplatePage>

    suspend fun update(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedTemplateUpdate,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun takeOffline(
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

    suspend fun tags(
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<List<TemplateTag>>

    /** 私密分享（私链）：同步机审通过即刻出码，不进入广场审核队列。 */
    suspend fun sharePrivate(
        serverUrl: String,
        bearerToken: String,
        request: ShareTemplateRequest,
        timeoutMillis: Int
    ): ApiResult<PrivateLinkShare> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供私密分享接口"
    )

    /** 申请上架广场：机审秒过立即上架，存疑进人工队列。 */
    suspend fun publish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedTemplateUpdate,
        timeoutMillis: Int
    ): ApiResult<TemplatePublishResult> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供广场上架接口"
    )

    /** 从广场撤回，保留分享码。 */
    suspend fun unpublish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供撤回接口"
    )

    /** 失效当前分享码（原链接立即停止解析）。 */
    suspend fun revoke(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供失效链接接口"
    )

    /** 重新生成分享码（旧码作废）。 */
    suspend fun regenerateLink(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<PrivateLinkShare> = ApiResult.Failure(
        com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "服务器未提供重新生成链接接口"
    )

    /** 举报广场/私链内容。reason：1 广告引流 / 2 垃圾信息 / 3 不良信息 / 4 侵权抄袭 / 5 其他。 */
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

interface LocalTemplateShareSource {
    suspend fun list(): List<LocalShareTemplate>
}

data class TemplateShareForm(
    val mode: ShareFormMode,
    val recordId: Long?,
    val sourceTemplateId: String?,
    val sourceName: String,
    val actionCount: Int,
    val totalSets: Int,
    val templateData: String?,
    val name: String,
    val description: String,
    val coverColor: String,
    val tagIds: List<Long>,
    val fieldErrors: Map<ShareField, String> = emptyMap(),
    val serverError: String? = null,
    val submitting: Boolean = false
)

data class TemplateSharingUiState(
    val serverUrl: String = "",
    val signedIn: Boolean = false,
    val localTemplates: List<LocalShareTemplate> = emptyList(),
    val localLoading: Boolean = false,
    val localError: String? = null,
    val keyword: String = "",
    val shares: List<SharedTemplateRecord> = emptyList(),
    val total: Long = 0,
    val loadedPage: Int = 0,
    val sharesLoading: Boolean = false,
    val loadingMore: Boolean = false,
    val sharesError: String? = null,
    val loadMoreError: String? = null,
    val tags: List<TemplateTag> = emptyList(),
    val tagsError: String? = null,
    val form: TemplateShareForm? = null,
    val pendingOffline: SharedTemplateRecord? = null,
    val busyShareId: Long? = null,
    val message: String? = null,
    val messageIsError: Boolean = false,
    val lastPublished: PublishedTemplate? = null,
    /** 非空时展示私链分享弹层（复制链接 / 复制文本 / 失效 / 重新生成）。 */
    val privateShare: PrivateLinkShare? = null,
    val privateShareBusy: Boolean = false
) {
    val requiresLogin: Boolean
        get() = !signedIn

    val hasMore: Boolean
        get() = signedIn && loadedPage > 0 && shares.size.toLong() < total
}
