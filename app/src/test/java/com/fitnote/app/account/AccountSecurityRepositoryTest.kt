package com.fitnote.app.account

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountSecurityRepositoryTest {
    private val server = "http://127.0.0.1:8088"
    private val unboundSession = AccountSession(
        serverUrl = server,
        accessToken = "token-a",
        refreshToken = "token-a",
        expiresAtMillis = Long.MAX_VALUE,
        user = AccountUser(id = "7", username = "tester", emailBound = false)
    )
    private val boundSession = unboundSession.copy(
        user = unboundSession.user.copy(
            emailMasked = "o*********@example.com",
            emailBound = true
        )
    )

    @Test
    fun bindingAndChangingEmailRequireTheCurrentAddressAndPersistTheConfirmedResponse() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(unboundSession)
        val cache = MemoryProfileCache()
        val repository = repository(api, sessions, cache)
        repository.restoreSession()

        api.bindResult = ApiResult.Success(
            profile(
                emailMasked = "f*********@example.com",
                emailBound = true
            )
        )
        repository.bindEmail("first@example.com", "")

        assertEquals("", api.lastOldEmail)
        val firstSession = (repository.state.value.session as SessionState.Authenticated).session
        assertTrue(firstSession.user.emailBound)
        assertEquals("f*********@example.com", firstSession.user.emailMasked)
        assertTrue(sessions.session!!.user.emailBound)
        assertEquals("f*********@example.com", cache.read(server, "7")!!.profile.emailMasked)
        assertEquals(AccountSecurityOperation.UPDATE_EMAIL, repository.state.value.lastSecurityCompletion)

        api.bindResult = ApiResult.Success(
            profile(
                emailMasked = "r*********@new.example",
                emailBound = true
            )
        )
        repository.bindEmail("replacement@new.example", "first@example.com")

        assertEquals("first@example.com", api.lastOldEmail)
        assertEquals("r*********@new.example", sessions.session!!.user.emailMasked)
        assertEquals("r*********@new.example", cache.read(server, "7")!!.profile.emailMasked)
    }

    @Test
    fun emailValidationRejectsMissingOldAddressAndSameAddressBeforeNetworkWrites() = runBlocking {
        val api = FakeSecurityApi()
        val repository = repository(api, MemorySessionStore(unboundSession), MemoryProfileCache())
        repository.restoreSession()

        repository.bindEmail("not-an-email", "")
        assertEquals(0, api.bindCalls)
        assertTrue(repository.state.value.message!!.contains("邮箱"))
        repository.bindEmail("new@example.com", "")
        assertEquals(1, api.bindCalls)

        val boundRepository = repository(api, MemorySessionStore(boundSession), MemoryProfileCache())
        boundRepository.restoreSession()
        boundRepository.bindEmail("new@example.com", "")
        boundRepository.bindEmail("same@example.com", " SAME@example.com ")
        assertEquals(1, api.bindCalls)
        assertTrue(
            boundRepository.state.value.message!!.let {
                it.contains("原邮箱") || it.contains("当前绑定邮箱")
            }
        )
    }

    @Test
    fun successfulUsernameChangeUpdatesTheEncryptedSessionProfileAndCache() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(boundSession)
        val cache = MemoryProfileCache()
        val repository = repository(api, sessions, cache)
        repository.restoreSession()
        api.profile = ApiResult.Success(profile())
        repository.refreshProfile()

        api.usernameResult = ApiResult.Success(profile(username = "new_name"))
        repository.changeUsername(" new_name ", "owner@example.com")

        assertEquals("new_name", api.lastNewUsername)
        assertEquals("owner@example.com", api.lastEmail)
        assertEquals("new_name", (repository.state.value.session as SessionState.Authenticated).session.user.username)
        assertEquals("new_name", sessions.session!!.user.username)
        assertEquals("new_name", cache.read(server, "7")!!.profile.username)
        assertEquals(AccountSecurityOperation.UPDATE_USERNAME, repository.state.value.lastSecurityCompletion)
        assertFalse(repository.state.value.busy)
    }

    @Test
    fun usernameAndPasswordValidationErrorsAreShownBeforeAnyNetworkWrite() = runBlocking {
        val api = FakeSecurityApi()
        val repository = repository(api, MemorySessionStore(boundSession), MemoryProfileCache())
        repository.restoreSession()

        repository.changeUsername("ab", "owner@example.com")
        repository.changeUsername("bad name", "owner@example.com")
        repository.changeUsername("valid_name", "")
        repository.changePassword("", "newpass1", "newpass1")
        repository.changePassword("owner@example.com", "123", "123")
        repository.changePassword("owner@example.com", "newpass1", "different")

        assertEquals(0, api.usernameCalls)
        assertEquals(0, api.passwordCalls)
        assertTrue(repository.state.value.message!!.isNotBlank())
        assertTrue(repository.state.value.session is SessionState.Authenticated)
    }

    @Test
    fun ambiguousOrRejectedSecurityResponsesNeverPretendToHaveChangedTheAccount() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(boundSession)
        val cache = MemoryProfileCache()
        val repository = repository(api, sessions, cache)
        repository.restoreSession()
        api.profile = ApiResult.Success(profile())
        repository.refreshProfile()
        val beforeSession = sessions.session
        val beforeCache = cache.read(server, "7")

        api.bindResult = ApiResult.Failure(ApiFailureKind.SERVER, "原邮箱不正确，请输入完整的当前绑定邮箱")
        repository.bindEmail("replacement@example.com", "wrong@example.com")
        assertEquals(beforeSession, sessions.session)
        assertEquals(beforeCache, cache.read(server, "7"))
        assertTrue(repository.state.value.message!!.contains("原邮箱不正确"))

        api.usernameResult = ApiResult.Success(profile(username = "server_ignored_name"))
        repository.changeUsername("requested_name", "owner@example.com")
        assertEquals("tester", sessions.session!!.user.username)
        assertEquals("tester", repository.state.value.profile!!.profile.username)
        assertTrue(repository.state.value.message!!.contains("未确认"))

        api.bindResult = ApiResult.Success(profile(emailMasked = "other@example.org", emailBound = false))
        repository.bindEmail("replacement@example.com", "owner@example.com")
        assertEquals(beforeSession, sessions.session)
        assertTrue(repository.state.value.message!!.contains("未确认"))
    }

    @Test
    fun passwordChangeKeepsIdentityAndNeverRetainsTheEnteredAddressOrPasswordsInUiState() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(boundSession)
        val repository = repository(api, sessions, MemoryProfileCache())
        repository.restoreSession()
        val beforeSession = sessions.session

        api.passwordResult = ApiResult.Failure(ApiFailureKind.SERVER, "邮箱不正确，请输入完整的绑定邮箱")
        repository.changePassword("owner@example.com", "NewSecret1", "NewSecret1")
        assertEquals(beforeSession, sessions.session)
        assertTrue(repository.state.value.message!!.contains("邮箱不正确"))
        assertFalse(repository.state.value.toString().contains("NewSecret1"))

        api.passwordResult = ApiResult.Success(Unit)
        repository.changePassword("owner@example.com", "NewSecret1", "NewSecret1")
        assertEquals(beforeSession, sessions.session)
        assertEquals(AccountSecurityOperation.UPDATE_PASSWORD, repository.state.value.lastSecurityCompletion)
        assertFalse(repository.state.value.toString().contains("owner@example.com"))
        assertFalse(repository.state.value.toString().contains("NewSecret1"))
    }

    @Test
    fun passwordRecoveryMustPrecheckThenResetAndClearsRecoveryStateAfterSuccess() = runBlocking {
        val api = FakeSecurityApi()
        val repository = repository(api, MemorySessionStore(null), MemoryProfileCache())
        repository.restoreSession()

        repository.resetPassword("tester", "owner@example.com", "newpass1", "newpass1")
        assertEquals(0, api.resetCalls)
        assertTrue(repository.state.value.message!!.contains("先查询"))

        api.precheckResult = ApiResult.Success(
            PasswordRecoveryHint("tester", "o*********@example.com", true)
        )
        repository.precheckPasswordRecovery(" tester ")
        val hint = repository.state.value.passwordRecoveryHint!!
        assertEquals("tester", hint.username)
        assertEquals("o*********@example.com", hint.maskedEmail)

        api.resetResult = ApiResult.Failure(ApiFailureKind.SERVER, "邮箱不正确，请填写完整的绑定邮箱")
        repository.resetPassword("tester", "wrong@example.com", "newpass1", "newpass1")
        assertEquals(hint, repository.state.value.passwordRecoveryHint)
        assertTrue(repository.state.value.message!!.contains("邮箱不正确"))

        api.resetResult = ApiResult.Success(Unit)
        repository.resetPassword("tester", "owner@example.com", "newpass1", "newpass1")
        assertEquals("owner@example.com", api.lastEmail)
        assertNull(repository.state.value.passwordRecoveryHint)
        assertEquals(AccountSecurityOperation.RESET_PASSWORD, repository.state.value.lastSecurityCompletion)
        assertTrue(repository.state.value.message!!.contains("登录"))
        assertFalse(repository.state.value.toString().contains("newpass1"))
    }

    @Test
    fun successfulPasswordResetDropsAnyStoredCredentialAndProfileCache() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(boundSession)
        val cache = MemoryProfileCache().apply {
            write(CachedAccountProfile(server, "7", profile(), null, 1_000))
        }
        val repository = repository(api, sessions, cache)

        api.precheckResult = ApiResult.Success(
            PasswordRecoveryHint("tester", "o*********@example.com", true)
        )
        repository.precheckPasswordRecovery("tester")
        api.resetResult = ApiResult.Success(Unit)
        repository.resetPassword("tester", "owner@example.com", "newpass1", "newpass1")

        assertNull(sessions.session)
        assertNull(cache.read(server, "7"))
        assertTrue(repository.state.value.session is SessionState.SignedOut)
        assertEquals(
            "密码已重置，请使用新密码登录",
            (repository.state.value.session as SessionState.SignedOut).reason
        )
    }

    @Test
    fun unboundAccountsAndMismatchedPrecheckHintsCannotResetAPassword() = runBlocking {
        val api = FakeSecurityApi()
        val repository = repository(api, MemorySessionStore(null), MemoryProfileCache())
        repository.restoreSession()

        api.precheckResult = ApiResult.Success(PasswordRecoveryHint("tester", "", false))
        repository.precheckPasswordRecovery("tester")
        repository.resetPassword("tester", "owner@example.com", "newpass1", "newpass1")
        assertEquals(0, api.resetCalls)
        assertTrue(repository.state.value.message!!.contains("未绑定邮箱"))

        api.precheckResult = ApiResult.Success(
            PasswordRecoveryHint("another_account", "o*********@example.com", true)
        )
        repository.precheckPasswordRecovery("tester")
        assertNull(repository.state.value.passwordRecoveryHint)
        assertTrue(repository.state.value.message!!.contains("不一致"))
        repository.resetPassword("tester", "owner@example.com", "newpass1", "newpass1")
        assertEquals(0, api.resetCalls)
    }

    @Test
    fun anExpiredCredentialClearsTokensAndCachesButNetworkFailurePreservesTheSession() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(boundSession)
        val cache = MemoryProfileCache()
        val repository = repository(api, sessions, cache)
        repository.restoreSession()
        api.profile = ApiResult.Success(profile())
        repository.refreshProfile()
        val beforeFailureSession = sessions.session

        api.bindResult = ApiResult.Failure(ApiFailureKind.NETWORK, "断网")
        repository.bindEmail("replacement@example.com", "owner@example.com")
        assertEquals(beforeFailureSession, sessions.session)
        assertEquals("tester", cache.read(server, "7")!!.profile.username)

        api.usernameResult = ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或已过期", 401)
        repository.changeUsername("new_name", "owner@example.com")
        assertNull(sessions.session)
        assertNull(cache.read(server, "7"))
        assertTrue(repository.state.value.session is SessionState.SignedOut)
        assertNull(repository.state.value.profile)
    }

    @Test
    fun logoutClearsRecoveryHintsCompletionsTokensAndSensitiveCaches() = runBlocking {
        val api = FakeSecurityApi()
        val sessions = MemorySessionStore(boundSession)
        val cache = MemoryProfileCache()
        val repository = repository(api, sessions, cache)
        repository.restoreSession()
        api.profile = ApiResult.Success(profile())
        repository.refreshProfile()
        api.precheckResult = ApiResult.Success(
            PasswordRecoveryHint("tester", "o*********@example.com", true)
        )
        repository.precheckPasswordRecovery("tester")
        api.passwordResult = ApiResult.Success(Unit)
        repository.changePassword("owner@example.com", "newpass1", "newpass1")

        repository.logout()

        assertNull(sessions.session)
        assertNull(cache.read(server, "7"))
        assertNull(repository.state.value.profile)
        assertNull(repository.state.value.passwordRecoveryHint)
        assertNull(repository.state.value.lastSecurityCompletion)
        assertTrue(repository.state.value.session is SessionState.SignedOut)
    }

    private suspend fun repository(
        api: FakeSecurityApi,
        sessions: MemorySessionStore,
        cache: MemoryProfileCache
    ): AccountRepository {
        return AccountRepository(
            api = api,
            settingsStore = MemorySettings(server),
            sessionStore = sessions,
            profileApi = api,
            securityApi = api,
            profileCache = cache,
            clock = { 1_000 }
        )
    }

    private fun profile(
        username: String = "tester",
        emailMasked: String = "o*********@example.com",
        emailBound: Boolean = true
    ) = AccountProfile(
        serverUrl = server,
        userId = "7",
        username = username,
        avatarUrl = "/avatars/old.png",
        emailMasked = emailMasked,
        emailBound = emailBound,
        registerTime = "2026-01-02T03:04:05",
        refreshedAtMillis = 1_000
    )

    private class MemorySettings(var url: String) : AccountSettingsStore {
        override fun readServerUrl() = url
        override fun writeServerUrl(serverUrl: String) {
            url = serverUrl
        }
    }

    private class MemorySessionStore(var session: AccountSession?) : SecureSessionStore {
        override fun read() = session
        override fun write(session: AccountSession) {
            this.session = session
        }

        override fun clear() {
            session = null
        }
    }

    private class MemoryProfileCache : AccountProfileCacheStore {
        private val values = mutableMapOf<Pair<String, String>, CachedAccountProfile>()
        override fun read(serverUrl: String, userId: String) = values[serverUrl to userId]
        override fun write(value: CachedAccountProfile) {
            values[value.serverUrl to value.userId] = value
        }

        override fun clear() {
            values.clear()
        }
    }

    private class FakeSecurityApi : AccountApi, AccountProfileApi, AccountSecurityApi {
        var profile: ApiResult<AccountProfile> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var avatar: ApiResult<ByteArray> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var bindResult: ApiResult<AccountProfile> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var usernameResult: ApiResult<AccountProfile> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var passwordResult: ApiResult<Unit> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var precheckResult: ApiResult<PasswordRecoveryHint> =
            ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var resetResult: ApiResult<Unit> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var bindCalls = 0
        var usernameCalls = 0
        var passwordCalls = 0
        var resetCalls = 0
        var lastOldEmail = ""
        var lastNewUsername = ""
        var lastEmail = ""

        override suspend fun getProfile(
            serverUrl: String,
            accessToken: String,
            timeoutMillis: Int
        ) = profile

        override suspend fun updateNickname(
            serverUrl: String,
            accessToken: String,
            nickname: String,
            timeoutMillis: Int
        ) = profile

        override suspend fun uploadAvatar(
            serverUrl: String,
            accessToken: String,
            upload: AvatarUpload,
            timeoutMillis: Int
        ): ApiResult<String> = error("unused")

        override suspend fun downloadAvatar(
            serverUrl: String,
            avatarUrl: String,
            timeoutMillis: Int
        ) = avatar

        override suspend fun bindEmail(
            serverUrl: String,
            accessToken: String,
            email: String,
            oldEmail: String,
            timeoutMillis: Int
        ): ApiResult<AccountProfile> {
            bindCalls++
            lastEmail = email
            lastOldEmail = oldEmail
            return bindResult
        }

        override suspend fun changeUsername(
            serverUrl: String,
            accessToken: String,
            newUsername: String,
            email: String,
            timeoutMillis: Int
        ): ApiResult<AccountProfile> {
            usernameCalls++
            lastNewUsername = newUsername
            lastEmail = email
            return usernameResult
        }

        override suspend fun changePassword(
            serverUrl: String,
            accessToken: String,
            email: String,
            newPassword: String,
            confirmPassword: String,
            timeoutMillis: Int
        ): ApiResult<Unit> {
            passwordCalls++
            lastEmail = email
            return passwordResult
        }

        override suspend fun precheckPasswordRecovery(
            serverUrl: String,
            username: String,
            timeoutMillis: Int
        ) = precheckResult

        override suspend fun resetPassword(
            serverUrl: String,
            username: String,
            email: String,
            newPassword: String,
            confirmPassword: String,
            timeoutMillis: Int
        ): ApiResult<Unit> {
            resetCalls++
            lastEmail = email
            return resetResult
        }

        override suspend fun check(serverUrl: String, timeoutMillis: Int) = ApiResult.Success(Unit)
        override suspend fun register(
            serverUrl: String,
            username: String,
            password: String,
            confirmPassword: String,
            email: String,
            timeoutMillis: Int
        ): ApiResult<AccountSession> = error("unused")

        override suspend fun login(
            serverUrl: String,
            username: String,
            password: String,
            timeoutMillis: Int
        ): ApiResult<AccountSession> = error("unused")

        override suspend fun refresh(
            serverUrl: String,
            refreshToken: String,
            timeoutMillis: Int
        ): ApiResult<Pair<String, Long>> = error("unused")

        override suspend fun logout(
            serverUrl: String,
            accessToken: String,
            timeoutMillis: Int
        ) = ApiResult.Success(Unit)
    }
}
