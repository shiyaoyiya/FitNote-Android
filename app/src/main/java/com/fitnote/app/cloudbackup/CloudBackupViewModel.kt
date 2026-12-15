package com.fitnote.app.cloudbackup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CloudBackupViewModel(app: Application) : AndroidViewModel(app) {
    private val gateway = BackupGateway(AppDatabase.get(app))
    private var invalidateSession: suspend (AccountSession, String) -> Unit = { _, _ -> }
    private val controller = CloudBackupController(
        api = HttpCloudBackupApi(),
        exportBackup = { withContext(Dispatchers.IO) { gateway.export() } },
        onSessionExpired = { session, reason -> invalidateSession(session, reason) }
    )
    val state = controller.state

    fun syncAccount(
        serverUrl: String,
        session: SessionState,
        onSessionExpired: suspend (AccountSession, String) -> Unit = invalidateSession
    ) {
        invalidateSession = onSessionExpired
        if (controller.updateAccount(serverUrl, session)) {
            viewModelScope.launch { controller.refresh() }
        }
    }

    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun search(query: String) = viewModelScope.launch { controller.search(query) }
    fun nextPage() = viewModelScope.launch { controller.nextPage() }
    fun previousPage() = viewModelScope.launch { controller.previousPage() }
    fun upload(note: String) = viewModelScope.launch { controller.upload(note) }
    fun retryUpload() = viewModelScope.launch { controller.retryUpload() }
}
