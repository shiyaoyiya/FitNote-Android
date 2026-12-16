package com.fitnote.app.reminders

import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingReminderEngineTest {
    private val now = ZonedDateTime.of(2026, 12, 15, 20, 0, 0, 0, ZoneId.of("Asia/Shanghai"))
    private val template = TemplateEntity("push", "推日", "#112233")
    private val trainingSnapshot = ReminderPlanSnapshot(
        plan = PlanEntity(enabled = true, mode = "weekly"),
        slots = listOf(
            PlanSlotEntity(
                "weekly",
                now.dayOfWeek.value - 1,
                templateId = template.id,
                templateName = template.name
            )
        ),
        templates = listOf(template),
        dayTemplates = emptyList(),
        days = emptyList()
    )

    @Test
    fun disabledReminderCancelsAlarmWithoutReadingPlanOrNotifying() {
        val fixture = fixture(ReminderSettings(enabled = false, hour = 20, minute = 0))

        val result = runBlocking { fixture.engine.onTrigger(now) }

        assertTrue(result is ReminderTriggerResult.Disabled)
        assertNull(fixture.scheduler.scheduled)
        assertTrue(fixture.scheduler.cancelled)
        assertEquals(0, fixture.reader.reads)
        assertTrue(fixture.notifier.decisions.isEmpty())
    }

    @Test
    fun plannedTrainingDaySchedulesNextAlarmAndPostsTappableReminder() {
        val fixture = fixture(ReminderSettings(enabled = true, hour = 20, minute = 0))

        val result = runBlocking { fixture.engine.onTrigger(now) }

        val notified = result as ReminderTriggerResult.Notified
        assertEquals("推日", notified.decision.templateName)
        assertEquals(now.toLocalDate().toString(), notified.decision.date)
        assertEquals(1, fixture.reader.reads)
        assertEquals(1, fixture.notifier.decisions.size)
        assertTrue(fixture.scheduler.scheduled!!.toInstant().isAfter(now.toInstant()))
        assertFalse(fixture.scheduler.cancelled)
    }

    @Test
    fun nonTrainingDayStillSchedulesTomorrowButDoesNotNotify() {
        val fixture = fixture(
            ReminderSettings(enabled = true, hour = 20, minute = 0),
            snapshot = trainingSnapshot.copy(
                slots = listOf(
                    PlanSlotEntity(
                        "weekly",
                        now.dayOfWeek.value - 1,
                        enabled = false
                    )
                )
            )
        )

        val result = runBlocking { fixture.engine.onTrigger(now) }

        assertTrue(result is ReminderTriggerResult.NotTrainingDay)
        assertTrue(fixture.notifier.decisions.isEmpty())
        assertTrue(fixture.scheduler.scheduled!!.toInstant().isAfter(now.toInstant()))
    }

    @Test
    fun permissionDenialDegradesSilentlyAndKeepsTrainingDataUntouched() {
        val fixture = fixture(
            ReminderSettings(enabled = true, hour = 20, minute = 0),
            permissionGranted = false
        )

        val result = runBlocking { fixture.engine.onTrigger(now) }

        assertTrue(result is ReminderTriggerResult.PermissionDenied)
        assertTrue(fixture.notifier.decisions.isEmpty())
        assertTrue(fixture.scheduler.scheduled!!.toInstant().isAfter(now.toInstant()))
    }

    @Test
    fun enablingAndChangingTimePersistAndRescheduleImmediately() {
        val fixture = fixture(ReminderSettings(enabled = false, hour = 20, minute = 0))

        fixture.engine.setEnabled(true)
        assertTrue(fixture.repository.read().enabled)
        assertTrue(fixture.scheduler.scheduled != null)

        fixture.engine.setTime(7, 30)
        val saved = fixture.repository.read()
        assertTrue(saved.enabled)
        assertEquals(7, saved.hour)
        assertEquals(30, saved.minute)
        assertEquals("07:30", ReminderRules.formatTime(saved))

        fixture.engine.setEnabled(false)
        assertFalse(fixture.repository.read().enabled)
        assertTrue(fixture.scheduler.cancelled)
    }

    @Test
    fun rejectedInvalidTimeLeavesPersistedSettingsUnchanged() {
        val fixture = fixture(ReminderSettings(enabled = true, hour = 20, minute = 0))
        val before = fixture.repository.read()

        val threw = runCatching { fixture.engine.setTime(24, 60) }.isFailure

        assertTrue(threw)
        assertEquals(before, fixture.repository.read())
    }

    private data class Fixture(
        val engine: TrainingReminderEngine,
        val repository: FakeSettingsRepository,
        val reader: FakePlanReader,
        val scheduler: FakeScheduler,
        val notifier: FakeNotifier
    )

    private fun fixture(
        initial: ReminderSettings,
        snapshot: ReminderPlanSnapshot = trainingSnapshot,
        permissionGranted: Boolean = true
    ): Fixture {
        val repository = FakeSettingsRepository(initial)
        val reader = FakePlanReader(snapshot)
        val scheduler = FakeScheduler(now.zone)
        val notifier = FakeNotifier(permissionGranted)
        val engine = TrainingReminderEngine(repository, reader, scheduler, notifier) { now }
        return Fixture(engine, repository, reader, scheduler, notifier)
    }

    private class FakeSettingsRepository(private var settings: ReminderSettings) : ReminderSettingsRepository {
        override fun read(): ReminderSettings = settings
        override fun save(settings: ReminderSettings) {
            this.settings = settings
        }
    }

    private class FakePlanReader(private val snapshot: ReminderPlanSnapshot) : ReminderPlanReader {
        var reads = 0
        override suspend fun read(): ReminderPlanSnapshot {
            reads++
            return snapshot
        }
    }

    private class FakeScheduler(private val zone: ZoneId) : ReminderAlarmScheduler {
        var scheduled: ZonedDateTime? = null
        var cancelled = false
        override fun scheduleNext(settings: ReminderSettings, now: ZonedDateTime): ZonedDateTime {
            cancelled = false
            return ReminderRules.nextTriggerAt(now, settings.hour, settings.minute, zone)
                .also { scheduled = it }
        }

        override fun cancel() {
            cancelled = true
            scheduled = null
        }

        override fun canScheduleExact(): Boolean = true
    }

    private class FakeNotifier(private val permissionGranted: Boolean) : ReminderNotifier {
        val decisions = mutableListOf<ReminderDecision>()
        override fun canNotify(): Boolean = permissionGranted
        override fun show(decision: ReminderDecision): Boolean {
            decisions += decision
            return true
        }
    }
}
