package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrainingSummaryCalculatorTest {
    private val actions = listOf(
        ActionEntity("external", "负重推举", bodyweightMode = "EXTERNAL"),
        ActionEntity("unilateral", "单侧划船", isUnilateral = true, bodyweightMode = "EXTERNAL"),
        ActionEntity("bodyweight", "俯卧撑", bodyweightMode = "BODYWEIGHT"),
        ActionEntity("assisted", "辅助引体", bodyweightMode = "ASSISTED"),
        ActionEntity("weighted", "负重自重", isUnilateral = true, bodyweightMode = "WEIGHTED"),
        ActionEntity("archived", "已归档动作", bodyweightMode = "EXTERNAL", archived = true)
    )

    private fun action(id: String, name: String, mode: String) =
        ActionEntity(id, name, bodyweightMode = mode)

    private fun entry(
        id: String,
        date: String,
        actionId: String = "external",
        templateId: String? = null,
        placeholder: Boolean = false
    ) = EntryEntity(
        id = id,
        date = date,
        templateId = templateId,
        actionId = actionId,
        position = 0,
        type = SetType.NORMAL.name,
        isPlaceholder = placeholder
    )

    private fun stage(entryId: String, reps: Int, weight: Double, position: Int = 0) =
        StageEntity("$entryId:$position", entryId, position, reps, weight)

    private val decemberEntries = listOf(
        entry("normal", "2026-12-01"),
        entry("dropset", "2026-12-01", "unilateral"),
        entry("weighted", "2026-12-02", "weighted"),
        entry("assisted", "2026-12-02", "assisted"),
        entry("bodyweight", "2026-12-03", "bodyweight"),
        entry("archived", "2026-12-03", "archived"),
        entry("placeholder", "2026-12-04", placeholder = true),
        entry("rest", "2026-12-05"),
        entry("cardio", "2026-12-06", templateId = "aerobic"),
        entry("invalid-date", "2026-02-30"),
        entry("zero-reps", "2026-12-07")
    )
    private val decemberStages = listOf(
        stage("normal", 10, 50.0),
        stage("dropset", 5, 20.0, 0),
        stage("dropset", 3, 25.0, 1),
        stage("weighted", 8, 10.0),
        stage("assisted", 6, 20.0),
        stage("bodyweight", 12, 0.0),
        stage("archived", 4, 30.0),
        stage("placeholder", 10, 100.0),
        stage("rest", 10, 100.0),
        stage("cardio", 10, 100.0),
        stage("invalid-date", 10, 100.0),
        stage("zero-reps", 0, 100.0)
    )
    private val days = listOf(
        DayEntity("2026-12-05", isRestDay = true),
        DayEntity("2026-12-06", isRestDay = false)
    )
    private val dayTemplates = listOf(
        DayTemplateEntity("aerobic", "2026-12-06", "有氧", "", isAerobic = true, aerobicMinutes = 30.0)
    )

    private fun summary(
        entries: List<EntryEntity> = decemberEntries,
        stages: List<StageEntity> = decemberStages,
        period: SummaryPeriod = SummaryPeriod.MONTH,
        year: Int = 2026,
        month: Int = 12
    ) = TrainingSummaryCalculator.calculate(
        entries, stages, actions, days, dayTemplates, period, year, month
    )

    @Test
    fun `monthly fixed sample uses original set and exercise capacity rules`() {
        val result = summary()

        assertEquals(3, result.totals.trainingDays)
        assertEquals(6, result.totals.effectiveSets)
        // 自重、辅助不计入 kg 容量；负重自重按附加重量（单侧×2）计容量。
        assertEquals(1130.0, result.totals.volumeKg, 0.0)
        assertEquals(listOf("2026-12-01", "2026-12-02", "2026-12-03"), result.days.map { it.date })
        assertEquals(listOf(850.0, 160.0, 120.0), result.days.map { it.volumeKg })
        assertEquals(listOf(2, 2, 2), result.days.map { it.effectiveSets })
    }

    @Test
    fun `changes compare the selected calendar period with the immediately previous one`() {
        val entries = decemberEntries + listOf(entry("november", "2026-11-30"))
        val stages = decemberStages + stage("november", 10, 20.0)

        val result = summary(entries, stages)

        assertEquals(1, result.previousTotals.trainingDays)
        assertEquals(1, result.previousTotals.effectiveSets)
        assertEquals(200.0, result.previousTotals.volumeKg, 0.0)
        assertEquals(2.0, result.change(SummaryDimension.TRAINING_DAYS).absolute, 0.0)
        assertEquals(200.0, result.change(SummaryDimension.TRAINING_DAYS).percent)
        assertEquals(5.0, result.change(SummaryDimension.EFFECTIVE_SETS).absolute, 0.0)
        assertEquals(500.0, result.change(SummaryDimension.EFFECTIVE_SETS).percent)
        assertEquals(930.0, result.change(SummaryDimension.VOLUME).absolute, 0.0)
        assertEquals(465.0, result.change(SummaryDimension.VOLUME).percent)
    }

    @Test
    fun `zero previous period exposes absolute growth without inventing a percentage`() {
        val result = summary(entries = emptyList(), stages = emptyList())

        assertEquals(0.0, result.change(SummaryDimension.VOLUME).absolute, 0.0)
        assertNull(result.change(SummaryDimension.VOLUME).percent)
    }

    @Test
    fun `year selection aggregates every month in that year and compares previous year`() {
        val entries = decemberEntries + listOf(
            entry("january", "2026-01-15"),
            entry("previous-year", "2025-12-31"),
            entry("next-year", "2027-01-01")
        )
        val stages = decemberStages + listOf(
            stage("january", 10, 10.0),
            stage("previous-year", 10, 40.0),
            stage("next-year", 10, 999.0)
        )

        val result = summary(entries, stages, SummaryPeriod.YEAR, 2026, 12)

        assertEquals(4, result.totals.trainingDays)
        assertEquals(7, result.totals.effectiveSets)
        assertEquals(1230.0, result.totals.volumeKg, 0.0)
        assertEquals(400.0, result.previousTotals.volumeKg, 0.0)
        assertEquals(830.0, result.change(SummaryDimension.VOLUME).absolute, 0.0)
    }

    @Test
    fun `editing or deleting a fact immediately changes totals and comparison`() {
        val allEntries = decemberEntries + entry("november", "2026-11-30")
        val allStages = decemberStages + stage("november", 10, 20.0)
        val edited = allStages.map {
            if (it.id == "normal:0") it.copy(reps = 12) else it
        }
        val afterEdit = summary(allEntries, edited)
        val afterDeleteLastDecemberDay = summary(
            entries = decemberEntries.filterNot { it.date == "2026-12-03" },
            stages = decemberStages.filterNot { it.entryId in setOf("bodyweight", "archived") }
        )

        assertEquals(1230.0, afterEdit.totals.volumeKg, 0.0)
        assertEquals(1030.0, afterEdit.change(SummaryDimension.VOLUME).absolute, 0.0)
        assertEquals(2, afterDeleteLastDecemberDay.totals.trainingDays)
        assertEquals(4, afterDeleteLastDecemberDay.totals.effectiveSets)
        assertEquals(1010.0, afterDeleteLastDecemberDay.totals.volumeKg, 0.0)
    }
}
