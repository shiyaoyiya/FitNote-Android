package com.fitnote.app.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class AccountViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = AccountRepository(
        api = HttpAccountApi(),
        settingsStore = AndroidAccountSettingsStore(app),
        sessionStore = AndroidSecureSessionStore(app),
        profileCache = AndroidAccountProfileCache(app)
    )
    val state = repository.state
    private val loginPrefs = app.getSharedPreferences("fitnote_login_prefs", android.content.Context.MODE_PRIVATE)
    private val rememberedStore = AndroidRememberedCredentialStore(app)
    private val _rememberMe = MutableStateFlow(loginPrefs.getBoolean("remember_me", true))
    val rememberMe: StateFlow<Boolean> = _rememberMe.asStateFlow()
    private val _rememberPassword = MutableStateFlow(loginPrefs.getBoolean("remember_password", true))
    val rememberPassword: StateFlow<Boolean> = _rememberPassword.asStateFlow()
    private val _savedCredential = MutableStateFlow<RememberedCredential?>(null)
    val savedCredential: StateFlow<RememberedCredential?> = _savedCredential.asStateFlow()
    private val dao = AppDatabase.get(app).dao()
    val trainingTotals = combine(
        dao.observeEntries(),
        dao.observeStages(),
        dao.observeActions(),
        dao.observeDays(),
        dao.observeDayTemplates()
    ) { entries, stages, actions, days, dayTemplates ->
        ProfileTrainingTotalsCalculator.calculate(entries, stages, actions, days, dayTemplates)
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        ProfileTrainingTotals(trainingDays = 0, volumeKg = 0.0)
    )

    init {
        // Keystore 解密（记住的账号密码 / 登录会话）可能耗时几十到几百毫秒，绝不能放在主线程：
        // 之前这两次同步解密发生在 FitNoteRoot 首帧组合里，直接拉长了冷启动白屏和首屏卡顿。
        viewModelScope.launch(Dispatchers.IO) {
            _savedCredential.value = runCatching { rememberedStore.read() }.getOrNull()
            runCatching { repository.restoreSession() }
        }
    }

    fun saveServer(value: String) = viewModelScope.launch { repository.saveServer(value) }
    fun saveAndCheck(value: String) = viewModelScope.launch {
        if (repository.saveServer(value)) repository.checkConnection()
    }
    fun checkConnection() = viewModelScope.launch { repository.checkConnection() }
    fun register(username: String, password: String, confirmPassword: String, email: String) =
        viewModelScope.launch { repository.register(username, password, confirmPassword, email) }

    fun setRememberMe(value: Boolean) {
        _rememberMe.value = value
        loginPrefs.edit().putBoolean("remember_me", value).apply()
    }

    fun setRememberPassword(value: Boolean) {
        _rememberPassword.value = value
        loginPrefs.edit().putBoolean("remember_password", value).apply()
        if (!value) {
            rememberedStore.clear()
            _savedCredential.value = null
        }
    }

    fun login(username: String, password: String) = viewModelScope.launch {
        val trimmed = username.trim()
        repository.login(trimmed, password)
        if (repository.state.value.session is SessionState.Authenticated) {
            val remembered = when {
                _rememberPassword.value -> RememberedCredential(trimmed, password)
                _rememberMe.value -> RememberedCredential(trimmed, null)
                else -> null
            }
            if (remembered != null) rememberedStore.write(remembered) else rememberedStore.clear()
            _savedCredential.value = remembered
        }
    }

    fun logout() = viewModelScope.launch { repository.logout() }
    fun refreshProfile() = viewModelScope.launch { repository.refreshProfile() }
    fun updateNickname(value: String) = viewModelScope.launch { repository.updateNickname(value) }
    fun uploadAvatar(bytes: ByteArray, contentType: String, filename: String) =
        viewModelScope.launch { repository.uploadAvatar(AvatarUpload(bytes, contentType, filename)) }
    fun bindEmail(email: String, oldEmail: String) =
        viewModelScope.launch { repository.bindEmail(email, oldEmail) }
    fun changeUsername(newUsername: String, email: String) =
        viewModelScope.launch { repository.changeUsername(newUsername, email) }
    fun changePassword(email: String, newPassword: String, confirmPassword: String) =
        viewModelScope.launch { repository.changePassword(email, newPassword, confirmPassword) }
    fun precheckPasswordRecovery(username: String) =
        viewModelScope.launch { repository.precheckPasswordRecovery(username) }
    fun resetPassword(username: String, email: String, newPassword: String, confirmPassword: String) =
        viewModelScope.launch {
            repository.resetPassword(username, email, newPassword, confirmPassword)
        }

    suspend fun invalidateCloudSession(expected: AccountSession, reason: String) {
        repository.invalidateSessionIfCurrent(expected, reason)
    }

    /** 业务请求报 401 时先续期再决定是否退出登录，不再直接清掉本地会话。 */
    suspend fun revalidateCloudSession(expected: AccountSession, reason: String): Boolean =
        repository.revalidateSession(expected, reason)

    /** 回到前台 / 进入账号页时检查并续期；冷启动待重新验证的会话也会自动重试恢复。 */
    suspend fun ensureSessionFresh() {
        repository.ensureSessionFresh()
    }
}
