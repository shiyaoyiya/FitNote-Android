package com.fitnote.app.account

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

class HttpAccountApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport(),
    private val gson: Gson = Gson(),
    private val now: () -> Long = System::currentTimeMillis
) : AccountApi {
    private data class Envelope(
        val code: Int? = null,
        val message: String? = null,
        val data: JsonElement? = null
    )

    private data class LoginData(
        val token: String? = null,
        val expiresIn: Long? = null,
        val user: JsonObject? = null
    )

    private data class RefreshData(
        val token: String? = null,
        val expiresIn: Long? = null
    )

    override suspend fun check(serverUrl: String, timeoutMillis: Int): ApiResult<Unit> =
        when (val response = envelope("GET", "$serverUrl/api/announce/list?page=1&size=1", timeoutMillis)) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> if (response.value.code == 200) {
                ApiResult.Success(Unit)
            } else {
                ApiResult.Failure(
                    ApiFailureKind.SERVER,
                    response.value.message?.takeIf { it.isNotBlank() } ?: "服务器返回了异常响应"
                )
            }
        }

    override suspend fun register(
        serverUrl: String,
        username: String,
        password: String,
        confirmPassword: String,
        timeoutMillis: Int
    ): ApiResult<AccountSession> {
        val result = auth(
            path = "/api/auth/user/register",
            payload = mapOf(
                "username" to username,
                "password" to password,
                "confirmPassword" to confirmPassword
            ),
            serverUrl = serverUrl,
            timeoutMillis = timeoutMillis
        )
        if (result is ApiResult.Success || result is ApiResult.Failure && result.kind != ApiFailureKind.INVALID_RESPONSE) {
            return result
        }
        // Some compatible deployments return a successful registration without issuing the first token.
        return login(serverUrl, username, password, timeoutMillis)
    }

    override suspend fun login(
        serverUrl: String,
        username: String,
        password: String,
        timeoutMillis: Int
    ): ApiResult<AccountSession> = auth(
        path = "/api/auth/user/login",
        payload = mapOf("username" to username, "password" to password),
        serverUrl = serverUrl,
        timeoutMillis = timeoutMillis
    )

    override suspend fun refresh(
        serverUrl: String,
        refreshToken: String,
        timeoutMillis: Int
    ): ApiResult<Pair<String, Long>> {
        val response = envelope(
            method = "POST",
            url = "$serverUrl/api/auth/refresh",
            timeoutMillis = timeoutMillis,
            body = "{}",
            bearerToken = refreshToken
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> {
                val envelope = response.value
                if (envelope.code != 200) return envelopeFailure(envelope)
                val data = runCatching {
                    gson.fromJson(envelope.data, RefreshData::class.java)
                }.getOrNull()
                val token = data?.token?.takeIf { it.isNotBlank() }
                val expiresIn = data?.expiresIn?.takeIf { it > 0 }
                if (token == null || expiresIn == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "刷新响应缺少令牌或有效期")
                } else {
                    ApiResult.Success(token to checkedExpiry(expiresIn))
                }
            }
        }
    }

    override suspend fun logout(
        serverUrl: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        val response = envelope(
            "POST",
            "$serverUrl/api/auth/logout",
            timeoutMillis,
            body = "{}",
            bearerToken = accessToken
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> if (response.value.code == 200) {
                ApiResult.Success(Unit)
            } else {
                envelopeFailure(response.value)
            }
        }
    }

    private suspend fun auth(
        path: String,
        payload: Any,
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<AccountSession> {
        val response = envelope(
            "POST",
            "$serverUrl$path",
            timeoutMillis,
            body = gson.toJson(payload)
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> {
                val envelope = response.value
                if (envelope.code != 200) return envelopeFailure(envelope)
                val data = runCatching { gson.fromJson(envelope.data, LoginData::class.java) }.getOrNull()
                val token = data?.token?.takeIf { it.isNotBlank() }
                val expiresIn = data?.expiresIn?.takeIf { it > 0 }
                if (token == null || expiresIn == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "账号响应缺少令牌或有效期")
                } else {
                    val user = data.user
                    ApiResult.Success(
                        AccountSession(
                            serverUrl = serverUrl,
                            accessToken = token,
                            refreshToken = token,
                            expiresAtMillis = checkedExpiry(expiresIn),
                            user = AccountUser(
                                id = user?.get("id")?.stringValue(),
                                username = user?.get("username")?.stringValue()
                                    ?: user?.get("nickname")?.stringValue().orEmpty(),
                                emailMasked = user?.get("emailMasked")?.stringValue().orEmpty(),
                                emailBound = user?.get("emailBound")?.let {
                                    runCatching { it.asBoolean }.getOrDefault(false)
                                } ?: false,
                                avatarUrl = user?.get("avatarUrl")?.stringValue().orEmpty()
                            )
                        )
                    )
                }
            }
        }
    }

    private suspend fun envelope(
        method: String,
        url: String,
        timeoutMillis: Int,
        body: String? = null,
        bearerToken: String? = null
    ): ApiResult<Envelope> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = method,
                    url = url,
                    body = body,
                    bearerToken = bearerToken,
                    timeoutMillis = timeoutMillis
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或已过期", response.status)
        }
        val envelope = try {
            gson.fromJson(JsonParser.parseString(response.body), Envelope::class.java)
        } catch (_: JsonParseException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        if (response.status !in 200..299) {
            val reason = envelope?.message?.takeIf { it.isNotBlank() }
                ?: "服务器返回 HTTP ${response.status}"
            return failure(ApiFailureKind.SERVER, reason, response.status)
        }
        if (envelope == null) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "服务器响应不是有效的 JSON 契约", response.status)
        }
        return ApiResult.Success(envelope)
    }

    private fun envelopeFailure(envelope: Envelope): ApiResult.Failure {
        val kind = if (envelope.code == 401 || envelope.code == 403) {
            ApiFailureKind.UNAUTHORIZED
        } else {
            ApiFailureKind.SERVER
        }
        return ApiResult.Failure(
            kind,
            envelope.message?.takeIf { it.isNotBlank() } ?: "服务器拒绝了请求"
        )
    }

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
            else ->
                failure(ApiFailureKind.NETWORK, error.message?.takeIf { it.isNotBlank() } ?: "网络请求失败")
        }
    }

    private fun checkedExpiry(expiresInSeconds: Long): Long {
        val addition = runCatching { Math.multiplyExact(expiresInSeconds, 1_000L) }.getOrNull()
        val expiry = addition?.let { runCatching { Math.addExact(now(), it) }.getOrNull() }
        return expiry ?: Long.MAX_VALUE
    }

    private fun JsonElement.stringValue(): String? = when {
        isJsonPrimitive -> asString
        else -> null
    }

    private fun failure(kind: ApiFailureKind, message: String, status: Int? = null) =
        ApiResult.Failure(kind, message, status)
}
