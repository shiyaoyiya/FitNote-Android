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
 * Uses the original Spring Boot template-square contract through the same transport and
 * failure vocabulary as account and notification requests.
 */
class HttpTemplateSquareApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport()
) : TemplateSquareApi, TemplateCommunityApi {
    override suspend fun list(
        serverUrl: String,
        query: SquareQuery,
        timeoutMillis: Int
    ): ApiResult<SquarePage> {
        val safePage = query.page.coerceAtLeast(1)
        val safeSize = query.size.coerceIn(1, MAX_PAGE_SIZE)
        val parameters = buildList {
            add("page" to safePage.toString())
            add("size" to safeSize.toString())
            query.keyword.trim().takeIf { it.isNotEmpty() }?.let { add("keyword" to it) }
            query.tagId?.let { add("tagId" to it.toString()) }
            add("sort" to query.sort.wireValue)
        }
        val suffix = parameters.joinToString("&") { (key, value) -> "${encode(key)}=${encode(value)}" }
        return when (val result = envelope("$serverUrl/api/template/square/page?$suffix", timeoutMillis)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePage(result.value.data, safePage)
        }
    }

    override suspend fun tags(
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<List<TemplateTag>> {
        return when (val result = envelope("$serverUrl/api/template/tag/list", timeoutMillis)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val array = result.value.data?.takeIf { it.isJsonArray }?.asJsonArray
                    ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板标签响应缺少数组")
                val tags = array.map { parseTag(it) }
                if (tags.any { it == null }) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "模板标签响应包含无效记录")
                } else {
                    ApiResult.Success(tags.filterNotNull())
                }
            }
        }
    }

    override suspend fun detail(
        serverUrl: String,
        id: Long,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<SquareTemplateDetail> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "模板编号无效")
        val url = "$serverUrl/api/template/square/$id"
        val token = bearerToken?.takeIf { it.isNotBlank() }
        val initial = envelope(url, timeoutMillis, token)
        // Detail is public. A stale optional token must not hide it; retry once anonymously and
        // let the server decide. A real public-service error remains a failure.
        val result = if (initial is ApiResult.Failure &&
            initial.kind == ApiFailureKind.UNAUTHORIZED &&
            token != null
        ) {
            envelope(url, timeoutMillis)
        } else {
            initial
        }
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parseDetail(result.value.data)
        }
    }

    override suspend fun detailByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String?,
        timeoutMillis: Int
    ): ApiResult<SquareTemplateDetail> {
        val code = shareCode.trim()
        if (code.isEmpty()) return failure(ApiFailureKind.INVALID_ADDRESS, "分享码无效")
        val url = "$serverUrl/api/template/share/${encode(code)}"
        val token = bearerToken?.takeIf { it.isNotBlank() }
        val initial = envelope(url, timeoutMillis, token)
        val result = if (initial is ApiResult.Failure &&
            initial.kind == ApiFailureKind.UNAUTHORIZED &&
            token != null
        ) {
            envelope(url, timeoutMillis)
        } else {
            initial
        }
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> when (val parsed = parseDetail(result.value.data)) {
                is ApiResult.Failure -> parsed
                is ApiResult.Success -> ApiResult.Success(parsed.value.copy(shareCode = code))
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
        if (targetId <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "模板编号无效")
        if (bearerToken.isBlank()) return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再举报")
        val body = JsonObject().apply {
            addProperty("targetType", "template")
            addProperty("targetId", targetId)
            addProperty("reason", reason)
            if (detail.isNotBlank()) addProperty("detail", detail.trim())
        }.toString()
        return when (
            val result = envelope(
                url = "${serverUrl.trimEnd('/')}/api/template/report",
                timeoutMillis = timeoutMillis,
                bearerToken = bearerToken,
                method = "POST",
                body = body
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    override suspend fun downloadByCode(
        serverUrl: String,
        shareCode: String,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<String> {
        val code = shareCode.trim()
        if (code.isEmpty()) return failure(ApiFailureKind.INVALID_ADDRESS, "分享码无效")
        if (bearerToken.isBlank()) {
            return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再下载模板")
        }
        val url = "${serverUrl.trimEnd('/')}/api/template/share/${encode(code)}/download"
        return when (val result = envelope(url, timeoutMillis, bearerToken)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val data = result.value.data
                val payload = when {
                    data == null || data.isJsonNull -> null
                    data.isJsonPrimitive && data.asJsonPrimitive.isString -> data.asString
                    data.isJsonObject || data.isJsonArray -> data.toString()
                    else -> null
                }
                if (payload.isNullOrBlank()) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "服务器未返回可导入的模板数据")
                } else {
                    ApiResult.Success(payload)
                }
            }
        }
    }

    override suspend fun download(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<String> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "模板编号无效")
        if (bearerToken.isBlank()) {
            return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再下载模板")
        }
        val url = "${serverUrl.trimEnd('/')}/api/template/square/$id/download"
        return when (val result = envelope(url, timeoutMillis, bearerToken)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val data = result.value.data
                val payload = when {
                    data == null || data.isJsonNull -> null
                    data.isJsonPrimitive && data.asJsonPrimitive.isString -> data.asString
                    data.isJsonObject || data.isJsonArray -> data.toString()
                    else -> null
                }
                if (payload.isNullOrBlank()) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "服务器未返回可导入的模板数据")
                } else {
                    ApiResult.Success(payload)
                }
            }
        }
    }

    override suspend fun collect(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = mutateCollection(
        serverUrl, id, bearerToken, timeoutMillis, collect = true
    )

    override suspend fun uncollect(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = mutateCollection(
        serverUrl, id, bearerToken, timeoutMillis, collect = false
    )

    override suspend fun collections(
        serverUrl: String,
        page: Int,
        size: Int,
        bearerToken: String,
        timeoutMillis: Int
    ): ApiResult<SquarePage> {
        if (bearerToken.isBlank()) {
            return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再查看收藏")
        }
        val safePage = page.coerceAtLeast(1)
        val safeSize = size.coerceIn(1, MAX_PAGE_SIZE)
        return when (val result = envelope(
            url = "${serverUrl.trimEnd('/')}/api/template/collect/page?page=$safePage&size=$safeSize",
            timeoutMillis = timeoutMillis,
            bearerToken = bearerToken
        )) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePage(result.value.data, safePage)
        }
    }

    private suspend fun mutateCollection(
        serverUrl: String,
        id: Long,
        bearerToken: String,
        timeoutMillis: Int,
        collect: Boolean
    ): ApiResult<Unit> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "模板编号无效")
        if (bearerToken.isBlank()) {
            return failure(ApiFailureKind.UNAUTHORIZED, "请先登录后再管理收藏")
        }
        val result = envelope(
            url = "${serverUrl.trimEnd('/')}/api/template/collect/$id",
            timeoutMillis = timeoutMillis,
            bearerToken = bearerToken,
            method = if (collect) "POST" else "DELETE"
        )
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    private suspend fun envelope(
        url: String,
        timeoutMillis: Int,
        bearerToken: String? = null,
        method: String = "GET",
        body: String? = null
    ): ApiResult<Envelope> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = method,
                    url = url,
                    body = body,
                    bearerToken = bearerToken,
                    timeoutMillis = timeoutMillis.coerceAtLeast(1)
                )
            )
        } catch (error: CancellationException) {
            throw error
        } catch (error: Throwable) {
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或无权访问", response.status)
        }
        val envelope = runCatching {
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
                envelope?.message?.takeIf { it.isNotBlank() } ?: "服务器返回 HTTP ${response.status}",
                response.status
            )
        }
        if (envelope?.code == null) {
            return failure(
                ApiFailureKind.INVALID_RESPONSE,
                "服务器响应不是有效的模板广场契约",
                response.status
            )
        }
        if (envelope.code != 200) {
            val kind = if (envelope.code == 401 || envelope.code == 403) {
                ApiFailureKind.UNAUTHORIZED
            } else {
                ApiFailureKind.SERVER
            }
            val fallback = if (envelope.code == 404) "模板不存在或已下架" else "服务器拒绝了模板广场请求"
            return failure(kind, envelope.message?.takeIf { it.isNotBlank() } ?: fallback)
        }
        return ApiResult.Success(envelope)
    }

    private fun parsePage(data: JsonElement?, requestedPage: Int): ApiResult<SquarePage> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板广场响应缺少分页数据")
        val total = root.get("total").nonNegativeLong()
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板广场响应缺少有效总数")
        val array = root.get("records")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板广场响应缺少记录数组")
        val templates = array.map { parseTemplate(it) }
        if (templates.any { it == null }) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "模板广场响应包含无效模板")
        }
        return ApiResult.Success(
            SquarePage(total = total, page = requestedPage, templates = templates.filterNotNull())
        )
    }

    private fun parseTemplate(element: JsonElement): SquareTemplate? {
        val root = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.get("id").positiveLong() ?: return null
        val name = root.string("name")?.takeIf { it.isNotBlank() } ?: return null
        val rawTags = root.get("tags")
        if (rawTags != null && !rawTags.isJsonArray) return null
        val tags = rawTags?.asJsonArray?.map { parseTag(it) } ?: emptyList()
        if (tags.any { it == null }) return null
        return SquareTemplate(
            id = id,
            name = name,
            description = root.string("description").orEmpty(),
            coverColor = root.string("coverColor").orEmpty(),
            actionCount = root.int("actionCount")?.coerceAtLeast(0) ?: 0,
            totalSets = root.int("totalSets")?.coerceAtLeast(0) ?: 0,
            isOfficial = root.int("isOfficial")?.coerceAtLeast(0) ?: 0,
            sortWeight = root.int("sortWeight")?.coerceAtLeast(0) ?: 0,
            viewCount = root.int("viewCount")?.coerceAtLeast(0) ?: 0,
            collectCount = root.int("collectCount")?.coerceAtLeast(0) ?: 0,
            downloadCount = root.int("downloadCount")?.coerceAtLeast(0) ?: 0,
            createTime = root.string("createTime"),
            userName = root.string("userName")?.takeIf { it.isNotBlank() },
            tags = tags.filterNotNull()
        )
    }

    private fun parseTag(element: JsonElement): TemplateTag? {
        val root = element.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.get("id").positiveLong() ?: return null
        val name = root.string("name")?.takeIf { it.isNotBlank() } ?: return null
        return TemplateTag(id = id, name = name, color = root.string("color").orEmpty())
    }

    private fun parseDetail(data: JsonElement?): ApiResult<SquareTemplateDetail> {
        val summary = parseTemplate(data ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板详情为空"))
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板详情格式无效")
        val root = data.asJsonObject
        val rawTemplateData = root.string("templateData")
        val actions = parseActions(rawTemplateData)
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "模板动作清单格式无效")
        if (summary.actionCount > 0 && actions.isEmpty()) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "模板详情缺少动作清单")
        }
        val actionSetTotal = actions.sumOf { it.targetSets }
        return ApiResult.Success(
            SquareTemplateDetail(
                summary = summary,
                actions = actions,
                totalSets = if (summary.totalSets > 0) summary.totalSets else actionSetTotal,
                collected = root.boolean("collected") ?: false,
                templateData = rawTemplateData.orEmpty()
            )
        )
    }

    /**
     * Original shares contain action names in `actions`/`actionOrder` plus sets in
     * `actionSets`; some clients serialize action objects with a `sets` field instead.
     */
    private fun parseActions(raw: String?): List<TemplateActionPreview>? {
        val encoded = raw?.trim().orEmpty()
        if (encoded.isEmpty()) return emptyList()
        val parsed = runCatching { JsonParser.parseString(encoded) }.getOrNull() ?: return null
        val root = when {
            parsed.isJsonObject -> parsed.asJsonObject
            parsed.isJsonArray -> JsonObject().apply { add("actions", parsed.asJsonArray) }
            parsed.isJsonPrimitive && parsed.asJsonPrimitive.isString ->
                runCatching { JsonParser.parseString(parsed.asString).asJsonObject }.getOrNull() ?: return null
            else -> return null
        }
        val targetMap = root.get("actionSets")?.takeIf { it.isJsonObject }?.asJsonObject
            ?: root.get("targetSets")?.takeIf { it.isJsonObject }?.asJsonObject
        val primary = root.get("actions")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: root.get("actionList")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: root.get("actionOrder")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: root.get("actionWeights")?.takeIf { it.isJsonObject }?.asJsonObject?.keySet()
                ?.let { keys -> JsonArray().apply { keys.forEach(::add) } }
            ?: return emptyList()
        val result = mutableListOf<TemplateActionPreview>()
        val seen = mutableSetOf<String>()
        primary.forEach { element ->
            val action = parseAction(element, targetMap)
            if (action != null && seen.add(action.name)) result += action
        }
        return result
    }

    private fun parseAction(
        element: JsonElement,
        targetMap: JsonObject?
    ): TemplateActionPreview? {
        val objectValue = element.takeIf { it.isJsonObject }?.asJsonObject
        val nestedAction = objectValue?.get("action")?.takeIf { it.isJsonObject }?.asJsonObject
        val name = when {
            element.isJsonPrimitive && element.asJsonPrimitive.isString -> element.asString
            objectValue != null -> listOf("name", "actionName", "title").firstNotNullOfOrNull {
                objectValue.string(it)
            } ?: nestedAction?.string("name")
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val directSets = objectValue?.let {
            listOf("sets", "targetSets", "targetSet", "setCount").firstNotNullOfOrNull { key ->
                it.int(key)
            }
        }
        val mappedSets = targetMap?.get(name)?.let(::parseSetValue)
        return TemplateActionPreview(
            name = name,
            targetSets = (directSets ?: mappedSets ?: 0).coerceAtLeast(0)
        )
    }

    private fun parseSetValue(element: JsonElement): Int? = when {
        element.isJsonPrimitive && element.asJsonPrimitive.isNumber ->
            runCatching { element.asInt }.getOrNull()
        element.isJsonObject -> {
            val value = element.asJsonObject
            listOf("sets", "targetSets", "count").firstNotNullOfOrNull { value.int(it) }
        }
        else -> null
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.boolean(key: String): Boolean? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isBoolean }
            ?.let { runCatching { it.asBoolean }.getOrNull() }

    private fun JsonElement?.positiveLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun JsonElement?.nonNegativeLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it >= 0 }

    private fun failureFor(error: Throwable): ApiResult.Failure =
        com.fitnote.app.account.HttpFailureClassifier.classify(error)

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
