package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlobalStrengthCalculatorTest {
    private val action = ActionEntity(
        id = "bench",
        name = "卧推",
        categories = "chest",
        categoryName = "胸部",
        bodyweightMode = "EXTERNAL"
    )

    @Test
    fun `global records keep the best estimated one rep maximum separate from the heaviest lifted weight`() {
        val entries = listOf(
            EntryEntity("heavy", "2026-12-01", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("high-reps", "2026-12-03", actionId = action.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("heavy-stage", "heavy", 0, reps = 1, weightKg = 100.0),
            StageEntity("high-reps-stage", "high-reps", 0, reps = 15, weightKg = 80.0)
        )

        val record = GlobalStrengthCalculator.calculate(entries, stages, listOf(action)).single()

        assertEquals(action.id, record.actionId)
        assertEquals("卧推", record.actionName)
        assertEquals(120.0, record.bestEstimatedOneRm.estimatedOneRmKg, 0.001)
        assertEquals(80.0, record.bestEstimatedOneRm.weightKg, 0.001)
        assertEquals(15, record.bestEstimatedOneRm.reps)
        assertEquals("2026-12-03", record.bestEstimatedOneRm.date)
        assertEquals(100.0, record.bestWeight.weightKg, 0.001)
        assertEquals(1, record.bestWeight.reps)
        assertEquals("2026-12-01", record.bestWeight.date)
    }

    @Test
    fun `epley fixed samples match the shared training rule and highest reps break equal weight ties`() {
        val entries = listOf(
            EntryEntity("eight", "2026-12-01", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("five", "2026-12-02", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("also-five", "2026-12-03", actionId = action.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("eight-stage", "eight", 0, reps = 8, weightKg = 50.0),
            StageEntity("five-stage", "five", 0, reps = 5, weightKg = 60.0),
            StageEntity("also-five-stage", "also-five", 0, reps = 5, weightKg = 60.0)
        )

        val record = GlobalStrengthCalculator.calculate(entries, stages, listOf(action)).single()

        assertEquals(60.0 * (1.0 + 5.0 / 30.0), record.bestEstimatedOneRm.estimatedOneRmKg, 0.001)
        assertEquals("2026-12-02", record.bestEstimatedOneRm.date)
        assertEquals(60.0, record.bestWeight.weightKg, 0.001)
        assertEquals(5, record.bestWeight.reps)
        assertEquals("2026-12-02", record.bestWeight.date)
    }

    @Test
    fun `bodyweight and assisted actions are excluded from global strength records`() {
        val bodyweight = ActionEntity("pullup", "引体向上", bodyweightMode = "BODYWEIGHT")
        val assisted = ActionEntity("assisted", "辅助引体", bodyweightMode = "ASSISTED")
        val weighted = ActionEntity("weighted", "负重引体", bodyweightMode = "WEIGHTED")
        val entries = listOf(
            EntryEntity("e-body", "2026-12-01", actionId = bodyweight.id, position = 0, type = "NORMAL"),
            EntryEntity("e-assist", "2026-12-01", actionId = assisted.id, position = 0, type = "NORMAL"),
            EntryEntity("e-weighted", "2026-12-02", actionId = weighted.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("s-body", "e-body", 0, reps = 12, weightKg = 20.0),
            StageEntity("s-assist", "e-assist", 0, reps = 8, weightKg = 25.0),
            StageEntity("s-weighted", "e-weighted", 0, reps = 8, weightKg = 10.0)
        )

        val records = GlobalStrengthCalculator.calculate(entries, stages, listOf(bodyweight, assisted, weighted))

        assertEquals(listOf("weighted"), records.map { it.actionId })
        assertEquals(10.0, records.single().bestWeight.weightKg, 0.001)
    }

    @Test
    fun `renaming and soft deleting an action preserve the same identity and achievements`() {
        val entries = listOf(EntryEntity("session", "2026-12-05", actionId = action.id, position = 0, type = "NORMAL"))
        val stages = listOf(StageEntity("stage", "session", 0, reps = 6, weightKg = 60.0))

        val original = GlobalStrengthCalculator.calculate(entries, stages, listOf(action)).single()
        val renamed = GlobalStrengthCalculator.calculate(
            entries,
            stages,
            listOf(action.copy(name = "上斜卧推", deletedAt = 99L))
        ).single()

        assertEquals(original.actionId, renamed.actionId)
        assertEquals("上斜卧推", renamed.actionName)
        assertEquals(original.bestEstimatedOneRm.estimatedOneRmKg, renamed.bestEstimatedOneRm.estimatedOneRmKg, 0.001)
        assertEquals(original.bestWeight, renamed.bestWeight)
    }

    @Test
    fun `only effective finite positive weight facts from strength days produce a record`() {
        val validDate = "2026-12-10"
        val restDate = "2026-12-09"
        val linkedAerobicDate = "2026-12-08"
        val aerobicOnlyDate = "2026-12-07"
        val entries = listOf(
            EntryEntity("valid", validDate, actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("rest", restDate, actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("linked-cardio", linkedAerobicDate, "cardio-linked", action.id, 0, "NORMAL"),
            EntryEntity("cardio", aerobicOnlyDate, actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("placeholder", validDate, actionId = action.id, position = 1, type = "NORMAL", isPlaceholder = true),
            EntryEntity("bad-date", "2026-99-99", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("zero", validDate, actionId = action.id, position = 2, type = "NORMAL"),
            EntryEntity("negative", validDate, actionId = action.id, position = 3, type = "NORMAL"),
            EntryEntity("non-finite", validDate, actionId = action.id, position = 4, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("valid-stage", "valid", 0, reps = 8, weightKg = 50.0),
            StageEntity("rest-stage", "rest", 0, reps = 8, weightKg = 60.0),
            StageEntity("linked-cardio-stage", "linked-cardio", 0, reps = 8, weightKg = 70.0),
            StageEntity("cardio-stage", "cardio", 0, reps = 8, weightKg = 80.0),
            StageEntity("placeholder-stage", "placeholder", 0, reps = 8, weightKg = 90.0),
            StageEntity("bad-date-stage", "bad-date", 0, reps = 8, weightKg = 100.0),
            StageEntity("zero-stage", "zero", 0, reps = 8, weightKg = 0.0),
            StageEntity("negative-stage", "negative", 0, reps = 8, weightKg = -5.0),
            StageEntity("non-finite-stage", "non-finite", 0, reps = 8, weightKg = Double.NaN)
        )
        val days = listOf(
            DayEntity(validDate),
            DayEntity(restDate, isRestDay = true),
            DayEntity(linkedAerobicDate),
            DayEntity(aerobicOnlyDate)
        )
        val templates = listOf(
            DayTemplateEntity("strength", validDate, "力量", "#111111"),
            DayTemplateEntity("aerobic-linked", linkedAerobicDate, "跑步", "#222222", isAerobic = true),
            DayTemplateEntity("aerobic-only", aerobicOnlyDate, "单车", "#333333", isAerobic = true)
        )

        val record = GlobalStrengthCalculator.calculate(entries, stages, listOf(action), days, templates).single()

        assertEquals(50.0, record.bestEstimatedOneRm.weightKg, 0.001)
        assertEquals(50.0, record.bestWeight.weightKg, 0.001)
        assertEquals(validDate, record.bestEstimatedOneRm.date)
        assertTrue(GlobalStrengthCalculator.calculate(emptyList(), emptyList(), listOf(action)).isEmpty())
    }

    @Test
    fun `records are recalculated from corrected or deleted stages and sorted by estimated one rep maximum`() {
        val other = ActionEntity("squat", "深蹲", bodyweightMode = "EXTERNAL")
        val entries = listOf(
            EntryEntity("bench-entry", "2026-12-01", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("squat-entry", "2026-12-02", actionId = other.id, position = 0, type = "NORMAL")
        )
        val originalStages = listOf(
            StageEntity("bench-stage", "bench-entry", 0, reps = 5, weightKg = 50.0),
            StageEntity("squat-stage", "squat-entry", 0, reps = 5, weightKg = 100.0)
        )

        assertEquals(listOf("squat", "bench"), GlobalStrengthCalculator.calculate(entries, originalStages, listOf(action, other)).map { it.actionId })

        val correctedStages = listOf(StageEntity("bench-stage", "bench-entry", 0, reps = 5, weightKg = 150.0))
        val corrected = GlobalStrengthCalculator.calculate(entries, correctedStages, listOf(action, other))
        assertEquals(listOf("bench"), corrected.map { it.actionId })
        assertEquals(175.0, corrected.single().bestEstimatedOneRm.estimatedOneRmKg, 0.001)
    }
}
