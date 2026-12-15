package com.fitnote.app.reminders

import androidx.room.withTransaction
import com.fitnote.app.data.AppDatabase
import java.time.ZonedDateTime
import kotlinx.coroutines.CancellationException

interface ReminderSettingsRepository {
    fun read(): ReminderSettings
    fun save(settings: ReminderSettings)
}

interface ReminderPlanReader {
    suspend fun read(): ReminderPlanSnapshot
}

interface ReminderAlarmScheduler {
    fun scheduleNext(settings: ReminderSettings, now: ZonedDateTime): ZonedDateTime
    fun cancel()
    fun canScheduleExact(): Boolean
}

interface ReminderNotifier {
    fun canNotify(): Boolean
    fun show(decision: ReminderDecision): Boolean
}

class RoomReminderPlanReader(private val db: AppDatabase) : ReminderPlanReader {
    override suspend fun read(): ReminderPlanSnapshot = db.withTransaction {
        val dao = db.dao()
        ReminderPlanSnapshot(
            plan = dao.plan(),
            slots = dao.planSlots(),
            templates = dao.templates(),
            dayTemplates = dao.dayTemplates(),
            days = dao.days()
        )
    }
}

class TrainingReminderEngine(
    private val settingsRepository: ReminderSettingsRepository,
    private val planReader: ReminderPlanReader,
    private val scheduler: ReminderAlarmScheduler,
    private val notifier: ReminderNotifier,
    private val clock: () -> ZonedDateTime = { ZonedDateTime.now() }
) {
    fun settings(): ReminderSettings = ReminderRules.normalized(settingsRepository.read())

    fun setEnabled(enabled: Boolean): ReminderSettings {
        val next = settings().copy(enabled = enabled)
        settingsRepository.save(next)
        applySchedule(next, clock())
        return next
    }

    fun setTime(hour: Int, minute: Int): ReminderSettings {
        require(ReminderRules.isValidTime(hour, minute)) { "提醒时间必须在 00:00 到 23:59 之间" }
        val next = settings().copy(hour = hour, minute = minute)
        settingsRepository.save(next)
        applySchedule(next, clock())
        return next
    }

    fun sync() = applySchedule(settings(), clock())

    suspend fun onTrigger(now: ZonedDateTime = clock()): ReminderTriggerResult {
        val settings = settings()
        if (!settings.enabled) {
            scheduler.cancel()
            return ReminderTriggerResult.Disabled
        }
        if (!notifier.canNotify()) {
            scheduleNextSafely(settings, now)
            return ReminderTriggerResult.PermissionDenied
        }
        val snapshot = try {
            planReader.read()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Throwable) {
            scheduleNextSafely(settings, now)
            return ReminderTriggerResult.Failed(
                error.message?.takeIf { it.isNotBlank() } ?: "读取分化计划失败"
            )
        }
        val decision = ReminderRules.evaluate(snapshot, now.toLocalDate())
        scheduleNextSafely(settings, now)
        if (decision == null) return ReminderTriggerResult.NotTrainingDay
        return if (notifier.show(decision)) {
            ReminderTriggerResult.Notified(decision)
        } else {
            ReminderTriggerResult.PermissionDenied
        }
    }

    private fun applySchedule(settings: ReminderSettings, now: ZonedDateTime) {
        if (settings.enabled) scheduleNextSafely(settings, now) else scheduler.cancel()
    }

    private fun scheduleNextSafely(settings: ReminderSettings, now: ZonedDateTime): ZonedDateTime? =
        try {
            scheduler.scheduleNext(settings, now)
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
}
