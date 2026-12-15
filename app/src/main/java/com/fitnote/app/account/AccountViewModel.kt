package com.fitnote.app.account

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.launch

class AccountViewModel(app: Application) : AndroidViewModel(app) {
    private val repository = AccountRepository(
        api = HttpAccountApi(),
        settingsStore = AndroidAccountSettingsStore(app),
        sessionStore = AndroidSecureSessionStore(app)
    )
    val state = repository.state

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

    suspend fun invalidateCloudSession(expected: AccountSession, reason: String) {
        repository.invalidateSessionIfCurrent(expected, reason)
    }
}
