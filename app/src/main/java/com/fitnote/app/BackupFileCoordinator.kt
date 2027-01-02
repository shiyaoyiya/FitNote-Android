package com.fitnote.app

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.room.withTransaction
import com.fitnote.app.backup.AndroidBackupFileAccess
import com.fitnote.app.backup.AUTO_BACKUP_KEEP
import com.fitnote.app.backup.AutoBackupStore
import com.fitnote.app.backup.BACKUP_SHARE_CACHE_PATH
import com.fitnote.app.backup.BackupContentFingerprint
import com.fitnote.app.backup.BackupDirectoryDocument
import com.fitnote.app.backup.BackupDirectoryFile
import com.fitnote.app.backup.BackupDirectoryManager
import com.fitnote.app.backup.BackupDirectoryStore
import com.fitnote.app.backup.LOCAL_BACKUP_PAGE_SIZE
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
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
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
    /** 点击“加载更多”正在校验下一批文件。 */
    val loadingMore: Boolean = false,
    val writable: Boolean = false,
    val error: String? = null,
    /** 当前目录 JSON 总数（含尚未读取的旧备份）。 */
    val totalCount: Int = 0,
    /** 目录里还有未读取的旧备份可以“加载更多”。 */
    val hasMore: Boolean = false
)

/** 自动备份写入本地所选目录的结果。 */
sealed interface AutoLocalBackupResult {
    data object NoDirectory : AutoLocalBackupResult
    data object ReadOnly : AutoLocalBackupResult
    data class Success(val documentName: String, val pruned: Int) : AutoLocalBackupResult
    data class Failure(val message: String) : AutoLocalBackupResult
}

/**
 * Owns full/incremental files, backup directories, CSV and clipboard/share flows.
 * Portable template and training-text exchange lives in a separate coordinator.
 */
internal class BackupFileCoordinator(
    private val app: Application,
    private val db: AppDatabase,
    private val gateway: BackupGateway,
    private val localBackups: LocalBackupUseCases,
    private val autoBackupStore: AutoBackupStore,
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

    private var directoryScanJob: Job? = null
    /** 当前目录按最新优先排序后的全部文档元数据（只含 SAF 列出的文件名/大小/时间，不读内容）。 */
    private var directoryDocuments: List<BackupDirectoryDocument> = emptyList()
    private var directoryDocumentsTreeUri: String? = null

    private fun cancelDirectoryScan() {
        directoryScanJob?.cancel()
        directoryScanJob = null
    }

    fun restoreSavedDirectory() {
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                runCatching {
                    val treeUri = backupDirectoryStore.readTreeUri() ?: return@runCatching null
                    val writable = backupDirectoryManager.hasWritePermission(treeUri)
                    val displayName = runCatching { backupDirectoryManager.displayName(treeUri) }.getOrNull()
                    Triple(treeUri, writable, displayName)
                }.getOrNull()
            } ?: return@launch
            startDirectoryScan(
                treeUri = saved.first,
                writable = saved.second,
                displayName = saved.third,
                keepExistingFiles = false,
                onSuccess = null,
                onFailure = null
            )
        }
    }

    /**
     * 先立即切到新目录的卡片状态，再后台列出目录：
     * 只读取并校验最新一页（[LOCAL_BACKUP_PAGE_SIZE] 份），已校验过的文件直接用缓存秒出，
     * 未缓存的备份最多 4 个并发读取+校验，每校验完一份就更新到列表里；
     * 更早的备份等用户点击“加载更多”时再按批读取，避免目录文件多时一次性解析、组合全部列表行。
     */
    private fun startDirectoryScan(
        treeUri: String,
        writable: Boolean,
        displayName: String?,
        keepExistingFiles: Boolean,
        onSuccess: ((BackupDirectoryState) -> Unit)?,
        onFailure: ((Throwable) -> Unit)?
    ) {
        cancelDirectoryScan()
        directoryDocuments = emptyList()
        directoryDocumentsTreeUri = null
        val previous = backupDirectory.value
        val keepPrevious = keepExistingFiles && previous.treeUri == treeUri
        backupDirectory.value = BackupDirectoryState(
            treeUri = treeUri,
            displayName = displayName
                ?: if (previous.treeUri == treeUri && !previous.displayName.isNullOrBlank()) previous.displayName else "已选目录",
            files = if (keepPrevious) previous.files else emptyList(),
            loading = true,
            loadingMore = false,
            writable = writable,
            error = null,
            totalCount = if (keepPrevious) previous.totalCount else 0,
            hasMore = false
        )
        directoryScanJob = scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val snapshot = backupDirectoryManager.sortedSnapshot(treeUri)
                    directoryDocuments = snapshot.documents
                    directoryDocumentsTreeUri = treeUri
                    val firstPage = snapshot.documents.take(LOCAL_BACKUP_PAGE_SIZE)
                    val total = snapshot.documents.size
                    val hasMore = firstPage.size < total
                    val cached = firstPage.mapNotNull(backupDirectoryManager::cachedInspection)
                    val cachedUris = cached.mapTo(mutableSetOf()) { it.documentUri }
                    backupDirectory.value = BackupDirectoryState(
                        treeUri = treeUri,
                        displayName = snapshot.displayName,
                        files = backupDirectoryManager.sortFiles(cached),
                        loading = true,
                        loadingMore = false,
                        writable = writable,
                        error = null,
                        totalCount = total,
                        hasMore = hasMore
                    )
                    val missing = firstPage.filter { it.documentUri !in cachedUris }
                    val inspected = if (missing.isEmpty()) emptyList() else coroutineScope {
                        // 逐份校验：每份备份解析瞬时内存占用不小，串行避免多份同时展开把堆顶满触发阻塞主线程的 GC 长停顿。
                            val gate = Semaphore(1)
                        missing.map { document ->
                            async(Dispatchers.IO) {
                                gate.withPermit {
                                    val file = backupDirectoryManager.inspectAndCache(document)
                                    backupDirectory.update { state ->
                                        if (state.treeUri != treeUri) return@update state
                                        val merged = state.files.filterNot { it.documentUri == file.documentUri } + file
                                        state.copy(files = backupDirectoryManager.sortFiles(merged))
                                    }
                                    file
                                }
                            }
                        }.awaitAll()
                    }
                    BackupDirectoryState(
                        treeUri = treeUri,
                        displayName = snapshot.displayName,
                        files = backupDirectoryManager.sortFiles(
                            (cached + inspected).distinctBy { it.documentUri }
                        ),
                        loading = false,
                        loadingMore = false,
                        writable = writable,
                        error = null,
                        totalCount = total,
                        hasMore = hasMore
                    ).also { backupDirectory.value = it }
                }
            }
            result.fold(
                onSuccess = { state -> onSuccess?.invoke(state) },
                onFailure = { error ->
                    if (error is CancellationException) throw error
                    backupDirectory.value = backupDirectory.value.copy(
                        treeUri = treeUri,
                        loading = false,
                        loadingMore = false,
                        error = error.message ?: "无法读取目录"
                    )
                    onFailure?.invoke(error)
                }
            )
        }
    }

    /** 本地备份“加载更多”：从目录元数据里取下一批 [LOCAL_BACKUP_PAGE_SIZE] 份，只读取并校验这一批。 */
    fun loadMoreDirectory() {
        val state = backupDirectory.value
        val treeUri = state.treeUri ?: return
        if (state.loading || state.loadingMore || !state.hasMore) return
        val documents = directoryDocuments
        if (directoryDocumentsTreeUri != treeUri || documents.isEmpty()) {
            // 目录文档列表不在内存（例如进程重建后）：重新从第一页扫描
            startDirectoryScan(
                treeUri = treeUri,
                writable = runCatching { backupDirectoryManager.hasWritePermission(treeUri) }.getOrDefault(state.writable),
                displayName = state.displayName,
                keepExistingFiles = true,
                onSuccess = null,
                onFailure = null
            )
            return
        }
        val nextPage = documents.drop(state.files.size).take(LOCAL_BACKUP_PAGE_SIZE)
        if (nextPage.isEmpty()) {
            backupDirectory.update { it.copy(hasMore = false) }
            return
        }
        backupDirectory.update { current ->
            if (current.treeUri != treeUri) current else current.copy(loadingMore = true, error = null)
        }
        directoryScanJob = scope.launch {
            val result = runCatching {
                withContext(Dispatchers.IO) {
                    val cached = nextPage.mapNotNull(backupDirectoryManager::cachedInspection)
                    val cachedUris = cached.mapTo(mutableSetOf()) { it.documentUri }
                    val missing = nextPage.filter { it.documentUri !in cachedUris }
                    val inspected = if (missing.isEmpty()) emptyList() else coroutineScope {
                        // 逐份校验：每份备份解析瞬时内存占用不小，串行避免多份同时展开把堆顶满触发阻塞主线程的 GC 长停顿。
                            val gate = Semaphore(1)
                        missing.map { document ->
                            async(Dispatchers.IO) {
                                gate.withPermit {
                                    val file = backupDirectoryManager.inspectAndCache(document)
                                    backupDirectory.update { state ->
                                        if (state.treeUri != treeUri) return@update state
                                        val merged = state.files.filterNot { it.documentUri == file.documentUri } + file
                                        state.copy(files = backupDirectoryManager.sortFiles(merged))
                                    }
                                    file
                                }
                            }
                        }.awaitAll()
                    }
                    val merged = backupDirectoryManager.sortFiles(
                        (backupDirectory.value.files + cached + inspected).distinctBy { it.documentUri }
                    )
                    val total = directoryDocuments.size
                    backupDirectory.update { current ->
                        if (current.treeUri != treeUri) return@update current
                        current.copy(
                            files = merged,
                            loading = false,
                            loadingMore = false,
                            error = null,
                            totalCount = total,
                            hasMore = merged.size < total
                        )
                    }
                }
            }
            result.onFailure { error ->
                if (error is CancellationException) throw error
                backupDirectory.update { current ->
                    if (current.treeUri != treeUri) current
                    else current.copy(
                        loadingMore = false,
                        error = current.error ?: error.message ?: "无法读取目录"
                    )
                }
            }
        }
    }

    /** 写完/删完文件后同步刷新第一页（不读取更早的旧备份，保持列表为最新一页 + 加载更多）。 */
    private fun freshFirstPageState(treeUri: String, writable: Boolean): BackupDirectoryState {
        val snapshot = backupDirectoryManager.sortedSnapshot(treeUri)
        directoryDocuments = snapshot.documents
        directoryDocumentsTreeUri = treeUri
        val firstPage = snapshot.documents.take(LOCAL_BACKUP_PAGE_SIZE)
        val files = firstPage.map(backupDirectoryManager::inspectAndCache)
        return BackupDirectoryState(
            treeUri = treeUri,
            displayName = snapshot.displayName,
            files = backupDirectoryManager.sortFiles(files),
            loading = false,
            loadingMore = false,
            writable = writable,
            error = null,
            totalCount = snapshot.documents.size,
            hasMore = snapshot.documents.size > firstPage.size
        )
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
        val treeUri = uri.toString()
        val prepared = withContext(Dispatchers.IO) {
            runCatching {
                val writable = backupDirectoryManager.persistTreePermission(treeUri)
                backupDirectoryStore.writeTreeUri(treeUri)
                val displayName = runCatching { backupDirectoryManager.displayName(treeUri) }.getOrNull()
                writable to displayName
            }
        }
        prepared.fold(
            onFailure = { notify("无法使用所选备份目录：${it.message ?: "权限或存储错误"}") },
            onSuccess = { (writable, displayName) ->
                startDirectoryScan(
                    treeUri = treeUri,
                    writable = writable,
                    displayName = displayName,
                    keepExistingFiles = false,
                    onSuccess = { state ->
                        notify(
                            if (state.hasMore) {
                                "已选择备份目录：${state.displayName ?: "已选目录"}，共 ${state.totalCount} 份文件，" +
                                    "已列出最新 ${state.files.size} 份"
                            } else {
                                "已选择备份目录：${state.displayName ?: "已选目录"}，" +
                                    "识别 ${state.files.count { it.valid }} 份有效备份"
                            }
                        )
                    },
                    onFailure = { notify("无法使用所选备份目录：${it.message ?: "权限或存储错误"}") }
                )
            }
        )
    }

    fun scanBackupDirectory() {
        val treeUri = backupDirectory.value.treeUri
        if (treeUri == null) {
            notify("请先选择备份目录")
            return
        }
        val current = backupDirectory.value
        startDirectoryScan(
            treeUri = treeUri,
            writable = runCatching { backupDirectoryManager.hasWritePermission(treeUri) }.getOrDefault(current.writable),
            displayName = current.displayName,
            keepExistingFiles = true,
            onSuccess = { state ->
                notify(
                    if (state.hasMore) {
                        "已重新扫描：共 ${state.totalCount} 份文件，已列出最新 ${state.files.size} 份"
                    } else {
                        "已重新扫描：识别 ${state.files.count { it.valid }} 份有效备份"
                    }
                )
            },
            onFailure = { notify("扫描备份目录失败：${it.message ?: "无法读取目录"}") }
        )
    }

    fun deleteLocalBackup(documentUri: String) = scope.launch {
        cancelDirectoryScan()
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
                backupDirectory.value = freshFirstPageState(treeUri, writable = true)
                target.name
            }
        }
        result.fold(
            onSuccess = { name -> notify("已删除本地备份：$name") },
            onFailure = { notify("删除本地备份失败：${it.message ?: "无法删除文件"}") }
        )
    }

    fun saveBackupToDirectory() = scope.launch {
        cancelDirectoryScan()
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
                    // 手动保存到目录成功：更新本地内容对比基准，之后没新内容时自动检查不会重复写入。
                    autoBackupStore.markLocalSuccess(
                        LocalDate.now().toString(),
                        System.currentTimeMillis(),
                        manual = true,
                        fingerprint = runCatching { BackupContentFingerprint.of(prepared.content) }.getOrNull()
                    )
                    localBackupProgress.value = 0.92f
                    val refresh = runCatching { freshFirstPageState(treeUri, writable = true) }
                    refresh.onSuccess { state ->
                        backupDirectory.value = state
                    }.onFailure { error ->
                        backupDirectory.value = backupDirectory.value.copy(
                            loading = false,
                            loadingMore = false,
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

    /**
     * 自动备份写入所选目录：使用独立文件名前缀，写成功后只清理超出 10 份的最旧自动文件
     * （手动保存的文件不会被自动删除），并刷新目录列表。不弹提示。
     */
    suspend fun writeAutoBackupSnapshot(json: String, nowMillis: Long): AutoLocalBackupResult {
        cancelDirectoryScan()
        val state = backupDirectory.value
        val treeUri = state.treeUri ?: return AutoLocalBackupResult.NoDirectory
        val writable = runCatching { backupDirectoryManager.hasWritePermission(treeUri) }
            .getOrDefault(state.writable)
        if (!writable) return AutoLocalBackupResult.ReadOnly
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                if (!backupDirectoryManager.hasWritePermission(treeUri)) {
                    return@backupOperation AutoLocalBackupResult.ReadOnly
                }
                val (document, pruned) = backupDirectoryManager.writeAutoSnapshot(
                    treeUri,
                    json,
                    nowMillis,
                    AUTO_BACKUP_KEEP
                )
                val refresh = runCatching { freshFirstPageState(treeUri, writable = true) }
                refresh.onSuccess { state ->
                    backupDirectory.value = state
                }.onFailure { error ->
                    backupDirectory.value = backupDirectory.value.copy(
                        loading = false,
                        loadingMore = false,
                        error = error.message ?: "无法重新读取目录"
                    )
                }
                AutoLocalBackupResult.Success(document.name, pruned)
            }
        }
        return result.getOrElse { AutoLocalBackupResult.Failure(it.message ?: "写入错误") }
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
