package com.fitnote.app.domain

import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TrainingPlanRulesTest {
    private val templates = listOf(
        TemplateEntity("push", "推日", "#112233", position = 0),
        TemplateEntity("pull", "拉日", "#223344", position = 1),
        TemplateEntity("legs", "腿日", "#334455", position = 2),
        TemplateEntity("deleted", "已删除", "#445566", position = 3, deletedAt = 100)
    )

    @Test
    fun `weekly plan follows Monday through Sunday and treats disabled days as rest`() {
        val plan = PlanEntity(enabled = true, mode = "weekly")
        val slots = listOf(
            slot("weekly", 0, "push"),
            slot("weekly", 1),
            slot("weekly", 2, "legs"),
            slot("weekly", 6, "pull")
        )

        assertEquals("push", recommendation(plan, slots, LocalDate.of(2026, 12, 14)))
        assertTrue(resolve(plan, slots, LocalDate.of(2026, 12, 15)) is PlanDayResolution.Rest)
        assertEquals("legs", recommendation(plan, slots, LocalDate.of(2026, 12, 16)))
        assertEquals("pull", recommendation(plan, slots, LocalDate.of(2026, 12, 20)))
        assertNull(recommendation(plan, slots, LocalDate.of(2026, 12, 17)))
    }

    @Test
    fun `cycle starts from day one without recent history and ignores stale legacy offset`() {
        val slots = listOf(
            slot("cycle", 0, "push"),
            slot("cycle", 1),
            slot("cycle", 2, "legs")
        )
        val startingAtTwo = PlanEntity(enabled = true, mode = "cycle", cycleLength = 3, startOffset = 2)

        assertEquals("push", recommendation(startingAtTwo, slots, LocalDate.of(2026, 12, 15)))
        val startingAtOne = startingAtTwo.copy(startOffset = 1)
        assertEquals("push", recommendation(startingAtOne, slots, LocalDate.of(2026, 12, 15)))
    }

    @Test
    fun `cycle resets to day one after a full cycle without planned training`() {
        val plan = PlanEntity(enabled = true, mode = "cycle", cycleLength = 3, startOffset = 2)
        val slots = listOf(
            slot("cycle", 0, "push"),
            slot("cycle", 1, "pull"),
            slot("cycle", 2, "legs")
        )
        val today = LocalDate.of(2026, 12, 19)
        // 15 号练了拉日（第 2 天），16~19 连续 4 天没有计划内训练（>= 一个 3 天循环），
        // 今天应重新从第 1 天推日开始，而不是按日历日继续推到腿日。
        val snapshots = listOf(snapshot("2026-12-15", "拉日"))
        assertEquals("push", recommendation(plan, slots, today, snapshots))
        // 仍在循环长度以内的间隔仍按日历日往后推：昨天推日 -> 今天拉日。
        assertEquals(
            "pull",
            recommendation(plan, slots, LocalDate.of(2026, 12, 16), listOf(snapshot("2026-12-15", "推日")))
        )
    }

    @Test
    fun `cycle infers today from the nearest matching snapshot in the last fourteen days`() {
        val plan = PlanEntity(enabled = true, mode = "cycle", cycleLength = 3, startOffset = 2)
        val slots = listOf(
            slot("cycle", 0, "push"),
            slot("cycle", 1, "pull"),
            slot("cycle", 2)
        )
        val today = LocalDate.of(2026, 12, 15)
        val snapshots = listOf(
            snapshot("2026-12-14", "推日"),
            snapshot("2026-12-13", "拉日")
        )

        // Yesterday's push means today is cycle index 1, so pull wins over the saved offset.
        assertEquals("pull", recommendation(plan, slots, today, snapshots))
        // A nearer unknown or aerobic snapshot does not skip the closer matching training day.
        val withUnknown = snapshots + listOf(
            snapshot("2026-12-14", "没有计划", isAerobic = true),
            snapshot("2026-12-11", "已删除")
        )
        assertEquals("pull", recommendation(plan, slots, today, withUnknown))
        // Once yesterday is marked rest, matching skips to pull two days ago:
        // (index 1 + two days) maps to today's push slot.
        assertEquals(
            "push",
            recommendation(plan, slots, today, snapshots, listOf(DayEntity("2026-12-14", isRestDay = true)))
        )
        // 第十四天前的训练已超过一个完整循环，按停练重新从第 1 天推日开始。
        assertEquals(
            "push",
            recommendation(plan, slots, today, listOf(snapshot("2026-12-01", "推日")))
        )
    }

    @Test
    fun `history older than fourteen days restarts from day one and missing templates never recommend`() {
        val plan = PlanEntity(enabled = true, mode = "cycle", cycleLength = 3, startOffset = 2)
        val slots = listOf(
            slot("cycle", 0, "push"),
            slot("cycle", 1),
            slot("cycle", 2, "legs")
        )
        val today = LocalDate.of(2026, 12, 15)

        assertEquals("push", recommendation(plan, slots, today, listOf(snapshot("2026-11-30", "推日"))))
        val deletedFirst = listOf(
            slot("cycle", 0, "deleted"),
            slot("cycle", 1),
            slot("cycle", 2, "legs")
        )
        assertNull(recommendation(plan, deletedFirst, today))
        assertTrue(resolve(plan, deletedFirst, today) is PlanDayResolution.Unavailable)

        val deletedPlan = plan.copy(mode = "weekly")
        val weekly = listOf(slot("weekly", today.dayOfWeek.value - 1, "deleted"))
        assertNull(recommendation(deletedPlan, weekly, today))
    }

    @Test
    fun `disabled plan and invalid mode lengths produce no executable suggestion`() {
        val slots = listOf(slot("cycle", 0, "push"))
        val today = LocalDate.of(2026, 12, 15)

        assertNull(recommendation(PlanEntity(enabled = false, mode = "cycle"), slots, today))
        assertNull(recommendation(PlanEntity(enabled = true, mode = "cycle", cycleLength = 0), slots, today))
        // An explicit rest slot as the first day stays a rest day and is never turned into day one training.
        assertNull(
            recommendation(
                PlanEntity(enabled = true, mode = "cycle", cycleLength = 2),
                listOf(slot("cycle", 0), slot("cycle", 1, "push")),
                today
            )
        )
    }

    @Test
    fun `canonical modes keep week aliases from backups compatible`() {
        assertEquals("weekly", TrainingPlanRules.normalizeMode("week"))
        assertEquals("weekly", TrainingPlanRules.normalizeMode("weekly"))
        assertEquals("cycle", TrainingPlanRules.normalizeMode("unknown"))
        assertEquals(7, TrainingPlanRules.planLength("week", 99))
        assertEquals(4, TrainingPlanRules.planLength("cycle", 4))
        assertEquals(1, TrainingPlanRules.planLength("cycle", 0))
    }

    private fun recommendation(
        plan: PlanEntity,
        slots: List<PlanSlotEntity>,
        date: LocalDate,
        snapshots: List<DayTemplateEntity> = emptyList(),
        days: List<DayEntity> = emptyList()
    ): String? = TrainingPlanRules.resolveDay(plan, slots, templates, snapshots, days, date)
        .let { (it as? PlanDayResolution.Training)?.templateId }

    private fun resolve(
        plan: PlanEntity,
        slots: List<PlanSlotEntity>,
        date: LocalDate,
        snapshots: List<DayTemplateEntity> = emptyList(),
        days: List<DayEntity> = emptyList()
    ): PlanDayResolution = TrainingPlanRules.resolveDay(plan, slots, templates, snapshots, days, date)

    private fun slot(mode: String, index: Int, templateId: String? = null) =
        PlanSlotEntity(
            mode = mode,
            dayIndex = index,
            position = index,
            enabled = templateId != null,
            templateId = templateId,
            templateName = templates.firstOrNull { it.id == templateId }?.name.orEmpty()
        )

    private fun snapshot(date: String, name: String, isAerobic: Boolean = false) =
        DayTemplateEntity("snapshot:$date:$name", date, name, "#112233", isAerobic = isAerobic)
}
