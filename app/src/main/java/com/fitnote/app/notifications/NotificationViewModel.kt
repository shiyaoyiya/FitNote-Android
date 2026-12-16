package com.fitnote.app.notifications

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.SessionState
import kotlinx.coroutines.launch

class NotificationViewModel(app: Application) : AndroidViewModel(app) {
    private var invalidateSession: suspend (AccountSession, String) -> Unit = { _, _ -> }
    private val controller = NotificationController(
        api = HttpNotificationApi(),
        resolver = AndroidNotificationTargetResolver(),
        onSessionExpired = { session, reason -> invalidateSession(session, reason) }
    )
    val state = controller.state

    fun bindAccount(
        serverUrl: String,
        session: SessionState,
        onSessionExpired: suspend (AccountSession, String) -> Unit
    ) {
        invalidateSession = onSessionExpired
        if (controller.updateAccount(serverUrl, session)) {
            viewModelScope.launch { controller.refresh() }
        }
    }

    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun loadMore() = viewModelScope.launch { controller.loadMore() }
    fun markAllRead() = viewModelScope.launch { controller.markAllRead() }
    fun open(item: NotificationItem) = viewModelScope.launch { controller.open(item) }
    fun dismissDetail() = controller.dismissDetail()
    fun navigationConsumed(serial: Long) = controller.navigationConsumed(serial)
}
