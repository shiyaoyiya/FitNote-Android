package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class CalendarTrainingOverviewCalculatorTest {
    private val actions = listOf(
        ActionEntity("squat", "深蹲", bodyweightMode = "EXTERNAL"),
        ActionEntity("row", "单侧划船", isUnilateral = true, bodyweightMode = "EXTERNAL")
    )

    private fun entry(id: String, date: String, actionId: String = "squat", templateId: String? = null, placeholder: Boolean = false) =
        EntryEntity(id, date, templateId, actionId, 0, SetType.NORMAL.name, placeholder)

    private fun stage(entryId: String, reps: Int, weight: Double) =
        StageEntity("$entryId:0", entryId, 0, reps, weight)

    private val entries = listOf(
        entry("current-mon", "2026-12-07"),
        entry("current-wed", "2026-12-09", "row"),
        entry("previous-tue", "2026-12-01"),
        entry("rest", "2026-12-08"),
        entry("placeholder", "2026-12-09", placeholder = true),
        entry("aerobic", "2026-12-13", templateId = "cardio"),
        entry("next-week", "2026-12-14")
    )
    private val stages = listOf(
        stage("current-mon", 10, 50.0),
        stage("current-wed", 5, 20.0),
        stage("previous-tue", 10, 30.0),
        stage("rest", 10, 100.0),
        stage("placeholder", 10, 100.0),
        stage("aerobic", 10, 100.0),
        stage("next-week", 10, 100.0)
    )
    private val days = listOf(DayEntity("2026-12-08", isRestDay = true))
    private val templates = listOf(DayTemplateEntity("cardio", "2026-12-13", "慢跑", "", isAerobic = true, aerobicMinutes = 30.0))

    @Test
    fun `daily volumes use effective strength facts and all original capacity modes`() {
        val result = CalendarTrainingOverviewCalculator.calculate(
            entries, stages, actions, days, templates, LocalDate.of(2026, 12, 9)
        )

        assertEquals(500.0, result.dailyVolumeKg["2026-12-07"]!!, 0.0)
        assertEquals(200.0, result.dailyVolumeKg["2026-12-09"]!!, 0.0)
        assertEquals(300.0, result.dailyVolumeKg["2026-12-01"]!!, 0.0)
        assertEquals(1000.0, result.dailyVolumeKg["2026-12-14"]!!, 0.0)
        assertEquals(setOf("2026-12-01", "2026-12-07", "2026-12-09", "2026-12-14"), result.dailyVolumeKg.keys)
    }

    @Test
    fun `monday based current and previous weeks compare only effective capacity`() {
        val result = CalendarTrainingOverviewCalculator.calculate(
            entries, stages, actions, days, templates, LocalDate.of(2026, 12, 9)
        )
        val week = result.currentWeek

        assertEquals(LocalDate.of(2026, 12, 7), week.start)
        assertEquals(LocalDate.of(2026, 12, 14), week.endExclusive)
        assertEquals(700.0, week.currentWeekKg, 0.0)
        assertEquals(300.0, week.previousWeekKg, 0.0)
        assertEquals(400.0, week.differenceKg, 0.0)
        assertEquals(133.3, week.percentChange!!, 0.0)
    }

    @Test
    fun `zero previous week exposes absolute change without inventing percentage`() {
        val result = CalendarTrainingOverviewCalculator.calculate(
            entries.filter { it.id == "current-mon" },
            stages.filter { it.entryId == "current-mon" },
            actions, emptyList(), emptyList(), LocalDate.of(2026, 12, 9)
        )

        assertEquals(500.0, result.currentWeek.currentWeekKg, 0.0)
        assertEquals(0.0, result.currentWeek.previousWeekKg, 0.0)
        assertEquals(500.0, result.currentWeek.differenceKg, 0.0)
        assertNull(result.currentWeek.percentChange)
    }
}
