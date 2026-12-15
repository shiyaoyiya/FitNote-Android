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
    PUBLISH,
    EDIT
}

enum class SharedTemplateStatus(val code: Int, val label: String) {
    PENDING(0, "待审核"),
    APPROVED(1, "已上架"),
    REJECTED(2, "已驳回"),
    OFFLINE(3, "已下架"),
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
    val shareUrl: String?
)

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
    val lastPublished: PublishedTemplate? = null
) {
    val requiresLogin: Boolean
        get() = !signedIn

    val hasMore: Boolean
        get() = signedIn && loadedPage > 0 && shares.size.toLong() < total
}
