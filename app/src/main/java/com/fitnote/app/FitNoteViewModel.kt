package com.fitnote.app

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.withTransaction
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
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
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

    val message = MutableSharedFlow<String>(extraBufferCapacity = 4)

    private fun notify(text: String) {
        message.tryEmit(text)
    }

    private fun <T> kotlinx.coroutines.flow.Flow<T>.cached(initial: T) =
        stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), initial)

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
    val settings: StateFlow<ThemeSettings> = preferences
        .map { (it ?: TrainingPreferencesEntity()).toThemeSettings() }
        .stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            ThemeSettings(themeMode = themeCache.readOrDefault())
        )
    val categories = dao.observeCategories().cached(emptyList())
    val subcategories = dao.observeSubcategories().cached(emptyList())
    val actionCategories = dao.observeActionCategories().cached(emptyList())
    val actionSubcategories = dao.observeActionSubcategories().cached(emptyList())
    val statConfig = dao.observeStatConfig().cached(null)
    val statBaselines = dao.observeStatBaselines().cached(emptyList())

    private val bodyPlan = BodyPlanUseCases(db, { LocalDate.now().toString() }, System::currentTimeMillis, ::notify)
    private val trainingCatalog = TrainingCatalogUseCases(db, ::notify)
    private val localBackups = LocalBackupUseCases(app, gateway)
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
        notify = ::notify
    )
    private val backupExchange = BackupExchangeCoordinator(
        app = app,
        db = db,
        gateway = gateway,
        localBackups = localBackups,
        scope = viewModelScope,
        reconcileSessions = { trainingDay.reconcileSessions() },
        notify = ::notify
    )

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
            val legacySettings = settingsStore.settings.first().toEntity()
            db.withTransaction {
                if (dao.preferences() == null) dao.putPreferences(legacySettings)
            }
            themeCache.write((dao.preferences() ?: legacySettings).themeMode)
            trainingCatalog.ensureDefaultCategories()
            trainingDay.reconcileSessions()
        }
        backupExchange.restoreSavedDirectory()
    }

    fun reportMessage(text: String) = notify(text)

    // Backup, portable export and exchange commands.
    fun importPreview(uri: Uri) = backupExchange.importPreview(uri)
    fun previewBackupText(text: String) = backupExchange.previewBackupText(text)
    fun previewDirectoryBackup(documentUri: String) = backupExchange.previewDirectoryBackup(documentUri)
    fun selectBackupDirectory(uri: Uri) = backupExchange.selectBackupDirectory(uri)
    fun scanBackupDirectory() = backupExchange.scanBackupDirectory()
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
        val next = transform(current)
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
        unilateral: Boolean,
        mode: BodyweightMode,
        createdAt: Long = System.currentTimeMillis()
    ) = viewModelScope.launch(Dispatchers.IO) {
        trainingCatalog.saveAction(id, name, categories, subcategories, unilateral, mode, createdAt)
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
    fun saveEntry(
        date: String,
        actionId: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        editingId: String? = null
    ) = trainingDay.saveEntry(date, actionId, type, inputStages, editingId)
    fun convertPlaceholder(id: String, type: SetType, inputStages: List<Pair<Int, Double>>) =
        trainingDay.convertPlaceholder(id, type, inputStages)
    fun addPlaceholder(date: String, actionId: String) = trainingDay.addPlaceholder(date, actionId)
    fun deleteEntry(id: String) = trainingDay.deleteEntry(id)
    fun saveDraft(date: String, templateId: String?, scroll: Int, weight: String, reps: String, actionId: String?) =
        trainingDay.saveDraft(date, templateId, scroll, weight, reps, actionId)
    fun clearDraft(date: String) = trainingDay.clearDraft(date)
    fun startRest(seconds: Int? = null) = trainingDay.startRest(seconds)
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
    fun savePlan(mode: String, cycleLength: Int, slots: List<Pair<Int, String>>) =
        viewModelScope.launch(Dispatchers.IO) {
            bodyPlan.savePlan(mode, cycleLength, slots)
        }
}
