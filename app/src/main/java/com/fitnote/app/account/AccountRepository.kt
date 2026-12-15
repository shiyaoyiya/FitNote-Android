package com.fitnote.app.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

class AccountRepository(
    private val api: AccountApi,
    private val settingsStore: AccountSettingsStore,
    private val sessionStore: SecureSessionStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val latencyClock: () -> Long = System::nanoTime
) {
    private val mutex = Mutex()
    private val initialUrl = settingsStore.readServerUrl().let { raw ->
        AccountUrl.normalize(raw).getOrDefault(AccountUrl.DEFAULT_SERVER)
    }
    private val _state = MutableStateFlow(
        AccountUiState(
            serverUrl = initialUrl,
            session = SessionState.Restoring
        )
    )
    val state: StateFlow<AccountUiState> = _state.asStateFlow()

    suspend fun restoreSession() = mutex.withLock {
        val current = _state.value
        val stored = sessionStore.read()
        if (stored == null) {
            _state.value = current.copy(session = SessionState.SignedOut(), busy = false)
            return@withLock
        }
        if (stored.serverUrl != current.serverUrl) {
            sessionStore.clear()
            _state.value = current.copy(
                connection = ConnectionState.Idle,
                session = SessionState.SignedOut("服务器地址已更改，请重新登录"),
                busy = false
            )
            return@withLock
        }
        if (clock() < stored.expiresAtMillis) {
            _state.value = current.copy(
                session = SessionState.Authenticated(stored),
                busy = false
            )
            return@withLock
        }
        when (
            val refreshed = api.refresh(
                stored.serverUrl,
                stored.refreshToken,
                REFRESH_TIMEOUT_MILLIS
            )
        ) {
            is ApiResult.Success -> {
                val renewed = stored.copy(
                    accessToken = refreshed.value.first,
                    refreshToken = refreshed.value.first,
                    expiresAtMillis = refreshed.value.second
                )
                saveSessionOrSignOut(renewed)
            }
            is ApiResult.Failure -> {
                if (refreshed.kind == ApiFailureKind.UNAUTHORIZED) {
                    sessionStore.clear()
                    _state.value = current.copy(
                        session = SessionState.SignedOut("会话已失效，请重新登录"),
                        busy = false
                    )
                } else {
                    // Keep the encrypted credential for a later retry, but do not expose a realtime session.
                    _state.value = current.copy(
                        session = SessionState.SignedOut("会话待重新验证：${refreshed.message}"),
                        busy = false
                    )
                }
            }
        }
    }

    suspend fun saveServer(raw: String) = mutex.withLock {
        val parsed = AccountUrl.normalize(raw)
        val normalized = parsed.getOrElse { error ->
            val reason = error.message?.takeIf { it.isNotBlank() } ?: "格式无效"
            _state.update { it.copy(message = "服务器地址无效：$reason", busy = false) }
            return@withLock false
        }
        val previous = _state.value.serverUrl
        if (normalized == previous) {
            _state.update { it.copy(serverUrl = normalized, message = "服务器地址未变化") }
            return@withLock true
        }
        settingsStore.writeServerUrl(normalized)
        sessionStore.clear()
        _state.update {
            it.copy(
                serverUrl = normalized,
                connection = ConnectionState.Idle,
                session = SessionState.SignedOut("服务器地址已切换，请重新登录；本地数据库未改变"),
                busy = false,
                message = "服务器地址已保存"
            )
        }
        true
    }

    suspend fun checkConnection(timeoutMillis: Int = CHECK_TIMEOUT_MILLIS) = mutex.withLock {
        val server = _state.value.serverUrl
        _state.update { it.copy(connection = ConnectionState.Checking, busy = true, message = null) }
        val started = latencyClock()
        when (val result = api.check(server, timeoutMillis.coerceIn(1_000, 15_000))) {
            is ApiResult.Success -> {
                val elapsed = ((latencyClock() - started) / 1_000_000L).coerceAtLeast(0)
                _state.update {
                    it.copy(
                        connection = ConnectionState.Online(elapsed),
                        busy = false,
                        message = "服务器连接正常"
                    )
                }
            }
            is ApiResult.Failure -> _state.update {
                it.copy(
                    connection = ConnectionState.Offline(result.message),
                    busy = false,
                    message = "连接检测失败：${result.message}"
                )
            }
        }
    }

    suspend fun register(username: String, password: String, confirmPassword: String) = mutex.withLock {
        val input = validateCredentials(username, password)
        if (input != null) {
            _state.update { it.copy(message = input, busy = false) }
            return@withLock
        }
        if (password != confirmPassword) {
            _state.update { it.copy(message = "两次输入的密码不一致", busy = false) }
            return@withLock
        }
        authenticate {
            api.register(
                _state.value.serverUrl,
                username.trim(),
                password,
                confirmPassword,
                AUTH_TIMEOUT_MILLIS
            )
        }
    }

    suspend fun login(username: String, password: String) = mutex.withLock {
        val input = validateCredentials(username, password)
        if (input != null) {
            _state.update { it.copy(message = input, busy = false) }
            return@withLock
        }
        authenticate {
            api.login(_state.value.serverUrl, username.trim(), password, AUTH_TIMEOUT_MILLIS)
        }
    }

    suspend fun logout() = mutex.withLock {
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        sessionStore.clear()
        _state.update {
            it.copy(
                session = SessionState.SignedOut("已退出账号；本地训练与备份保持不变"),
                busy = false,
                message = "已清除本机实时会话"
            )
        }
        if (session != null) {
            // The backend logout is stateless. A failed notification never resurrects or retains local tokens.
            api.logout(session.serverUrl, session.accessToken, LOGOUT_TIMEOUT_MILLIS)
        }
        Unit
    }

    /**
     * A cloud request can discover that its bearer credential is no longer accepted.
     * Clear the Keystore-backed session only when it is still the exact session that
     * made the failed request, so a stale response cannot sign out a newer login.
     */
    suspend fun invalidateSessionIfCurrent(expected: AccountSession, reason: String): Boolean =
        mutex.withLock {
            val current = (_state.value.session as? SessionState.Authenticated)?.session
            if (current == null || current != expected) {
                return@withLock false
            }
            sessionStore.clear()
            _state.update {
                it.copy(
                    session = SessionState.SignedOut(reason),
                    busy = false,
                    message = reason
                )
            }
            true
        }

    private suspend fun authenticate(call: suspend () -> ApiResult<AccountSession>) {
        _state.update { it.copy(busy = true, message = "正在连接账号服务器…") }
        when (val result = call()) {
            is ApiResult.Success -> {
                saveSessionOrSignOut(result.value)
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        session = SessionState.SignedOut(result.message),
                        busy = false,
                        message = result.message
                    )
                }
            }
        }
    }

    private fun saveSessionOrSignOut(session: AccountSession) {
        try {
            sessionStore.write(session)
            _state.update {
                it.copy(
                    session = SessionState.Authenticated(session),
                    busy = false,
                    message = "账号已登录；本地数据不会自动上传或覆盖"
                )
            }
        } catch (_: Exception) {
            sessionStore.clear()
            _state.update {
                it.copy(
                    session = SessionState.SignedOut("无法安全保存登录状态，会话未建立"),
                    busy = false,
                    message = "无法安全保存登录状态，会话未建立"
                )
            }
        }
    }

    private fun validateCredentials(username: String, password: String): String? = when {
        username.trim().length !in 3..30 -> "用户名需为 3-30 个字符"
        password.length !in 6..30 -> "密码需为 6-30 个字符"
        else -> null
    }

    private companion object {
        const val CHECK_TIMEOUT_MILLIS = 5_000
        const val AUTH_TIMEOUT_MILLIS = 10_000
        const val REFRESH_TIMEOUT_MILLIS = 7_000
        const val LOGOUT_TIMEOUT_MILLIS = 3_000
    }
}
