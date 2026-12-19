package com.fitnote.app

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.fitnote.app.backup.AndroidBackupFileAccess
import com.fitnote.app.backup.BACKUP_SHARE_CACHE_PATH
import com.fitnote.app.backup.BackupDirectoryFile
import com.fitnote.app.backup.BackupDirectoryManager
import com.fitnote.app.backup.BackupDirectoryStore
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.ParsedBackup
import com.fitnote.app.backup.PreparedBackup
import com.fitnote.app.backup.SharedPreferencesBackupDirectoryStore
import com.fitnote.app.backup.writeBackupShareFile
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.SettingsStore
import com.fitnote.app.data.TrainingPreferencesEntity
import com.fitnote.app.data.toEntity
import com.fitnote.app.data.toThemeSettings
import com.fitnote.app.platform.copyBackupText
import com.fitnote.app.platform.readClipboardText
import com.fitnote.app.trainingexport.TrainingCsvFileWriter
import com.fitnote.app.trainingexport.TrainingCsvService
import com.fitnote.app.trainingexport.trainingCsvFileName
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime

data class BackupDirectoryState(
    val treeUri: String? = null,
    val displayName: String? = null,
    val files: List<BackupDirectoryFile> = emptyList(),
    val loading: Boolean = false,
    val writable: Boolean = false,
    val error: String? = null
)

/**
 * Owns full/incremental files, backup directories, CSV and clipboard/share flows.
 * Portable template and training-text exchange lives in a separate coordinator.
 */
internal class BackupFileCoordinator(
    private val app: Application,
    private val db: AppDatabase,
    private val gateway: BackupGateway,
    private val localBackups: LocalBackupUseCases,
    private val scope: CoroutineScope,
    private val reconcileSessions: suspend () -> Unit,
    private val notify: (String) -> Unit,
    val busy: MutableStateFlow<Boolean>
) {
    private val trainingCsv = TrainingCsvService(db)
    private val backupFileAccess = AndroidBackupFileAccess(app)
    private val backupDirectoryManager = BackupDirectoryManager(backupFileAccess)
    private val backupDirectoryStore: BackupDirectoryStore =
        SharedPreferencesBackupDirectoryStore(app)
    private val backupMutex = Mutex()

    val pendingImport = MutableStateFlow<ParsedBackup?>(null)
    val backupDirectory = MutableStateFlow(BackupDirectoryState())
    val localBackupProgress = MutableStateFlow<Float?>(null)
    val localBackupFailed = MutableStateFlow(false)

    private suspend fun <T> backupOperation(block: suspend () -> T): Result<T> =
        backupMutex.withLock {
            busy.value = true
            try {
                Result.success(block())
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                Result.failure(error)
            } finally {
                busy.value = false
            }
        }

    fun restoreSavedDirectory() {
        scope.launch(Dispatchers.IO) {
            backupOperation {
                backupDirectoryStore.readTreeUri()?.let(::scanBackupDirectoryNow)
            }
        }
    }

    fun importPreview(uri: Uri) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                pendingImport.value = null
                val input = app.contentResolver.openInputStream(uri)
                    ?: error("无法读取所选文件")
                val bytes = input.use { stream ->
                    val output = ByteArrayOutputStream()
                    val buffer = ByteArray(8 * 1024)
                    var total = 0
                    while (true) {
                        val count = stream.read(buffer)
                        if (count < 0) break
                        total += count
                        if (total > BackupDirectoryManager.MAX_BACKUP_BYTES) {
                            error(BackupDirectoryManager.TOO_LARGE)
                        }
                        output.write(buffer, 0, count)
                    }
                    output.toByteArray()
                }
                val parsed = gateway.preview(bytes.decodeToString(throwOnInvalidSequence = true))
                pendingImport.value = parsed
            }
        }
        result.exceptionOrNull()?.let {
            notify("备份文件校验失败，本地数据未改变：${it.message ?: "格式无效"}")
        }
    }

    fun previewBackupText(text: String) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                pendingImport.value = null
                if (text.isBlank()) error("请先粘贴或输入完整备份 JSON")
                val parsed = gateway.preview(text)
                pendingImport.value = parsed
            }
        }
        result.exceptionOrNull()?.let {
            notify("备份文本校验失败，本地数据未改变：${it.message ?: "格式无效"}")
        }
    }

    fun previewDirectoryBackup(documentUri: String) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                pendingImport.value = null
                val listed = backupDirectory.value.files.firstOrNull {
                    it.valid && it.documentUri == documentUri
                } ?: error("该文件不在当前有效备份列表中，请重新扫描")
                val parsed = gateway.preview(backupDirectoryManager.readSnapshot(listed.documentUri))
                pendingImport.value = parsed
            }
        }
        result.exceptionOrNull()?.let {
            notify("无法预览该备份，本地数据未改变：${it.message ?: "读取或校验失败"}")
        }
    }

    fun selectBackupDirectory(uri: Uri) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val treeUri = uri.toString()
                val writable = backupDirectoryManager.persistTreePermission(treeUri)
                val listing = backupDirectoryManager.scan(treeUri)
                backupDirectoryStore.writeTreeUri(treeUri)
                BackupDirectoryState(
                    treeUri = treeUri,
                    displayName = listing.displayName,
                    files = listing.files,
                    writable = writable,
                    error = null
                ).also { backupDirectory.value = it }
            }
        }
        result.fold(
            onSuccess = { state ->
                notify(
                    "已选择备份目录：${state.displayName ?: "已选目录"}，" +
                        "识别 ${state.files.count { it.valid }} 份有效备份"
                )
            },
            onFailure = { notify("无法使用所选备份目录：${it.message ?: "权限或存储错误"}") }
        )
    }

    fun scanBackupDirectory() {
        val treeUri = backupDirectory.value.treeUri
        if (treeUri == null) {
            notify("请先选择备份目录")
            return
        }
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                backupOperation { scanBackupDirectoryNow(treeUri) }
            }
            result.fold(
                onSuccess = {
                    val state = backupDirectory.value
                    state.error?.let { notify("扫描备份目录失败：$it") }
                        ?: notify("已重新扫描：识别 ${state.files.count { it.valid }} 份有效备份")
                },
                onFailure = { notify("扫描备份目录失败：${it.message ?: "无法读取目录"}") }
            )
        }
    }

    private fun scanBackupDirectoryNow(treeUri: String) {
        backupDirectory.value = backupDirectory.value.copy(treeUri = treeUri, loading = true, error = null)
        runCatching { backupDirectoryManager.scan(treeUri) }.fold(
            onSuccess = { listing ->
                backupDirectory.value = BackupDirectoryState(
                    treeUri = treeUri,
                    displayName = listing.displayName,
                    files = listing.files,
                    writable = backupDirectoryManager.hasWritePermission(treeUri)
                )
            },
            onFailure = { error ->
                backupDirectory.value = backupDirectory.value.copy(
                    treeUri = treeUri,
                    loading = false,
                    writable = backupDirectoryManager.hasWritePermission(treeUri),
                    error = error.message ?: "无法读取目录"
                )
            }
        )
    }

    fun deleteLocalBackup(documentUri: String) = scope.launch {
        val treeUri = backupDirectory.value.treeUri
        if (treeUri == null) {
            notify("请先选择备份目录")
            return@launch
        }
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                if (!backupDirectoryManager.hasWritePermission(treeUri)) {
                    error("所选目录只授予读取权限，无法删除备份文件")
                }
                val target = backupDirectory.value.files.firstOrNull { it.documentUri == documentUri }
                    ?: error("该文件已不在当前备份列表中，请先刷新")
                backupDirectoryManager.delete(target.documentUri)
                val listing = backupDirectoryManager.scan(treeUri)
                backupDirectory.value = BackupDirectoryState(
                    treeUri = treeUri,
                    displayName = listing.displayName,
                    files = listing.files,
                    writable = true
                )
                target.name
            }
        }
        result.fold(
            onSuccess = { name -> notify("已删除本地备份：$name") },
            onFailure = { notify("删除本地备份失败：${it.message ?: "无法删除文件"}") }
        )
    }

    fun saveBackupToDirectory() = scope.launch {
        val treeUri = backupDirectory.value.treeUri
        if (treeUri == null) {
            notify("请先选择备份目录")
            return@launch
        }
        localBackupFailed.value = false
        localBackupProgress.value = 0.04f
        val result = try {
            withContext(Dispatchers.IO) {
                backupOperation {
                    if (!backupDirectoryManager.hasWritePermission(treeUri)) {
                        error("所选目录只授予读取权限，请重新选择并允许保存")
                    }
                    localBackupProgress.value = 0.16f
                    val prepared = localBackups.prepareFull()
                    localBackupProgress.value = 0.46f
                    val document = backupDirectoryManager.writeSnapshot(
                        treeUri,
                        prepared.content,
                        System.currentTimeMillis()
                    )
                    localBackupProgress.value = 0.82f
                    localBackups.recordSuccessfulBackup(prepared)
                    localBackupProgress.value = 0.92f
                    val refresh = runCatching { backupDirectoryManager.scan(treeUri) }
                    refresh.onSuccess { listing ->
                        backupDirectory.value = BackupDirectoryState(
                            treeUri = treeUri,
                            displayName = listing.displayName,
                            files = listing.files,
                            writable = true
                        )
                    }.onFailure { error ->
                        backupDirectory.value = backupDirectory.value.copy(
                            loading = false,
                            error = error.message ?: "无法重新读取目录"
                        )
                    }
                    document.name to refresh.isFailure
                }
            }
        } finally {
            localBackupProgress.value = null
        }
        result.fold(
            onSuccess = { (name, refreshFailed) ->
                localBackupFailed.value = false
                notify(
                    if (refreshFailed) "完整备份已保存到目录：$name；目录刷新失败，请重新扫描"
                    else "完整备份已保存到目录：$name"
                )
            },
            onFailure = {
                localBackupFailed.value = true
                notify("保存备份失败，本地训练数据未改变：${it.message ?: "写入错误"}")
            }
        )
    }

    fun cancelImport() {
        pendingImport.value = null
    }

    fun confirmImport(overwrite: Boolean) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val parsed = pendingImport.value ?: error("没有等待确认的备份")
                gateway.restore(parsed, overwrite)
                pendingImport.value = null
                parsed
            }
        }
        result.fold(
            onSuccess = { parsed ->
                notify(
                    "已${if (overwrite && parsed.summary.isFull) "覆盖恢复" else "按日期合并"}：" +
                        "${parsed.summary.days} 个有效日（文件共 ${parsed.summary.rawDayKeys} 个日期键）、" +
                        "${parsed.summary.entries} 条组记录"
                )
                reconcileSessions()
            },
            onFailure = { notify("导入失败，原有数据未改变：${it.message ?: "写入错误"}") }
        )
    }

    fun exportTo(
        uri: Uri,
        backupType: String = "full",
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val prepared = localBackups.prepare(backupType)
                app.contentResolver.openOutputStream(uri)
                    ?.bufferedWriter(Charsets.UTF_8)?.use { it.write(prepared.content) }
                    ?: error("无法打开导出位置")
                localBackups.recordSuccessfulBackup(prepared)
                prepared
            }
        }
        result.fold(
            onSuccess = { prepared ->
                notify(if (prepared.incremental) "增量备份已导出，仅包含新增或变更日期" else "兼容备份已导出")
                onDone(true, null)
            },
            onFailure = {
                notify("导出失败：${it.message ?: "写入错误"}")
                onDone(false, it.message ?: "导出失败")
            }
        )
    }

    fun prepareTrainingCsvExport(onReady: (String?) -> Unit) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                trainingCsv.exportRecent(LocalDate.now())
                    .takeIf { it.hasData }
                    ?.let { trainingCsvFileName(LocalDateTime.now()) }
            }
        }
        result.fold(
            onSuccess = { fileName ->
                if (fileName == null) notify("最近 90 天没有可导出的训练数据")
                onReady(fileName)
            },
            onFailure = {
                notify("检查训练导出数据失败：${it.message ?: "读取错误"}")
                onReady(null)
            }
        )
    }

    fun exportTrainingCsv(uri: Uri, onDone: (Result<Int>) -> Unit = {}) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val document = trainingCsv.exportRecent(LocalDate.now())
                if (!document.hasData) {
                    runCatching { app.contentResolver.delete(uri, null, null) }
                    error("最近 90 天没有可导出的训练数据")
                }
                TrainingCsvFileWriter().write(
                    openOutput = { app.contentResolver.openOutputStream(uri, "w") },
                    bytes = document.encodedBytes(),
                    cleanup = { runCatching { app.contentResolver.delete(uri, null, null) } }
                ).getOrThrow()
                document.dataRows
            }
        }
        result.fold(
            onSuccess = { rows -> notify("训练 CSV 已导出：$rows 行数据") },
            onFailure = { notify("CSV 导出失败，训练数据未改变：${it.message ?: "写入错误"}") }
        )
        onDone(result)
    }

    fun copyBackupToClipboard(onDone: (Result<Unit>) -> Unit = {}) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val prepared = localBackups.prepareFull()
                copyBackupText(app, prepared.content)
                localBackups.recordSuccessfulBackup(prepared)
            }
        }
        result.exceptionOrNull()?.let { notify("复制失败：${it.message ?: "剪贴板不可用"}") }
        onDone(result)
    }

    fun pasteBackupFromClipboard(onReady: (Result<String?>) -> Unit = {}) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation { readClipboardText(app) }
        }
        result.exceptionOrNull()?.let { notify("无法读取剪贴板：${it.message ?: "没有访问权限"}") }
        onReady(result)
    }

    fun prepareShareBackup(onReady: (Result<Uri>) -> Unit) = scope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val directory = File(app.cacheDir, BACKUP_SHARE_CACHE_PATH)
                val prepared = localBackups.prepareFull()
                val file = writeBackupShareFile(directory, prepared.content, System.currentTimeMillis())
                localBackups.recordSuccessfulBackup(prepared)
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            }
        }
        result.exceptionOrNull()?.let { notify("生成分享文件失败：${it.message ?: "导出错误"}") }
        onReady(result)
    }

}
