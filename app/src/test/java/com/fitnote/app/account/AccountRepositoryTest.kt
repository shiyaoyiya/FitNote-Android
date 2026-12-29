package com.fitnote.app.account

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountRepositoryTest {
    private class MemorySettings(var url: String = "http://127.0.0.1:8088") : AccountSettingsStore {
        override fun readServerUrl() = url
        override fun writeServerUrl(serverUrl: String) {
            url = serverUrl
        }
    }

    private class MemorySessions(var session: AccountSession? = null) : SecureSessionStore {
        override fun read() = session
        override fun write(session: AccountSession) {
            this.session = session
        }
        override fun clear() {
            session = null
        }
    }

    private class FakeApi : AccountApi {
        var checkResult: ApiResult<Unit> = ApiResult.Success(Unit)
        var authResult: ApiResult<AccountSession>? = null
        var refreshResult: ApiResult<Pair<String, Long>>? = null
        var logoutResult: ApiResult<Unit> = ApiResult.Success(Unit)
        var checkStarted = CompletableDeferred<Unit>()
        var checkGate: CompletableDeferred<Unit>? = null
        var authCalls = 0
        var logoutCalls = 0

        override suspend fun check(serverUrl: String, timeoutMillis: Int): ApiResult<Unit> {
            checkStarted.complete(Unit)
            checkGate?.await()
            return checkResult
        }

        override suspend fun register(
            serverUrl: String,
            username: String,
            password: String,
            confirmPassword: String,
            email: String,
            timeoutMillis: Int
        ): ApiResult<AccountSession> {
            authCalls++
            return authResult!!
        }

        override suspend fun login(
            serverUrl: String,
            username: String,
            password: String,
            timeoutMillis: Int
        ): ApiResult<AccountSession> {
            authCalls++
            return authResult!!
        }

        override suspend fun refresh(
            serverUrl: String,
            refreshToken: String,
            timeoutMillis: Int
        ): ApiResult<Pair<String, Long>> = refreshResult!!

        override suspend fun logout(
            serverUrl: String,
            accessToken: String,
            timeoutMillis: Int
        ): ApiResult<Unit> {
            logoutCalls++
            return logoutResult
        }
    }

    private fun session(token: String = "jwt-token", expiresAt: Long = 20_000) = AccountSession(
        serverUrl = "http://127.0.0.1:8088",
        accessToken = token,
        refreshToken = token,
        expiresAtMillis = expiresAt,
        user = AccountUser(id = "7", username = "tester")
    )

    @Test
    fun serverChangeClearsRealtimeSessionWithoutChangingAnyLocalDatabaseContract() = runBlocking {
        val settings = MemorySettings()
        val sessions = MemorySessions(session())
        val api = FakeApi()
        val repository = AccountRepository(api, settings, sessions)

        repository.saveServer("http://127.0.0.1:8089/")

        assertEquals("http://127.0.0.1:8089", settings.url)
        assertNull(sessions.session)
        assertTrue(repository.state.value.session is SessionState.SignedOut)
        assertEquals(ConnectionState.Idle, repository.state.value.connection)

        repository.saveServer("ftp://not-supported")
        assertEquals("http://127.0.0.1:8089", settings.url)
        assertTrue(repository.state.value.message!!.startsWith("服务器地址无效"))
    }

    @Test
    fun connectionExposesCheckingThenOnlineOrOfflineWithSpecificReason() = runBlocking {
        val api = FakeApi().apply { checkGate = CompletableDeferred() }
        val repository = AccountRepository(api, MemorySettings(), MemorySessions())
        val job = launch(Dispatchers.Default) { repository.checkConnection() }
        withTimeout(2_000) {
            repository.state.first { it.connection is ConnectionState.Checking }
        }
        api.checkGate!!.complete(Unit)
        job.join()
        assertTrue(repository.state.value.connection is ConnectionState.Online)

        api.checkGate = null
        api.checkResult = ApiResult.Failure(ApiFailureKind.TIMEOUT, "连接服务器超时")
        repository.checkConnection()
        val offline = repository.state.value.connection as ConnectionState.Offline
        assertEquals("连接服务器超时", offline.reason)
    }

    @Test
    fun registrationLoginAndLogoutManageOnlyTheEncryptedSession() = runBlocking {
        val api = FakeApi().apply { authResult = ApiResult.Success(session()) }
        val sessions = MemorySessions()
        val repository = AccountRepository(api, MemorySettings(), sessions)

        repository.register("te", "secret", "secret", "tester@example.com")
        assertEquals(0, api.authCalls)
        repository.register("tester", "secret1", "different", "tester@example.com")
        assertEquals(0, api.authCalls)
        repository.register("tester", "secret1", "secret1", "not-an-email")
        assertEquals(0, api.authCalls)

        repository.register("tester", "secret1", "secret1", "tester@example.com")
        assertEquals(1, api.authCalls)
        assertNotNull(sessions.session)
        assertTrue(repository.state.value.session is SessionState.Authenticated)

        api.logoutResult = ApiResult.Failure(ApiFailureKind.NETWORK, "离线")
        repository.logout()
        assertNull(sessions.session)
        assertTrue(repository.state.value.session is SessionState.SignedOut)
        assertEquals(1, api.logoutCalls)
    }

    @Test
    fun restoreUsesValidEncryptedSessionAndClearsAnInvalidExpiredOne() = runBlocking {
        val settings = MemorySettings()
        val sessions = MemorySessions(session(expiresAt = 2_000))
        val api = FakeApi()
        val repository = AccountRepository(api, settings, sessions, clock = { 1_000 })
        repository.restoreSession()
        assertTrue(repository.state.value.session is SessionState.Authenticated)

        sessions.session = session("expired", expiresAt = 2_000)
        api.refreshResult = ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "已失效", 401)
        val expired = AccountRepository(api, settings, sessions, clock = { 3_000 })
        expired.restoreSession()
        assertNull(sessions.session)
        assertTrue(expired.state.value.session is SessionState.SignedOut)
    }

    @Test
    fun expiredSessionCanBeRenewedAndOtherRefreshFailuresDoNotPretendToBeOnline() = runBlocking {
        val settings = MemorySettings()
        val sessions = MemorySessions(session("old", expiresAt = 2_000))
        val api = FakeApi().apply {
            refreshResult = ApiResult.Success("renewed" to 50_000)
        }
        val renewed = AccountRepository(api, settings, sessions, clock = { 3_000 })
        renewed.restoreSession()
        val auth = renewed.state.value.session as SessionState.Authenticated
        assertEquals("renewed", auth.session.accessToken)
        assertEquals("renewed", sessions.session!!.refreshToken)

        sessions.session = session("old", expiresAt = 2_000)
        api.refreshResult = ApiResult.Failure(ApiFailureKind.NETWORK, "断网")
        val offline = AccountRepository(api, settings, sessions, clock = { 3_000 })
        offline.restoreSession()
        assertNotNull("Encrypted credential stays available for explicit later verification", sessions.session)
        assertTrue(offline.state.value.session is SessionState.SignedOut)
        assertTrue((offline.state.value.session as SessionState.SignedOut).reason!!.contains("待重新验证"))
    }

    @Test
    fun cloudAuthorizationFailureClearsOnlyTheExactEncryptedSessionThatMadeTheRequest() = runBlocking {
        val oldSession = session("old-token")
        val newSession = session("new-token")
        val sessions = MemorySessions()
        val api = FakeApi().apply { authResult = ApiResult.Success(newSession) }
        val repository = AccountRepository(api, MemorySettings(), sessions)
        repository.login("tester", "secret1")

        assertTrue(!repository.invalidateSessionIfCurrent(oldSession, "旧请求失效"))
        assertEquals(newSession, sessions.session)
        assertTrue(repository.state.value.session is SessionState.Authenticated)

        assertTrue(repository.invalidateSessionIfCurrent(newSession, "新会话也已被服务器拒绝"))
        assertNull(sessions.session)
        val signedOut = repository.state.value.session as SessionState.SignedOut
        assertTrue(signedOut.reason!!.contains("新会话也已被服务器拒绝"))
    }

    @Test
    fun foregroundRefreshRenewsNearExpiryAndSurvivesTransientFailures() = runBlocking {
        var now = 10_000L
        val api = FakeApi().apply {
            authResult = ApiResult.Success(session("old", expiresAt = 100_000))
            refreshResult = ApiResult.Success("renewed" to 300_000)
        }
        val sessions = MemorySessions()
        val repository = AccountRepository(api, MemorySettings(), sessions, clock = { now })

        repository.login("tester", "secret1")
        // 离过期还早：不触发刷新。
        now = 20_000
        repository.ensureSessionFresh()
        assertEquals("old", sessions.session!!.accessToken)

        // 距过期不足提前量：自动续期，保持登录态。
        now = 95_000
        repository.ensureSessionFresh()
        assertTrue(repository.state.value.session is SessionState.Authenticated)
        assertEquals("renewed", sessions.session!!.accessToken)
        assertEquals(300_000, sessions.session!!.expiresAtMillis)

        // 再次临期但遇到断网：保留登录态和凭据，不清会话。
        now = 290_000
        api.refreshResult = ApiResult.Failure(ApiFailureKind.NETWORK, "断网")
        repository.ensureSessionFresh()
        assertTrue(repository.state.value.session is SessionState.Authenticated)
        assertEquals("renewed", sessions.session!!.accessToken)

        // 只有服务端明确判定刷新令牌失效（401）才退出登录。
        api.refreshResult = ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "REFRESH_GRACE_EXCEEDED", 401)
        repository.ensureSessionFresh()
        assertNull(sessions.session)
        assertTrue(repository.state.value.session is SessionState.SignedOut)
    }

    @Test
    fun cloudUnauthorizedRenewsSessionInsteadOfLoggingOutAndStaleRetriesDoNotClearIt() = runBlocking {
        val api = FakeApi().apply {
            authResult = ApiResult.Success(session("old-token", expiresAt = 100_000))
            refreshResult = ApiResult.Success("fresh-token" to 500_000)
        }
        val sessions = MemorySessions()
        val repository = AccountRepository(api, MemorySettings(), sessions, clock = { 10_000 })

        repository.login("tester", "secret1")
        val oldSession = (repository.state.value.session as SessionState.Authenticated).session
        assertTrue(repository.revalidateSession(oldSession, "云端请求发现会话已失效"))
        val freshSession = (repository.state.value.session as SessionState.Authenticated).session
        assertEquals("fresh-token", freshSession.accessToken)
        assertEquals("fresh-token", sessions.session!!.accessToken)

        // 使用旧令牌的迟到 401 不会清掉已经续期的新会话。
        assertTrue(repository.revalidateSession(oldSession, "旧请求失效"))
        assertEquals("fresh-token", sessions.session!!.accessToken)
        assertTrue(repository.state.value.session is SessionState.Authenticated)

        // 续期本身也被服务端拒绝才真正退出登录。
        api.refreshResult = ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "已失效", 401)
        assertTrue(!repository.revalidateSession(freshSession, "会话已失效，请重新登录"))
        assertNull(sessions.session)
        assertTrue(repository.state.value.session is SessionState.SignedOut)
    }
}
