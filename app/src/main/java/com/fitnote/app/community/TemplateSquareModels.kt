package com.fitnote.app.community

import com.fitnote.app.account.ApiResult

enum class SquareSort(val wireValue: String, val label: String) {
    HOT("hot", "热门"),
    LATEST("latest", "最新")
}

data class SquareQuery(
    val page: Int = 1,
    val size: Int = 20,
    val keyword: String = "",
    val tagId: Long? = null,
    // 模板广场固定按热门度排序，界面不再提供排序切换。
    val sort: SquareSort = SquareSort.HOT
)

data class TemplateTag(
    val id: Long,
    val name: String,
    val color: String = ""
)

data class TemplateActionPreview(
    val name: String,
    val targetSets: Int
)

data class SquareTemplate(
    val id: Long,
    val name: String,
    val description: String,
    val coverColor: String,
    val actionCount: Int,
    val totalSets: Int,
    val isOfficial: Int,
    val sortWeight: Int,
    val viewCount: Int,
    val collectCount: Int,
    val downloadCount: Int,
    val createTime: String?,
    val userName: String?,
    val tags: List<TemplateTag>
) {
    val authorLabel: String
        get() = userName?.takeIf { it.isNotBlank() } ?: if (isOfficial == 1) "FitNote 官方" else "未署名作者"
}

data class SquareTemplateDetail(
    val summary: SquareTemplate,
    val actions: List<TemplateActionPreview>,
    val totalSets: Int,
    val collected: Boolean,
    val templateData: String = ""
)

data class SquarePage(
    val total: Long,
    val page: Int,
    val templates: List<SquareTemplate>
)

interface TemplateSquareApi {
    suspend fun list(
        serverUrl: String,
        query: SquareQuery,
        timeoutMillis: Int
    ): ApiResult<SquarePage>

    suspend fun tags(
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<List<TemplateTag>>

    suspend fun detail(
        serverUrl: String,
        id: Long,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<SquareTemplateDetail>
}
