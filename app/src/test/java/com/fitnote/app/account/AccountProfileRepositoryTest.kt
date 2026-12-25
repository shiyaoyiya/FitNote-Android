package com.fitnote.app.account

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountProfileRepositoryTest {
    private val server = "http://127.0.0.1:8088"
    private val session = AccountSession(
        serverUrl = server,
        accessToken = "token-a",
        refreshToken = "token-a",
        expiresAtMillis = Long.MAX_VALUE,
        user = AccountUser(id = "7", username = "tester")
    )

    @Test
    fun refreshCachesConfirmedProfileAndAvatarAndKeepsLastGoodCopyWhenOffline() = runBlocking {
        val api = FakeProfileApi()
        val cache = MemoryProfileCache()
        val sessions = MemorySessionStore(session)
        val repository = AccountRepository(
            api = api,
            settingsStore = MemorySettings(server),
            sessionStore = sessions,
            profileApi = api,
            profileCache = cache,
            clock = { 1_000 }
        )
        repository.restoreSession()
        api.profile = ApiResult.Success(profile(nickname = "铁人", avatarUrl = "/avatars/a.png"))
        api.avatar = ApiResult.Success(byteArrayOf(1, 2, 3, 4))

        repository.refreshProfile()

        val fresh = repository.state.value.profile!!
        assertFalse(fresh.isCached)
        assertEquals("铁人", fresh.profile.nickname)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), fresh.avatarBytes)
        assertEquals("铁人", cache.read(server, "7")!!.profile.nickname)
        assertEquals("token-a", api.lastToken)

        api.profile = ApiResult.Failure(ApiFailureKind.NETWORK, "断网")
        repository.refreshProfile()

        val offline = repository.state.value.profile!!
        assertTrue(offline.isCached)
        assertEquals("铁人", offline.profile.nickname)
        assertArrayEquals(byteArrayOf(1, 2, 3, 4), offline.avatarBytes)
        assertTrue(repository.state.value.message!!.contains("缓存"))
    }

    @Test
    fun failedNicknameUpdateDoesNotChangeTheVisibleOrCachedProfile() = runBlocking {
        val api = FakeProfileApi()
        val cache = MemoryProfileCache()
        val repository = authenticatedRepository(api, cache)
        api.profile = ApiResult.Success(profile(nickname = "旧昵称"))
        repository.refreshProfile()
        val before = repository.state.value.profile
        val cachedBefore = cache.read(server, "7")

        api.update = ApiResult.Failure(ApiFailureKind.SERVER, "昵称不可用", 409)
        repository.updateNickname("新昵称")

        assertEquals(before!!.profile.nickname, repository.state.value.profile!!.profile.nickname)
        assertEquals(cachedBefore!!.profile.nickname, cache.read(server, "7")!!.profile.nickname)
        assertTrue(repository.state.value.message!!.contains("昵称不可用"))

        api.update = ApiResult.Success(profile(nickname = "服务器没有采用这个值"))
        repository.updateNickname("另一个昵称")
        assertEquals("旧昵称", repository.state.value.profile!!.profile.nickname)
        assertTrue(repository.state.value.message!!.contains("未确认"))
    }

    @Test
    fun successfulNicknameAndAvatarUpdatesAreCachedAndLogoutRemovesTheBoundary() = runBlocking {
        val api = FakeProfileApi()
        val cache = MemoryProfileCache()
        val sessions = MemorySessionStore(session)
        val repository = AccountRepository(
            api, MemorySettings(server), sessions, profileApi = api, profileCache = cache
        )
        repository.restoreSession()
        api.profile = ApiResult.Success(profile(nickname = "旧昵称"))
        repository.refreshProfile()

        api.update = ApiResult.Success(profile(nickname = "新昵称"))
        repository.updateNickname(" 新昵称 ")
        assertEquals("新昵称", repository.state.value.profile!!.profile.nickname)
        assertEquals("新昵称", cache.read(server, "7")!!.profile.nickname)

        val upload = AvatarUpload(pngBytes(), "image/png", "avatar.png")
        api.uploadResult = ApiResult.Success("/avatars/new.png")
        repository.uploadAvatar(upload)
        assertEquals("/avatars/new.png", cache.read(server, "7")!!.profile.avatarUrl)
        assertArrayEquals(upload.bytes, cache.read(server, "7")!!.avatarBytes)
        assertEquals("/avatars/new.png", sessions.session!!.user.avatarUrl)

        api.uploadResult = ApiResult.Failure(ApiFailureKind.NETWORK, "上传失败")
        repository.uploadAvatar(AvatarUpload(pngBytes(), "image/jpeg", "x.jpg"))
        assertArrayEquals(upload.bytes, repository.state.value.profile!!.avatarBytes)
        assertTrue(repository.state.value.message!!.contains("上传失败"))

        repository.logout()
        assertNull(repository.state.value.profile)
        assertNull(cache.read(server, "7"))
        assertNull(sessions.session)
    }

    @Test
    fun invalidAvatarAndDifferentAccountCacheAreRejectedBeforeAnyNetworkWrite() = runBlocking {
        val api = FakeProfileApi()
        val cache = MemoryProfileCache().apply {
            write(
                CachedAccountProfile(
                    server, "8", profile(nickname = "另一个账号", userId = "8"),
                    byteArrayOf(4), 100
                )
            )
        }
        val repository = authenticatedRepository(api, cache)

        repository.uploadAvatar(AvatarUpload(byteArrayOf(), "image/png", "empty.png"))
        repository.uploadAvatar(AvatarUpload(ByteArray(5 * 1024 * 1024 + 1), "image/png", "large.png"))
        repository.uploadAvatar(AvatarUpload(pngBytes(), "text/html", "x.html"))

        assertEquals(0, api.uploadCalls)
        assertNull(repository.state.value.profile)
        assertEquals("另一个账号", cache.read(server, "8")!!.profile.nickname)
        assertNull(cache.read(server, "7"))
    }

    @Test
    fun expiredOfflineSessionExposesOnlyAReadOnlyCachedCopy() = runBlocking {
        val api = FakeProfileApi().apply {
            refreshResult = ApiResult.Failure(ApiFailureKind.NETWORK, "断网")
        }
        val expired = session.copy(expiresAtMillis = 2_000)
        val cache = MemoryProfileCache().apply {
            write(
                CachedAccountProfile(
                    server, "7", profile(nickname = "缓存昵称"),
                    byteArrayOf(1, 2), 100
                )
            )
        }
        val repository = AccountRepository(
            api, MemorySettings(server), MemorySessionStore(expired),
            clock = { 3_000 }, profileApi = api, profileCache = cache
        )

        repository.restoreSession()

        assertTrue(repository.state.value.session is SessionState.SignedOut)
        val cached = repository.state.value.profile!!
        assertTrue(cached.isCached)
        assertEquals("缓存昵称", cached.profile.nickname)
    }

    private suspend fun authenticatedRepository(
        api: FakeProfileApi,
        cache: MemoryProfileCache
    ): AccountRepository {
        val repository = AccountRepository(
            api, MemorySettings(server), MemorySessionStore(session),
            profileApi = api, profileCache = cache
        )
        repository.restoreSession()
        return repository
    }

    private fun profile(nickname: String, avatarUrl: String = "", userId: String = "7") = AccountProfile(
        serverUrl = server,
        userId = userId,
        username = "tester",
        nickname = nickname,
        avatarUrl = avatarUrl,
        emailMasked = "t***@example.com",
        emailBound = true,
        registerTime = "2026-01-02T03:04:05",
        refreshedAtMillis = 1_000
    )

    private fun pngBytes() = byteArrayOf(
        0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 9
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

    private class FakeProfileApi : AccountApi, AccountProfileApi {
        var profile: ApiResult<AccountProfile> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var update: ApiResult<AccountProfile> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var uploadResult: ApiResult<String> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var avatar: ApiResult<ByteArray> = ApiResult.Failure(ApiFailureKind.NETWORK, "offline")
        var refreshResult: ApiResult<Pair<String, Long>>? = null
        var uploadCalls = 0
        var lastToken: String? = null

        override suspend fun getProfile(
            serverUrl: String,
            accessToken: String,
            timeoutMillis: Int
        ): ApiResult<AccountProfile> {
            lastToken = accessToken
            return profile
        }

        override suspend fun updateNickname(
            serverUrl: String,
            accessToken: String,
            nickname: String,
            timeoutMillis: Int
        ): ApiResult<AccountProfile> {
            lastToken = accessToken
            return update
        }

        override suspend fun uploadAvatar(
            serverUrl: String,
            accessToken: String,
            upload: AvatarUpload,
            timeoutMillis: Int
        ): ApiResult<String> {
            uploadCalls++
            lastToken = accessToken
            return uploadResult
        }

        override suspend fun downloadAvatar(
            serverUrl: String,
            avatarUrl: String,
            timeoutMillis: Int
        ): ApiResult<ByteArray> = avatar

        override suspend fun check(serverUrl: String, timeoutMillis: Int) = ApiResult.Success(Unit)
        override suspend fun register(
            serverUrl: String, username: String, password: String, confirmPassword: String,
            email: String, timeoutMillis: Int
        ): ApiResult<AccountSession> = error("unused")

        override suspend fun login(
            serverUrl: String, username: String, password: String, timeoutMillis: Int
        ): ApiResult<AccountSession> = error("unused")

        override suspend fun refresh(
            serverUrl: String, refreshToken: String, timeoutMillis: Int
        ): ApiResult<Pair<String, Long>> = refreshResult ?: error("unused")

        override suspend fun logout(
            serverUrl: String, accessToken: String, timeoutMillis: Int
        ): ApiResult<Unit> = ApiResult.Success(Unit)
    }
}
