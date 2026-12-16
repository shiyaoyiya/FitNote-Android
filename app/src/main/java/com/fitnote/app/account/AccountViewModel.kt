package com.fitnote.app.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.flow.SharingStarted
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
        viewModelScope.launch { repository.restoreSession() }
    }

    fun saveServer(value: String) = viewModelScope.launch { repository.saveServer(value) }
    fun saveAndCheck(value: String) = viewModelScope.launch {
        if (repository.saveServer(value)) repository.checkConnection()
    }
    fun checkConnection() = viewModelScope.launch { repository.checkConnection() }
    fun register(username: String, password: String, confirmPassword: String) =
        viewModelScope.launch { repository.register(username, password, confirmPassword) }

    fun login(username: String, password: String) =
        viewModelScope.launch { repository.login(username, password) }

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
}
