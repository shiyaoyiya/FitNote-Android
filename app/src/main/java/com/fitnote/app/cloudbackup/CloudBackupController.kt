package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.ParsedBackup
import com.fitnote.app.backup.PreparedBackup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Public facade for the cloud backup feature. Credential scope and each independent
 * state machine live in dedicated coordinators behind this stable API.
 */
class CloudBackupController(
    api: CloudBackupApi,
    exportBackup: suspend () -> String,
    clock: () -> Long = System::currentTimeMillis,
    pageSize: Int = 10,
    listTimeoutMillis: Int = 10_000,
    uploadTimeoutMillis: Int = 30_000,
    private val onSessionExpired: suspend (AccountSession, String) -> Unit = { _, _ -> },
    previewBackup: suspend (String) -> ParsedBackup = BackupFormat::parse,
    restoreBackup: suspend (ParsedBackup, Boolean) -> Unit = { _, _ -> },
    downloadTimeoutMillis: Int = 30_000,
    exportIncrementalBackup: suspend () -> PreparedBackup = {
        error("此环境未配置增量备份生成器")
    },
    onBackupSucceeded: suspend (String) -> Unit = {}
) {
    private val _state = MutableStateFlow(CloudBackupUiState())
    val state: StateFlow<CloudBackupUiState> = _state.asStateFlow()

    private val credentials = CloudCredentialGuard()
    private val listCoordinator = CloudBackupListCoordinator(
        api = api,
        state = _state,
        credentials = credentials,
        pageSize = pageSize,
        timeoutMillis = listTimeoutMillis,
        expireCredential = ::expireCredential
    )
    private val restoreCoordinator = CloudBackupRestoreCoordinator(
        api = api,
        state = _state,
        credentials = credentials,
        timeoutMillis = downloadTimeoutMillis,
        previewBackup = previewBackup,
        restoreBackup = restoreBackup,
        expireCredential = ::expireCredential
    )
    private val uploadCoordinator = CloudBackupUploadCoordinator(
        api = api,
        state = _state,
        credentials = credentials,
        exportBackup = exportBackup,
        exportIncrementalBackup = exportIncrementalBackup,
        clock = clock,
        timeoutMillis = uploadTimeoutMillis,
        onBackupSucceeded = onBackupSucceeded,
        expireCredential = ::expireCredential,
        refreshList = { listCoordinator.loadPage(page = 1, query = _state.value.query) }
    )
    private val deleteCoordinator = CloudBackupDeleteCoordinator(
        api = api,
        state = _state,
        credential = credentials::current,
        generation = credentials::generation,
        timeoutMillis = downloadTimeoutMillis,
        expireCredential = ::expireCredential,
        reloadPage = { page, query -> listCoordinator.loadPage(page, query) },
        failureMessage = ::cloudDeleteFailureMessage,
        isMissingTarget = ::isMissingCloudTarget
    )

    /**
     * Returns true only when a newly authenticated account should trigger an initial list request.
     * Tokens stay in private controller state and never enter UI state, Room or a backup.
     */
    @Synchronized
    fun updateAccount(serverUrl: String, session: SessionState): Boolean {
        val normalized = serverUrl.trim().trimEnd('/')
        val authenticated = session as? SessionState.Authenticated
        val next = authenticated?.let { CloudCredential(normalized, it.session) }
        if (next == credentials.current() && normalized == _state.value.serverUrl) return false
        listCoordinator.invalidate()
        restoreCoordinator.invalidate()
        uploadCoordinator.invalidate()
        deleteCoordinator.invalidate()
        credentials.replace(next)
        _state.value = CloudBackupUiState(
            serverUrl = normalized,
            list = if (next == null) CloudListState.SignedOut else CloudListState.Loading
        )
        return next != null
    }

    suspend fun refresh() = listCoordinator.refresh()
    suspend fun search(query: String) = listCoordinator.search(query)
    suspend fun nextPage() = listCoordinator.nextPage()
    suspend fun previousPage() = listCoordinator.previousPage()

    suspend fun download(record: CloudBackupRecord) = restoreCoordinator.download(record)
    fun cancelRestore() = restoreCoordinator.cancelRestore()
    suspend fun confirmRestore(overwrite: Boolean) = restoreCoordinator.confirmRestore(overwrite)
    suspend fun retryRestore() = restoreCoordinator.retryRestore()

    fun requestDelete(record: CloudBackupRecord) = deleteCoordinator.request(record)
    fun cancelDelete() = deleteCoordinator.cancel()
    suspend fun confirmDelete() = deleteCoordinator.confirm()
    suspend fun retryDelete() = deleteCoordinator.retry()

    suspend fun upload(note: String) = uploadCoordinator.upload(note)
    suspend fun uploadIncremental(note: String) = uploadCoordinator.uploadIncremental(note)
    suspend fun retryUpload() = uploadCoordinator.retryUpload()

    private suspend fun expireCredential(credential: CloudCredential, expectedGeneration: Long) {
        credentials.expire(credential, expectedGeneration, onSessionExpired)
    }
}
