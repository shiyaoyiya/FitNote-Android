package com.fitnote.app.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Profile reads, confirmed writes and the cache/session projection shared with the
 * security flows. Callers serialize account mutations through AccountRepository.
 */
internal class AccountProfileService(
    private val profileApi: AccountProfileApi?,
    private val sessionStore: SecureSessionStore,
    private val profileCache: AccountProfileCacheStore,
    private val state: MutableStateFlow<AccountUiState>,
    private val clock: () -> Long
) {
    suspend fun refreshProfile(timeoutMillis: Int) {
        val session = authenticatedSession()
        if (session == null) {
            state.update { it.copy(profile = null, message = "请先登录后再刷新个人资料") }
            return
        }
        val api = profileApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持个人资料") }
            return
        }
        state.update { it.copy(busy = true, message = "正在刷新个人资料…") }
        when (val result = api.getProfile(session.serverUrl, session.accessToken, timeoutMillis)) {
            is ApiResult.Success -> {
                if (!sameIdentity(result.value, session)) {
                    state.update {
                        it.copy(busy = false, message = "服务器返回了其他账号的资料，已拒绝写入缓存")
                    }
                    return
                }
                val avatar = loadAvatarFor(session, result.value, api, timeoutMillis, state.value.profile)
                persistFreshProfile(session, result.value, avatar, "个人资料已更新")
            }
            is ApiResult.Failure -> handleProfileFailure(session, result, "刷新个人资料")
        }
    }

    suspend fun updateNickname(value: String, timeoutMillis: Int) {
        val inputError = AccountProfileValidation.nicknameError(value)
        if (inputError != null) {
            state.update { it.copy(message = inputError) }
            return
        }
        val session = authenticatedSession()
        if (session == null) {
            state.update { it.copy(message = "请先登录后再修改昵称") }
            return
        }
        val api = profileApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持修改昵称") }
            return
        }
        val wanted = value.trim()
        state.update { it.copy(busy = true, message = "正在保存昵称…") }
        when (val result = api.updateNickname(session.serverUrl, session.accessToken, wanted, timeoutMillis)) {
            is ApiResult.Success -> {
                val confirmed = result.value
                if (!sameIdentity(confirmed, session) || confirmed.nickname.trim() != wanted) {
                    state.update {
                        it.copy(busy = false, message = "服务器未确认昵称变更，本机资料保持不变")
                    }
                    return
                }
                val previous = state.value.profile
                val avatar = if (previous != null && previous.profile.avatarUrl == confirmed.avatarUrl) {
                    previous.avatarBytes
                } else {
                    null
                }
                persistFreshProfile(session, confirmed, avatar, "昵称已保存")
            }
            is ApiResult.Failure -> handleProfileFailure(session, result, "修改昵称")
        }
    }

    suspend fun uploadAvatar(upload: AvatarUpload, timeoutMillis: Int) {
        val inputError = AccountProfileValidation.avatarError(upload)
        if (inputError != null) {
            state.update { it.copy(message = inputError) }
            return
        }
        val session = authenticatedSession()
        if (session == null) {
            state.update { it.copy(message = "请先登录后再上传头像") }
            return
        }
        val api = profileApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持上传头像") }
            return
        }
        state.update { it.copy(busy = true, message = "正在上传头像…") }
        when (val result = api.uploadAvatar(session.serverUrl, session.accessToken, upload, timeoutMillis)) {
            is ApiResult.Success -> {
                val avatarUrl = result.value
                if (!avatarUrl.startsWith("/avatars/")) {
                    state.update { it.copy(busy = false, message = "服务器返回的头像地址无效") }
                    return
                }
                val previous = state.value.profile
                if (previous == null) {
                    val refreshed = api.getProfile(session.serverUrl, session.accessToken, timeoutMillis)
                    if (refreshed !is ApiResult.Success || !sameIdentity(refreshed.value, session)) {
                        state.update {
                            it.copy(
                                busy = false,
                                message = "头像已上传，但无法读取确认后的资料；请刷新重试"
                            )
                        }
                        return
                    }
                    persistFreshProfile(
                        session,
                        refreshed.value.copy(avatarUrl = avatarUrl, refreshedAtMillis = clock()),
                        upload.bytes,
                        "头像已上传并缓存"
                    )
                } else {
                    val updated = previous.profile.copy(avatarUrl = avatarUrl, refreshedAtMillis = clock())
                    persistFreshProfile(session, updated, upload.bytes, "头像已上传并缓存")
                }
            }
            is ApiResult.Failure -> handleProfileFailure(session, result, "上传头像")
        }
    }

    internal fun readCachedProfile(session: AccountSession): AccountProfileSnapshot? {
        val userId = session.user.id ?: return null
        val cached = profileCache.read(session.serverUrl, userId) ?: return null
        if (cached.serverUrl != session.serverUrl || cached.userId != userId) return null
        // The encrypted session remains authoritative for identity; never let a cache rename it.
        val profile = cached.profile.copy(
            serverUrl = session.serverUrl,
            userId = userId,
            username = session.user.username
        )
        return AccountProfileSnapshot(
            profile = profile,
            avatarBytes = cached.avatarBytes,
            isCached = true,
            cachedAtMillis = cached.cachedAtMillis
        )
    }

    internal suspend fun persistFreshProfile(
        session: AccountSession,
        remote: AccountProfile,
        avatarBytes: ByteArray?,
        successMessage: String
    ) {
        val now = clock()
        val profile = remote.copy(
            serverUrl = session.serverUrl,
            userId = session.user.id ?: remote.userId,
            username = remote.username.ifBlank { session.user.username },
            refreshedAtMillis = now
        )
        val snapshot = AccountProfileSnapshot(profile, avatarBytes, isCached = false, cachedAtMillis = now)
        val cacheProblem = try {
            profileCache.write(
                CachedAccountProfile(session.serverUrl, profile.userId, profile, avatarBytes, now)
            )
            null
        } catch (_: Exception) {
            "服务器已更新，但本机离线缓存写入失败"
        }
        val updatedSession = session.copy(
            user = session.user.copy(
                username = profile.username,
                nickname = profile.nickname,
                emailMasked = profile.emailMasked,
                emailBound = profile.emailBound,
                avatarUrl = profile.avatarUrl
            )
        )
        val sessionProblem = try {
            sessionStore.write(updatedSession)
            null
        } catch (_: Exception) {
            "服务器已更新，但登录会话中的资料未能同步"
        }
        state.update {
            it.copy(
                session = SessionState.Authenticated(updatedSession),
                profile = snapshot,
                busy = false,
                message = cacheProblem ?: sessionProblem ?: successMessage
            )
        }
    }

    internal suspend fun handleProfileFailure(
        session: AccountSession,
        failure: ApiResult.Failure,
        action: String
    ) {
        if (failure.kind == ApiFailureKind.UNAUTHORIZED) {
            sessionStore.clear()
            profileCache.clear()
            state.update {
                it.copy(
                    session = SessionState.SignedOut("会话已失效，请重新登录"),
                    profile = null,
                    busy = false,
                    message = "会话已失效；已清除资料缓存，请重新登录"
                )
            }
            return
        }
        val previous = state.value.profile
        if (previous != null) {
            state.update {
                it.copy(
                    profile = previous.copy(isCached = true),
                    busy = false,
                    message = "${action}失败：${failure.message}；当前显示上次可用缓存"
                )
            }
        } else {
            state.update {
                it.copy(profile = null, busy = false, message = "${action}失败：${failure.message}")
            }
        }
        // Keep the current in-memory and on-disk copy untouched. Network/server failure is not a write.
    }

    internal fun sameIdentity(profile: AccountProfile, session: AccountSession): Boolean =
        profile.serverUrl == session.serverUrl &&
            profile.userId.isNotBlank() &&
            profile.userId == session.user.id

    private fun authenticatedSession(): AccountSession? =
        (state.value.session as? SessionState.Authenticated)?.session

    private suspend fun loadAvatarFor(
        session: AccountSession,
        profile: AccountProfile,
        api: AccountProfileApi,
        timeoutMillis: Int,
        previous: AccountProfileSnapshot?
    ): ByteArray? {
        if (profile.avatarUrl.isBlank()) return null
        if (previous != null && previous.profile.avatarUrl == profile.avatarUrl) {
            previous.avatarBytes?.let { return it }
        }
        return when (val result = api.downloadAvatar(session.serverUrl, profile.avatarUrl, timeoutMillis)) {
            is ApiResult.Success -> result.value
            is ApiResult.Failure -> previous?.avatarBytes
        }
    }
}
