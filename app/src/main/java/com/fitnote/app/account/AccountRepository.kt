package com.fitnote.app.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Serialized public facade for account state. Session, profile and security
 * workflows live in separate collaborators and share this repository's state.
 */
class AccountRepository(
    api: AccountApi,
    settingsStore: AccountSettingsStore,
    sessionStore: SecureSessionStore,
    private val clock: () -> Long = System::currentTimeMillis,
    latencyClock: () -> Long = System::nanoTime,
    profileApi: AccountProfileApi? = api as? AccountProfileApi,
    securityApi: AccountSecurityApi? = api as? AccountSecurityApi,
    profileCache: AccountProfileCacheStore = NoOpAccountProfileCache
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

    private val profiles = AccountProfileService(
        profileApi = profileApi,
        sessionStore = sessionStore,
        profileCache = profileCache,
        state = _state,
        clock = clock
    )
    private val sessions = AccountSessionManager(
        api = api,
        settingsStore = settingsStore,
        sessionStore = sessionStore,
        profileCache = profileCache,
        profiles = profiles,
        state = _state,
        clock = clock,
        latencyClock = latencyClock
    )
    private val security = AccountSecurityService(
        securityApi = securityApi,
        sessionStore = sessionStore,
        profileCache = profileCache,
        profiles = profiles,
        state = _state
    )

    suspend fun restoreSession() = mutex.withLock { sessions.restoreSession() }

    suspend fun ensureSessionFresh() = mutex.withLock { sessions.ensureSessionFresh() }

    suspend fun revalidateSession(expected: AccountSession, reason: String): Boolean =
        mutex.withLock { sessions.revalidateSession(expected, reason) }

    suspend fun saveServer(raw: String): Boolean = mutex.withLock { sessions.saveServer(raw) }

    suspend fun checkConnection(timeoutMillis: Int = AccountTimeouts.CHECK) =
        mutex.withLock { sessions.checkConnection(timeoutMillis) }

    suspend fun register(username: String, password: String, confirmPassword: String, email: String) =
        mutex.withLock {
            sessions.register(username, password, confirmPassword, email)
            // 注册接口若未直接写入邮箱，则在已登录会话上立即自动绑定，用户无需再次绑定。
            val session = (state.value.session as? SessionState.Authenticated)?.session
            if (session != null && !session.user.emailBound) {
                security.bindEmail(email, "", AccountTimeouts.PROFILE)
            }
        }

    suspend fun login(username: String, password: String) =
        mutex.withLock { sessions.login(username, password) }

    suspend fun logout() = mutex.withLock { sessions.logout() }

    suspend fun refreshProfile(timeoutMillis: Int = AccountTimeouts.PROFILE) =
        mutex.withLock { profiles.refreshProfile(timeoutMillis) }

    suspend fun updateNickname(value: String, timeoutMillis: Int = AccountTimeouts.PROFILE) =
        mutex.withLock { profiles.updateNickname(value, timeoutMillis) }

    suspend fun uploadAvatar(upload: AvatarUpload, timeoutMillis: Int = AccountTimeouts.PROFILE) =
        mutex.withLock { profiles.uploadAvatar(upload, timeoutMillis) }

    suspend fun bindEmail(
        email: String,
        oldEmail: String = "",
        timeoutMillis: Int = AccountTimeouts.PROFILE
    ) = mutex.withLock { security.bindEmail(email, oldEmail, timeoutMillis) }

    suspend fun changeUsername(
        newUsername: String,
        email: String,
        timeoutMillis: Int = AccountTimeouts.PROFILE
    ) = mutex.withLock { security.changeUsername(newUsername, email, timeoutMillis) }

    suspend fun changePassword(
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int = AccountTimeouts.PROFILE
    ) = mutex.withLock { security.changePassword(email, newPassword, confirmPassword, timeoutMillis) }

    suspend fun precheckPasswordRecovery(
        username: String,
        timeoutMillis: Int = AccountTimeouts.PROFILE
    ) = mutex.withLock { security.precheckPasswordRecovery(username, timeoutMillis) }

    suspend fun resetPassword(
        username: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int = AccountTimeouts.PROFILE
    ) = mutex.withLock {
        security.resetPassword(username, email, newPassword, confirmPassword, timeoutMillis)
    }

    suspend fun invalidateSessionIfCurrent(expected: AccountSession, reason: String): Boolean =
        mutex.withLock { sessions.invalidateSessionIfCurrent(expected, reason) }
}
