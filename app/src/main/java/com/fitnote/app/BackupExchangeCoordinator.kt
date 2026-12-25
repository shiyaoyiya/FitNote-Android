package com.fitnote.app

import android.app.Application
import android.net.Uri
import com.fitnote.app.backup.AutoBackupStore
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.TemplateImportRequest
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow

/**
 * Stable facade for backup/exchange UI flows. File backup and portable
 * template/training-text exchange have separate coordinators and share only busy state.
 */
internal class BackupExchangeCoordinator(
    app: Application,
    db: AppDatabase,
    gateway: BackupGateway,
    localBackups: LocalBackupUseCases,
    autoBackupStore: AutoBackupStore,
    scope: CoroutineScope,
    reconcileSessions: suspend () -> Unit,
    notify: (String) -> Unit
) {
    val busy = MutableStateFlow(false)
    private val files = BackupFileCoordinator(
        app, db, gateway, localBackups, autoBackupStore, scope, reconcileSessions, notify, busy
    )
    private val portable = PortableExchangeCoordinator(
        app, db, scope, busy, reconcileSessions, notify
    )

    val pendingImport get() = files.pendingImport
    val backupDirectory get() = files.backupDirectory
    val localBackupProgress get() = files.localBackupProgress
    val localBackupFailed get() = files.localBackupFailed
    val pendingTemplateExchange get() = portable.pendingTemplateExchange
    val pendingTrainingText get() = portable.pendingTrainingText

    fun restoreSavedDirectory() = files.restoreSavedDirectory()
    fun importPreview(uri: Uri) = files.importPreview(uri)
    fun previewBackupText(text: String) = files.previewBackupText(text)
    fun previewDirectoryBackup(documentUri: String) = files.previewDirectoryBackup(documentUri)
    fun selectBackupDirectory(uri: Uri) = files.selectBackupDirectory(uri)
    fun scanBackupDirectory() = files.scanBackupDirectory()
    fun loadMoreBackupDirectory() = files.loadMoreDirectory()
    fun saveBackupToDirectory() = files.saveBackupToDirectory()
    suspend fun writeAutoBackupSnapshot(json: String, nowMillis: Long): AutoLocalBackupResult =
        files.writeAutoBackupSnapshot(json, nowMillis)
    fun deleteLocalBackup(documentUri: String) = files.deleteLocalBackup(documentUri)
    fun cancelImport() = files.cancelImport()
    fun confirmImport(overwrite: Boolean) = files.confirmImport(overwrite)
    fun exportTo(
        uri: Uri,
        backupType: String = "full",
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) = files.exportTo(uri, backupType, onDone)
    fun prepareTrainingCsvExport(onReady: (String?) -> Unit) =
        files.prepareTrainingCsvExport(onReady)
    fun exportTrainingCsv(uri: Uri, onDone: (Result<Int>) -> Unit = {}) =
        files.exportTrainingCsv(uri, onDone)
    fun copyBackupToClipboard(onDone: (Result<Unit>) -> Unit = {}) =
        files.copyBackupToClipboard(onDone)
    fun pasteBackupFromClipboard(onReady: (Result<String?>) -> Unit = {}) =
        files.pasteBackupFromClipboard(onReady)
    fun prepareShareBackup(onReady: (Result<Uri>) -> Unit) = files.prepareShareBackup(onReady)

    fun previewTemplateExchange(uri: Uri) = portable.previewTemplateExchange(uri)
    fun previewTemplateExchangeText(text: String) = portable.previewTemplateExchangeText(text)
    fun cancelTemplateExchange() = portable.cancelTemplateExchange()
    fun previewTrainingText(date: String, text: String) = portable.previewTrainingText(date, text)
    fun cancelTrainingTextImport() = portable.cancelTrainingTextImport()
    fun confirmTrainingTextImport(request: TrainingTextImportRequest) =
        portable.confirmTrainingTextImport(request)
    fun copyTrainingText(date: String, onReady: (String?) -> Unit) =
        portable.copyTrainingText(date, onReady)
    fun confirmTemplateExchange(request: TemplateImportRequest, onDone: (Boolean) -> Unit = {}) =
        portable.confirmTemplateExchange(request, onDone)
    fun loadTemplateExportText(templateIds: Set<String>, onReady: (String?) -> Unit) =
        portable.loadTemplateExportText(templateIds, onReady)
    fun exportTemplatesTo(uri: Uri, templateIds: Set<String>) =
        portable.exportTemplatesTo(uri, templateIds)
}
