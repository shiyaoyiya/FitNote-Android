package com.fitnote.app.notifications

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
import java.net.UnknownHostException
import javax.net.ssl.SSLException

class HttpNotificationApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport()
) : NotificationApi {
    private data class Envelope(
        val code: Int?,
        val message: String?,
        val data: JsonElement?
    )

    override suspend fun list(
        serverUrl: String,
        accessToken: String,
        page: Int,
        size: Int,
        timeoutMillis: Int
    ): ApiResult<NotificationPage> {
        val safePage = page.coerceAtLeast(1)
        val safeSize = size.coerceIn(1, 50)
        val response = envelope(
            method = "GET",
            url = "${serverUrl.trimEnd('/')}/api/notification/list" +
                "?page=$safePage&size=$safeSize&includeAnnouncements=true",
            accessToken = accessToken,
            timeoutMillis = timeoutMillis
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> parsePage(response.value.data)
        }
    }

    override suspend fun unreadCounts(
        serverUrl: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<NotificationUnreadCounts> {
        val response = envelope(
            "GET",
            "${serverUrl.trimEnd('/')}/api/notification/unread-count",
            accessToken,
            timeoutMillis
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> {
                val data = response.value.data as? JsonObject
                    ?: return invalid("未读计数响应缺少 data")
                val total = data.nonNegativeNumber("unread")
                    ?: return invalid("未读计数缺少 unread")
                val announcements = data.nonNegativeNumber("announcementUnread") ?: 0L
                val notifications = data.nonNegativeNumber("notificationUnread")
                    ?: (total - announcements).coerceAtLeast(0L)
                ApiResult.Success(NotificationUnreadCounts(total, announcements, notifications))
            }
        }
    }

    override suspend fun markRead(
        serverUrl: String,
        accessToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        if (id <= 0L) return invalid("通知编号无效")
        return mutation(
            "${serverUrl.trimEnd('/')}/api/notification/$id/read",
            accessToken,
            timeoutMillis
        )
    }

    override suspend fun markAllRead(
        serverUrl: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = mutation(
        "${serverUrl.trimEnd('/')}/api/notification/read-all?includeAnnouncements=true",
        accessToken,
        timeoutMillis
    )

    private suspend fun mutation(
        url: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = when (
        val response = envelope("PUT", url, accessToken, timeoutMillis)
    ) {
        is ApiResult.Failure -> response
        is ApiResult.Success -> ApiResult.Success(Unit)
    }

    private suspend fun envelope(
        method: String,
        url: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<Envelope> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = method,
                    url = url,
                    bearerToken = accessToken,
                    timeoutMillis = timeoutMillis
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return ApiResult.Failure(
                ApiFailureKind.UNAUTHORIZED,
                "登录状态已失效，请重新登录账号",
                response.status
            )
        }
        val root = runCatching { JsonParser.parseString(response.body) as? JsonObject }.getOrNull()
        val message = root?.string("message")?.takeIf { it.isNotBlank() }
        if (response.status !in 200..299) {
            return ApiResult.Failure(
                ApiFailureKind.SERVER,
                message ?: "服务器返回 HTTP ${response.status}",
                response.status
            )
        }
        if (root == null) {
            return invalid("服务器响应不是有效的通知 JSON 契约", response.status)
        }
        val code = root.int("code")
        if (code == 401 || code == 403) {
            return ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, message ?: "登录状态已失效", code)
        }
        if (code != 200) {
            return ApiResult.Failure(
                ApiFailureKind.SERVER,
                message ?: "服务器拒绝了通知请求",
                code
            )
        }
        return ApiResult.Success(Envelope(code, message, root.get("data")))
    }

    private fun parsePage(data: JsonElement?): ApiResult<NotificationPage> {
        val root = data as? JsonObject ?: return invalid("通知列表响应缺少分页数据")
        val total = root.nonNegativeLong("total") ?: return invalid("通知列表缺少有效总数")
        val array = (root.get("records") as? JsonArray)
            ?: (root.get("list") as? JsonArray)
            ?: return invalid("通知列表缺少记录数组")
        val records = array.map { element ->
            parseItem(element as? JsonObject) ?: return invalid("通知列表包含无效记录")
        }
        if (total < records.size.toLong()) return invalid("通知列表总数小于当前页记录数")
        return ApiResult.Success(NotificationPage(total, records))
    }

    private fun parseItem(root: JsonObject?): NotificationItem? {
        if (root == null) return null
        val id = root.positiveLong("id") ?: return null
        val type = root.int("type")
        val read = root.int("isRead")?.takeIf { it == 0 || it == 1 } ?: return null
        val kind = NotificationKind.fromCode(type)
        val createTime = root.timeString("createTime")
        return NotificationItem(
            id = id,
            type = type,
            kind = kind,
            typeText = root.string("typeText")?.trim()?.takeIf { it.isNotEmpty() } ?: kind.defaultLabel,
            title = root.string("title")?.trim().orEmpty().ifBlank { "系统通知" },
            content = root.string("content").orEmpty(),
            relatedId = root.positiveLong("relatedId"),
            relatedLabel = root.string("relatedLabel")?.trim()?.takeIf { it.isNotEmpty() },
            isRead = read == 1,
            createTime = createTime
        )
    }

    private fun failureFor(error: Throwable): ApiResult.Failure {
        val causes = generateSequence(error) { it.cause }.toList()
        val kind = when {
            causes.any { it is SocketTimeoutException } -> ApiFailureKind.TIMEOUT
            causes.any { it is UnknownHostException || it is ConnectException || it is SSLException } ->
                ApiFailureKind.NETWORK
            causes.any { it is java.net.MalformedURLException || it is IllegalArgumentException } ->
                ApiFailureKind.INVALID_ADDRESS
            else -> ApiFailureKind.NETWORK
        }
        return ApiResult.Failure(
            kind,
            when (kind) {
                ApiFailureKind.TIMEOUT -> "连接服务器超时，请检查网络后重试"
                ApiFailureKind.INVALID_ADDRESS -> "服务器地址无效"
                else -> error.message?.takeIf { it.isNotBlank() } ?: "网络请求失败"
            }
        )
    }

    private fun invalid(message: String, status: Int? = null) =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, message, status)
}

private fun JsonObject.string(name: String): String? =
    get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString }.getOrNull() }

private fun JsonObject.int(name: String): Int? =
    get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asInt }.getOrNull() }

private fun JsonObject.long(name: String): Long? =
    get(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asLong }.getOrNull() }

private fun JsonObject.positiveLong(name: String): Long? = long(name)?.takeIf { it > 0L }

private fun JsonObject.nonNegativeLong(name: String): Long? = long(name)?.takeIf { it >= 0L }

private fun JsonObject.nonNegativeNumber(name: String): Long? =
    get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
        ?.let { runCatching { it.asLong }.getOrNull() }
        ?.takeIf { it >= 0L }

private fun JsonObject.timeString(name: String): String {
    val value = get(name) ?: return ""
    if (value.isJsonPrimitive) return runCatching { value.asString }.getOrDefault("")
    if (value is JsonArray) {
        val parts = value.mapNotNull { runCatching { it.asString }.getOrNull() }
        if (parts.size >= 3) return parts.take(6).joinToString("-")
    }
    return ""
}
