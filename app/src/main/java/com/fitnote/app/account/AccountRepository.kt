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
    private val latencyClock: () -> Long = System::nanoTime,
    private val profileApi: AccountProfileApi? = api as? AccountProfileApi,
    private val securityApi: AccountSecurityApi? = api as? AccountSecurityApi,
    private val profileCache: AccountProfileCacheStore = NoOpAccountProfileCache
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
            _state.value = current.copy(
                session = SessionState.SignedOut(),
                profile = null,
                busy = false,
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
            return@withLock
        }
        if (stored.serverUrl != current.serverUrl) {
            sessionStore.clear()
            profileCache.clear()
            _state.value = current.copy(
                connection = ConnectionState.Idle,
                session = SessionState.SignedOut("服务器地址已更改，请重新登录"),
                profile = null,
                busy = false,
                passwordRecoveryHint = null,
                lastSecurityCompletion = null
            )
            return@withLock
        }
        if (clock() < stored.expiresAtMillis) {
            _state.value = current.copy(
                session = SessionState.Authenticated(stored),
                profile = readCachedProfile(stored),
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
                saveSessionOrSignOut(renewed, clearProfile = false)
                if (_state.value.session is SessionState.Authenticated) {
                    _state.update { it.copy(profile = readCachedProfile(renewed)) }
                }
            }
            is ApiResult.Failure -> {
                if (refreshed.kind == ApiFailureKind.UNAUTHORIZED) {
                    sessionStore.clear()
                    profileCache.clear()
                    _state.value = current.copy(
                        session = SessionState.SignedOut("会话已失效，请重新登录"),
                        profile = null,
                        busy = false,
                        passwordRecoveryHint = null,
                        lastSecurityCompletion = null
                    )
                } else {
                    // Keep the encrypted credential for a later retry, but do not expose a realtime session.
                    _state.value = current.copy(
                        session = SessionState.SignedOut("会话待重新验证：${refreshed.message}"),
                        profile = readCachedProfile(stored),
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
        profileCache.clear()
        _state.update {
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
        profileCache.clear()
        _state.update {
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
            // The backend logout is stateless. A failed notification never resurrects or retains local tokens.
            api.logout(session.serverUrl, session.accessToken, LOGOUT_TIMEOUT_MILLIS)
        }
        Unit
    }

    suspend fun refreshProfile(timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS) = mutex.withLock {
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        if (session == null) {
            _state.update { it.copy(profile = null, message = "请先登录后再刷新个人资料") }
            return@withLock
        }
        val api = profileApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持个人资料") }
            return@withLock
        }
        _state.update { it.copy(busy = true, message = "正在刷新个人资料…") }
        when (val result = api.getProfile(session.serverUrl, session.accessToken, timeoutMillis)) {
            is ApiResult.Success -> {
                if (!sameIdentity(result.value, session)) {
                    _state.update {
                        it.copy(busy = false, message = "服务器返回了其他账号的资料，已拒绝写入缓存")
                    }
                    return@withLock
                }
                val previous = _state.value.profile
                val avatar = loadAvatarFor(session, result.value, api, timeoutMillis, previous)
                persistFreshProfile(session, result.value, avatar, "个人资料已更新")
            }
            is ApiResult.Failure -> handleProfileFailure(session, result, "刷新个人资料")
        }
    }

    suspend fun updateNickname(
        value: String,
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val inputError = AccountProfileValidation.nicknameError(value)
        if (inputError != null) {
            _state.update { it.copy(message = inputError) }
            return@withLock
        }
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        if (session == null) {
            _state.update { it.copy(message = "请先登录后再修改昵称") }
            return@withLock
        }
        val api = profileApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持修改昵称") }
            return@withLock
        }
        val wanted = value.trim()
        _state.update { it.copy(busy = true, message = "正在保存昵称…") }
        when (val result = api.updateNickname(session.serverUrl, session.accessToken, wanted, timeoutMillis)) {
            is ApiResult.Success -> {
                val confirmed = result.value
                if (!sameIdentity(confirmed, session) || confirmed.nickname.trim() != wanted) {
                    _state.update {
                        it.copy(busy = false, message = "服务器未确认昵称变更，本机资料保持不变")
                    }
                    return@withLock
                }
                val previous = _state.value.profile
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

    suspend fun uploadAvatar(
        upload: AvatarUpload,
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val inputError = AccountProfileValidation.avatarError(upload)
        if (inputError != null) {
            _state.update { it.copy(message = inputError) }
            return@withLock
        }
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        if (session == null) {
            _state.update { it.copy(message = "请先登录后再上传头像") }
            return@withLock
        }
        val api = profileApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持上传头像") }
            return@withLock
        }
        _state.update { it.copy(busy = true, message = "正在上传头像…") }
        when (val result = api.uploadAvatar(session.serverUrl, session.accessToken, upload, timeoutMillis)) {
            is ApiResult.Success -> {
                val avatarUrl = result.value
                if (!avatarUrl.startsWith("/avatars/")) {
                    _state.update { it.copy(busy = false, message = "服务器返回的头像地址无效") }
                    return@withLock
                }
                val previous = _state.value.profile
                if (previous == null) {
                    val refreshed = api.getProfile(session.serverUrl, session.accessToken, timeoutMillis)
                    if (refreshed !is ApiResult.Success || !sameIdentity(refreshed.value, session)) {
                        _state.update {
                            it.copy(
                                busy = false,
                                message = "头像已上传，但无法读取确认后的资料；请刷新重试"
                            )
                        }
                        return@withLock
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

    suspend fun bindEmail(
        email: String,
        oldEmail: String = "",
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val newEmail = email.trim()
        AccountSecurityValidation.emailError(newEmail, "新邮箱")?.let { inputError ->
            _state.update { it.copy(message = inputError, busy = false) }
            return@withLock
        }
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        if (session == null) {
            _state.update { it.copy(message = "请先登录后再绑定邮箱", busy = false) }
            return@withLock
        }
        val api = securityApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持修改邮箱", busy = false) }
            return@withLock
        }
        val changing = session.user.emailBound || _state.value.profile?.profile?.emailBound == true
        val previousEmail = oldEmail.trim()
        if (changing) {
            AccountSecurityValidation.emailError(previousEmail, "原绑定邮箱")?.let { inputError ->
                _state.update {
                    it.copy(
                        message = "更换邮箱需要验证原邮箱：$inputError",
                        busy = false
                    )
                }
                return@withLock
            }
            if (previousEmail.equals(newEmail, ignoreCase = true)) {
                _state.update {
                    it.copy(
                        message = "新邮箱不能与当前绑定邮箱相同",
                        busy = false
                    )
                }
                return@withLock
            }
        }
        _state.update { it.copy(busy = true, message = if (changing) "正在更换邮箱…" else "正在绑定邮箱…") }
        when (
            val result = api.bindEmail(
                session.serverUrl,
                session.accessToken,
                newEmail,
                if (changing) previousEmail else "",
                timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                val confirmed = result.value
                if (!sameIdentity(confirmed, session) ||
                    confirmed.username.trim() != session.user.username ||
                    !confirmed.emailBound ||
                    !confirmed.emailMasked.trim().equals(
                        AccountSecurityValidation.maskEmail(newEmail),
                        ignoreCase = true
                    )
                ) {
                    _state.update {
                        it.copy(
                            busy = false,
                            message = "服务器未确认邮箱变更，本机登录态和资料保持不变"
                        )
                    }
                    return@withLock
                }
                val previous = _state.value.profile
                val avatar = previous
                    ?.takeIf { it.profile.avatarUrl == confirmed.avatarUrl }
                    ?.avatarBytes
                persistFreshProfile(
                    session,
                    confirmed,
                    avatar,
                    if (changing) "邮箱已更换" else "邮箱已绑定"
                )
                markSecurityCompleted(AccountSecurityOperation.UPDATE_EMAIL)
            }
            is ApiResult.Failure -> handleSecurityFailure(session, result, if (changing) "更换邮箱" else "绑定邮箱")
        }
    }

    suspend fun changeUsername(
        newUsername: String,
        email: String,
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val wanted = newUsername.trim()
        AccountSecurityValidation.newUsernameError(wanted)?.let { inputError ->
            _state.update { it.copy(message = inputError, busy = false) }
            return@withLock
        }
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        if (session == null) {
            _state.update { it.copy(message = "请先登录后再修改用户名", busy = false) }
            return@withLock
        }
        if (!session.user.emailBound) {
            _state.update { it.copy(message = "请先绑定邮箱后再修改用户名", busy = false) }
            return@withLock
        }
        val confirmation = email.trim()
        AccountSecurityValidation.emailError(confirmation, "绑定邮箱")?.let { inputError ->
            _state.update { it.copy(message = "修改用户名需要验证邮箱：$inputError", busy = false) }
            return@withLock
        }
        if (wanted == session.user.username) {
            _state.update { it.copy(message = "新用户名不能与当前用户名相同", busy = false) }
            return@withLock
        }
        val api = securityApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持修改用户名", busy = false) }
            return@withLock
        }
        _state.update { it.copy(busy = true, message = "正在修改用户名…") }
        when (
            val result = api.changeUsername(
                session.serverUrl,
                session.accessToken,
                wanted,
                confirmation,
                timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                val confirmed = result.value
                if (!sameIdentity(confirmed, session) ||
                    confirmed.username.trim() != wanted ||
                    !confirmed.emailBound ||
                    !confirmed.emailMasked.trim().equals(
                        session.user.emailMasked,
                        ignoreCase = true
                    )
                ) {
                    _state.update {
                        it.copy(
                            busy = false,
                            message = "服务器未确认用户名变更，本机登录态和资料保持不变"
                        )
                    }
                    return@withLock
                }
                val previous = _state.value.profile
                val avatar = previous
                    ?.takeIf { it.profile.avatarUrl == confirmed.avatarUrl }
                    ?.avatarBytes
                persistFreshProfile(session, confirmed, avatar, "用户名已修改")
                markSecurityCompleted(AccountSecurityOperation.UPDATE_USERNAME)
            }
            is ApiResult.Failure -> handleSecurityFailure(session, result, "修改用户名")
        }
    }

    suspend fun changePassword(
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val session = (_state.value.session as? SessionState.Authenticated)?.session
        if (session == null) {
            _state.update { it.copy(message = "请先登录后再修改密码", busy = false) }
            return@withLock
        }
        if (!session.user.emailBound) {
            _state.update { it.copy(message = "请先绑定邮箱后再修改密码", busy = false) }
            return@withLock
        }
        val confirmation = email.trim()
        val inputError = AccountSecurityValidation.emailError(confirmation, "绑定邮箱")
            ?: AccountSecurityValidation.passwordError(newPassword, confirmPassword)
        if (inputError != null) {
            _state.update {
                it.copy(
                    message = if (confirmation.isEmpty()) "修改密码需要验证绑定邮箱：$inputError"
                    else inputError,
                    busy = false
                )
            }
            return@withLock
        }
        val api = securityApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持修改密码", busy = false) }
            return@withLock
        }
        _state.update { it.copy(busy = true, message = "正在修改密码…") }
        when (
            val result = api.changePassword(
                session.serverUrl,
                session.accessToken,
                confirmation,
                newPassword,
                confirmPassword,
                timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                _state.update {
                    it.copy(
                        busy = false,
                        message = "密码已更新；当前登录会话仍然有效"
                    )
                }
                markSecurityCompleted(AccountSecurityOperation.UPDATE_PASSWORD)
            }
            is ApiResult.Failure -> handleSecurityFailure(session, result, "修改密码")
        }
    }

    suspend fun precheckPasswordRecovery(
        username: String,
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val wanted = username.trim()
        if (wanted.isEmpty()) {
            _state.update {
                it.copy(message = "请输入要找回密码的用户名", busy = false)
            }
            return@withLock
        }
        val api = securityApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持找回密码", busy = false) }
            return@withLock
        }
        _state.update { it.copy(busy = true, message = "正在查询账号…") }
        when (val result = api.precheckPasswordRecovery(_state.value.serverUrl, wanted, timeoutMillis)) {
            is ApiResult.Success -> {
                val hint = result.value
                if (hint.username.trim() != wanted) {
                    _state.update {
                        it.copy(
                            passwordRecoveryHint = null,
                            busy = false,
                            message = "服务器返回的账号与查询不一致，已拒绝显示找回信息"
                        )
                    }
                    return@withLock
                }
                _state.update {
                    it.copy(
                        passwordRecoveryHint = hint.copy(username = wanted),
                        busy = false,
                        message = if (hint.emailBound) {
                            "已找到账号；请输入完整绑定邮箱以验证身份"
                        } else {
                            "该账号未绑定邮箱，无法自助找回密码"
                        }
                    )
                }
            }
            is ApiResult.Failure -> {
                _state.update {
                    it.copy(
                        passwordRecoveryHint = null,
                        busy = false,
                        message = "查询账号失败：${result.message}"
                    )
                }
            }
        }
    }

    suspend fun resetPassword(
        username: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int = PROFILE_TIMEOUT_MILLIS
    ) = mutex.withLock {
        val wanted = username.trim()
        val hint = _state.value.passwordRecoveryHint
        if (wanted.isEmpty() || hint == null || hint.username != wanted) {
            _state.update {
                it.copy(message = "请先查询要找回的账号，再验证绑定邮箱", busy = false)
            }
            return@withLock
        }
        if (!hint.emailBound) {
            _state.update {
                it.copy(message = "该账号未绑定邮箱，无法自助找回密码", busy = false)
            }
            return@withLock
        }
        val confirmation = email.trim()
        val inputError = AccountSecurityValidation.emailError(confirmation, "绑定邮箱")
            ?: AccountSecurityValidation.passwordError(newPassword, confirmPassword)
        if (inputError != null) {
            _state.update { it.copy(message = inputError, busy = false) }
            return@withLock
        }
        val api = securityApi
        if (api == null) {
            _state.update { it.copy(message = "当前账号客户端不支持找回密码", busy = false) }
            return@withLock
        }
        _state.update { it.copy(busy = true, message = "正在验证邮箱并重置密码…") }
        when (
            val result = api.resetPassword(
                _state.value.serverUrl,
                wanted,
                confirmation,
                newPassword,
                confirmPassword,
                timeoutMillis
            )
        ) {
            is ApiResult.Success -> {
                sessionStore.clear()
                profileCache.clear()
                _state.update {
                    it.copy(
                        session = SessionState.SignedOut("密码已重置，请使用新密码登录"),
                        profile = null,
                        passwordRecoveryHint = null,
                        busy = false,
                        message = "密码已重置，请使用新密码登录"
                    )
                }
                markSecurityCompleted(AccountSecurityOperation.RESET_PASSWORD)
            }
            is ApiResult.Failure -> _state.update {
                it.copy(
                    busy = false,
                    message = "重置密码失败：${result.message}"
                )
            }
        }
    }

    /**
     * A cloud request can discover that its bearer credential is no longer accepted.
     * Clear the Keystore-backed session only when it is still the exact session that
     * made the failed request, so a stale response cannot sign out a newer login.
     */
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
                    message = reason,
                    passwordRecoveryHint = null,
                    lastSecurityCompletion = null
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

    private fun saveSessionOrSignOut(session: AccountSession, clearProfile: Boolean = true) {
        try {
            sessionStore.write(session)
            if (clearProfile) profileCache.clear()
            _state.update {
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
            sessionStore.clear()
            profileCache.clear()
            _state.update {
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

    private fun validateCredentials(username: String, password: String): String? = when {
        username.trim().length !in 3..30 -> "用户名需为 3-30 个字符"
        password.length !in 6..30 -> "密码需为 6-30 个字符"
        else -> null
    }

    private fun readCachedProfile(session: AccountSession): AccountProfileSnapshot? {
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

    private suspend fun persistFreshProfile(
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
        _state.update {
            it.copy(
                session = SessionState.Authenticated(updatedSession),
                profile = snapshot,
                busy = false,
                message = cacheProblem ?: sessionProblem ?: successMessage
            )
        }
    }

    private suspend fun handleProfileFailure(
        session: AccountSession,
        failure: ApiResult.Failure,
        action: String
    ) {
        if (failure.kind == ApiFailureKind.UNAUTHORIZED) {
            sessionStore.clear()
            profileCache.clear()
            _state.update {
                it.copy(
                    session = SessionState.SignedOut("会话已失效，请重新登录"),
                    profile = null,
                    busy = false,
                    message = "会话已失效；已清除资料缓存，请重新登录"
                )
            }
            return
        }
        val previous = _state.value.profile
        if (previous != null) {
            _state.update {
                it.copy(
                    profile = previous.copy(isCached = true),
                    busy = false,
                    message = "${action}失败：${failure.message}；当前显示上次可用缓存"
                )
            }
        } else {
            _state.update {
                it.copy(profile = null, busy = false, message = "${action}失败：${failure.message}")
            }
        }
        // Keep the current in-memory and on-disk copy untouched. Network/server failure is not a write.
        if (previous == null) Unit
    }

    private fun markSecurityCompleted(operation: AccountSecurityOperation) {
        _state.update {
            it.copy(
                lastSecurityCompletion = operation,
                securityCompletionSerial = it.securityCompletionSerial + 1
            )
        }
    }

    private fun handleSecurityFailure(
        session: AccountSession,
        failure: ApiResult.Failure,
        action: String
    ) {
        if (failure.kind == ApiFailureKind.UNAUTHORIZED) {
            sessionStore.clear()
            profileCache.clear()
            _state.update {
                it.copy(
                    session = SessionState.SignedOut("会话已失效，请重新登录"),
                    profile = null,
                    busy = false,
                    message = "会话已失效；已清除令牌与资料缓存，请重新登录",
                    passwordRecoveryHint = null,
                    lastSecurityCompletion = null
                )
            }
        } else {
            // A rejected security write is not a local update; keep the encrypted session and
            // the last confirmed profile/cache byte-for-byte unchanged.
            _state.update {
                it.copy(
                    busy = false,
                    message = "${action}失败：${failure.message}"
                )
            }
        }
    }

    private fun sameIdentity(profile: AccountProfile, session: AccountSession): Boolean =
        profile.serverUrl == session.serverUrl &&
            profile.userId.isNotBlank() &&
            profile.userId == session.user.id

    private companion object {
        const val CHECK_TIMEOUT_MILLIS = 5_000
        const val AUTH_TIMEOUT_MILLIS = 10_000
        const val REFRESH_TIMEOUT_MILLIS = 7_000
        const val LOGOUT_TIMEOUT_MILLIS = 3_000
        const val PROFILE_TIMEOUT_MILLIS = 10_000
    }
}
