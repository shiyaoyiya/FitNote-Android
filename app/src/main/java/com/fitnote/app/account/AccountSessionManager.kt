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

    private fun saveSessionOrSignOut(session: AccountSession, clearProfile: Boolean = true) {
        try {
            sessionStore.write(session)
            if (clearProfile) profileCache.clear()
            state.update {
                it.copy(
                    session = SessionState.Authenticated(session),
                    profile = if (clearProfile) null else it.profile,
                    busy = false,
                    message = "账号已登录；本地数据不会自动上传或覆盖",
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
