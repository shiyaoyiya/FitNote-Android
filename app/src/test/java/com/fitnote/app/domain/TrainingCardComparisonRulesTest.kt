package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TrainingCardComparisonRulesTest {
    private val action = ActionEntity("bench", "卧推", bodyweightMode = "EXTERNAL")

    private fun entry(
        id: String,
        date: String,
        actionId: String = action.id,
        position: Int = 0,
        placeholder: Boolean = false
    ) = EntryEntity(
        id = id,
        date = date,
        actionId = actionId,
        position = position,
        type = "NORMAL",
        isPlaceholder = placeholder
    )

    private fun stage(entryId: String, weight: Double, reps: Int, position: Int = 0) =
        StageEntity("$entryId:$position", entryId, position, reps, weight)

    @Test
    fun `latest effective prior session supplies every saved set and ignores the current training day`() {
        val entries = listOf(
            entry("old", "2026-12-01"),
            entry("latest-1", "2026-12-05", position = 0),
            entry("latest-2", "2026-12-05", position = 1),
            entry("latest-placeholder", "2026-12-05", position = 4, placeholder = true),
            entry("latest-rest", "2026-12-06", position = 0),
            entry("latest-cardio", "2026-12-07", position = 0),
            entry("today", "2026-12-08"),
            entry("future", "2026-12-09")
        )
        val stages = listOf(
            stage("old", 30.0, 10),
            stage("latest-1", 50.0, 8),
            stage("latest-2", 40.0, 10),
            stage("latest-placeholder", 99.0, 9),
            stage("latest-rest", 200.0, 9),
            stage("latest-cardio", 300.0, 9),
            stage("today", 60.0, 5),
            stage("future", 70.0, 5)
        )
        val days = listOf(DayEntity("2026-12-06", isRestDay = true))
        val templates = listOf(
            DayTemplateEntity("latest-strength", "2026-12-05", "力量", "#111111"),
            DayTemplateEntity("latest-cardio-template", "2026-12-07", "跑步", "#222222", isAerobic = true)
        )

        val result = TrainingCardComparisonRules.calculate(
            action,
            trainingDate = "2026-12-08",
            entries = entries,
            stages = stages,
            days = days,
            dayTemplates = templates
        )

        assertEquals("2026-12-05", result.latestDate)
        assertEquals(listOf("latest-1", "latest-2"), result.latestSets.map { it.entryId })
        assertEquals(listOf(50.0, 40.0), result.latestSets.map { it.stages.single().weightKg })
        assertEquals(listOf(8, 10), result.latestSets.map { it.stages.single().reps })
        assertEquals("2026-12-05", result.latestSets[0].date)
    }

    @Test
    fun `each current effective set compares with the same ordinal in the latest session`() {
        val entries = listOf(
            entry("previous-1", "2026-12-05", position = 0),
            entry("previous-2", "2026-12-05", position = 1),
            entry("placeholder", "2026-12-08", position = 0, placeholder = true),
            entry("current-1", "2026-12-08", position = 1),
            entry("current-2", "2026-12-08", position = 2),
            entry("current-3", "2026-12-08", position = 3)
        )
        val stages = listOf(
            stage("previous-1", 50.0, 8),
            stage("previous-2", 40.0, 10),
            stage("placeholder", 99.0, 10),
            stage("current-1", 50.0, 9),
            stage("current-2", 40.0, 8),
            stage("current-3", 45.0, 8)
        )

        val result = TrainingCardComparisonRules.calculate(action, "2026-12-08", entries, stages)

        assertEquals(listOf("current-1", "current-2", "current-3"), result.sets.map { it.entryId })
        assertEquals(
            listOf(SetComparisonOutcome.IMPROVED, SetComparisonOutcome.REGRESSED, SetComparisonOutcome.NO_CORRESPONDING_SET),
            result.sets.map { it.outcome }
        )
        assertEquals(450.0, result.sets[0].currentAmount, 0.0)
        assertEquals(400.0, result.sets[0].previousAmount)
        assertEquals(1, result.sets[0].setNumber)
        assertEquals(3, result.sets[2].setNumber)
        assertNull(result.sets[2].previousAmount)
    }

    @Test
    fun `bodyweight compares reps while assisted and added weight compare performance in the favorable direction`() {
        val bodyweight = action.copy(id = "pushup", bodyweightMode = "BODYWEIGHT")
        val assisted = action.copy(id = "pullup", bodyweightMode = "ASSISTED")
        val weighted = action.copy(id = "dip", bodyweightMode = "WEIGHTED")
        val entries = listOf(
            entry("bw-prev", "2026-12-01", bodyweight.id, 0),
            entry("bw-now", "2026-12-02", bodyweight.id, 0),
            entry("as-prev", "2026-12-01", assisted.id, 0),
            entry("as-prev-more-reps", "2026-12-01", assisted.id, 1),
            entry("as-now", "2026-12-02", assisted.id, 0),
            entry("as-now-more-reps", "2026-12-02", assisted.id, 1),
            entry("we-prev", "2026-12-01", weighted.id, 0),
            entry("we-now", "2026-12-02", weighted.id, 0)
        )
        val stages = listOf(
            stage("bw-prev", 0.0, 10),
            stage("bw-now", 0.0, 12),
            stage("as-prev", 20.0, 8),
            stage("as-prev-more-reps", 20.0, 8),
            stage("as-now", 15.0, 8),
            stage("as-now-more-reps", 20.0, 10),
            stage("we-prev", 10.0, 8),
            stage("we-now", 15.0, 8)
        )

        val bw = TrainingCardComparisonRules.calculate(bodyweight, "2026-12-02", entries, stages).sets.single()
        val asAssisted = TrainingCardComparisonRules.calculate(assisted, "2026-12-02", entries, stages).sets
        val we = TrainingCardComparisonRules.calculate(weighted, "2026-12-02", entries, stages).sets.single()

        assertEquals(12.0, bw.currentAmount, 0.0)
        assertEquals(10.0, bw.previousAmount!!, 0.0)
        assertEquals(SetComparisonOutcome.IMPROVED, bw.outcome)
        assertEquals(-120.0, asAssisted[0].currentAmount, 0.0)
        assertEquals(-160.0, asAssisted[0].previousAmount!!, 0.0)
        assertEquals(SetComparisonOutcome.IMPROVED, asAssisted[0].outcome)
        assertEquals(-200.0, asAssisted[1].currentAmount, 0.0)
        assertEquals(-160.0, asAssisted[1].previousAmount!!, 0.0)
        assertEquals(SetComparisonOutcome.IMPROVED, asAssisted[1].outcome)
        assertEquals(120.0, we.currentAmount, 0.0)
        assertEquals(80.0, we.previousAmount!!, 0.0)
        assertEquals(SetComparisonOutcome.IMPROVED, we.outcome)
    }

    @Test
    fun `same performance is unchanged and missing or excluded history is explicit`() {
        val entries = listOf(
            entry("rest-prior", "2026-12-01"),
            entry("aerobic-prior", "2026-12-02"),
            entry("bad-prior", "2026-12-32"),
            entry("placeholder-prior", "2026-12-03", placeholder = true),
            entry("previous", "2026-12-04", position = 0),
            entry("current", "2026-12-05", position = 0)
        )
        val stages = listOf(
            stage("rest-prior", 100.0, 10),
            stage("aerobic-prior", 100.0, 10),
            stage("bad-prior", 100.0, 10),
            stage("placeholder-prior", 100.0, 10),
            stage("previous", 50.0, 8),
            stage("current", 50.0, 8)
        )
        val days = listOf(DayEntity("2026-12-01", isRestDay = true))
        val templates = listOf(
            DayTemplateEntity("cardio", "2026-12-02", "跑步", "", isAerobic = true, aerobicMinutes = 30.0)
        )

        val same = TrainingCardComparisonRules.calculate(action, "2026-12-05", entries, stages, days, templates)
        val withoutHistory = listOf(entry("missing-current", "2026-12-03"))
        val noHistory = TrainingCardComparisonRules.calculate(
            action, "2026-12-03", withoutHistory, listOf(stage("missing-current", 50.0, 8))
        )

        assertEquals("2026-12-04", same.latestDate)
        assertEquals(SetComparisonOutcome.UNCHANGED, same.sets.single().outcome)
        assertNull(noHistory.latestDate)
        assertEquals(SetComparisonOutcome.NO_HISTORY, noHistory.sets.single().outcome)
        assertNull(noHistory.sets.single().previousAmount)
    }
}
