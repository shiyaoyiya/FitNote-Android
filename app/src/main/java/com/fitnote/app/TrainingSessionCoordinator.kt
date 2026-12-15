package com.fitnote.app

import android.app.Application
import androidx.room.withTransaction
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.RestTimerEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.data.TrainingPreferencesEntity
import com.fitnote.app.data.toThemeSettings
import com.fitnote.app.domain.PlanDayResolution
import com.fitnote.app.domain.SessionFacts
import com.fitnote.app.domain.SessionResolution
import com.fitnote.app.domain.SessionState
import com.fitnote.app.domain.TrainingPlanRules
import com.fitnote.app.domain.TrainingRules
import com.fitnote.app.platform.TimerScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.LocalDate

/** Owns derived training state, session convergence, automatic recovery and rest timer. */
internal class TrainingSessionCoordinator(
    private val app: Application,
    private val db: AppDatabase,
    private val scope: CoroutineScope,
    private val localBackups: LocalBackupUseCases,
    private val days: StateFlow<List<DayEntity>>,
    private val entries: StateFlow<List<EntryEntity>>,
    private val stages: StateFlow<List<StageEntity>>,
    private val dayActions: StateFlow<List<DayActionEntity>>,
    private val templates: StateFlow<List<TemplateEntity>>,
    private val plan: StateFlow<PlanEntity?>,
    private val planSlots: StateFlow<List<PlanSlotEntity>>,
    private val dayTemplates: StateFlow<List<DayTemplateEntity>>,
    private val timer: StateFlow<RestTimerEntity?>,
    private val defaultRestSeconds: () -> Int,
    private val notify: (String) -> Unit
) {
    private val dao = db.dao()

    private fun today() = LocalDate.now().toString()

    fun finishTraining(date: String = today()) = scope.launch(Dispatchers.IO) {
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
            localBackups.saveAutoBackup(key)
        }
        notify("训练已结束")
    }

    fun startRest(seconds: Int? = null) = scope.launch(Dispatchers.IO) {
        val duration = (seconds ?: defaultRestSeconds()).coerceIn(15, 600)
        val end = System.currentTimeMillis() + duration * 1000L
        dao.putTimer(RestTimerEntity(endAt = end, durationSeconds = duration, label = "组间休息", running = true))
        TimerScheduler.start(app, end, duration)
    }

    fun stopRest() = scope.launch(Dispatchers.IO) {
        dao.putTimer((timer.value ?: RestTimerEntity()).copy(running = false, endAt = null))
        TimerScheduler.stop(app)
    }

    fun tick() = scope.launch(Dispatchers.IO) { reconcileSessions() }

    fun retryBackup(sessionKey: String) = scope.launch(Dispatchers.IO) {
        localBackups.saveAutoBackup(sessionKey)
    }

    internal suspend fun databaseSessionFacts(day: DayEntity): SessionFacts {
        val stageEntryIds = dao.stages().mapTo(mutableSetOf()) { it.entryId }
        val valid = dao.entries().count {
            it.date == day.date && !it.isPlaceholder && it.id in stageEntryIds
        }
        val planned = dao.dayActions().filter {
            it.date == day.date && it.included
        }.sumOf { it.targetSets }
        return SessionFacts(
            day.date,
            day.isRestDay,
            planned,
            valid,
            day.startedAt,
            day.lastActiveAt,
            day.finishedAt,
            day.reopenedAt
        )
    }

    internal suspend fun configuredIdleMinutes(): Int =
        (dao.preferences() ?: TrainingPreferencesEntity()).toThemeSettings().idleMinutes

    suspend fun reconcileSessions(now: Long = System.currentTimeMillis()) {
        val allDays = dao.days()
        val allEntries = dao.entries()
        val allStages = dao.stages().groupBy { it.entryId }
        val allPlanned = dao.dayActions()
        val idleMinutes = configuredIdleMinutes()
        allDays.forEach { day ->
            val facts = SessionFacts(
                day.date,
                day.isRestDay,
                allPlanned.filter {
                    it.date == day.date && it.included
                }.sumOf { it.targetSets },
                allEntries.count {
                    it.date == day.date && !it.isPlaceholder && allStages[it.id].orEmpty().isNotEmpty()
                },
                day.startedAt,
                day.lastActiveAt,
                day.finishedAt,
                day.reopenedAt
            )
            val resolution = TrainingRules.resolveSession(facts, now, idleMinutes = idleMinutes)
            if (resolution.shouldPersistCompletion) {
                val ended = resolution.endedAt ?: facts.lastActiveAt ?: now
                dao.putDay(day.copy(finishedAt = ended))
                val key = "${day.date}:${facts.startedAt ?: ended}"
                val exists = dao.backupRecords().any { it.sessionKey == key && it.success }
                if (!exists) localBackups.saveAutoBackup(key)
            }
        }
    }

    fun resolve(date: String, day: DayEntity?, idleMinutes: Int): SessionResolution {
        val d = day ?: DayEntity(date)
        val stageByEntry = stages.value.groupBy { it.entryId }
        val valid = entries.value.count {
            it.date == d.date && !it.isPlaceholder && stageByEntry[it.id].orEmpty().isNotEmpty()
        }
        val planned = dayActions.value.filter {
            it.date == d.date && it.included
        }.sumOf { it.targetSets }
        val facts = SessionFacts(
            d.date,
            d.isRestDay,
            planned,
            valid,
            d.startedAt,
            d.lastActiveAt,
            d.finishedAt,
            d.reopenedAt
        )
        return TrainingRules.resolveSession(
            facts,
            System.currentTimeMillis(),
            idleMinutes = idleMinutes
        )
    }

    fun suggestedTemplateIndex(date: LocalDate): Int? {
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
