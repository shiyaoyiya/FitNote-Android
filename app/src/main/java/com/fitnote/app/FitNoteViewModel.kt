package com.fitnote.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.AutoBackupState
import com.fitnote.app.backup.AutoBackupStore
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.ParsedBackup
import com.fitnote.app.backup.TemplateImportPreview
import com.fitnote.app.backup.TemplateImportRequest
import com.fitnote.app.data.*
import com.fitnote.app.domain.*
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * UI-facing state facade. Mutation workflows are implemented by feature-specific
 * use cases/coordinators; this class only exposes observable state and forwards commands.
 */
class FitNoteViewModel(app: Application) : AndroidViewModel(app) {
    val db = AppDatabase.get(app)
    val dao = db.dao()
    val gateway = BackupGateway(db)
    private val settingsStore = SettingsStore(app)
    private val themeCache = ThemeModeCache(app)
    val statPartDisplay = StatPartDisplayStore(app)
    private val guidePromptStore = GuidePromptStore(app)
    private val _guidePromptDismissedForever = MutableStateFlow(guidePromptStore.isDismissedForever())
    val guidePromptDismissedForever: StateFlow<Boolean> = _guidePromptDismissedForever

    fun dismissFirstWorkoutGuideForever() {
        guidePromptStore.setDismissedForever(true)
        _guidePromptDismissedForever.value = true
    }

    fun hasHomeTourSeen(): Boolean = guidePromptStore.isHomeTourSeen()

    fun markHomeTourSeen() {
        guidePromptStore.setHomeTourSeen(true)
    }

    /** 是否已有至少一条「已完成」的训练记录；用于决定第一次训练新手指引弹窗是否还要出现。 */
    fun hasCompletedWorkout(now: Long = System.currentTimeMillis()): Boolean =
        FirstWorkoutGuide.hasCompletedWorkout(
            days = days.value,
            entries = entries.value,
            stages = stages.value,
            dayActions = dayActions.value,
            idleMinutes = settings.value.idleMinutes,
            now = now
        )

    val message = MutableSharedFlow<String>(extraBufferCapacity = 4)

    private fun notify(text: String) {
        message.tryEmit(text)
    }

    // 首屏数据门控：所有 Room 观察流在 ViewModel 创建时就以 Eagerly 启动并各自打上 key，
    // 只有每一路都至少发出过一次真实查询结果（空表也会发空列表），dataReady 才变 true。
    // FitNoteRoot 在此之前只画环境光背景，避免先渲染“空数据骨架”再逐块跳成真实内容。
    private val coreReadyKeys = MutableStateFlow<Set<String>>(emptySet())
    private val requiredCoreKeys = setOf(
        "actions", "templates", "templateActions", "days", "dayTemplates", "dayActions",
        "entries", "stages", "profile", "weights", "anniversaries", "plan", "planSlots",
        "backupRecords", "timer", "preferences", "categories", "subcategories",
        "actionCategories", "actionSubcategories", "statConfig", "statBaselines"
    )
    val dataReady: StateFlow<Boolean> = coreReadyKeys
        .map { it.containsAll(requiredCoreKeys) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private fun <T> kotlinx.coroutines.flow.Flow<T>.tracked(key: String): kotlinx.coroutines.flow.Flow<T> =
        onEach { coreReadyKeys.update { ready -> ready + key } }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.cached(initial: T, coreKey: String? = null): StateFlow<T> =
        if (coreKey == null) {
            stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)
        } else {
            tracked(coreKey).stateIn(viewModelScope, SharingStarted.Eagerly, initial)
        }

    val actions = dao.observeActions().cached(emptyList(), "actions")
    val templates = dao.observeTemplates().cached(emptyList(), "templates")
    val templateActions = dao.observeTemplateActions().cached(emptyList(), "templateActions")
    val days = dao.observeDays().cached(emptyList(), "days")
    val dayTemplates = dao.observeDayTemplates().cached(emptyList(), "dayTemplates")
    val dayActions = dao.observeDayActions().cached(emptyList(), "dayActions")
    val entries = dao.observeEntries().cached(emptyList(), "entries")
    val stages = dao.observeStages().cached(emptyList(), "stages")
    val profile = dao.observeProfile().cached(null, "profile")
    val weights = dao.observeWeights().cached(emptyList(), "weights")
    val anniversaries = dao.observeAnniversaries().cached(emptyList(), "anniversaries")
    val plan = dao.observePlan().cached(null, "plan")
    val planSlots = dao.observePlanSlots().cached(emptyList(), "planSlots")
    val backupRecords = dao.observeBackupRecords().cached(emptyList(), "backupRecords")
    val timer = dao.observeTimer().cached(null, "timer")
    val preferences = dao.observePreferences().cached(TrainingPreferencesEntity(), "preferences")
    // 直接监听 Room 的 preferences 表，不要经过带占位默认值（themeMode = "system"）的
    // `preferences` StateFlow：否则在真实设置读出来之前会先冒出一帧 "system"，
    // 系统是深色的用户会看到“浅色启动后闪一下深色页面再跳回保存的浅色”。
    val settings: StateFlow<ThemeSettings> = dao.observePreferences()
        .tracked("preferences")
        .map { (it ?: TrainingPreferencesEntity()).toThemeSettings() }
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            ThemeSettings(themeMode = themeCache.readOrDefault())
        )
    val categories = dao.observeCategories().cached(emptyList(), "categories")
    val subcategories = dao.observeSubcategories().cached(emptyList(), "subcategories")
    val actionCategories = dao.observeActionCategories().cached(emptyList(), "actionCategories")
    val actionSubcategories = dao.observeActionSubcategories().cached(emptyList(), "actionSubcategories")
    val statConfig = dao.observeStatConfig().cached(null, "statConfig")
    val statBaselines = dao.observeStatBaselines().cached(emptyList(), "statBaselines")

    private val bodyPlan = BodyPlanUseCases(db, { LocalDate.now().toString() }, System::currentTimeMillis, ::notify)
    private val planImportCoordinator = com.fitnote.app.planshare.RoomPlanImportCoordinator(db)
    private val _hasImportBackup = MutableStateFlow(false)
    val hasImportBackup: StateFlow<Boolean> = _hasImportBackup.asStateFlow()
    private val trainingCatalog = TrainingCatalogUseCases(db, ::notify)
    private val localBackups = LocalBackupUseCases(app, gateway)
    private val autoBackupStore = AutoBackupStore(app)
    private val trainingDay = TrainingDayCoordinator(
        app = app,
        db = db,
        scope = viewModelScope,
        localBackups = localBackups,
        days = days,
        entries = entries,
        stages = stages,
        dayActions = dayActions,
        templates = templates,
        plan = plan,
        planSlots = planSlots,
        dayTemplates = dayTemplates,
        timer = timer,
        defaultRestSeconds = { settings.value.defaultRestSeconds },
        notify = ::notify,
        onTrainingFinished = { autoBackup.onTrainingFinished() }
    )
    private val backupExchange = BackupExchangeCoordinator(
        app = app,
        db = db,
        gateway = gateway,
        localBackups = localBackups,
        autoBackupStore = autoBackupStore,
        scope = viewModelScope,
        reconcileSessions = { trainingDay.reconcileSessions() },
        notify = ::notify
    )
    // lazy：AutoBackupCoordinator 需要读取 trainingDay 是否训练中，而 trainingDay 的训练结束
    // 回调又指向 autoBackup，用 lazy 打破构造顺序上的循环引用（回调只在实际事件发生后才执行）。
    private val autoBackup: AutoBackupCoordinator by lazy {
        AutoBackupCoordinator(
            app = app,
            gateway = gateway,
            localBackups = localBackups,
            backupExchange = backupExchange,
            store = autoBackupStore,
            scope = viewModelScope,
            isTrainingActive = { trainingDay.isTrainingActiveNow() },
            notify = ::notify
        )
    }

    val autoBackupState: StateFlow<AutoBackupState> get() = autoBackup.state

    fun setAutoBackupEnabled(enabled: Boolean) = autoBackup.setEnabled(enabled)
    fun retryAutoBackupNow() = autoBackup.retryNow()
    fun bindAutoBackupAccount(
        serverUrl: String,
        session: SessionState,
        onSessionExpired: suspend (AccountSession, String) -> Unit
    ) = autoBackup.bindAccount(serverUrl, session, onSessionExpired)

    val pendingImport: StateFlow<ParsedBackup?> get() = backupExchange.pendingImport
    val backupDirectory: StateFlow<BackupDirectoryState> get() = backupExchange.backupDirectory
    val localBackupProgress: StateFlow<Float?> get() = backupExchange.localBackupProgress
    val localBackupFailed: StateFlow<Boolean> get() = backupExchange.localBackupFailed
    val pendingTemplateExchange: StateFlow<TemplateImportPreview?> get() =
        backupExchange.pendingTemplateExchange
    val pendingTrainingText: StateFlow<TrainingTextPreview?> get() = backupExchange.pendingTrainingText
    val busy: StateFlow<Boolean> get() = backupExchange.busy

    init {
        viewModelScope.launch(Dispatchers.IO) {
            // 写入/校正类维护工作放到首屏真实数据已经可读之后再做，避免启动瞬间的写事务
            // 和首屏那批观察查询抢 Room 执行器，导致内容晚一两帧才补出来。
            dataReady.first { it }
            val legacySettings = settingsStore.settings.first().toEntity()
            if (themeCache.needsDefaultLightMigration()) {
                val current = dao.preferences()
                val next = (current ?: legacySettings).copy(themeMode = "light")
                if (current == null || current.themeMode != "light") dao.putPreferences(next)
                themeCache.write("light")
                themeCache.markDefaultLightMigrated()
            } else {
                db.withTransaction {
                    if (dao.preferences() == null) dao.putPreferences(legacySettings)
                }
                themeCache.write((dao.preferences() ?: legacySettings).themeMode)
            }
            trainingCatalog.ensureDefaultCategories()
            trainingDay.reconcileSessions()
            _hasImportBackup.value = planImportCoordinator.hasBackup()
        }
        // 恢复本地备份目录放到首屏稳定后再做：冷启动瞬间在 IO 线程解析最新多份 ~1MB 备份 JSON
        // 会瞬时分配上百 MB，触发阻塞主线程的 GC（实测 140ms+）并抢占 JIT，拖出冷启动长帧。
        viewModelScope.launch {
            dataReady.first { it }
            kotlinx.coroutines.delay(2200)
            backupExchange.restoreSavedDirectory()
        }
    }

    fun reportMessage(text: String) = notify(text)

    // Backup, portable export and exchange commands.
    fun importPreview(uri: Uri) = backupExchange.importPreview(uri)
    fun previewBackupText(text: String) = backupExchange.previewBackupText(text)
    fun previewDirectoryBackup(documentUri: String) = backupExchange.previewDirectoryBackup(documentUri)
    fun selectBackupDirectory(uri: Uri) = backupExchange.selectBackupDirectory(uri)
    fun scanBackupDirectory() = backupExchange.scanBackupDirectory()
    fun loadMoreBackupDirectory() = backupExchange.loadMoreBackupDirectory()
    fun saveBackupToDirectory() = backupExchange.saveBackupToDirectory()
    fun deleteLocalBackup(documentUri: String) = backupExchange.deleteLocalBackup(documentUri)
    fun cancelImport() = backupExchange.cancelImport()
    fun confirmImport(overwrite: Boolean) = backupExchange.confirmImport(overwrite)
    fun exportTo(
        uri: Uri,
        backupType: String = "full",
        onDone: (Boolean, String?) -> Unit = { _, _ -> }
    ) = backupExchange.exportTo(uri, backupType, onDone)
    fun prepareTrainingCsvExport(onReady: (String?) -> Unit) =
        backupExchange.prepareTrainingCsvExport(onReady)
    fun exportTrainingCsv(uri: Uri, onDone: (Result<Int>) -> Unit = {}) =
        backupExchange.exportTrainingCsv(uri, onDone)
    fun copyBackupToClipboard(onDone: (Result<Unit>) -> Unit = {}) =
        backupExchange.copyBackupToClipboard(onDone)
    fun pasteBackupFromClipboard(onReady: (Result<String?>) -> Unit = {}) =
        backupExchange.pasteBackupFromClipboard(onReady)
    fun prepareShareBackup(onReady: (Result<Uri>) -> Unit) =
        backupExchange.prepareShareBackup(onReady)
    fun previewTemplateExchange(uri: Uri) = backupExchange.previewTemplateExchange(uri)
    fun previewTemplateExchangeText(text: String) = backupExchange.previewTemplateExchangeText(text)
    fun cancelTemplateExchange() = backupExchange.cancelTemplateExchange()
    fun previewTrainingText(date: String, text: String) =
        backupExchange.previewTrainingText(date, text)
    fun cancelTrainingTextImport() = backupExchange.cancelTrainingTextImport()
    fun confirmTrainingTextImport(request: TrainingTextImportRequest) =
        backupExchange.confirmTrainingTextImport(request)
    fun copyTrainingText(date: String, onReady: (String?) -> Unit) =
        backupExchange.copyTrainingText(date, onReady)
    fun confirmTemplateExchange(request: TemplateImportRequest, onDone: (Boolean) -> Unit = {}) =
        backupExchange.confirmTemplateExchange(request, onDone)
    fun loadTemplateExportText(templateIds: Set<String>, onReady: (String?) -> Unit) =
        backupExchange.loadTemplateExportText(templateIds, onReady)
    fun exportTemplatesTo(uri: Uri, templateIds: Set<String>) =
        backupExchange.exportTemplatesTo(uri, templateIds)

    // Preferences, catalog and reusable-template commands.
    fun updateSettings(transform: (ThemeSettings) -> ThemeSettings) = viewModelScope.launch {
        val current = (dao.preferences() ?: TrainingPreferencesEntity()).toThemeSettings()
        val next = transform(current).let {
            if (it.showTodayEntry) it else it.copy(showQuickWeightEntry = false)
        }
        themeCache.write(next.themeMode)
        settingsStore.update { next }
        dao.putPreferences(next.toEntity())
    }

    fun updateStatPartDisplay(transform: (StatPartDisplayConfig) -> StatPartDisplayConfig) =
        statPartDisplay.update(transform)

    fun addCategory(name: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { trainingCatalog.addCategory(name) }
    fun renameCategory(id: String, name: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { trainingCatalog.renameCategory(id, name) }
    fun deleteCategory(
        id: String,
        migrateToId: String? = null,
        onResult: (CategoryCommandResult) -> Unit = {}
    ) = categoryCommand(onResult) { trainingCatalog.deleteCategory(id, migrateToId) }
    fun addSubcategory(categoryId: String, name: String, onResult: (CategoryCommandResult) -> Unit = {}) =
        categoryCommand(onResult) { trainingCatalog.addSubcategory(categoryId, name) }
    fun renameSubcategory(
        categoryId: String,
        id: String,
        name: String,
        onResult: (CategoryCommandResult) -> Unit = {}
    ) = categoryCommand(onResult) { trainingCatalog.renameSubcategory(categoryId, id, name) }
    fun deleteSubcategory(
        categoryId: String,
        id: String,
        onResult: (CategoryCommandResult) -> Unit = {}
    ) = categoryCommand(onResult) { trainingCatalog.deleteSubcategory(categoryId, id) }

    private fun categoryCommand(
        onResult: (CategoryCommandResult) -> Unit,
        command: suspend () -> CategoryCommandResult
    ) = viewModelScope.launch {
        val result = kotlinx.coroutines.withContext(Dispatchers.IO) { command() }
        notify(result.message)
        onResult(result)
    }

    fun addOrUpdateAction(
        id: String?,
        name: String,
        categories: String,
        subcategories: String,
        recordMode: ActionRecordMode,
        mode: BodyweightMode,
        createdAt: Long = System.currentTimeMillis()
    ) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.saveAction(id, name, categories, subcategories, recordMode, mode, createdAt)
    }
    fun deleteAction(id: String) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.deleteAction(id)
    }
    fun saveTemplate(
        id: String?,
        name: String,
        color: String,
        links: List<Pair<String, Int>>,
        onSaved: (String?) -> Unit = {},
        quiet: Boolean = false
    ) = viewModelScope.launch {
        val savedId = withContext(Dispatchers.IO) { trainingCatalog.saveTemplate(id, name, color, links, quiet) }
        if (savedId != null) onSaved(savedId)
    }
    fun reorderTemplates(orderedIds: List<String>) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.reorderTemplates(orderedIds)
    }
    fun deleteTemplate(id: String) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.deleteTemplate(id)
    }
    fun restoreTemplate(id: String) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.restoreTemplate(id)
    }
    fun duplicateTemplate(id: String) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.duplicateTemplate(id)
    }
    fun applyTemplate(date: String, templateId: String): Job = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.applyTemplate(date, templateId)
    }

    // Day actions, sets, timer and session commands.
    fun addDayAction(date: String, actionId: String, onResult: (DayActionChangeResult) -> Unit = {}) =
        trainingDay.addDayAction(date, actionId, onResult)
    fun removeDayAction(
        date: String,
        actionId: String,
        confirmed: Boolean = false,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = trainingDay.removeDayAction(date, actionId, confirmed, onResult)
    fun reorderDayActions(
        date: String,
        orderedActionIds: List<String>,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = trainingDay.reorderDayActions(date, orderedActionIds, onResult)
    fun setRestDay(date: String, rest: Boolean) = trainingDay.setRestDay(date, rest)
    fun saveRestDay(date: String, reason: String, color: String, onResult: (DayTypeResult) -> Unit = {}) =
        trainingDay.saveRestDay(date, reason, color, onResult)
    fun saveAerobicDay(
        date: String,
        name: String,
        minutes: Double,
        color: String,
        onResult: (DayTypeResult) -> Unit = {}
    ) = trainingDay.saveAerobicDay(date, name, minutes, color, onResult)
    fun clearDayType(date: String, onResult: (DayTypeResult) -> Unit = {}) =
        trainingDay.clearDayType(date, onResult)
    fun clearDayTraining(date: String, onResult: (Boolean) -> Unit = {}) =
        trainingDay.clearDayTraining(date, onResult)
    fun finishTraining(date: String = LocalDate.now().toString()) = trainingDay.finishTraining(date)
    fun finishTrainingOnLastCardCollapsed(date: String = LocalDate.now().toString()) =
        trainingDay.finishTrainingOnLastCardCollapsed(date)
    fun saveEntry(
        date: String,
        actionId: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        editingId: String? = null,
        side: String? = null,
        mode: String? = null
    ) = trainingDay.saveEntry(date, actionId, type, inputStages, editingId, side, mode)
    fun convertPlaceholder(
        id: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        side: String? = null,
        mode: String? = null
    ) = trainingDay.convertPlaceholder(id, type, inputStages, side, mode)
    fun addPlaceholder(date: String, actionId: String) = trainingDay.addPlaceholder(date, actionId)
    fun deleteEntry(id: String) = trainingDay.deleteEntry(id)
    fun saveDraft(date: String, templateId: String?, scroll: Int, weight: String, reps: String, actionId: String?) =
        trainingDay.saveDraft(date, templateId, scroll, weight, reps, actionId)
    fun clearDraft(date: String) = trainingDay.clearDraft(date)
    fun startRest(seconds: Int? = null, label: String? = null, date: String? = null) = trainingDay.startRest(seconds, label, date)
    fun stopRest() = trainingDay.stopRest()
    fun completeRest() = trainingDay.completeRest()
    fun adjustRest(deltaSeconds: Int) = trainingDay.adjustRest(deltaSeconds)
    fun tick() = trainingDay.tick()
    fun retryBackup(sessionKey: String) = trainingDay.retryBackup(sessionKey)
    suspend fun reconcileSessions(now: Long = System.currentTimeMillis()) =
        trainingDay.reconcileSessions(now)
    fun resolve(date: String, day: DayEntity?): SessionResolution =
        trainingDay.resolve(date, day, settings.value.idleMinutes)
    fun suggestedTemplateIndex(date: LocalDate = LocalDate.now()): Int? =
        trainingDay.suggestedTemplateIndex(date)

    // Body, anniversary and plan commands.
    fun saveBodyProfile(gender: String, birth: String, height: Double, weight: Double, factor: Double) =
        viewModelScope.launch(Dispatchers.IO) {
            bodyPlan.saveBodyProfile(gender, birth, height, weight, factor)
        }
    fun recordWeight(date: String, weight: Double) = viewModelScope.launch(Dispatchers.IO) {
        bodyPlan.recordWeight(date, weight)
    }
    fun deleteWeight(date: String) = viewModelScope.launch(Dispatchers.IO) {
        bodyPlan.deleteWeight(date)
    }
    fun saveAnniversary(id: String?, title: String, date: String, show: Boolean) =
        viewModelScope.launch(Dispatchers.IO) {
            bodyPlan.saveAnniversary(id, title, date, show)
        }
    fun deleteAnniversary(id: String) = viewModelScope.launch(Dispatchers.IO) {
        bodyPlan.deleteAnniversary(id)
    }
    fun savePlan(
        mode: String,
        cycleLength: Int,
        slots: List<Pair<Int, String>>,
        announce: Boolean = true
    ) = viewModelScope.launch(Dispatchers.IO) {
        bodyPlan.savePlan(mode, cycleLength, slots, announce)
    }

    /** 刷新「是否存在计划导入前备份」，供分化计划页决定恢复入口是否可见。 */
    fun refreshImportBackup() = viewModelScope.launch(Dispatchers.IO) {
        _hasImportBackup.value = planImportCoordinator.hasBackup()
    }

    /** 还原导入前的整套 plans 行与两种 mode 槽位；不删除导入生成的模板副本。 */
    fun restoreImportedPlan() = viewModelScope.launch(Dispatchers.IO) {
        val restored = planImportCoordinator.restoreLatestBackup()
        _hasImportBackup.value = planImportCoordinator.hasBackup()
        notify(if (restored) "已恢复导入前的计划" else "没有可恢复的计划备份")
    }
}
