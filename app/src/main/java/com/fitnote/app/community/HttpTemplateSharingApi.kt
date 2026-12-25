package com.fitnote.app.community

import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.UrlConnectionAccountTransport
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLException

/**
 * Authenticated original template-community contract. The original publish and mine endpoints
 * are retained; owner edit and voluntary offline are the additive REST operations used by the
 * native client.
 */
class HttpTemplateSharingApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport()
) : TemplateSharingApi {
    override suspend fun share(
        serverUrl: String,
        bearerToken: String,
        request: ShareTemplateRequest,
        timeoutMillis: Int
    ): ApiResult<PublishedTemplate> {
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            addProperty("actionCount", request.actionCount)
            addProperty("totalSets", request.totalSets)
            addProperty("templateData", request.templateData)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return when (
            val result = envelope(
                method = "POST",
                url = "$serverUrl/api/template/share",
                token = bearerToken,
                timeoutMillis = timeoutMillis,
                body = body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePublished(result.value.data)
        }
    }

    override suspend fun mine(
        serverUrl: String,
        bearerToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<SharedTemplatePage> {
        val safePage = page.coerceAtLeast(1)
        val safeSize = size.coerceIn(1, MAX_PAGE_SIZE)
        val parameters = buildList {
            add("page" to safePage.toString())
            add("size" to safeSize.toString())
            keyword.trim().takeIf { it.isNotEmpty() }?.let { add("keyword" to it) }
        }
        val query = parameters.joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        return when (
            val result = envelope(
                method = "GET",
                url = "$serverUrl/api/template/mine/page?$query",
                token = bearerToken,
                timeoutMillis = timeoutMillis
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseMinePage(result.value.data, safePage)
        }
    }

    override suspend fun update(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedTemplateUpdate,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return unitResult(
            envelope(
                "PUT",
                "$serverUrl/api/template/share/$id",
                bearerToken,
                timeoutMillis,
                body
            )
        )
    }

    override suspend fun takeOffline(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(
            envelope(
                "PUT",
                "$serverUrl/api/template/share/$id/offline",
                bearerToken,
                timeoutMillis
            )
        )
    }

    override suspend fun resubmit(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(
            envelope(
                "PUT",
                "$serverUrl/api/template/share/$id/resubmit",
                bearerToken,
                timeoutMillis
            )
        )
    }

    override suspend fun sharePrivate(
        serverUrl: String,
        bearerToken: String,
        request: ShareTemplateRequest,
        timeoutMillis: Int
    ): ApiResult<PrivateLinkShare> {
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            addProperty("actionCount", request.actionCount)
            addProperty("totalSets", request.totalSets)
            addProperty("templateData", request.templateData)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return when (
            val result = envelope(
                "POST", "$serverUrl/api/template/share/private", bearerToken, timeoutMillis, body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePrivateLink(result.value.data, request.name, request.actionCount, request.totalSets)
        }
    }

    override suspend fun publish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedTemplateUpdate,
        timeoutMillis: Int
    ): ApiResult<TemplatePublishResult> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        val body = JsonObject().apply {
            addProperty("name", request.name)
            addProperty("description", request.description)
            addProperty("coverColor", request.coverColor)
            add("tagIds", JsonArray().apply { request.tagIds.forEach(::add) })
        }
        return when (
            val result = envelope(
                "POST", "$serverUrl/api/template/share/$id/publish", bearerToken, timeoutMillis, body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val root = result.value.data?.takeIf { it.isJsonObject }?.asJsonObject
                if (root == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "上架响应格式无效")
                } else {
                    ApiResult.Success(
                        TemplatePublishResult(
                            id = root.positiveLong("id") ?: id,
                            status = root.int("status") ?: 0,
                            moderation = root.string("moderation") ?: "MANUAL"
                        )
                    )
                }
            }
        }
    }

    override suspend fun unpublish(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(envelope("POST", "$serverUrl/api/template/share/$id/unpublish", bearerToken, timeoutMillis))
    }

    override suspend fun revoke(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return unitResult(envelope("POST", "$serverUrl/api/template/share/$id/revoke", bearerToken, timeoutMillis))
    }

    override suspend fun regenerateLink(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<PrivateLinkShare> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "分享编号无效")
        return when (
            val result = envelope("POST", "$serverUrl/api/template/share/$id/regen-link", bearerToken, timeoutMillis)
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val root = result.value.data?.takeIf { it.isJsonObject }?.asJsonObject
                if (root == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "重新生成链接响应格式无效")
                } else {
                    parsePrivateLink(root, "", 0, 0)
                }
            }
        }
    }

    override suspend fun report(
        serverUrl: String,
        bearerToken: String,
        targetId: Long,
        reason: Int,
        detail: String,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (targetId <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "内容编号无效")
        val body = JsonObject().apply {
            addProperty("targetType", "template")
            addProperty("targetId", targetId)
            addProperty("reason", reason)
            if (detail.isNotBlank()) addProperty("detail", detail.trim())
        }
        return unitResult(envelope("POST", "$serverUrl/api/template/report", bearerToken, timeoutMillis, body))
    }

    private fun parsePrivateLink(
        data: JsonElement?,
        fallbackName: String,
        actionCount: Int,
        totalSets: Int
    ): ApiResult<PrivateLinkShare> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return invalid("私密分享响应缺少数据")
        val id = root.positiveLong("id") ?: return invalid("私密分享响应缺少有效编号")
        val code = root.string("shareCode")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return invalid("私密分享响应缺少分享码")
        val url = root.string("shareUrl")?.trim()?.takeIf { it.isNotEmpty() }
            ?: return invalid("私密分享响应缺少分享链接")
        return ApiResult.Success(
            PrivateLinkShare(
                id = id,
                name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackName,
                shareCode = code,
                shareUrl = url,
                actionCount = root.int("actionCount") ?: actionCount,
                totalSets = root.int("totalSets") ?: totalSets
            )
        )
    }

    override suspend fun tags(
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<List<TemplateTag>> {
        return when (
            val result = envelope(
                "GET",
                "$serverUrl/api/template/tag/list",
                token = null,
                timeoutMillis = timeoutMillis
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val array = result.value.data?.takeIf { it.isJsonArray }?.asJsonArray
                    ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板标签响应缺少数组")
                val tags = array.map(::parseTag)
                if (tags.any { it == null }) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "模板标签响应包含无效记录")
                } else {
                    ApiResult.Success(tags.filterNotNull())
                }
            }
        }
    }

    private suspend fun envelope(
        method: String,
        url: String,
        token: String?,
        timeoutMillis: Int,
        body: JsonObject? = null
    ): ApiResult<Envelope> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = method,
                    url = url,
                    body = body?.toString(),
                    bearerToken = token?.takeIf { it.isNotBlank() },
                    timeoutMillis = timeoutMillis.coerceAtLeast(1)
                )
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return failure(
                ApiFailureKind.UNAUTHORIZED,
                "登录状态无效或无权操作该分享",
                response.status
            )
        }
        val parsed = runCatching {
            val root = JsonParser.parseString(response.body).asJsonObject
            Envelope(
                code = root.int("code"),
                message = root.string("message"),
                data = root.get("data")
            )
        }.getOrNull()
        if (response.status !in 200..299) {
            return failure(
                ApiFailureKind.SERVER,
                parsed?.message?.takeIf { it.isNotBlank() }
                    ?: "服务器返回 HTTP ${response.status}",
                response.status
            )
        }
        if (parsed?.code == null) {
            return failure(
                ApiFailureKind.INVALID_RESPONSE,
                "服务器响应不是有效的模板分享契约",
                response.status
            )
        }
        if (parsed.code != 200) {
            val kind = if (parsed.code == 401 || parsed.code == 403) {
                ApiFailureKind.UNAUTHORIZED
            } else {
                ApiFailureKind.SERVER
            }
            return failure(
                kind,
                parsed.message?.takeIf { it.isNotBlank() } ?: "服务器拒绝了模板分享请求"
            )
        }
        return ApiResult.Success(parsed)
    }

    private fun unitResult(result: ApiResult<Envelope>): ApiResult<Unit> = when (result) {
        is ApiResult.Failure -> result
        is ApiResult.Success -> ApiResult.Success(Unit)
    }

    private fun parsePublished(data: JsonElement?): ApiResult<PublishedTemplate> {
        val element = data ?: return invalid("发布响应缺少分享编号")
        if (element.isJsonPrimitive && element.asJsonPrimitive.isNumber) {
            val id = runCatching { element.asLong }.getOrNull()?.takeIf { it > 0 }
                ?: return invalid("发布响应包含无效的分享编号")
            return ApiResult.Success(PublishedTemplate(id))
        }
        val root = element.takeIf { it.isJsonObject }?.asJsonObject
            ?: return invalid("发布响应格式无效")
        val id = root.positiveLong("id") ?: return invalid("发布响应缺少有效分享编号")
        return ApiResult.Success(
            PublishedTemplate(
                id = id,
                shareCode = root.string("shareCode")?.trim()?.takeIf { it.isNotEmpty() },
                shareUrl = root.string("shareUrl")?.trim()?.takeIf { it.isNotEmpty() }
            )
        )
    }

    private fun parseMinePage(data: JsonElement?, requestedPage: Int): ApiResult<SharedTemplatePage> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return invalid("我的分享响应缺少分页数据")
        val total = root.get("total").nonNegativeLong()
            ?: return invalid("我的分享响应缺少有效总数")
        val array = root.get("records")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return invalid("我的分享响应缺少记录数组")
        val records = array.map(::parseRecord)
        if (records.any { it == null }) return invalid("我的分享响应包含无效记录")
        return ApiResult.Success(
            SharedTemplatePage(
                total = total,
                page = requestedPage,
                records = records.filterNotNull()
            )
        )
    }

    private fun parseRecord(element: JsonElement): SharedTemplateRecord? {
        val root = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.get("id").positiveLong() ?: return null
        val name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val statusCode = root.int("status") ?: return null
        val rawTags = root.get("tags")
        if (rawTags != null && !rawTags.isJsonArray) return null
        val tags = rawTags?.asJsonArray?.map(::parseTag) ?: emptyList()
        if (tags.any { it == null }) return null
        return SharedTemplateRecord(
            id = id,
            name = name,
            description = root.string("description").orEmpty(),
            coverColor = root.string("coverColor").orEmpty(),
            actionCount = root.int("actionCount")?.coerceAtLeast(0) ?: 0,
            totalSets = root.int("totalSets")?.coerceAtLeast(0) ?: 0,
            status = SharedTemplateStatus.fromCode(statusCode),
            rejectReason = root.string("rejectReason")?.trim()?.takeIf { it.isNotEmpty() },
            auditTime = root.string("auditTime")?.takeIf { it.isNotBlank() },
            createTime = root.string("createTime")?.takeIf { it.isNotBlank() },
            viewCount = root.int("viewCount")?.coerceAtLeast(0) ?: 0,
            collectCount = root.int("collectCount")?.coerceAtLeast(0) ?: 0,
            downloadCount = root.int("downloadCount")?.coerceAtLeast(0) ?: 0,
            tags = tags.filterNotNull(),
            shareCode = root.string("shareCode")?.trim()?.takeIf { it.isNotEmpty() },
            shareUrl = root.string("shareUrl")?.trim()?.takeIf { it.isNotEmpty() },
            visibility = root.int("visibility") ?: 1
        )
    }

    private fun parseTag(element: JsonElement): TemplateTag? {
        val root = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.positiveLong("id") ?: return null
        val name = root.string("name")?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        return TemplateTag(id = id, name = name, color = root.string("color").orEmpty())
    }

    private fun JsonObject.positiveLong(key: String): Long? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun JsonElement?.positiveLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun JsonElement?.nonNegativeLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it >= 0 }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asInt }.getOrNull() }

    private fun failureFor(error: Throwable): ApiResult.Failure =
        com.fitnote.app.account.HttpFailureClassifier.classify(error)

    private fun invalid(message: String): ApiResult.Failure =
        failure(ApiFailureKind.INVALID_RESPONSE, message)

    private fun failure(
        kind: ApiFailureKind,
        message: String,
        status: Int? = null
    ): ApiResult.Failure = ApiResult.Failure(kind, message, status)

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)

    private data class Envelope(
        val code: Int?,
        val message: String?,
        val data: JsonElement?
    )

    private companion object {
        const val MAX_PAGE_SIZE = 100
    }
}
