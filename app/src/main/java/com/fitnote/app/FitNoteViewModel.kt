package com.fitnote.app

import android.app.Application
import android.net.Uri
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.fitnote.app.backup.AndroidBackupFileAccess
import com.fitnote.app.backup.BACKUP_SHARE_CACHE_PATH
import com.fitnote.app.backup.BackupDirectoryFile
import com.fitnote.app.backup.BackupDirectoryManager
import com.fitnote.app.backup.BackupDirectoryStore
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.FileBackupBaselineStore
import com.fitnote.app.backup.IncrementalBackupService
import com.fitnote.app.backup.ParsedBackup
import com.fitnote.app.backup.PreparedBackup
import com.fitnote.app.backup.SharedPreferencesBackupDirectoryStore
import com.fitnote.app.backup.TemplateExchangeService
import com.fitnote.app.backup.TemplateImportPreview
import com.fitnote.app.backup.TemplateImportRequest
import com.fitnote.app.backup.writeBackupShareFile
import com.fitnote.app.data.*
import com.fitnote.app.domain.*
import com.fitnote.app.platform.copyBackupText
import com.fitnote.app.platform.readClipboardText
import com.fitnote.app.platform.TimerScheduler
import com.fitnote.app.trainingexport.TrainingCsvFileWriter
import com.fitnote.app.trainingexport.TrainingCsvService
import com.fitnote.app.trainingexport.trainingCsvFileName
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextImportResult
import com.fitnote.app.trainingtext.TrainingTextPreview
import com.fitnote.app.trainingtext.TrainingTextService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.UUID

data class BackupDirectoryState(
    val treeUri: String? = null,
    val displayName: String? = null,
    val files: List<BackupDirectoryFile> = emptyList(),
    val loading: Boolean = false,
    val writable: Boolean = false,
    val error: String? = null
)

class FitNoteViewModel(app: Application) : AndroidViewModel(app) {
    val db = AppDatabase.get(app)
    val dao = db.dao()
    val gateway = BackupGateway(db)
    private val templateExchange = TemplateExchangeService(db)
    private val trainingText = TrainingTextService(db)
    private val trainingCsv = TrainingCsvService(db)
    private val categoryService = CategoryService(db)
    private val templateStore = TemplateRepository(db)
    private val dayTypeService = DayTypeService(db)
    private val dayActionStore = DayActionService(db)
    private val settingsStore = SettingsStore(app)
    private val backupFileAccess = AndroidBackupFileAccess(app)
    private val backupDirectoryManager = BackupDirectoryManager(backupFileAccess)
    private val backupDirectoryStore: BackupDirectoryStore = SharedPreferencesBackupDirectoryStore(app)
    private val incrementalBackups = IncrementalBackupService(
        exportFull = { gateway.export() },
        baselineStore = FileBackupBaselineStore(File(app.filesDir, "backups/last-successful-baseline.json"))
    )
    private val backupMutex = Mutex()

    private fun <T> Flow<T>.cached(initial: T) = stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
    val actions = dao.observeActions().cached(emptyList())
    val templates = dao.observeTemplates().cached(emptyList())
    val templateActions = dao.observeTemplateActions().cached(emptyList())
    val days = dao.observeDays().cached(emptyList())
    val dayTemplates = dao.observeDayTemplates().cached(emptyList())
    val dayActions = dao.observeDayActions().cached(emptyList())
    val entries = dao.observeEntries().cached(emptyList())
    val stages = dao.observeStages().cached(emptyList())
    val profile = dao.observeProfile().cached(null)
    val weights = dao.observeWeights().cached(emptyList())
    val anniversaries = dao.observeAnniversaries().cached(emptyList())
    val plan = dao.observePlan().cached(null)
    val planSlots = dao.observePlanSlots().cached(emptyList())
    val backupRecords = dao.observeBackupRecords().cached(emptyList())
    val timer = dao.observeTimer().cached(null)
    val preferences = dao.observePreferences().cached(TrainingPreferencesEntity())
    val settings = preferences.map { (it ?: TrainingPreferencesEntity()).toThemeSettings() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ThemeSettings())
    val categories = dao.observeCategories().cached(emptyList())
    val subcategories = dao.observeSubcategories().cached(emptyList())
    val actionCategories = dao.observeActionCategories().cached(emptyList())
    val actionSubcategories = dao.observeActionSubcategories().cached(emptyList())
    val statConfig = dao.observeStatConfig().cached(null)
    val statBaselines = dao.observeStatBaselines().cached(emptyList())

    val pendingImport = MutableStateFlow<ParsedBackup?>(null)
    val backupDirectory = MutableStateFlow(BackupDirectoryState())
    val pendingTemplateExchange = MutableStateFlow<TemplateImportPreview?>(null)
    val pendingTrainingText = MutableStateFlow<TrainingTextPreview?>(null)
    val busy = MutableStateFlow(false)
    val message = MutableSharedFlow<String>(extraBufferCapacity = 4)

    init {
        viewModelScope.launch(Dispatchers.IO) {
            val legacySettings = settingsStore.settings.first().toEntity()
            db.withTransaction {
                if (dao.preferences() == null) dao.putPreferences(legacySettings)
            }
            categoryService.ensureDefaults()
            reconcileSessions()
        }
        viewModelScope.launch(Dispatchers.IO) {
            backupOperation {
                backupDirectoryStore.readTreeUri()?.let(::scanBackupDirectoryNow)
            }
        }
    }

    private fun notify(text: String) { message.tryEmit(text) }
    fun reportMessage(text: String) = notify(text)
    private fun today() = LocalDate.now().toString()
    private suspend fun prepareBackup(backupType: String): PreparedBackup =
        if (backupType.equals("incremental", ignoreCase = true)) {
            incrementalBackups.prepareIncremental()
        } else {
            incrementalBackups.prepareFull()
        }

    private suspend fun prepareFullBackup(): PreparedBackup = incrementalBackups.prepareFull()

    private fun recordSuccessfulBackup(prepared: PreparedBackup) {
        incrementalBackups.recordSuccessfulBackup(prepared.snapshotToCommit)
    }

    private suspend fun saveAutoBackup(key: String) {
        val record = gateway.saveAutoBackup(key, File(getApplication<Application>().filesDir, "auto_backups"))
        if (record.success) {
            File(record.path).takeIf { it.isFile }?.readText(Charsets.UTF_8)?.let { snapshot ->
                runCatching { incrementalBackups.recordSuccessfulBackup(snapshot) }
            }
        }
    }

    private suspend fun <T> backupOperation(block: suspend () -> T): Result<T> = backupMutex.withLock {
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

    fun importPreview(uri: Uri) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                pendingImport.value = null
                val input = getApplication<Application>().contentResolver.openInputStream(uri)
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
        result.exceptionOrNull()?.let { notify("备份文件校验失败，本地数据未改变：${it.message ?: "格式无效"}") }
    }

    fun previewBackupText(text: String) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                pendingImport.value = null
                if (text.isBlank()) error("请先粘贴或输入完整备份 JSON")
                val parsed = gateway.preview(text)
                pendingImport.value = parsed
            }
        }
        result.exceptionOrNull()?.let { notify("备份文本校验失败，本地数据未改变：${it.message ?: "格式无效"}") }
    }

    fun previewDirectoryBackup(documentUri: String) = viewModelScope.launch {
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
        result.exceptionOrNull()?.let { notify("无法预览该备份，本地数据未改变：${it.message ?: "读取或校验失败"}") }
    }

    fun selectBackupDirectory(uri: Uri) = viewModelScope.launch {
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
                notify("已选择备份目录：${state.displayName ?: "已选目录"}，识别 ${state.files.count { it.valid }} 份有效备份")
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
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { backupOperation { scanBackupDirectoryNow(treeUri) } }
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

    fun saveBackupToDirectory() = viewModelScope.launch {
        val treeUri = backupDirectory.value.treeUri
        if (treeUri == null) {
            notify("请先选择备份目录")
            return@launch
        }
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                if (!backupDirectoryManager.hasWritePermission(treeUri)) {
                    error("所选目录只授予读取权限，请重新选择并允许保存")
                }
                val prepared = prepareFullBackup()
                val document = backupDirectoryManager.writeSnapshot(
                    treeUri,
                    prepared.content,
                    System.currentTimeMillis()
                )
                recordSuccessfulBackup(prepared)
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
        result.fold(
            onSuccess = { (name, refreshFailed) ->
                notify(
                    if (refreshFailed) "完整备份已保存到目录：$name；目录刷新失败，请重新扫描"
                    else "完整备份已保存到目录：$name"
                )
            },
            onFailure = { notify("保存备份失败，本地训练数据未改变：${it.message ?: "写入错误"}") }
        )
    }

    fun cancelImport() { pendingImport.value = null }
    fun confirmImport(overwrite: Boolean) = viewModelScope.launch {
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
                        "${parsed.summary.days} 个有效日（文件共 ${parsed.summary.rawDayKeys} 个日期键）、${parsed.summary.entries} 条组记录"
                )
                reconcileSessions()
            },
            onFailure = { notify("导入失败，原有数据未改变：${it.message ?: "写入错误"}") }
        )
    }

    fun exportTo(uri: Uri, backupType: String = "full", onDone: (Boolean, String?) -> Unit = { _, _ -> }) =
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                backupOperation {
                    val prepared = prepareBackup(backupType)
                    getApplication<Application>().contentResolver.openOutputStream(uri)
                        ?.bufferedWriter(Charsets.UTF_8)?.use { it.write(prepared.content) }
                        ?: error("无法打开导出位置")
                    recordSuccessfulBackup(prepared)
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

    fun prepareTrainingCsvExport(onReady: (String?) -> Unit) = viewModelScope.launch {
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

    fun exportTrainingCsv(uri: Uri, onDone: (Result<Int>) -> Unit = {}) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val document = trainingCsv.exportRecent(LocalDate.now())
                if (!document.hasData) {
                    runCatching { getApplication<Application>().contentResolver.delete(uri, null, null) }
                    error("最近 90 天没有可导出的训练数据")
                }
                val app = getApplication<Application>()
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

    fun copyBackupToClipboard(onDone: (Result<Unit>) -> Unit = {}) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val prepared = prepareFullBackup()
                copyBackupText(getApplication(), prepared.content)
                recordSuccessfulBackup(prepared)
            }
        }
        result.exceptionOrNull()?.let { notify("复制失败：${it.message ?: "剪贴板不可用"}") }
        onDone(result)
    }

    fun pasteBackupFromClipboard(onReady: (Result<String?>) -> Unit = {}) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { backupOperation { readClipboardText(getApplication()) } }
        result.exceptionOrNull()?.let { notify("无法读取剪贴板：${it.message ?: "没有访问权限"}") }
        onReady(result)
    }

    fun prepareShareBackup(onReady: (Result<Uri>) -> Unit) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            backupOperation {
                val app = getApplication<Application>()
                val directory = File(app.cacheDir, BACKUP_SHARE_CACHE_PATH)
                val prepared = prepareFullBackup()
                val file = writeBackupShareFile(directory, prepared.content, System.currentTimeMillis())
                recordSuccessfulBackup(prepared)
                FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
            }
        }
        result.exceptionOrNull()?.let { notify("生成分享文件失败：${it.message ?: "导出错误"}") }
        onReady(result)
    }

    fun previewTemplateExchange(uri: Uri) = viewModelScope.launch(Dispatchers.IO) {
        busy.value = true
        try {
            pendingTemplateExchange.value = null
            val bytes = getApplication<Application>().contentResolver.openInputStream(uri)?.use {
                it.readNBytes(2_000_001)
            } ?: error("无法读取所选文件")
            require(bytes.size <= 2_000_000) { "模板 JSON 超过 2 MB 限制" }
            pendingTemplateExchange.value = templateExchange.preview(bytes.decodeToString())
        } catch (e: Exception) {
            notify("模板 JSON 无法预览：${e.message ?: "文件解析失败"}")
        } finally { busy.value = false }
    }

    fun previewTemplateExchangeText(text: String) = viewModelScope.launch(Dispatchers.IO) {
        busy.value = true
        try {
            pendingTemplateExchange.value = null
            pendingTemplateExchange.value = templateExchange.preview(text)
        } catch (e: Exception) {
            notify("模板 JSON 无法预览：${e.message ?: "文件解析失败"}")
        } finally { busy.value = false }
    }

    fun cancelTemplateExchange() { pendingTemplateExchange.value = null }

    fun previewTrainingText(date: String, text: String) = viewModelScope.launch(Dispatchers.IO) {
        if (busy.value) return@launch
        busy.value = true
        try {
            pendingTrainingText.value = trainingText.preview(date, text)
        } catch (e: Exception) {
            pendingTrainingText.value = null
            notify(e.message ?: "训练文本解析失败")
        } finally {
            busy.value = false
        }
    }

    fun cancelTrainingTextImport() {
        pendingTrainingText.value = null
    }

    fun confirmTrainingTextImport(request: TrainingTextImportRequest) = viewModelScope.launch(Dispatchers.IO) {
        val preview = pendingTrainingText.value ?: return@launch
        if (busy.value) return@launch
        busy.value = true
        try {
            when (val result = trainingText.confirm(preview, request)) {
                is TrainingTextImportResult.Imported -> {
                    pendingTrainingText.value = null
                    notify(
                        if (result.repeatedConfirmation) "这份文本已经导入，没有重复添加"
                        else "已导入 ${result.entries} 组训练记录"
                    )
                    reconcileSessions()
                }
                is TrainingTextImportResult.Rejected -> notify(result.message)
            }
        } finally {
            busy.value = false
        }
    }

    fun copyTrainingText(date: String, onReady: (String?) -> Unit) = viewModelScope.launch {
        val text = withContext(Dispatchers.IO) {
            runCatching { trainingText.copyDay(date) }
                .onFailure { notify(it.message ?: "复制训练文本失败") }
                .getOrNull()
        }
        onReady(text)
        if (text != null) notify("当天有效训练已复制为文本") else notify("这一天没有可复制的有效训练")
    }

    fun confirmTemplateExchange(request: TemplateImportRequest, onDone: (Boolean) -> Unit = {}) =
        viewModelScope.launch(Dispatchers.IO) {
            val preview = pendingTemplateExchange.value ?: return@launch
            busy.value = true
            var ok = false
            try {
                templateExchange.import(preview.document, request)
                pendingTemplateExchange.value = null
                val skipped = preview.templates.count {
                    it.existingTemplateId != null && it.sourceId !in request.overwriteTemplateIds
                }
                val imported = preview.templates.size - skipped
                notify("模板导入完成：处理 $imported 个，跳过 $skipped 个；训练历史未改变")
                ok = true
            } catch (e: Exception) {
                notify("模板导入失败，本地数据未改变：${e.message ?: "写入错误"}")
            } finally {
                busy.value = false
                onDone(ok)
            }
        }

    fun exportTemplatesTo(uri: Uri, templateIds: Set<String>) =
        viewModelScope.launch(Dispatchers.IO) {
            busy.value = true
            try {
                require(templateIds.isNotEmpty()) { "请先选择要导出的模板" }
                val json = templateExchange.export(templateIds)
                getApplication<Application>().contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { it.write(json) }
                    ?: error("无法打开导出位置")
                notify("已导出 ${templateIds.size} 个模板；文件只包含模板和动作定义")
            } catch (e: Exception) {
                notify("模板导出失败：${e.message ?: "写入错误"}")
            } finally { busy.value = false }
        }

    fun updateSettings(transform: (ThemeSettings) -> ThemeSettings) = viewModelScope.launch {
        val current = (dao.preferences() ?: TrainingPreferencesEntity()).toThemeSettings()
        val next = transform(current)
        settingsStore.update { next }
        dao.putPreferences(next.toEntity())
    }

    fun addCategory(name: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { categoryService.addCategory(name) }

    fun renameCategory(id: String, name: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { categoryService.renameCategory(id, name) }

    fun deleteCategory(id: String, migrateToId: String? = null, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { categoryService.deleteCategory(id, migrateToId) }

    fun addSubcategory(categoryId: String, name: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { categoryService.addSubcategory(categoryId, name) }

    fun renameSubcategory(
        categoryId: String, id: String, name: String, onResult: (CategoryCommandResult) -> Unit = {}
    ) = categoryCommand(onResult) { categoryService.renameSubcategory(categoryId, id, name) }

    fun deleteSubcategory(categoryId: String, id: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { categoryService.deleteSubcategory(categoryId, id) }

    private fun categoryCommand(
        onResult: (CategoryCommandResult) -> Unit,
        command: suspend () -> CategoryCommandResult
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { command() }
        notify(result.message)
        onResult(result)
    }

    fun addOrUpdateAction(
        id: String?, name: String, categories: String, subcategories: String,
        unilateral: Boolean, mode: BodyweightMode, createdAt: Long = System.currentTimeMillis()
    ) = viewModelScope.launch(Dispatchers.IO) {
        if (name.isBlank()) { notify("动作名称不能为空"); return@launch }
        val existing = actions.value.firstOrNull { it.id == id }
        val actionId = id ?: "u:${UUID.randomUUID()}"
        val categoryIds = categories.split('|').map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (categoryIds.isEmpty()) { notify("请至少选择一个身体部位"); return@launch }
        val subcategoryRefs = subcategories.split('|').map { it.trim() }.filter { it.contains(':') }.mapNotNull { token ->
            val categoryId = token.substringBefore(':')
            val subcategoryId = token.substringAfter(':')
            if (categoryId in categoryIds && subcategoryId.isNotBlank()) categoryId to subcategoryId else null
        }.distinct()
        db.withTransaction {
            dao.putAction(ActionEntity(
                id = actionId, name = name.trim(), categories = categoryIds.joinToString("|"),
                subcategories = subcategoryRefs.joinToString("|") { "${it.first}:${it.second}" },
                categoryName = categories.substringBefore('|').substringBefore(',').trim(),
                createdAt = existing?.createdAt ?: createdAt, isUnilateral = unilateral, bodyweightMode = mode.name,
                deletedAt = existing?.deletedAt, archived = false
            ))
            dao.deleteActionCategoriesForAction(actionId)
            dao.deleteActionSubcategoriesForAction(actionId)
            dao.putActionCategories(categoryIds.map { ActionCategoryEntity(actionId, it) })
            dao.putActionSubcategories(subcategoryRefs.map { (categoryId, subcategoryId) ->
                ActionSubcategoryEntity(actionId, categoryId, subcategoryId)
            })
        }
        notify("动作已保存")
    }

    fun deleteAction(id: String) = viewModelScope.launch(Dispatchers.IO) {
        val a = actions.value.firstOrNull { it.id == id } ?: return@launch
        dao.putAction(a.copy(deletedAt = System.currentTimeMillis()))
        notify("已从当前动作库移除，历史记录保留")
    }

    fun saveTemplate(id: String?, name: String, color: String, links: List<Pair<String, Int>>) =
        viewModelScope.launch(Dispatchers.IO) {
            try {
                templateStore.save(
                    id = id,
                    name = name,
                    color = color,
                    links = links.map { (actionId, sets) -> TemplateLinkDraft(actionId, sets) }
                )
                notify("模板已保存")
            } catch (e: IllegalArgumentException) {
                notify(e.message ?: "模板保存失败")
            } catch (e: IllegalStateException) {
                notify(e.message ?: "模板保存失败")
            }
        }

    fun deleteTemplate(id: String) = viewModelScope.launch(Dispatchers.IO) {
        try {
            if (templateStore.softDelete(id)) notify("模板已删除，历史训练日不受影响")
        } catch (e: IllegalArgumentException) {
            notify(e.message ?: "模板不存在")
        }
    }

    fun duplicateTemplate(id: String) = viewModelScope.launch(Dispatchers.IO) {
        try {
            templateStore.duplicate(id)
            notify("模板已复制")
        } catch (e: IllegalArgumentException) {
            notify(e.message ?: "模板复制失败")
        }
    }

    fun applyTemplate(date: String, templateId: String) = viewModelScope.launch(Dispatchers.IO) {
        try {
            if (templateStore.applyToDay(date, templateId)) {
                notify("已应用模板：${templates.value.firstOrNull { it.id == templateId }?.name.orEmpty()}")
            }
        } catch (e: IllegalStateException) {
            notify(e.message ?: "模板应用失败")
        }
    }

    fun addDayAction(
        date: String,
        actionId: String,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { dayActionStore.add(date, actionId) }
        when (result) {
            DayActionChangeResult.Applied -> {
                reconcileSessions()
                notify("已加入当天动作，模板和其他日期不变")
            }
            DayActionChangeResult.AlreadyPresent -> notify("该动作已在当天训练中")
            is DayActionChangeResult.Rejected -> notify(result.reason)
            is DayActionChangeResult.NeedsConfirmation -> Unit
        }
        onResult(result)
    }

    fun removeDayAction(
        date: String,
        actionId: String,
        confirmed: Boolean = false,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            dayActionStore.remove(date, actionId, confirmed)
        }
        when (result) {
            DayActionChangeResult.Applied -> {
                reconcileSessions()
                notify("已从当天移除，已记录的组仍保留在历史和统计中")
            }
            DayActionChangeResult.AlreadyPresent -> Unit
            is DayActionChangeResult.Rejected -> notify(result.reason)
            is DayActionChangeResult.NeedsConfirmation -> Unit
        }
        onResult(result)
    }

    fun reorderDayActions(
        date: String,
        orderedActionIds: List<String>,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) {
            dayActionStore.reorder(date, orderedActionIds)
        }
        when (result) {
            DayActionChangeResult.Applied -> reconcileSessions()
            DayActionChangeResult.AlreadyPresent -> Unit
            is DayActionChangeResult.Rejected -> notify(result.reason)
            is DayActionChangeResult.NeedsConfirmation -> Unit
        }
        onResult(result)
    }

    fun setRestDay(date: String, rest: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        val existing = days.value.firstOrNull { it.date == date }
        if (!rest && entries.value.any { it.date == date && !it.isPlaceholder }) { notify("已有训练记录，不能设为休息日"); return@launch }
        dao.putDay((existing ?: DayEntity(date)).copy(isRestDay = rest, color = if (rest) existing?.color.orEmpty() else existing?.color.orEmpty()))
    }

    fun saveRestDay(
        date: String,
        reason: String,
        color: String,
        onResult: (DayTypeResult) -> Unit = {}
    ) = dayTypeCommand(onResult, "已保存休息日", "已清除日期类型") {
        dayTypeService.saveRest(date, reason, color)
    }

    fun saveAerobicDay(
        date: String,
        name: String,
        minutes: Double,
        color: String,
        onResult: (DayTypeResult) -> Unit = {}
    ) = dayTypeCommand(onResult, "已保存有氧记录", "已清除日期类型") {
        dayTypeService.saveAerobic(date, name, minutes, color)
    }

    fun clearDayType(date: String, onResult: (DayTypeResult) -> Unit = {}) =
        dayTypeCommand(onResult, "已清除日期类型", "已清除日期类型") {
            dayTypeService.clearType(date)
        }

    private fun dayTypeCommand(
        onResult: (DayTypeResult) -> Unit,
        successMessage: String,
        clearedMessage: String,
        command: suspend () -> DayTypeResult
    ) = viewModelScope.launch {
        val result = withContext(Dispatchers.IO) { command() }
        when (result) {
            is DayTypeResult.Saved -> notify(
                if (result.aerobic == null && result.day == null) clearedMessage else successMessage
            )
            is DayTypeResult.Rejected -> notify(result.message)
        }
        onResult(result)
    }

    fun finishTraining(date: String = today()) = viewModelScope.launch(Dispatchers.IO) {
        if (date != today()) {
            notify("只能结束今天的训练")
            return@launch
        }
        val now = System.currentTimeMillis()
        var finishedDay: DayEntity? = null
        var reason: String? = null
        db.withTransaction {
            val existing = dao.days().firstOrNull { it.date == date }
            if (existing == null) {
                reason = "尚无有效组，不能结束训练"
                return@withTransaction
            }
            val facts = databaseSessionFacts(existing)
            when (TrainingRules.resolveSession(facts, now, idleMinutes = configuredIdleMinutes()).state) {
                SessionState.ACTIVE -> {
                    val updated = existing.copy(
                        startedAt = existing.startedAt ?: now,
                        finishedAt = now
                    )
                    dao.putDay(updated)
                    finishedDay = updated
                }
                SessionState.COMPLETED -> reason = "本次训练已完成"
                SessionState.REST -> reason = "休息日无需结束训练"
                SessionState.TODO -> reason = "尚无有效组，不能结束训练"
            }
        }
        val day = finishedDay
        if (day == null) {
            notify(reason ?: "无法结束训练")
            return@launch
        }
        val key = "${date}:${day.startedAt ?: now}:manual"
        if (dao.backupRecords().none { it.sessionKey == key && it.success }) {
            saveAutoBackup(key)
        }
        notify("训练已结束")
    }

    fun saveEntry(date: String, actionId: String, type: SetType, inputStages: List<Pair<Int, Double>>, editingId: String? = null) =
        viewModelScope.launch(Dispatchers.IO) {
            val validStages = inputStages.filter { it.first > 0 && it.second.isFinite() }
            if (validStages.isEmpty()) {
                if (editingId != null) {
                    val wasPlaceholder = deleteEntryInternal(editingId)
                    if (wasPlaceholder != null) {
                        if (!wasPlaceholder) reconcileSessions()
                        notify(if (wasPlaceholder) "占位组已删除，训练进度和其他结果未改变" else "组记录已删除")
                    }
                }
                return@launch
            }
            try {
                writeFormalEntry(date, actionId, type, validStages, editingId, requirePlaceholder = false)
            } catch (e: Exception) {
                notify("本组保存失败：${e.message ?: "写入错误"}")
                return@launch
            }
            reconcileSessions()
            notify("本组已保存")
        }

    fun convertPlaceholder(id: String, type: SetType, inputStages: List<Pair<Int, Double>>) =
        viewModelScope.launch(Dispatchers.IO) {
            val validStages = validStagesOrNull(inputStages)
            if (validStages == null) {
                notify("占位组未转换：请至少填写一个有效阶段；次数需为正整数，重量需为有效数字")
                return@launch
            }
            try {
                val placeholder = dao.entries().firstOrNull { it.id == id }
                    ?: error("占位组不存在或已被删除")
                require(placeholder.isPlaceholder) { "该组已不是占位组，请刷新后重试" }
                writeFormalEntry(
                    placeholder.date,
                    placeholder.actionId,
                    type,
                    validStages,
                    editingId = id,
                    requirePlaceholder = true
                )
            } catch (e: Exception) {
                notify("占位组转换失败，原占位组未改变：${e.message ?: "写入错误"}")
                return@launch
            }
            reconcileSessions()
            notify("占位组已转换为${type.label}正式组，并计入训练结果")
        }

    private fun validStagesOrNull(input: List<Pair<Int, Double>>): List<Pair<Int, Double>>? =
        input.takeIf { stages ->
            stages.isNotEmpty() && stages.all { (reps, weight) -> reps > 0 && weight.isFinite() }
        }

    private suspend fun writeFormalEntry(
        date: String,
        actionId: String,
        type: SetType,
        validStages: List<Pair<Int, Double>>,
        editingId: String?,
        requirePlaceholder: Boolean
    ) {
        val now = System.currentTimeMillis()
        val isToday = date == today()
        db.withTransaction {
            val existingEntry = editingId?.let { id -> dao.entries().firstOrNull { it.id == id } }
            if (requirePlaceholder) {
                require(existingEntry?.isPlaceholder == true) { "占位组不存在或已改变" }
            } else {
                require(existingEntry?.isPlaceholder != true) { "占位组必须通过转换操作写入正式阶段" }
            }
            val storedDay = dao.days().firstOrNull { it.date == date }
            val day = storedDay ?: DayEntity(date)
            val snapshot = dao.dayTemplates().firstOrNull { it.date == date && !it.isAerobic }?.id
                ?: existingEntry?.templateId
            val entryId = existingEntry?.id ?: "u:${UUID.randomUUID()}"
            val position = existingEntry?.position
                ?: (dao.entries().filter { it.date == date && it.actionId == actionId }.maxOfOrNull { it.position }?.plus(1) ?: 0)
            val oldFacts = if (isToday) databaseSessionFacts(day) else null
            dao.deleteStagesForEntry(entryId)
            val committed = EntryEntity(
                entryId,
                date,
                snapshot,
                actionId,
                position,
                type.name,
                isPlaceholder = false,
                createdAt = existingEntry?.createdAt?.takeIf { it > 0 } ?: now,
                updatedAt = now
            )
            dao.putEntry(committed)
            dao.putStages(
                validStages.mapIndexed { index, (reps, weight) ->
                    StageEntity("$entryId:${UUID.randomUUID()}:$index", entryId, index, reps, weight)
                }
            )
            if (oldFacts != null) {
                val wasCompleted = TrainingRules.resolveSession(
                    oldFacts,
                    now,
                    idleMinutes = configuredIdleMinutes()
                ).state == SessionState.COMPLETED && oldFacts.validSets > 0
                val finalDay = day.copy(
                    isRestDay = false,
                    color = if (day.isRestDay) "" else day.color,
                    restReason = "",
                    startedAt = day.startedAt ?: now,
                    lastActiveAt = now,
                    finishedAt = null,
                    reopenedAt = if (wasCompleted) now else day.reopenedAt
                )
                dao.putDay(finalDay)
            } else if (storedDay == null) {
                dao.putDay(day)
            }
        }
    }

    fun addPlaceholder(date: String, actionId: String) = viewModelScope.launch(Dispatchers.IO) {
        try {
            val now = System.currentTimeMillis()
            db.withTransaction {
                require(dao.actions().any { it.id == actionId }) { "动作不存在或已不可用" }
                val snapshot = dao.dayTemplates().firstOrNull { it.date == date && !it.isAerobic }?.id
                val position = dao.entries()
                    .filter { it.date == date && it.actionId == actionId }
                    .maxOfOrNull { it.position }
                    ?.plus(1) ?: 0
                dao.putEntry(
                    EntryEntity(
                        id = "p:${UUID.randomUUID()}",
                        date = date,
                        templateId = snapshot,
                        actionId = actionId,
                        position = position,
                        type = SetType.NORMAL.name,
                        isPlaceholder = true,
                        createdAt = now,
                        updatedAt = now
                    )
                )
                if (dao.days().none { it.date == date }) dao.putDay(DayEntity(date))
            }
            notify("占位组已添加，不计入有效组、容量、训练进度和活跃时间")
        } catch (e: Exception) {
            notify("占位组添加失败：${e.message ?: "写入错误"}")
        }
    }

    private suspend fun deleteEntryInternal(id: String): Boolean? {
        val now = System.currentTimeMillis()
        return db.withTransaction {
            val current = dao.entries().firstOrNull { it.id == id } ?: return@withTransaction null
            val wasPlaceholder = current.isPlaceholder
            val wasValid = !current.isPlaceholder && dao.stages().any { it.entryId == id }
            val day = dao.days().firstOrNull { it.date == current.date }
            val oldFacts = if (current.date == today() && wasValid && day != null) databaseSessionFacts(day) else null
            val wasCompleted = oldFacts?.let {
                TrainingRules.resolveSession(it, now, idleMinutes = configuredIdleMinutes()).state == SessionState.COMPLETED
            } == true
            dao.deleteStagesForEntry(id)
            dao.deleteEntry(id)
            if (day != null && !day.isRestDay && oldFacts != null) {
                val remaining = databaseSessionFacts(day).validSets
                dao.putDay(
                    if (remaining == 0) {
                        day.copy(startedAt = null, lastActiveAt = null, finishedAt = null, reopenedAt = null)
                    } else {
                        day.copy(
                            lastActiveAt = now,
                            finishedAt = null,
                            reopenedAt = if (wasCompleted) now else day.reopenedAt
                        )
                    }
                )
            }
            wasPlaceholder
        }
    }

    fun deleteEntry(id: String) = viewModelScope.launch(Dispatchers.IO) {
        val wasPlaceholder = try {
            deleteEntryInternal(id) ?: return@launch
        } catch (e: Exception) {
            notify("组记录删除失败：${e.message ?: "写入错误"}")
            return@launch
        }
        if (!wasPlaceholder) reconcileSessions()
        notify(if (wasPlaceholder) "占位组已删除，训练进度和其他结果未改变" else "组记录已删除")
    }

    fun saveBodyProfile(gender: String, birth: String, height: Double, weight: Double, factor: Double) =
        viewModelScope.launch(Dispatchers.IO) {
            val canonicalGender = BodyProfileRules.normalizeGender(gender)
            val errors = BodyProfileRules.validateProfile(
                BodyProfile(canonicalGender ?: gender, birth, height, weight, factor),
                LocalDate.now()
            )
            if (canonicalGender == null || errors.isNotEmpty()) {
                notify(errors.firstOrNull()?.message ?: "性别需为男或女")
                return@launch
            }
            val now = System.currentTimeMillis()
            dao.putProfile(BodyProfileEntity(gender = canonicalGender, birthYearMonth = birth, heightCm = height, weightKg = weight, activityFactor = factor, updatedAt = now))
            dao.putWeight(WeightRecordEntity(today(), weight, now))
            notify("身体档案已保存")
        }

    fun recordWeight(date: String, weight: Double) = viewModelScope.launch(Dispatchers.IO) {
        val errors = BodyProfileRules.validateWeight(date, weight, LocalDate.now())
        if (errors.isNotEmpty()) { notify(errors.first().message); return@launch }
        dao.putWeight(WeightRecordEntity(date, weight, System.currentTimeMillis()))
        if (date == today()) profile.value?.let { dao.putProfile(it.copy(weightKg = weight, updatedAt = System.currentTimeMillis())) }
    }

    fun saveAnniversary(id: String?, title: String, date: String, show: Boolean) = viewModelScope.launch(Dispatchers.IO) {
        if (title.isBlank() || runCatching { LocalDate.parse(date) }.isFailure) { notify("请填写标题和有效日期"); return@launch }
        dao.putAnniversary(AnniversaryEntity(id ?: UUID.randomUUID().toString(), title.trim(), date, show))
        notify("纪念日已保存")
    }
    fun deleteAnniversary(id: String) = viewModelScope.launch(Dispatchers.IO) { dao.deleteAnniversary(id) }

    fun savePlan(mode: String, cycleLength: Int, slots: List<Pair<Int, String>>) = viewModelScope.launch(Dispatchers.IO) {
        val canonicalMode = TrainingPlanRules.normalizeMode(mode)
        val count = TrainingPlanRules.planLength(canonicalMode, cycleLength)
        db.withTransaction {
            val current = dao.plan()
            val activeTemplates = dao.templates().filter { it.deletedAt == null }.associateBy { it.id }
            val chosen = slots.toMap()
                .filterKeys { it in 0 until count }
                .mapValues { (_, templateId) -> activeTemplates[templateId] }
                .filterValues { it != null }
                .mapValues { (_, template) -> requireNotNull(template) }
            val sameMode = current != null && TrainingPlanRules.normalizeMode(current.mode) == canonicalMode
            dao.putPlan(
                (current ?: PlanEntity()).copy(
                    enabled = true,
                    mode = canonicalMode,
                    cycleLength = if (canonicalMode == "cycle") count else (current?.cycleLength ?: 3).coerceIn(1, TrainingPlanRules.MAX_CYCLE_DAYS),
                    startOffset = if (sameMode) Math.floorMod(current.startOffset, count) else 0,
                    lastActiveDate = if (sameMode) current.lastActiveDate else ""
                )
            )
            dao.clearPlanSlots(canonicalMode)
            dao.putPlanSlots((0 until count).map { index ->
                val template = chosen[index]
                PlanSlotEntity(
                    mode = canonicalMode,
                    dayIndex = index,
                    position = index,
                    enabled = template != null,
                    templateId = template?.id,
                    templateName = template?.name.orEmpty()
                )
            })
        }
        notify("分化计划已保存")
    }

    fun saveDraft(date: String, templateId: String?, scroll: Int, weight: String, reps: String, actionId: String?) = viewModelScope.launch(Dispatchers.IO) {
        dao.putDraft(TrainingDraftEntity(date, templateId, scroll, weight.take(12), reps.take(8), actionId, System.currentTimeMillis()))
    }
    fun clearDraft(date: String) = viewModelScope.launch(Dispatchers.IO) { dao.deleteDraft(date) }

    fun startRest(seconds: Int? = null) = viewModelScope.launch(Dispatchers.IO) {
        val duration = (seconds ?: settings.value.defaultRestSeconds).coerceIn(15, 600)
        val end = System.currentTimeMillis() + duration * 1000L
        dao.putTimer(RestTimerEntity(endAt = end, durationSeconds = duration, label = "组间休息", running = true))
        TimerScheduler.start(getApplication(), end, duration)
    }
    fun stopRest() = viewModelScope.launch(Dispatchers.IO) {
        dao.putTimer((timer.value ?: RestTimerEntity()).copy(running = false, endAt = null))
        TimerScheduler.stop(getApplication())
    }

    fun tick() = viewModelScope.launch(Dispatchers.IO) { reconcileSessions() }

    fun retryBackup(sessionKey: String) = viewModelScope.launch(Dispatchers.IO) {
        saveAutoBackup(sessionKey)
    }

    private fun sessionFacts(day: DayEntity): SessionFacts {
        val stageByEntry = stages.value.groupBy { it.entryId }
        val valid = entries.value.count { it.date == day.date && !it.isPlaceholder && stageByEntry[it.id].orEmpty().isNotEmpty() }
        val planned = dayActions.value.filter {
            it.date == day.date && it.included
        }.sumOf { it.targetSets }
        return SessionFacts(day.date, day.isRestDay, planned, valid, day.startedAt, day.lastActiveAt, day.finishedAt, day.reopenedAt)
    }

    private suspend fun databaseSessionFacts(day: DayEntity): SessionFacts {
        val stageEntryIds = dao.stages().mapTo(mutableSetOf()) { it.entryId }
        val valid = dao.entries().count { it.date == day.date && !it.isPlaceholder && it.id in stageEntryIds }
        val planned = dao.dayActions().filter {
            it.date == day.date && it.included
        }.sumOf { it.targetSets }
        return SessionFacts(day.date, day.isRestDay, planned, valid, day.startedAt, day.lastActiveAt, day.finishedAt, day.reopenedAt)
    }

    private suspend fun configuredIdleMinutes(): Int =
        (dao.preferences() ?: TrainingPreferencesEntity()).toThemeSettings().idleMinutes

    suspend fun reconcileSessions(now: Long = System.currentTimeMillis()) {
        val allDays = dao.days()
        val allEntries = dao.entries()
        val allStages = dao.stages().groupBy { it.entryId }
        val allPlanned = dao.dayActions()
        val idleMinutes = configuredIdleMinutes()
        allDays.forEach { day ->
            val facts = SessionFacts(
                day.date, day.isRestDay, allPlanned.filter {
                    it.date == day.date && it.included
                }.sumOf { it.targetSets },
                allEntries.count { it.date == day.date && !it.isPlaceholder && allStages[it.id].orEmpty().isNotEmpty() },
                day.startedAt, day.lastActiveAt, day.finishedAt, day.reopenedAt
            )
            val resolution = TrainingRules.resolveSession(facts, now, idleMinutes = idleMinutes)
            if (resolution.shouldPersistCompletion) {
                val ended = resolution.endedAt ?: facts.lastActiveAt ?: now
                dao.putDay(day.copy(finishedAt = ended))
                val key = "${day.date}:${facts.startedAt ?: ended}"
                val exists = dao.backupRecords().any { it.sessionKey == key && it.success }
                if (!exists) saveAutoBackup(key)
            }
        }
    }

    fun resolve(date: String, day: DayEntity?): SessionResolution {
        val d = day ?: DayEntity(date)
        return TrainingRules.resolveSession(
            sessionFacts(d),
            System.currentTimeMillis(),
            idleMinutes = settings.value.idleMinutes
        )
    }

    fun suggestedTemplateIndex(date: LocalDate = LocalDate.now()): Int? {
        val activeTemplates = templates.value.filter { it.deletedAt == null }
        val suggested = TrainingPlanRules.resolveDay(
            plan = plan.value,
            slots = planSlots.value,
            templates = activeTemplates,
            dayTemplates = dayTemplates.value,
            days = days.value,
            date = date
        ) as? PlanDayResolution.Training ?: return null
        return activeTemplates.indexOfFirst { it.id == suggested.templateId }.takeIf { it >= 0 }
    }
}
