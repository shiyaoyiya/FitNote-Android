package com.fitnote.app.feedback

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountUrl
import com.fitnote.app.account.AndroidAccountSettingsStore
import com.fitnote.app.account.AndroidSecureSessionStore
import kotlinx.coroutines.launch

class FeedbackViewModel(app: Application) : AndroidViewModel(app) {
    private val settings = AndroidAccountSettingsStore(app)
    private val sessions = AndroidSecureSessionStore(app)
    private val repository = FeedbackRepository(
        api = HttpFeedbackApi(),
        serverProvider = {
            AccountUrl.normalize(settings.readServerUrl()).getOrDefault(settings.readServerUrl())
        },
        sessionProvider = { sessions.read() },
        pendingStore = AndroidFeedbackPendingStore(app)
    )

    val state = repository.state

    fun onIdentityChanged(identity: String?) {
        if (repository.onIdentityChanged(identity) && identity != null) refresh()
    }

    fun updateCategory(code: Int) = repository.updateCategory(code)
    fun updateTitle(value: String) = repository.updateTitle(value)
    fun updateContent(value: String) = repository.updateContent(value)
    fun submit() = viewModelScope.launch { repository.submit() }
    fun verifyUncertainSubmission() = viewModelScope.launch { repository.verifyUncertainSubmission() }
    fun refresh() = viewModelScope.launch { repository.refresh() }
    fun loadMore() = viewModelScope.launch { repository.loadMore() }
}
