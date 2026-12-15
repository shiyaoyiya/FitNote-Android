package com.fitnote.app.feedback

import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.UrlConnectionAccountTransport
import com.google.gson.Gson
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

interface FeedbackApi {
    suspend fun submit(
        serverUrl: String,
        accessToken: String,
        draft: FeedbackDraft,
        timeoutMillis: Int = 10_000
    ): ApiResult<Long>

    suspend fun mine(
        serverUrl: String,
        accessToken: String,
        page: Int,
        size: Int,
        timeoutMillis: Int = 10_000
    ): ApiResult<FeedbackPage>
}

class HttpFeedbackApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport(),
    private val gson: Gson = Gson()
) : FeedbackApi {
    private data class Envelope(
        val code: Int? = null,
        val message: String? = null,
        val data: JsonElement? = null
    )

    override suspend fun submit(
        serverUrl: String,
        accessToken: String,
        draft: FeedbackDraft,
        timeoutMillis: Int
    ): ApiResult<Long> {
        val body = gson.toJson(
            mapOf(
                "category" to draft.category,
                "title" to draft.title,
                "content" to draft.content
            )
        )
        return when (
            val result = envelope(
                AccountHttpRequest(
                    method = "POST",
                    url = "${serverUrl.trimEnd('/')}/api/feedback/submit",
                    body = body,
                    bearerToken = accessToken,
                    timeoutMillis = timeoutMillis
                )
            )
        ) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                if (result.value.code != 200) return envelopeFailure(result.value)
                val id = primitiveLong(result.value.data)
                if (id == null || id <= 0L) {
                    ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "服务器未返回有效反馈编号")
                } else {
                    ApiResult.Success(id)
                }
            }
        }
    }

    override suspend fun mine(
        serverUrl: String,
        accessToken: String,
        page: Int,
        size: Int,
        timeoutMillis: Int
    ): ApiResult<FeedbackPage> {
        val result = envelope(
            AccountHttpRequest(
                method = "GET",
                url = "${serverUrl.trimEnd('/')}/api/feedback/mine?page=$page&size=$size",
                bearerToken = accessToken,
                timeoutMillis = timeoutMillis
            )
        )
        return when (result) {
            is ApiResult.Failure -> result
            is ApiResult.Success -> {
                if (result.value.code != 200) return envelopeFailure(result.value)
                parsePage(result.value.data)
            }
        }
    }

    private fun parsePage(data: JsonElement?): ApiResult<FeedbackPage> {
        val obj = data?.takeIf { it.isJsonObject }?.asJsonObject
            ?: return invalid("反馈列表响应缺少 data")
        val total = primitiveLong(obj.get("total"))?.takeIf { it >= 0L }
            ?: return invalid("反馈列表缺少有效总数")
        val records = obj.get("records")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: obj.get("list")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return invalid("反馈列表缺少 records 或 list")
        val items = records.mapNotNull { element ->
            parseItem(element as? JsonObject)
        }
        if (items.size != records.size()) return invalid("反馈记录字段格式无效")
        return ApiResult.Success(FeedbackPage(items, total))
    }

    private fun parseItem(obj: JsonObject?): FeedbackItem? {
        if (obj == null) return null
        val id = primitiveLong(obj.get("id"))?.takeIf { it > 0L } ?: return null
        val categoryCode = primitiveInt(obj.get("category")) ?: 0
        val statusCode = primitiveInt(obj.get("status")) ?: 0
        return FeedbackItem(
            id = id,
            categoryCode = categoryCode,
            categoryText = string(obj.get("categoryText"))
                .ifBlank { categoryLabel(categoryCode) },
            title = string(obj.get("title")),
            content = string(obj.get("content")),
            screenshotUrls = string(obj.get("screenshotUrls")),
            statusCode = statusCode,
            statusText = string(obj.get("statusText")).ifBlank { statusLabel(statusCode) },
            handlerAdminName = string(obj.get("handlerAdminName")),
            handleReply = string(obj.get("handleReply")),
            handleTime = string(obj.get("handleTime")),
            createTime = string(obj.get("createTime"))
        )
    }

    private suspend fun envelope(request: AccountHttpRequest): ApiResult<Envelope> {
        val response = try {
            transport.execute(request)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            return failureFor(error)
        }
        val parsed = runCatching {
            gson.fromJson(JsonParser.parseString(response.body), Envelope::class.java)
        }.getOrNull()
        if (response.status == 401 || response.status == 403) {
            return ApiResult.Failure(
                ApiFailureKind.UNAUTHORIZED,
                parsed?.message?.takeIf { it.isNotBlank() } ?: "登录状态无效或已过期",
                response.status
            )
        }
        if (response.status !in 200..299) {
            return ApiResult.Failure(
                ApiFailureKind.SERVER,
                parsed?.message?.takeIf { it.isNotBlank() } ?: "服务器返回 HTTP ${response.status}",
                response.status
            )
        }
        if (parsed == null || parsed.code == null) return invalid("服务器响应不是有效的反馈契约")
        return ApiResult.Success(parsed)
    }

    private fun envelopeFailure(envelope: Envelope): ApiResult.Failure {
        val code = envelope.code
        val kind = if (code == 401 || code == 403) {
            ApiFailureKind.UNAUTHORIZED
        } else {
            ApiFailureKind.SERVER
        }
        return ApiResult.Failure(
            kind,
            envelope.message?.takeIf { it.isNotBlank() } ?: "服务器拒绝了请求",
            code?.takeIf { it in 400..599 }
        )
    }

    private fun failureFor(error: Throwable): ApiResult.Failure {
        val causes = generateSequence(error) { it.cause }.toList()
        return when {
            causes.any { it is SocketTimeoutException } ->
                ApiResult.Failure(ApiFailureKind.TIMEOUT, "请求服务器超时，请检查网络后重试")
            causes.any { it is UnknownHostException || it is SSLException || it is ConnectException } ->
                ApiResult.Failure(ApiFailureKind.NETWORK, "网络不可用，无法连接服务器")
            causes.any { it is java.net.MalformedURLException || it is IllegalArgumentException } ->
                ApiResult.Failure(ApiFailureKind.INVALID_ADDRESS, "服务器地址无效")
            else -> ApiResult.Failure(
                ApiFailureKind.NETWORK,
                error.message?.takeIf { it.isNotBlank() } ?: "网络请求失败"
            )
        }
    }

    private fun primitiveLong(element: JsonElement?): Long? = runCatching {
        if (element == null || element.isJsonNull || !element.isJsonPrimitive) null
        else element.asJsonPrimitive.asString.toLong()
    }.getOrNull()

    private fun primitiveInt(element: JsonElement?): Int? = runCatching {
        if (element == null || element.isJsonNull || !element.isJsonPrimitive) null
        else element.asJsonPrimitive.asString.toInt()
    }.getOrNull()

    private fun string(element: JsonElement?): String = runCatching {
        if (element == null || element.isJsonNull || !element.isJsonPrimitive) ""
        else element.asString
    }.getOrDefault("")

    private fun invalid(message: String): ApiResult.Failure =
        ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, message)
}
