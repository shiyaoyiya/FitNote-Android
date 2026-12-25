package com.fitnote.app.reminders

import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderRulesTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val date = LocalDate.of(2026, 12, 15)

    @Test
    fun nextTriggerUsesTodayBeforeTimeAndTomorrowOnceDue() {
        val todayBefore = ZonedDateTime.of(2026, 12, 15, 7, 29, 59, 0, zone)
        val todayDue = ZonedDateTime.of(2026, 12, 15, 7, 30, 0, 0, zone)

        assertEquals(
            ZonedDateTime.of(2026, 12, 15, 7, 30, 0, 0, zone).toInstant().toEpochMilli(),
            ReminderRules.nextTriggerAt(todayBefore, 7, 30, zone).toInstant().toEpochMilli()
        )
        assertEquals(
            ZonedDateTime.of(2026, 12, 16, 7, 30, 0, 0, zone).toInstant().toEpochMilli(),
            ReminderRules.nextTriggerAt(todayDue, 7, 30, zone).toInstant().toEpochMilli()
        )
    }

    @Test
    fun weeklyPlanNotifiesTrainingAndSkipsRestOrDeletedTemplate() {
        val mondayIndex = date.dayOfWeek.value - 1
        val active = TemplateEntity("push", "推日", "#112233")
        val slots = listOf(PlanSlotEntity("weekly", mondayIndex, templateId = active.id, templateName = active.name))
        val snapshot = ReminderPlanSnapshot(
            plan = PlanEntity(enabled = true, mode = "weekly"),
            slots = slots,
            templates = listOf(active),
            dayTemplates = emptyList(),
            days = emptyList()
        )

        val decision = ReminderRules.evaluate(snapshot, date)
        assertEquals("推日", decision?.templateName)
        assertTrue(decision!!.title.contains("推日"))

        assertNull(
            ReminderRules.evaluate(
                snapshot.copy(slots = listOf(PlanSlotEntity("weekly", mondayIndex, enabled = false))),
                date
            )
        )
        assertNull(
            ReminderRules.evaluate(
                snapshot.copy(templates = listOf(active.copy(deletedAt = 123L))),
                date
            )
        )
        assertNull(
            ReminderRules.evaluate(
                snapshot.copy(plan = PlanEntity(enabled = false, mode = "weekly")),
                date
            )
        )
    }

    @Test
    fun cyclePlanUsesRecentSnapshotToResolveTodayTraining() {
        val push = TemplateEntity("push", "推日", "#112233", position = 0)
        val pull = TemplateEntity("pull", "拉日", "#223344", position = 1)
        val snapshot = ReminderPlanSnapshot(
            plan = PlanEntity(enabled = true, mode = "cycle", cycleLength = 2, startOffset = 1),
            slots = listOf(
                PlanSlotEntity("cycle", 0, templateId = push.id, templateName = push.name),
                PlanSlotEntity("cycle", 1, templateId = pull.id, templateName = pull.name)
            ),
            templates = listOf(push, pull),
            dayTemplates = listOf(
                DayTemplateEntity("yesterday", date.minusDays(1).toString(), pull.name, "#223344", 0)
            ),
            days = emptyList()
        )

        assertEquals("推日", ReminderRules.evaluate(snapshot, date)?.templateName)
        val restYesterday = snapshot.copy(
            dayTemplates = emptyList(),
            days = listOf(DayEntity(date.minusDays(1).toString(), isRestDay = true))
        )
        assertEquals("推日", ReminderRules.evaluate(restYesterday, date)?.templateName)
    }

    @Test
    fun formatsAndValidatesTime() {
        assertEquals("07:05", ReminderRules.formatTime(ReminderSettings(enabled = true, hour = 7, minute = 5)))
        assertTrue(ReminderRules.isValidTime(0, 0))
        assertTrue(ReminderRules.isValidTime(23, 59))
        assertTrue(!ReminderRules.isValidTime(-1, 0))
        assertTrue(!ReminderRules.isValidTime(24, 0))
        assertTrue(!ReminderRules.isValidTime(12, 60))
    }
}
