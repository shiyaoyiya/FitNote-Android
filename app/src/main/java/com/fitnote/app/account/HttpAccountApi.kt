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
import java.nio.charset.StandardCharsets
import java.util.UUID
import javax.net.ssl.SSLException

class HttpAccountApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport(),
    private val gson: Gson = Gson(),
    private val now: () -> Long = System::currentTimeMillis
) : AccountApi, AccountProfileApi, AccountSecurityApi {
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

    private data class ProfileData(
        val id: JsonElement? = null,
        val username: String? = null,
        val nickname: String? = null,
        val avatarUrl: String? = null,
        val emailMasked: String? = null,
        val emailBound: Boolean? = null,
        val registerTime: String? = null
    )

    private data class PasswordRecoveryHintData(
        val username: String? = null,
        val maskedEmail: String? = null,
        val emailBound: Boolean? = null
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
                                nickname = user?.get("nickname")?.stringValue().orEmpty(),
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

    override suspend fun getProfile(
        serverUrl: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile> = profileRequest(
        method = "GET",
        url = "$serverUrl/api/user/profile",
        accessToken = accessToken,
        timeoutMillis = timeoutMillis,
        serverUrl = serverUrl,
        requireConfirmedNickname = false
    )

    override suspend fun updateNickname(
        serverUrl: String,
        accessToken: String,
        nickname: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile> = profileRequest(
        method = "PUT",
        url = "$serverUrl/api/user/profile",
        accessToken = accessToken,
        timeoutMillis = timeoutMillis,
        serverUrl = serverUrl,
        body = gson.toJson(mapOf("nickname" to nickname)),
        requireConfirmedNickname = true
    )

    override suspend fun bindEmail(
        serverUrl: String,
        accessToken: String,
        email: String,
        oldEmail: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile> {
        val payload = mutableMapOf<String, String>("email" to email.trim())
        oldEmail.trim().takeIf { it.isNotEmpty() }?.let { payload["oldEmail"] = it }
        return profileRequest(
            method = "POST",
            url = "$serverUrl/api/user/email",
            accessToken = accessToken,
            timeoutMillis = timeoutMillis,
            serverUrl = serverUrl,
            body = gson.toJson(payload),
            requireConfirmedNickname = false
        )
    }

    override suspend fun changeUsername(
        serverUrl: String,
        accessToken: String,
        newUsername: String,
        email: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile> = profileRequest(
        method = "PUT",
        url = "$serverUrl/api/user/username",
        accessToken = accessToken,
        timeoutMillis = timeoutMillis,
        serverUrl = serverUrl,
        body = gson.toJson(
            mapOf(
                "newUsername" to newUsername.trim(),
                "email" to email.trim()
            )
        ),
        requireConfirmedNickname = false
    )

    override suspend fun changePassword(
        serverUrl: String,
        accessToken: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = emptyMutation(
        method = "PUT",
        url = "$serverUrl/api/user/password",
        timeoutMillis = timeoutMillis,
        payload = mapOf(
            "email" to email.trim(),
            "newPassword" to newPassword,
            "confirmPassword" to confirmPassword
        ),
        bearerToken = accessToken
    )

    override suspend fun precheckPasswordRecovery(
        serverUrl: String,
        username: String,
        timeoutMillis: Int
    ): ApiResult<PasswordRecoveryHint> {
        val response = envelope(
            method = "POST",
            url = "$serverUrl/api/auth/user/forgot-password/precheck",
            timeoutMillis = timeoutMillis,
            body = gson.toJson(mapOf("username" to username.trim()))
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> {
                val value = response.value
                if (value.code != 200) return envelopeFailure(value)
                val data = runCatching {
                    gson.fromJson(value.data, PasswordRecoveryHintData::class.java)
                }.getOrNull()
                val confirmedUsername = data?.username?.trim().orEmpty()
                val emailBound = data?.emailBound
                val maskedEmail = data?.maskedEmail?.trim().orEmpty()
                if (confirmedUsername.isBlank() || emailBound == null ||
                    (emailBound && maskedEmail.isBlank())
                ) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "找回密码响应缺少账号或绑定邮箱信息")
                } else {
                    ApiResult.Success(
                        PasswordRecoveryHint(
                            username = confirmedUsername,
                            maskedEmail = maskedEmail,
                            emailBound = emailBound
                        )
                    )
                }
            }
        }
    }

    override suspend fun resetPassword(
        serverUrl: String,
        username: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int
    ): ApiResult<Unit> = emptyMutation(
        method = "POST",
        url = "$serverUrl/api/auth/user/reset-password",
        timeoutMillis = timeoutMillis,
        payload = mapOf(
            "username" to username.trim(),
            "email" to email.trim(),
            "newPassword" to newPassword,
            "confirmPassword" to confirmPassword
        )
    )

    override suspend fun uploadAvatar(
        serverUrl: String,
        accessToken: String,
        upload: AvatarUpload,
        timeoutMillis: Int
    ): ApiResult<String> {
        val boundary = "FitNoteAndroid${UUID.randomUUID().toString().replace("-", "")}"
        val safeName = upload.filename.substringAfterLast('/').substringAfterLast('\\')
            .replace("\"", "_")
        val head = "--$boundary\r\n" +
            "Content-Disposition: form-data; name=\"file\"; filename=\"$safeName\"\r\n" +
            "Content-Type: ${upload.contentType}\r\n\r\n"
        val tail = "\r\n--$boundary--\r\n"
        val headBytes = head.toByteArray(StandardCharsets.UTF_8)
        val tailBytes = tail.toByteArray(StandardCharsets.UTF_8)
        val body = ByteArray(headBytes.size + upload.bytes.size + tailBytes.size)
        headBytes.copyInto(body)
        upload.bytes.copyInto(body, headBytes.size)
        tailBytes.copyInto(body, headBytes.size + upload.bytes.size)
        val response = binary(
            AccountBinaryRequest(
                method = "POST",
                url = "$serverUrl/api/user/avatar",
                body = body,
                contentType = "multipart/form-data; boundary=$boundary",
                bearerToken = accessToken,
                timeoutMillis = timeoutMillis
            )
        )
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> {
                val envelope = parseEnvelope(response.value.body) ?: return failure(
                    ApiFailureKind.INVALID_RESPONSE,
                    "头像上传响应不是有效的 JSON 契约",
                    response.value.status
                )
                if (envelope.code != 200) return envelopeFailure(envelope)
                val avatarUrl = envelope.data?.takeIf { it.isJsonPrimitive }?.asString
                    ?.takeIf { it.startsWith("/avatars/") }
                if (avatarUrl == null) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "头像上传响应缺少有效地址")
                } else {
                    ApiResult.Success(avatarUrl)
                }
            }
        }
    }

    override suspend fun downloadAvatar(
        serverUrl: String,
        avatarUrl: String,
        timeoutMillis: Int
    ): ApiResult<ByteArray> {
        val target = when {
            avatarUrl.startsWith("/avatars/") && !avatarUrl.startsWith("//") -> "$serverUrl$avatarUrl"
            avatarUrl.startsWith("$serverUrl/avatars/") -> avatarUrl
            else -> return failure(ApiFailureKind.INVALID_ADDRESS, "头像地址不属于当前服务器")
        }
        val response = binary(
            AccountBinaryRequest(
                method = "GET",
                url = target,
                timeoutMillis = timeoutMillis
            )
        )
        if (response is ApiResult.Failure) return response
        val value = (response as ApiResult.Success).value
        if (value.status !in 200..299) {
            val envelope = parseEnvelope(value.body)
            return ApiResult.Failure(
                ApiFailureKind.SERVER,
                envelope?.message?.takeIf { it.isNotBlank() } ?: "头像下载失败（HTTP ${value.status}）",
                value.status
            )
        }
        if (value.contentType?.lowercase()?.startsWith("image/") != true) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "头像响应不是图片", value.status)
        }
        if (value.body.isEmpty() || value.body.size > AccountProfileValidation.MAX_AVATAR_BYTES) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "头像大小超出允许范围", value.status)
        }
        if (!AccountProfileValidation.looksLikeSupportedImage(value.body)) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "头像文件内容与图片格式不符", value.status)
        }
        return ApiResult.Success(value.body)
    }

    private suspend fun profileRequest(
        method: String,
        url: String,
        accessToken: String,
        timeoutMillis: Int,
        serverUrl: String,
        body: String? = null,
        requireConfirmedNickname: Boolean
    ): ApiResult<AccountProfile> {
        val response = envelope(method, url, timeoutMillis, body, accessToken)
        return when (response) {
            is ApiResult.Failure -> response
            is ApiResult.Success -> {
                val envelope = response.value
                if (envelope.code != 200) return envelopeFailure(envelope)
                val data = runCatching { gson.fromJson(envelope.data, ProfileData::class.java) }.getOrNull()
                val id = data?.id?.stringValue()?.takeIf { it.isNotBlank() }
                val username = data?.username?.trim().orEmpty()
                if (id == null || username.isBlank()) {
                    return failure(ApiFailureKind.INVALID_RESPONSE, "个人资料响应缺少账号身份")
                }
                val explicitNickname = data.nickname?.trim().orEmpty()
                if (requireConfirmedNickname && explicitNickname.isBlank()) {
                    return ApiResult.Failure(
                        ApiFailureKind.INVALID_RESPONSE,
                        "服务器未确认昵称变更；当前后端可能尚未支持昵称"
                    )
                }
                ApiResult.Success(
                    AccountProfile(
                        serverUrl = serverUrl,
                        userId = id,
                        username = username,
                        nickname = explicitNickname,
                        avatarUrl = data.avatarUrl?.trim().orEmpty(),
                        emailMasked = data.emailMasked?.trim().orEmpty(),
                        emailBound = data.emailBound == true,
                        registerTime = data.registerTime?.trim().orEmpty(),
                        refreshedAtMillis = now()
                    )
                )
            }
        }
    }

    private suspend fun emptyMutation(
        method: String,
        url: String,
        timeoutMillis: Int,
        payload: Any,
        bearerToken: String? = null
    ): ApiResult<Unit> {
        val response = envelope(
            method = method,
            url = url,
            timeoutMillis = timeoutMillis,
            body = gson.toJson(payload),
            bearerToken = bearerToken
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

    private suspend fun binary(request: AccountBinaryRequest): ApiResult<AccountBinaryResponse> {
        val response = try {
            transport.executeBinary(request)
        } catch (error: Throwable) {
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或已过期", response.status)
        }
        return ApiResult.Success(response)
    }

    private fun parseEnvelope(body: ByteArray): Envelope? = try {
        gson.fromJson(JsonParser.parseString(body.toString(StandardCharsets.UTF_8)), Envelope::class.java)
    } catch (_: Exception) {
        null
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
