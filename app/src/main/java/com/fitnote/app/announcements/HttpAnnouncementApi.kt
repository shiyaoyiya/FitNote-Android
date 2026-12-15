package com.fitnote.app.announcements

import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountHttpResponse
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.UrlConnectionAccountTransport
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class HttpAnnouncementApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport()
) : AnnouncementApi {
    override suspend fun list(
        serverUrl: String,
        page: Int,
        size: Int,
        category: AnnouncementCategory,
        timeoutMillis: Int
    ): ApiResult<AnnouncementPage> {
        val safePage = page.coerceAtLeast(1)
        val safeSize = size.coerceAtLeast(1)
        val query = buildString {
            append("page=").append(safePage)
            append("&size=").append(safeSize)
            category.wireType?.let { append("&type=").append(it) }
        }
        return when (val result = envelope("$serverUrl/api/announce/list?$query", timeoutMillis)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> parsePage(result.value.data, safePage)
        }
    }

    override suspend fun detail(
        serverUrl: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Announcement> {
        if (id <= 0) return failure(ApiFailureKind.INVALID_ADDRESS, "公告编号无效")
        return when (val result = envelope("$serverUrl/api/announce/$id", timeoutMillis)) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                val announcement = result.value.data?.let(::parseAnnouncement)
                if (announcement == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "公告详情响应格式无效")
                } else {
                    ApiResult.Success(announcement)
                }
            }
        }
    }

    private suspend fun envelope(url: String, timeoutMillis: Int): ApiResult<Envelope> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = "GET",
                    url = url,
                    timeoutMillis = timeoutMillis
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
        val envelope = parseEnvelope(response.body)
        if (response.status !in 200..299) {
            val reason = envelope?.message?.takeIf { it.isNotBlank() }
                ?: "服务器返回 HTTP ${response.status}"
            return failure(ApiFailureKind.SERVER, reason, response.status)
        }
        if (envelope?.code == null) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "服务器响应不是有效的公告契约", response.status)
        }
        if (envelope.code != 200) {
            val kind = when (envelope.code) {
                401, 403 -> ApiFailureKind.UNAUTHORIZED
                else -> ApiFailureKind.SERVER
            }
            val fallback = if (envelope.code == 404) "公告不存在或已下架" else "服务器拒绝了公告请求"
            return failure(kind, envelope.message?.takeIf { it.isNotBlank() } ?: fallback)
        }
        return ApiResult.Success(envelope)
    }

    private fun parsePage(data: JsonElement?, requestedPage: Int): ApiResult<AnnouncementPage> {
        val root = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "公告列表响应缺少分页数据")
        val total = root.get("total").nonNegativeLong()
            ?: return failure(ApiFailureKind.INVALID_RESPONSE, "公告列表响应缺少有效总数")
        val array = when {
            root.get("records")?.isJsonArray == true -> root.getAsJsonArray("records")
            root.get("list")?.isJsonArray == true -> root.getAsJsonArray("list")
            else -> return failure(ApiFailureKind.INVALID_RESPONSE, "公告列表响应缺少记录数组")
        }
        val records = array.map { element ->
            parseAnnouncement(element)
                ?: return failure(ApiFailureKind.INVALID_RESPONSE, "公告列表中包含无效记录")
        }
        return ApiResult.Success(
            AnnouncementPage(
                total = total,
                page = requestedPage,
                records = records
            )
        )
    }

    private fun parseAnnouncement(element: JsonElement?): Announcement? {
        val root = element?.takeIf { it.isJsonObject }?.asJsonObject ?: return null
        val id = root.get("id").positiveLong() ?: return null
        val title = root.string("title")?.takeIf { it.isNotBlank() } ?: return null
        val content = root.string("content").orEmpty()
        val type = root.int("type")
        val priority = root.int("priority")?.coerceAtLeast(0) ?: 0
        val viewCount = root.int("viewCount")?.coerceAtLeast(0) ?: 0
        val typeText = root.string("typeText")?.takeIf { it.isNotBlank() }
            ?: defaultTypeText(type)
        return Announcement(
            id = id,
            title = title,
            content = content,
            type = type,
            typeText = typeText,
            priority = priority,
            publishTime = root.string("publishTime"),
            publishAdminName = root.string("publishAdminName")?.takeIf { it.isNotBlank() },
            viewCount = viewCount,
            createTime = root.string("createTime")
        )
    }

    private fun parseEnvelope(body: String): Envelope? = runCatching {
        val root = JsonParser.parseString(body).asJsonObject
        Envelope(
            code = root.int("code"),
            message = root.string("message"),
            data = root.get("data")
        )
    }.getOrNull()

    private fun defaultTypeText(type: Int?): String = when (type) {
        1 -> "系统公告"
        2 -> "活动通知"
        3 -> "版本更新"
        else -> "其他"
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asInt }.getOrNull() }

    private fun JsonObject.positiveLong(key: String): Long? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun JsonElement?.nonNegativeLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it >= 0 }

    private fun JsonElement?.positiveLong(): Long? =
        this?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { runCatching { it.asLong }.getOrNull() }
            ?.takeIf { it > 0 }

    private fun failureFor(error: Throwable): ApiResult.Failure {
        val causes = generateSequence(error) { it.cause }.toList()
        return when {
            causes.any { it is SocketTimeoutException } ->
                failure(ApiFailureKind.TIMEOUT, "连接服务器超时，请检查网络或地址")
            causes.any { it is UnknownHostException } ->
                failure(ApiFailureKind.NETWORK, "无法解析服务器主机名")
            causes.any { it is SSLException } ->
                failure(ApiFailureKind.NETWORK, "安全连接失败，请检查 HTTPS 证书")
            causes.any { it is ConnectException } ->
                failure(ApiFailureKind.NETWORK, "无法连接服务器，请检查地址、端口和服务状态")
            causes.any { it is java.net.MalformedURLException || it is IllegalArgumentException } ->
                failure(ApiFailureKind.INVALID_ADDRESS, "服务器地址无效")
            else -> failure(
                ApiFailureKind.NETWORK,
                error.message?.takeIf { it.isNotBlank() } ?: "网络请求失败"
            )
        }
    }

    private fun failure(
        kind: ApiFailureKind,
        message: String,
        status: Int? = null
    ): ApiResult.Failure = ApiResult.Failure(kind, message, status)

    private data class Envelope(
        val code: Int?,
        val message: String?,
        val data: JsonElement?
    )
}
