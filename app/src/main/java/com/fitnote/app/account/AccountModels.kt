package com.fitnote.app.account

data class AccountUser(
    val id: String? = null,
    val username: String = "",
    val nickname: String = "",
    val emailMasked: String = "",
    val emailBound: Boolean = false,
    val avatarUrl: String = ""
)

data class AccountSession(
    val serverUrl: String,
    val accessToken: String,
    val refreshToken: String,
    val expiresAtMillis: Long,
    val user: AccountUser
)

sealed interface ConnectionState {
    data object Idle : ConnectionState
    data object Checking : ConnectionState
    data class Online(val latencyMs: Long) : ConnectionState
    data class Offline(val reason: String) : ConnectionState
}

sealed interface SessionState {
    data object Restoring : SessionState
    data class SignedOut(val reason: String? = null) : SessionState
    data class Authenticated(val session: AccountSession) : SessionState
}

data class AccountUiState(
    val serverUrl: String,
    val connection: ConnectionState = ConnectionState.Idle,
    val session: SessionState = SessionState.SignedOut(),
    val profile: AccountProfileSnapshot? = null,
    val busy: Boolean = false,
    val message: String? = null,
    val passwordRecoveryHint: PasswordRecoveryHint? = null,
    val lastSecurityCompletion: AccountSecurityOperation? = null,
    val securityCompletionSerial: Long = 0
)

data class PasswordRecoveryHint(
    val username: String,
    val maskedEmail: String,
    val emailBound: Boolean
)

enum class AccountSecurityOperation {
    UPDATE_EMAIL,
    UPDATE_USERNAME,
    UPDATE_PASSWORD,
    RESET_PASSWORD
}

enum class ApiFailureKind {
    INVALID_ADDRESS,
    NETWORK,
    TIMEOUT,
    UNAUTHORIZED,
    SERVER,
    INVALID_RESPONSE
}

sealed interface ApiResult<out T> {
    data class Success<T>(val value: T) : ApiResult<T>
    data class Failure(
        val kind: ApiFailureKind,
        val message: String,
        val httpStatus: Int? = null
    ) : ApiResult<Nothing>
}

interface AccountApi {
    suspend fun check(serverUrl: String, timeoutMillis: Int): ApiResult<Unit>
    suspend fun register(
        serverUrl: String,
        username: String,
        password: String,
        confirmPassword: String,
        email: String,
        timeoutMillis: Int
    ): ApiResult<AccountSession>

    suspend fun login(
        serverUrl: String,
        username: String,
        password: String,
        timeoutMillis: Int
    ): ApiResult<AccountSession>

    suspend fun refresh(
        serverUrl: String,
        refreshToken: String,
        timeoutMillis: Int
    ): ApiResult<Pair<String, Long>>

    suspend fun logout(serverUrl: String, accessToken: String, timeoutMillis: Int): ApiResult<Unit>
}

interface AccountSecurityApi {
    suspend fun bindEmail(
        serverUrl: String,
        accessToken: String,
        email: String,
        oldEmail: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile>

    suspend fun changeUsername(
        serverUrl: String,
        accessToken: String,
        newUsername: String,
        email: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile>

    suspend fun changePassword(
        serverUrl: String,
        accessToken: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun precheckPasswordRecovery(
        serverUrl: String,
        username: String,
        timeoutMillis: Int
    ): ApiResult<PasswordRecoveryHint>

    suspend fun resetPassword(
        serverUrl: String,
        username: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int
    ): ApiResult<Unit>
}

interface AccountSettingsStore {
    fun readServerUrl(): String
    fun writeServerUrl(serverUrl: String)
}

interface SecureSessionStore {
    fun read(): AccountSession?
    fun write(session: AccountSession)
    fun clear()
}
