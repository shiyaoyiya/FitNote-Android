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

/** 僵尸计时清理宽限期：到点后给锁屏/后台广播留几秒送达时间，超过仍为 running=true 才视为残留。 */
private const val STALE_TIMER_GRACE_MS = 10_000L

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
    private val notify: (String) -> Unit,
    /** 训练结束（手动、自动收起、超时自动完成）时通知自动备份立即补抓。 */
    private val onTrainingFinished: () -> Unit = {}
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
            when (
                TrainingRules.resolveSession(
                    facts,
                    now,
                    idleMinutes = configuredIdleMinutes(),
                    restTimerActive = restTimerRunning(now)
                ).state
            ) {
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
        stopRestForFinishedTraining()
        val key = "${date}:${day.startedAt ?: now}:manual"
        if (dao.backupRecords().none { it.sessionKey == key && it.success }) {
            localBackups.saveAutoBackup(key)
        }
        notify("训练已结束")
        onTrainingFinished()
    }

    /**
     * 最后一张动作卡片收起（手动点收起，或练满目标组数自动收起）时调用：
     * 只要当天已有至少 1 组有效记录就立即结束训练；前面动作卡片收没收起、还剩几组都不再阻挡。
     * 当天 0 组有效记录时不动（保持待训练），已持久化完成或非今天的日期直接忽略。
     */
    fun finishTrainingOnLastCardCollapsed(date: String = today()) = scope.launch(Dispatchers.IO) {
        if (date != today()) return@launch
        val now = System.currentTimeMillis()
        var finishedDay: DayEntity? = null
        db.withTransaction {
            val existing = dao.days().firstOrNull { it.date == date } ?: return@withTransaction
            val facts = databaseSessionFacts(existing)
            if (facts.validSets <= 0) return@withTransaction
            val resolution = TrainingRules.resolveSession(
                facts,
                now,
                idleMinutes = configuredIdleMinutes(),
                restTimerActive = restTimerRunning(now)
            )
            val updated = when (resolution.state) {
                SessionState.ACTIVE -> existing.copy(
                    startedAt = existing.startedAt ?: now,
                    finishedAt = now
                )
                SessionState.COMPLETED -> {
                    if (existing.finishedAt != null) return@withTransaction
                    existing.copy(finishedAt = resolution.endedAt ?: now)
                }
                else -> return@withTransaction
            }
            dao.putDay(updated)
            finishedDay = updated
        }
        val day = finishedDay ?: return@launch
        stopRestForFinishedTraining()
        val key = "${date}:${day.startedAt ?: now}:manual"
        if (dao.backupRecords().none { it.sessionKey == key && it.success }) {
            localBackups.saveAutoBackup(key)
        }
        notify("训练已结束")
        onTrainingFinished()
    }

    fun startRest(seconds: Int? = null, label: String? = null, date: String? = null) = scope.launch(Dispatchers.IO) {
        val duration = (seconds ?: defaultRestSeconds()).coerceIn(15, 600)
        val end = System.currentTimeMillis() + duration * 1000L
        val sourceLabel = label?.trim()?.takeIf { it.isNotEmpty() } ?: TimerScheduler.DEFAULT_LABEL
        dao.putTimer(RestTimerEntity(endAt = end, durationSeconds = duration, label = sourceLabel, running = true))
        TimerScheduler.start(app, end, duration, sourceLabel, workoutDate = date ?: today())
    }

    fun stopRest() = scope.launch(Dispatchers.IO) {
        dao.putTimer((timer.value ?: RestTimerEntity()).copy(running = false, endAt = null))
        TimerScheduler.stop(app)
    }

    /**
     * 结束训练（手动点「结束训练」或最后一张动作卡片收起自动完成）时同步停掉组间休息计时：
     * 数据库置停，并收掉前台服务、闹钟、状态栏通知和系统悬浮窗，避免训练结束后计时还在跑/响铃。
     */
    private suspend fun stopRestForFinishedTraining() {
        val stored = runCatching { dao.timer() }.getOrNull() ?: timer.value
        if (stored != null && (stored.running || stored.endAt != null)) {
            dao.putTimer(stored.copy(running = false, endAt = null))
        }
        TimerScheduler.stop(app)
    }

    /** Marks the rest timer as ended at zero and tears down service, alarm and notification. */
    fun completeRest() = scope.launch(Dispatchers.IO) {
        dao.putTimer((timer.value ?: RestTimerEntity()).copy(running = false, endAt = null))
        TimerScheduler.stop(app)
    }

    fun adjustRest(deltaSeconds: Int) = scope.launch(Dispatchers.IO) {
        val current = timer.value ?: return@launch
        val endAt = current.endAt ?: return@launch
        if (!current.running) return@launch
        val now = System.currentTimeMillis()
        val adjusted = (endAt + deltaSeconds * 1000L).coerceIn(now + 1000L, now + 3600_000L)
        val remaining = ((adjusted - now) / 1000L).toInt().coerceAtLeast(1)
        dao.putTimer(current.copy(endAt = adjusted))
        // 保留原来的动作名（“下一组 · 动作名”），不能因 ±10 秒调整被重置成默认的“组间休息”，
        // 否则悬浮窗卡片样式底部会从“下一组 · xxx”退化成“总时长 mm:ss”。
        val label = current.label.takeIf { it.isNotBlank() } ?: TimerScheduler.DEFAULT_LABEL
        TimerScheduler.start(app, adjusted, remaining, label)
    }

    fun tick() = scope.launch(Dispatchers.IO) { reconcileSessions() }

    fun retryBackup(sessionKey: String) = scope.launch(Dispatchers.IO) {
        localBackups.saveAutoBackup(sessionKey)
    }

    private fun restTimerRunning(now: Long = System.currentTimeMillis()): Boolean =
        timer.value?.let { it.running && (it.endAt ?: 0L) > now } == true

    internal suspend fun databaseSessionFacts(day: DayEntity): SessionFacts {
        val stageEntryIds = dao.stages().mapTo(mutableSetOf()) { it.entryId }
        val validEntries = dao.entries().filter {
            it.date == day.date && !it.isPlaceholder && it.id in stageEntryIds
        }
        val plannedActions = dao.dayActions().filter {
            it.date == day.date && it.included
        }
        val setsByAction = validEntries.groupBy { it.actionId }
            .mapValues { (_, list) -> TrainingRules.recordedSetCount(list.map { it.side }) }
        val validSetCount = setsByAction.values.sum()
        val unfinished = plannedActions.count { (setsByAction[it.actionId] ?: 0) < it.targetSets }
        return SessionFacts(
            date = day.date,
            isRestDay = day.isRestDay,
            plannedSets = plannedActions.sumOf { it.targetSets },
            validSets = validSetCount,
            startedAt = day.startedAt,
            lastActiveAt = day.lastActiveAt,
            finishedAt = day.finishedAt,
            reopenedAt = day.reopenedAt,
            unfinishedPlannedActions = unfinished
        )
    }

    internal suspend fun configuredIdleMinutes(): Int =
        (dao.preferences() ?: TrainingPreferencesEntity()).toThemeSettings().idleMinutes

    suspend fun reconcileSessions(now: Long = System.currentTimeMillis()) {
        // 残留计时自愈：如果进程在休息计时期间被杀/强行停止，到点广播收不到，
        // 数据库里会留下 running=true 但 endAt 早已过期的“僵尸计时”，训练页会一直卡在 00:00。
        // 正常到点由 RestTimerReceiver 在几毫秒内把 running 置 false；只清理超过宽限期仍没收尾的记录。
        runCatching {
            val stored = dao.timer()
            val endAt = stored?.endAt ?: 0L
            if (stored?.running == true && endAt > 0L && now > endAt + STALE_TIMER_GRACE_MS) {
                dao.putTimer(stored.copy(running = false, endAt = null))
            }
        }
        val allDays = dao.days()
        val allEntries = dao.entries()
        val allStages = dao.stages().groupBy { it.entryId }
        val allPlanned = dao.dayActions()
        val idleMinutes = configuredIdleMinutes()
        val restRunning = (runCatching { dao.timer() }.getOrNull() ?: timer.value)
            ?.let { it.running && (it.endAt ?: 0L) > now } == true
        val todayDate = today()
        var completedToday = false
        allDays.forEach { day ->
            val dayPlanned = allPlanned.filter { it.date == day.date && it.included }
            val dayValid = allEntries.filter {
                it.date == day.date && !it.isPlaceholder && allStages[it.id].orEmpty().isNotEmpty()
            }
            val setsByAction = dayValid.groupBy { it.actionId }
                .mapValues { (_, list) -> TrainingRules.recordedSetCount(list.map { it.side }) }
            val unfinished = dayPlanned.count { (setsByAction[it.actionId] ?: 0) < it.targetSets }
            val facts = SessionFacts(
                date = day.date,
                isRestDay = day.isRestDay,
                plannedSets = dayPlanned.sumOf { it.targetSets },
                validSets = setsByAction.values.sum(),
                startedAt = day.startedAt,
                lastActiveAt = day.lastActiveAt,
                finishedAt = day.finishedAt,
                reopenedAt = day.reopenedAt,
                unfinishedPlannedActions = unfinished
            )
            val resolution = TrainingRules.resolveSession(
                facts,
                now,
                idleMinutes = idleMinutes,
                restTimerActive = restRunning
            )
            if (resolution.shouldPersistCompletion) {
                val ended = resolution.endedAt ?: facts.lastActiveAt ?: now
                dao.putDay(day.copy(finishedAt = ended))
                val key = "${day.date}:${facts.startedAt ?: ended}"
                val exists = dao.backupRecords().any { it.sessionKey == key && it.success }
                if (!exists) localBackups.saveAutoBackup(key)
                if (day.date == todayDate) completedToday = true
            }
        }
        if (completedToday) onTrainingFinished()
    }

    /** 当前是否正处于训练中（今天的会话解析为 ACTIVE，包含组间休息计时）。 */
    suspend fun isTrainingActiveNow(date: String = today()): Boolean {
        val day = dao.days().firstOrNull { it.date == date } ?: return false
        val facts = databaseSessionFacts(day)
        val now = System.currentTimeMillis()
        val restRunning = (runCatching { dao.timer() }.getOrNull() ?: timer.value)
            ?.let { it.running && (it.endAt ?: 0L) > now } == true
        return TrainingRules.resolveSession(
            facts,
            now,
            idleMinutes = configuredIdleMinutes(),
            restTimerActive = restRunning
        ).state == SessionState.ACTIVE
    }

    fun resolve(date: String, day: DayEntity?, idleMinutes: Int): SessionResolution {
        val d = day ?: DayEntity(date)
        val stageByEntry = stages.value.groupBy { it.entryId }
        val validEntries = entries.value.filter {
            it.date == d.date && !it.isPlaceholder && stageByEntry[it.id].orEmpty().isNotEmpty()
        }
        val plannedActions = dayActions.value.filter {
            it.date == d.date && it.included
        }
        val setsByAction = validEntries.groupingBy { it.actionId }.eachCount()
        val unfinished = plannedActions.count { (setsByAction[it.actionId] ?: 0) < it.targetSets }
        val facts = SessionFacts(
            date = d.date,
            isRestDay = d.isRestDay,
            plannedSets = plannedActions.sumOf { it.targetSets },
            validSets = validEntries.size,
            startedAt = d.startedAt,
            lastActiveAt = d.lastActiveAt,
            finishedAt = d.finishedAt,
            reopenedAt = d.reopenedAt,
            unfinishedPlannedActions = unfinished
        )
        return TrainingRules.resolveSession(
            facts,
            System.currentTimeMillis(),
            idleMinutes = idleMinutes,
            restTimerActive = restTimerRunning()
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
