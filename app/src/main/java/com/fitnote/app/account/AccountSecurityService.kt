package com.fitnote.app.account

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/** Owns verified email, username/password changes and password recovery. */
internal class AccountSecurityService(
    private val securityApi: AccountSecurityApi?,
    private val sessionStore: SecureSessionStore,
    private val profileCache: AccountProfileCacheStore,
    private val profiles: AccountProfileService,
    private val state: MutableStateFlow<AccountUiState>
) {
    suspend fun bindEmail(email: String, oldEmail: String, timeoutMillis: Int) {
        val newEmail = email.trim()
        AccountSecurityValidation.emailError(newEmail, "新邮箱")?.let { inputError ->
            state.update { it.copy(message = inputError, busy = false) }
            return
        }
        val session = authenticatedSession()
        if (session == null) {
            state.update { it.copy(message = "请先登录后再绑定邮箱", busy = false) }
            return
        }
        val api = securityApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持修改邮箱", busy = false) }
            return
        }
        val changing = session.user.emailBound || state.value.profile?.profile?.emailBound == true
        val previousEmail = oldEmail.trim()
        if (changing) {
            AccountSecurityValidation.emailError(previousEmail, "原绑定邮箱")?.let { inputError ->
                state.update {
                    it.copy(message = "更换邮箱需要验证原邮箱：$inputError", busy = false)
                }
                return
            }
            if (previousEmail.equals(newEmail, ignoreCase = true)) {
                state.update {
                    it.copy(message = "新邮箱不能与当前绑定邮箱相同", busy = false)
                }
                return
            }
        }
        state.update {
            it.copy(busy = true, message = if (changing) "正在更换邮箱…" else "正在绑定邮箱…")
        }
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
                if (!profiles.sameIdentity(confirmed, session) ||
                    confirmed.username.trim() != session.user.username ||
                    !confirmed.emailBound ||
                    !confirmed.emailMasked.trim().equals(
                        AccountSecurityValidation.maskEmail(newEmail),
                        ignoreCase = true
                    )
                ) {
                    state.update {
                        it.copy(
                            busy = false,
                            message = "服务器未确认邮箱变更，本机登录态和资料保持不变"
                        )
                    }
                    return
                }
                val previous = state.value.profile
                val avatar = previous
                    ?.takeIf { it.profile.avatarUrl == confirmed.avatarUrl }
                    ?.avatarBytes
                profiles.persistFreshProfile(
                    session,
                    confirmed,
                    avatar,
                    if (changing) "邮箱已更换" else "邮箱已绑定"
                )
                markSecurityCompleted(AccountSecurityOperation.UPDATE_EMAIL)
            }
            is ApiResult.Failure ->
                handleSecurityFailure(session, result, if (changing) "更换邮箱" else "绑定邮箱")
        }
    }

    suspend fun changeUsername(newUsername: String, email: String, timeoutMillis: Int) {
        val wanted = newUsername.trim()
        AccountSecurityValidation.newUsernameError(wanted)?.let { inputError ->
            state.update { it.copy(message = inputError, busy = false) }
            return
        }
        val session = authenticatedSession()
        if (session == null) {
            state.update { it.copy(message = "请先登录后再修改用户名", busy = false) }
            return
        }
        if (!session.user.emailBound) {
            state.update { it.copy(message = "请先绑定邮箱后再修改用户名", busy = false) }
            return
        }
        val confirmation = email.trim()
        AccountSecurityValidation.emailError(confirmation, "绑定邮箱")?.let { inputError ->
            state.update { it.copy(message = "修改用户名需要验证邮箱：$inputError", busy = false) }
            return
        }
        if (wanted == session.user.username) {
            state.update { it.copy(message = "新用户名不能与当前用户名相同", busy = false) }
            return
        }
        val api = securityApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持修改用户名", busy = false) }
            return
        }
        state.update { it.copy(busy = true, message = "正在修改用户名…") }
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
                if (!profiles.sameIdentity(confirmed, session) ||
                    confirmed.username.trim() != wanted ||
                    !confirmed.emailBound ||
                    !confirmed.emailMasked.trim().equals(
                        session.user.emailMasked,
                        ignoreCase = true
                    )
                ) {
                    state.update {
                        it.copy(
                            busy = false,
                            message = "服务器未确认用户名变更，本机登录态和资料保持不变"
                        )
                    }
                    return
                }
                val previous = state.value.profile
                val avatar = previous
                    ?.takeIf { it.profile.avatarUrl == confirmed.avatarUrl }
                    ?.avatarBytes
                profiles.persistFreshProfile(session, confirmed, avatar, "用户名已修改")
                markSecurityCompleted(AccountSecurityOperation.UPDATE_USERNAME)
            }
            is ApiResult.Failure -> handleSecurityFailure(session, result, "修改用户名")
        }
    }

    suspend fun changePassword(
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int
    ) {
        val session = authenticatedSession()
        if (session == null) {
            state.update { it.copy(message = "请先登录后再修改密码", busy = false) }
            return
        }
        if (!session.user.emailBound) {
            state.update { it.copy(message = "请先绑定邮箱后再修改密码", busy = false) }
            return
        }
        val confirmation = email.trim()
        val inputError = AccountSecurityValidation.emailError(confirmation, "绑定邮箱")
            ?: AccountSecurityValidation.passwordError(newPassword, confirmPassword)
        if (inputError != null) {
            state.update {
                it.copy(
                    message = if (confirmation.isEmpty()) "修改密码需要验证绑定邮箱：$inputError"
                    else inputError,
                    busy = false
                )
            }
            return
        }
        val api = securityApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持修改密码", busy = false) }
            return
        }
        state.update { it.copy(busy = true, message = "正在修改密码…") }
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
                state.update {
                    it.copy(busy = false, message = "密码已更新；当前登录会话仍然有效")
                }
                markSecurityCompleted(AccountSecurityOperation.UPDATE_PASSWORD)
            }
            is ApiResult.Failure -> handleSecurityFailure(session, result, "修改密码")
        }
    }

    suspend fun precheckPasswordRecovery(username: String, timeoutMillis: Int) {
        val wanted = username.trim()
        if (wanted.isEmpty()) {
            state.update { it.copy(message = "请输入要找回密码的用户名", busy = false) }
            return
        }
        val api = securityApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持找回密码", busy = false) }
            return
        }
        state.update { it.copy(busy = true, message = "正在查询账号…") }
        when (val result = api.precheckPasswordRecovery(state.value.serverUrl, wanted, timeoutMillis)) {
            is ApiResult.Success -> {
                val hint = result.value
                if (hint.username.trim() != wanted) {
                    state.update {
                        it.copy(
                            passwordRecoveryHint = null,
                            busy = false,
                            message = "服务器返回的账号与查询不一致，已拒绝显示找回信息"
                        )
                    }
                    return
                }
                state.update {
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
            is ApiResult.Failure -> state.update {
                it.copy(
                    passwordRecoveryHint = null,
                    busy = false,
                    message = "查询账号失败：${result.message}"
                )
            }
        }
    }

    suspend fun resetPassword(
        username: String,
        email: String,
        newPassword: String,
        confirmPassword: String,
        timeoutMillis: Int
    ) {
        val wanted = username.trim()
        val hint = state.value.passwordRecoveryHint
        if (wanted.isEmpty() || hint == null || hint.username != wanted) {
            state.update {
                it.copy(message = "请先查询要找回的账号，再验证绑定邮箱", busy = false)
            }
            return
        }
        if (!hint.emailBound) {
            state.update { it.copy(message = "该账号未绑定邮箱，无法自助找回密码", busy = false) }
            return
        }
        val confirmation = email.trim()
        val inputError = AccountSecurityValidation.emailError(confirmation, "绑定邮箱")
            ?: AccountSecurityValidation.passwordError(newPassword, confirmPassword)
        if (inputError != null) {
            state.update { it.copy(message = inputError, busy = false) }
            return
        }
        val api = securityApi
        if (api == null) {
            state.update { it.copy(message = "当前账号客户端不支持找回密码", busy = false) }
            return
        }
        state.update { it.copy(busy = true, message = "正在验证邮箱并重置密码…") }
        when (
            val result = api.resetPassword(
                state.value.serverUrl,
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
                state.update {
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
            is ApiResult.Failure -> state.update {
                it.copy(busy = false, message = "重置密码失败：${result.message}")
            }
        }
    }

    private fun authenticatedSession(): AccountSession? =
        (state.value.session as? SessionState.Authenticated)?.session

    private fun markSecurityCompleted(operation: AccountSecurityOperation) {
        state.update {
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
            state.update {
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
            // A rejected security write never mutates the last confirmed session or cache.
            state.update {
                it.copy(busy = false, message = "${action}失败：${failure.message}")
            }
        }
    }
}
