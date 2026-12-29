package com.fitnote.app.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

internal object AccountTimeouts {
    const val CHECK = 5_000
    const val AUTH = 10_000
    const val REFRESH = 7_000
    const val LOGOUT = 3_000
    const val PROFILE = 10_000
}

/** 距过期不足这个时间就提前续期，避免请求发到半路才过期。 */
internal const val SESSION_REFRESH_SKEW_MILLIS = 60_000L

/**
 * Owns server selection, login state and encrypted-session lifecycle. The
 * repository serializes calls; this class never exposes credentials to UI state.
 */
internal class AccountSessionManager(
    private val api: AccountApi,
    private val settingsStore: AccountSettingsStore,
    private val sessionStore: SecureSessionStore,
    private val profileCache: AccountProfileCacheStore,
    private val profiles: AccountProfileService,
    private val state: MutableStateFlow<AccountUiState>,
    private val clock: () -> Long,
    private val latencyClock: () -> Long
) {
    suspend fun restoreSession() {
        val current = state.value
        val stored = sessionStore.read()
        if (stored == null) {
            state.value = current.copy(
                session = SessionState.SignedOut(),
                profile = null,
                busy = false,
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
            return
        }
        if (stored.serverUrl != current.serverUrl) {
            clearCredentialsAndProfile()
            state.value = current.copy(
                connection = ConnectionState.Idle,
                session = SessionState.SignedOut("服务器地址已更改，请重新登录"),
                profile = null,
                busy = false,
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
            return
        }
        if (clock() < stored.expiresAtMillis) {
            state.value = current.copy(
                session = SessionState.Authenticated(stored),
                profile = profiles.readCachedProfile(stored),
                busy = false
            )
            return
        }
        when (val refreshed = api.refresh(stored.serverUrl, stored.refreshToken, AccountTimeouts.REFRESH)) {
            is ApiResult.Success -> {
                val renewed = stored.copy(
                    accessToken = refreshed.value.first,
                    refreshToken = refreshed.value.first,
                    expiresAtMillis = refreshed.value.second
                )
                saveSessionOrSignOut(renewed, clearProfile = false)
                if (state.value.session is SessionState.Authenticated) {
                    state.update { it.copy(profile = profiles.readCachedProfile(renewed)) }
                }
            }
            is ApiResult.Failure -> {
                if (refreshed.kind == ApiFailureKind.UNAUTHORIZED) {
                    clearCredentialsAndProfile()
                    state.value = current.copy(
                        session = SessionState.SignedOut("会话已失效，请重新登录"),
                        profile = null,
                        busy = false,
                        passwordRecoveryHint = null,
                        lastSecurityCompletion = null
                    )
                } else {
                    // Keep the encrypted credential for a later retry, but do not expose a realtime session.
                    state.value = current.copy(
                        session = SessionState.SignedOut("会话待重新验证：${refreshed.message}"),
                        profile = profiles.readCachedProfile(stored),
                        busy = false
                    )
                }
            }
        }
    }

    /**
     * 回到前台 / 定时检查时调用：
     *  - 已登录且令牌快过期：提前续期，网络临时失败也保留当前会话（下次再试），不把用户登出；
     *  - 冷启动时因断网/超时停在“待重新验证”且密文凭据仍在：自动再验证一次。
     * 续期只走服务端 7 天宽限期内的 /api/auth/refresh，不需要重新输入密码。
     */
    suspend fun ensureSessionFresh() {
        val current = state.value
        val session = (current.session as? SessionState.Authenticated)?.session
        if (session != null) {
            if (clock() < session.expiresAtMillis - SESSION_REFRESH_SKEW_MILLIS) return
            renewActiveSession(session, "会话已失效，请重新登录")
            return
        }
        if (current.session is SessionState.SignedOut && sessionStore.read() != null) {
            restoreSession()
        }
    }

    /**
     * 业务请求（云备份/通知/自动备份等）拿到 401 时不再直接清凭据：
     * 先用当前令牌刷新续期，成功则更新会话（调用方随状态变化重新绑定并重试）；
     * 只有刷新本身被服务端判定失效（401/403）才真正退出登录，网络失败则保持登录态。
     */
    suspend fun revalidateSession(expected: AccountSession, reason: String): Boolean {
        val current = (state.value.session as? SessionState.Authenticated)?.session ?: return false
        if (current != expected) return true
        return renewActiveSession(current, reason)
    }

    private suspend fun renewActiveSession(session: AccountSession, failureReason: String): Boolean {
        return when (val refreshed = api.refresh(session.serverUrl, session.refreshToken, AccountTimeouts.REFRESH)) {
            is ApiResult.Success -> {
                val renewed = session.copy(
                    accessToken = refreshed.value.first,
                    refreshToken = refreshed.value.first,
                    expiresAtMillis = refreshed.value.second
                )
                saveSessionOrSignOut(renewed, clearProfile = false, successMessage = null)
                if (state.value.session is SessionState.Authenticated) {
                    state.update { it.copy(profile = profiles.readCachedProfile(renewed)) }
                    true
                } else {
                    false
                }
            }
            is ApiResult.Failure -> {
                if (refreshed.kind == ApiFailureKind.UNAUTHORIZED) {
                    clearCredentialsAndProfile()
                    state.update {
                        it.copy(
                            session = SessionState.SignedOut(failureReason),
                            profile = null,
                            busy = false,
                            message = failureReason,
                            passwordRecoveryHint = null,
                            lastSecurityCompletion = null
                        )
                    }
                }
                // 网络/超时/服务器临时错误：保持当前登录态与密文凭据，下一次前台或请求再试。
                false
            }
        }
    }

    suspend fun saveServer(raw: String): Boolean {
        val normalized = AccountUrl.normalize(raw).getOrElse { error ->
            val reason = error.message?.takeIf { it.isNotBlank() } ?: "格式无效"
            state.update { it.copy(message = "服务器地址无效：$reason", busy = false) }
            return false
        }
        val previous = state.value.serverUrl
        if (normalized == previous) {
            state.update { it.copy(serverUrl = normalized, message = "服务器地址未变化") }
            return true
        }
        settingsStore.writeServerUrl(normalized)
        clearCredentialsAndProfile()
        state.update {
            it.copy(
                serverUrl = normalized,
                connection = ConnectionState.Idle,
                session = SessionState.SignedOut("服务器地址已切换，请重新登录；本地数据库未改变"),
                profile = null,
                busy = false,
                message = "服务器地址已保存",
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
        }
        return true
    }

    suspend fun checkConnection(timeoutMillis: Int) {
        val server = state.value.serverUrl
        state.update { it.copy(connection = ConnectionState.Checking, busy = true, message = null) }
        val started = latencyClock()
        when (val result = api.check(server, timeoutMillis.coerceIn(1_000, 15_000))) {
            is ApiResult.Success -> {
                val elapsed = ((latencyClock() - started) / 1_000_000L).coerceAtLeast(0)
                state.update {
                    it.copy(
                        connection = ConnectionState.Online(elapsed),
                        busy = false,
                        message = "服务器连接正常"
                    )
                }
            }
            is ApiResult.Failure -> state.update {
                it.copy(
                    connection = ConnectionState.Offline(result.message),
                    busy = false,
                    message = "连接检测失败：${result.message}"
                )
            }
        }
    }

    suspend fun register(username: String, password: String, confirmPassword: String, email: String) {
        val input = validateCredentials(username, password)
        if (input != null) {
            state.update { it.copy(message = input, busy = false) }
            return
        }
        AccountSecurityValidation.emailError(email, "邮箱")?.let { error ->
            state.update { it.copy(message = error, busy = false) }
            return
        }
        if (password != confirmPassword) {
            state.update { it.copy(message = "两次输入的密码不一致", busy = false) }
            return
        }
        authenticate {
            api.register(
                state.value.serverUrl,
                username.trim(),
                password,
                confirmPassword,
                email.trim(),
                AccountTimeouts.AUTH
            )
        }
    }

    suspend fun login(username: String, password: String) {
        val input = validateCredentials(username, password)
        if (input != null) {
            state.update { it.copy(message = input, busy = false) }
            return
        }
        authenticate {
            api.login(state.value.serverUrl, username.trim(), password, AccountTimeouts.AUTH)
        }
    }

    suspend fun logout() {
        val session = (state.value.session as? SessionState.Authenticated)?.session
        clearCredentialsAndProfile()
        state.update {
            it.copy(
                session = SessionState.SignedOut("已退出账号；本地训练与备份保持不变"),
                profile = null,
                busy = false,
                message = "已清除本机实时会话",
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
        }
        if (session != null) {
            // Logout is stateless. A failed notification never resurrects or retains local tokens.
            api.logout(session.serverUrl, session.accessToken, AccountTimeouts.LOGOUT)
        }
    }

    suspend fun invalidateSessionIfCurrent(expected: AccountSession, reason: String): Boolean {
        val current = (state.value.session as? SessionState.Authenticated)?.session
        if (current == null || current != expected) return false
        sessionStore.clear()
        state.update {
            it.copy(
                session = SessionState.SignedOut(reason),
                busy = false,
                message = reason,
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
        }
        return true
    }

    private suspend fun authenticate(call: suspend () -> ApiResult<AccountSession>) {
        state.update { it.copy(busy = true, message = "正在连接账号服务器…") }
        when (val result = call()) {
            is ApiResult.Success -> saveSessionOrSignOut(result.value)
            is ApiResult.Failure -> state.update {
                it.copy(
                    session = SessionState.SignedOut(result.message),
                    busy = false,
                    message = result.message
                )
            }
        }
    }

    private fun saveSessionOrSignOut(
        session: AccountSession,
        clearProfile: Boolean = true,
        successMessage: String? = "账号已登录；本地数据不会自动上传或覆盖"
    ) {
        try {
            sessionStore.write(session)
            if (clearProfile) profileCache.clear()
            state.update {
                it.copy(
                    session = SessionState.Authenticated(session),
                    profile = if (clearProfile) null else it.profile,
                    busy = false,
                    message = successMessage,
                    passwordRecoveryHint = null,
                    lastSecurityCompletion = null
                )
            }
        } catch (_: Exception) {
            clearCredentialsAndProfile()
            state.update {
                it.copy(
                    session = SessionState.SignedOut("无法安全保存登录状态，会话未建立"),
                    profile = null,
                    busy = false,
                    message = "无法安全保存登录状态，会话未建立",
                    passwordRecoveryHint = null,
                    lastSecurityCompletion = null
                )
            }
        }
    }

    private fun clearCredentialsAndProfile() {
        sessionStore.clear()
        profileCache.clear()
    }

    private fun validateCredentials(username: String, password: String): String? = when {
        username.trim().length !in 3..30 -> "用户名需为 3-30 个字符"
        password.length !in 6..30 -> "密码需为 6-30 个字符"
        else -> null
    }
}
