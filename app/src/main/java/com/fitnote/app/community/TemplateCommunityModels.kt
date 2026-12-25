package com.fitnote.app.community

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult

enum class ExistingTemplateReason {
    LINKED_COMMUNITY_TEMPLATE,
    SAME_NAME
}

data class CommunityImportAction(
    val remoteName: String,
    val targetSets: Int,
    val localActionId: String?,
    val localActionName: String?,
    val createsAction: Boolean
)

data class CommunityImportPreview(
    val serverUrl: String,
    val remoteTemplateId: Long,
    val templateName: String,
    val color: String,
    val actions: List<CommunityImportAction>,
    val existingTemplateId: String?,
    val existingTemplateReason: ExistingTemplateReason?
)

data class CommunityImportResult(
    val localTemplateId: String,
    val templateName: String,
    val downloadCount: Int?
)

data class CommunityFavorite(
    val serverUrl: String,
    val userId: String,
    val template: SquareTemplate,
    val confirmedAtMillis: Long
)

data class CommunityCollectionResult(
    val collected: Boolean,
    val collectCount: Int,
    val favorite: CommunityFavorite?
)

/**
 * Writes only after the authenticated download endpoint has returned valid data. The
 * implementation owns the Room transaction and keeps server-confirmed favorites scoped
 * to both the configured server and the signed-in user.
 */
interface TemplateCommunityOperations {
    suspend fun previewImport(
        serverUrl: String,
        detail: SquareTemplateDetail
    ): ApiResult<CommunityImportPreview>

    suspend fun confirmImport(
        serverUrl: String,
        accessToken: String,
        userId: String,
        detail: SquareTemplateDetail,
        preview: CommunityImportPreview
    ): ApiResult<CommunityImportResult>

    suspend fun setCollected(
        serverUrl: String,
        accessToken: String,
        userId: String,
        template: SquareTemplate,
        collect: Boolean
    ): ApiResult<CommunityCollectionResult>

    fun favorites(serverUrl: String, userId: String): List<CommunityFavorite>

    suspend fun refreshFavorites(
        serverUrl: String,
        accessToken: String,
        userId: String,
        timeoutMillis: Int
    ): ApiResult<List<CommunityFavorite>> =
        ApiResult.Success(favorites(serverUrl, userId))

    fun recordAuthoritativeDetail(
        serverUrl: String,
        userId: String,
        detail: SquareTemplateDetail
    )
}

interface TemplateCommunityApi {
    suspend fun download(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<String>

    /** 按分享码下载（私链 / 已上架链接通用）。默认失败以兼容旧实现。 */
    suspend fun downloadByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<String> =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "服务器未提供分享链接下载接口")

    suspend fun collect(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun uncollect(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun collections(
        serverUrl: String,
        page: Int,
        size: Int,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<SquarePage> =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "服务器未提供收藏列表接口")
}
