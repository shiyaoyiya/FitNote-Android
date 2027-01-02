package com.fitnote.app

import android.app.Application
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionChangeResult
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.DayTypeResult
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.RestTimerEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.SessionResolution
import com.fitnote.app.domain.SetType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate

/** Stable command facade over day commands, set entry and session convergence. */
internal class TrainingDayCoordinator(
    app: Application,
    db: AppDatabase,
    scope: CoroutineScope,
    localBackups: LocalBackupUseCases,
    days: StateFlow<List<DayEntity>>,
    entries: StateFlow<List<EntryEntity>>,
    stages: StateFlow<List<StageEntity>>,
    dayActions: StateFlow<List<DayActionEntity>>,
    templates: StateFlow<List<TemplateEntity>>,
    plan: StateFlow<PlanEntity?>,
    planSlots: StateFlow<List<PlanSlotEntity>>,
    dayTemplates: StateFlow<List<DayTemplateEntity>>,
    timer: StateFlow<RestTimerEntity?>,
    defaultRestSeconds: () -> Int,
    notify: (String) -> Unit,
    onTrainingFinished: () -> Unit = {}
) {
    private val sessions = TrainingSessionCoordinator(
        app, db, scope, localBackups, days, entries, stages, dayActions, templates,
        plan, planSlots, dayTemplates, timer, defaultRestSeconds, notify, onTrainingFinished
    )
    private val entriesCoordinator = TrainingEntryCoordinator(db, scope, sessions, notify)
    private val commands = TrainingDayCommandCoordinator(
        db = db,
        scope = scope,
        days = days,
        entries = entries,
        reconcileSessions = { sessions.reconcileSessions() },
        notify = notify
    )

    fun addDayAction(date: String, actionId: String, onResult: (DayActionChangeResult) -> Unit = {}) =
        commands.addDayAction(date, actionId, onResult)
    fun removeDayAction(
        date: String,
        actionId: String,
        confirmed: Boolean = false,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = commands.removeDayAction(date, actionId, confirmed, onResult)
    fun reorderDayActions(
        date: String,
        orderedActionIds: List<String>,
        onResult: (DayActionChangeResult) -> Unit = {}
    ) = commands.reorderDayActions(date, orderedActionIds, onResult)
    fun setRestDay(date: String, rest: Boolean) = commands.setRestDay(date, rest)
    fun saveRestDay(date: String, reason: String, color: String, onResult: (DayTypeResult) -> Unit = {}) =
        commands.saveRestDay(date, reason, color, onResult)
    fun saveAerobicDay(
        date: String,
        name: String,
        minutes: Double,
        color: String,
        onResult: (DayTypeResult) -> Unit = {}
    ) = commands.saveAerobicDay(date, name, minutes, color, onResult)
    fun clearDayType(date: String, onResult: (DayTypeResult) -> Unit = {}) =
        commands.clearDayType(date, onResult)
    fun clearDayTraining(date: String, onResult: (Boolean) -> Unit = {}) =
        commands.clearDayTraining(date) { cleared ->
            if (cleared && date == LocalDate.now().toString()) sessions.stopRest()
            onResult(cleared)
        }

    fun finishTraining(date: String = LocalDate.now().toString()) = sessions.finishTraining(date)
    fun finishTrainingOnLastCardCollapsed(date: String = LocalDate.now().toString()) =
        sessions.finishTrainingOnLastCardCollapsed(date)
    fun saveEntry(
        date: String,
        actionId: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        editingId: String? = null,
        side: String? = null,
        mode: String? = null
    ) = entriesCoordinator.saveEntry(date, actionId, type, inputStages, editingId, side, mode)
    fun convertPlaceholder(
        id: String,
        type: SetType,
        inputStages: List<Pair<Int, Double>>,
        side: String? = null,
        mode: String? = null
    ) = entriesCoordinator.convertPlaceholder(id, type, inputStages, side, mode)
    fun addPlaceholder(date: String, actionId: String) =
        entriesCoordinator.addPlaceholder(date, actionId)
    fun deleteEntry(id: String) = entriesCoordinator.deleteEntry(id)
    fun saveDraft(date: String, templateId: String?, scroll: Int, weight: String, reps: String, actionId: String?) =
        entriesCoordinator.saveDraft(date, templateId, scroll, weight, reps, actionId)
    fun clearDraft(date: String) = entriesCoordinator.clearDraft(date)

    fun startRest(seconds: Int? = null, label: String? = null, date: String? = null) = sessions.startRest(seconds, label, date)
    fun stopRest() = sessions.stopRest()
    fun completeRest() = sessions.completeRest()
    fun adjustRest(deltaSeconds: Int) = sessions.adjustRest(deltaSeconds)
    fun tick() = sessions.tick()
    fun retryBackup(sessionKey: String) = sessions.retryBackup(sessionKey)
    suspend fun reconcileSessions(now: Long = System.currentTimeMillis()) = sessions.reconcileSessions(now)
    suspend fun isTrainingActiveNow(date: String = LocalDate.now().toString()): Boolean =
        sessions.isTrainingActiveNow(date)
    fun resolve(date: String, day: DayEntity?, idleMinutes: Int): SessionResolution =
        sessions.resolve(date, day, idleMinutes)
    fun suggestedTemplateIndex(date: LocalDate): Int? = sessions.suggestedTemplateIndex(date)
}
