package com.fitnote.app.cloudbackup

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.AutoBackupStore
import com.fitnote.app.backup.BackupContentFingerprint
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.FileBackupBaselineStore
import com.fitnote.app.backup.IncrementalBackupService
import com.fitnote.app.backup.autoBackupAccountKey
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.Job
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class CloudBackupViewModel(app: Application) : AndroidViewModel(app) {
    private val gateway = BackupGateway(AppDatabase.get(app))
    private val autoBackupStore = AutoBackupStore(app)
    @Volatile
    private var currentAccountKey: String? = null
    private val incrementalBackups = IncrementalBackupService(
        exportFull = { gateway.export() },
        baselineStore = FileBackupBaselineStore(File(app.filesDir, "backups/last-successful-baseline.json"))
    )
    private var invalidateSession: suspend (AccountSession, String) -> Unit = { _, _ -> }
    private val controller = CloudBackupController(
        api = HttpCloudBackupApi(),
        exportBackup = { withContext(Dispatchers.IO) { gateway.export() } },
        onSessionExpired = { session, reason -> invalidateSession(session, reason) },
        previewBackup = { text ->
            withContext(Dispatchers.Default) { gateway.preview(text) }
        },
        restoreBackup = { parsed, overwrite ->
            withContext(Dispatchers.IO) { gateway.restore(parsed, overwrite) }
        },
        exportIncrementalBackup = { withContext(Dispatchers.IO) { incrementalBackups.prepareIncremental() } },
        onBackupSucceeded = { snapshot ->
            withContext(Dispatchers.IO) {
                incrementalBackups.recordSuccessfulBackup(snapshot)
                // 手动上传成功：更新该账号的内容对比基准，之后没新内容时自动检查不会重复上传。
                val key = currentAccountKey
                if (key != null) {
                    autoBackupStore.markCloudSuccess(
                        java.time.LocalDate.now().toString(),
                        System.currentTimeMillis(),
                        key,
                        manual = true,
                        fingerprint = runCatching { BackupContentFingerprint.of(snapshot) }.getOrNull()
                    )
                }
            }
        }
    )
    val state = controller.state
    private var downloadJob: Job? = null

    fun syncAccount(
        serverUrl: String,
        session: SessionState,
        onSessionExpired: suspend (AccountSession, String) -> Unit = invalidateSession
    ) {
        invalidateSession = onSessionExpired
        currentAccountKey = (session as? SessionState.Authenticated)?.session?.let {
            autoBackupAccountKey(serverUrl, it)
        }
        if (controller.updateAccount(serverUrl, session)) {
            viewModelScope.launch { controller.refresh() }
        }
    }

    fun refresh() = viewModelScope.launch { controller.refresh() }
    fun focusRecord(label: String) {
        val query = label.trim()
        if (query.isNotEmpty()) viewModelScope.launch { controller.search(query) }
    }
    fun search(query: String) = viewModelScope.launch { controller.search(query) }
    fun nextPage() = viewModelScope.launch { controller.nextPage() }
    fun previousPage() = viewModelScope.launch { controller.previousPage() }
    fun upload(note: String) = viewModelScope.launch { controller.upload(note) }
    fun uploadIncremental(note: String) = viewModelScope.launch { controller.uploadIncremental(note) }
    fun retryUpload() = viewModelScope.launch { controller.retryUpload() }
    fun download(record: CloudBackupRecord) {
        downloadJob?.cancel()
        downloadJob = viewModelScope.launch { controller.download(record) }
    }

    fun cancelRestore() {
        downloadJob?.cancel()
        downloadJob = null
        controller.cancelRestore()
    }

    fun confirmRestore(overwrite: Boolean) = viewModelScope.launch {
        controller.confirmRestore(overwrite)
    }

    fun retryRestore() = viewModelScope.launch { controller.retryRestore() }
    fun requestDelete(record: CloudBackupRecord) = controller.requestDelete(record)
    fun cancelDelete() = controller.cancelDelete()
    fun confirmDelete() = viewModelScope.launch { controller.confirmDelete() }
    fun retryDelete() = viewModelScope.launch { controller.retryDelete() }
}
