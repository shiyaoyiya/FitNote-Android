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

    @Test
    fun `batched calculation matches per-action results for every card`() {
        val pullup = ActionEntity("pullup", "引体向上", bodyweightMode = "BODYWEIGHT")
        val entries = listOf(
            entry("bench-prev", "2026-12-01"),
            entry("bench-now", "2026-12-03"),
            entry("pull-prev", "2026-12-01", actionId = pullup.id),
            entry("pull-now", "2026-12-03", actionId = pullup.id)
        )
        val stages = listOf(
            stage("bench-prev", 60.0, 8),
            stage("bench-now", 65.0, 8),
            stage("pull-prev", 0.0, 8),
            stage("pull-now", 0.0, 10)
        )

        val batch = TrainingCardComparisonRules.calculateAll(
            trainingDate = "2026-12-03",
            entries = entries,
            stages = stages,
            actions = listOf(action, pullup)
        )

        assertEquals(TrainingCardComparisonRules.calculate(action, "2026-12-03", entries, stages), batch[action.id])
        assertEquals(TrainingCardComparisonRules.calculate(pullup, "2026-12-03", entries, stages), batch[pullup.id])
        assertEquals(SetComparisonOutcome.IMPROVED, batch.getValue(pullup.id).sets.single().outcome)
        assertEquals(10.0, batch.getValue(pullup.id).sets.single().currentAmount, 0.0)
    }

    @Test
    fun `weight-x2 action skips side-recorded sessions and side-split action skips whole-set sessions`() {
        val rowX2 = ActionEntity("row", "哑铃侧平举", isUnilateral = true, recordMode = "WEIGHT_X2", bodyweightMode = "EXTERNAL")
        val rowSplit = ActionEntity("row", "单臂下拉", isUnilateral = true, recordMode = "SIDE_SPLIT", bodyweightMode = "EXTERNAL")
        val entries = listOf(
            // 前天：没有分侧记录，整组 3 组。
            EntryEntity("d21-1", "2026-12-21", actionId = "row", position = 0, type = "NORMAL"),
            EntryEntity("d21-2", "2026-12-21", actionId = "row", position = 1, type = "NORMAL"),
            EntryEntity("d21-3", "2026-12-21", actionId = "row", position = 2, type = "NORMAL"),
            // 昨天：按分侧训练记的，左右各一条共 6 条。
            EntryEntity("d22-r1", "2026-12-22", actionId = "row", position = 0, type = "NORMAL", side = "RIGHT"),
            EntryEntity("d22-l1", "2026-12-22", actionId = "row", position = 1, type = "NORMAL", side = "LEFT"),
            EntryEntity("d22-r2", "2026-12-22", actionId = "row", position = 2, type = "NORMAL", side = "RIGHT"),
            EntryEntity("d22-l2", "2026-12-22", actionId = "row", position = 3, type = "NORMAL", side = "LEFT"),
            EntryEntity("d22-r3", "2026-12-22", actionId = "row", position = 4, type = "NORMAL", side = "RIGHT"),
            EntryEntity("d22-l3", "2026-12-22", actionId = "row", position = 5, type = "NORMAL", side = "LEFT"),
            // 今天：按整组记录 3 组。
            EntryEntity("d23-1", "2026-12-23", actionId = "row", position = 0, type = "NORMAL"),
            EntryEntity("d23-2", "2026-12-23", actionId = "row", position = 1, type = "NORMAL"),
            EntryEntity("d23-3", "2026-12-23", actionId = "row", position = 2, type = "NORMAL")
        )
        val stages = listOf(
            stage("d21-1", 40.0, 12),
            stage("d21-2", 40.0, 11),
            stage("d21-3", 40.0, 10),
            stage("d22-r1", 40.0, 6),
            stage("d22-l1", 40.0, 7),
            stage("d22-r2", 40.0, 5),
            stage("d22-l2", 40.0, 8),
            stage("d22-r3", 40.0, 4),
            stage("d22-l3", 40.0, 9),
            stage("d23-1", 40.0, 13),
            stage("d23-2", 40.0, 11),
            stage("d23-3", 40.0, 9)
        )

        // 单侧计重动作：参考前天整组的 3 组，第 1/2/3 组一一对应，不串到昨天带侧别的记录。
        val regular = TrainingCardComparisonRules.calculate(
            rowX2, "2026-12-23", entries, stages
        )
        assertEquals("2026-12-21", regular.latestDate)
        assertEquals(listOf("d21-1", "d21-2", "d21-3"), regular.latestSets.map { it.entryId })
        assertEquals(listOf(null, null, null), regular.latestSets.map { it.side })
        assertEquals(listOf(1, 2, 3), regular.sets.map { it.setNumber })
        // 整组单侧动作沿用 ×2 口径：40×12×2=960、40×11×2=880、40×10×2=800。
        assertEquals(listOf(960.0, 880.0, 800.0), regular.sets.map { it.previousAmount })
        assertEquals(
            listOf(SetComparisonOutcome.IMPROVED, SetComparisonOutcome.UNCHANGED, SetComparisonOutcome.REGRESSED),
            regular.sets.map { it.outcome }
        )

        // 分侧训练动作：参考昨天带侧别的 6 条，同侧同序号对应。
        val side = TrainingCardComparisonRules.calculate(
            rowSplit, "2026-12-23", entries, stages
        )
        assertEquals("2026-12-22", side.latestDate)
        assertEquals(
            listOf("d22-r1", "d22-l1", "d22-r2", "d22-l2", "d22-r3", "d22-l3"),
            side.latestSets.map { it.entryId }
        )
        assertEquals(listOf(1, 1, 2, 2, 3, 3), side.latestSets.map { it.sideOrdinal })
        assertEquals(listOf("RIGHT", "LEFT", "RIGHT", "LEFT", "RIGHT", "LEFT"), side.latestSets.map { it.side })
        assertEquals(
            side,
            TrainingCardComparisonRules.calculateAll(
                trainingDate = "2026-12-23",
                entries = entries,
                stages = stages,
                actions = listOf(rowSplit)
            ).getValue(rowSplit.id)
        )
        assertEquals(
            regular,
            TrainingCardComparisonRules.calculateAll(
                trainingDate = "2026-12-23",
                entries = entries,
                stages = stages,
                actions = listOf(rowX2)
            ).getValue(rowX2.id)
        )
    }

    @Test
    fun `record mode decides history matching per action`() {
        val rowSplit = ActionEntity("row", "单臂下拉", isUnilateral = true, recordMode = "SIDE_SPLIT", bodyweightMode = "EXTERNAL")
        val rowX2 = ActionEntity("row", "哑铃侧平举", isUnilateral = true, recordMode = "WEIGHT_X2", bodyweightMode = "EXTERNAL")
        val entries = listOf(
            EntryEntity("old-r", "2026-12-20", actionId = "row", position = 0, type = "NORMAL", side = "RIGHT"),
            EntryEntity("old-l", "2026-12-20", actionId = "row", position = 1, type = "NORMAL", side = "LEFT"),
            EntryEntity("recent", "2026-12-22", actionId = "row", position = 2, type = "NORMAL"),
            // 常规动作的历史不带侧别。
            entry("bench-prev", "2026-12-22", position = 0)
        )
        val stages = listOf(
            stage("old-r", 30.0, 10),
            stage("old-l", 30.0, 10),
            stage("recent", 40.0, 10),
            stage("bench-prev", 60.0, 8)
        )

        // 分侧训练动作：跳过整组记录，回到最近一次带侧别的记录。
        val sideMode = TrainingCardComparisonRules.calculate(rowSplit, "2026-12-23", entries, stages)
        assertEquals("2026-12-20", sideMode.latestDate)
        assertEquals(listOf("old-r", "old-l"), sideMode.latestSets.map { it.entryId })

        // 单侧计重动作：跳过带侧别的记录，只看整组历史（×2 口径）。
        val x2Mode = TrainingCardComparisonRules.calculate(rowX2, "2026-12-23", entries, stages)
        assertEquals("2026-12-22", x2Mode.latestDate)
        assertEquals(listOf("recent"), x2Mode.latestSets.map { it.entryId })
        assertEquals(800.0, x2Mode.latestSets.single().comparableAmount, 0.0)

        // 只有整组历史时，分侧训练动作不会把整组记录硬当成单侧历史。
        val regularOnly = listOf(
            EntryEntity("only", "2026-12-22", actionId = "row", position = 0, type = "NORMAL")
        )
        val noSideHistory = TrainingCardComparisonRules.calculate(
            rowSplit, "2026-12-23", regularOnly, listOf(stage("only", 40.0, 10))
        )
        assertNull(noSideHistory.latestDate)
        assertEquals(emptyList<HistoricalTrainingSet>(), noSideHistory.latestSets)

        // 常规动作照常参考最近一次整组记录。
        val bench = TrainingCardComparisonRules.calculate(
            action, "2026-12-23", entries, stages
        )
        assertEquals("2026-12-22", bench.latestDate)
        assertEquals(listOf("bench-prev"), bench.latestSets.map { it.entryId })
    }

    @Test
    fun `legacy actions without record mode fall back to weight x2 or standard`() {
        val legacyUnilateral = ActionEntity("a", "旧单侧", isUnilateral = true)
        val normal = ActionEntity("b", "常规动作")
        assertEquals(ActionRecordMode.WEIGHT_X2, legacyUnilateral.resolvedRecordMode())
        assertEquals(ActionRecordMode.STANDARD, normal.resolvedRecordMode())
        assertEquals(
            ActionRecordMode.SIDE_SPLIT,
            ActionRecordMode.resolve("side_split", legacyUnilateral = false)
        )
    }
}
