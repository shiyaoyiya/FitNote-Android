package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ActionHistoryRulesTest {
    private val action = ActionEntity(
        id = "action-1",
        name = "卧推",
        categories = "chest",
        categoryName = "胸部",
        bodyweightMode = "EXTERNAL"
    )

    @Test
    fun `history groups saved stages by date newest first and compares the previous training`() {
        val entries = listOf(
            EntryEntity("old", "2026-12-10", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("new-1", "2026-12-13", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("new-2", "2026-12-13", actionId = action.id, position = 1, type = "DROP"),
            EntryEntity("placeholder", "2026-12-14", actionId = action.id, position = 0, type = "NORMAL", isPlaceholder = true),
            EntryEntity("other", "2026-12-14", actionId = "other", position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("s-old", "old", 0, reps = 6, weightKg = 50.0),
            StageEntity("s-new-1", "new-1", 0, reps = 8, weightKg = 50.0),
            StageEntity("s-new-2", "new-2", 0, reps = 6, weightKg = 40.0),
            StageEntity("s-placeholder", "placeholder", 0, reps = 99, weightKg = 99.0),
            StageEntity("s-other", "other", 0, reps = 5, weightKg = 100.0)
        )

        val history = ActionHistoryRules.sessions(action, entries, stages)

        assertEquals(listOf("2026-12-13", "2026-12-10"), history.map { it.date })
        assertEquals(listOf("2026/12/13", "2026/12/10"), history.map { it.displayDate })
        assertEquals(640.0, history.first().totalVolumeKg, 0.001)
        assertEquals(300.0, history.last().totalVolumeKg, 0.001)
        assertEquals(340.0, history.first().deltaFromPreviousKg!!, 0.001)
        assertNull(history.last().deltaFromPreviousKg)
        assertEquals(listOf("8×50kg", "6×40kg 递减"), history.first().entries.map { it.displayText })
        assertEquals(SetType.DROP, history.first().entries.last().type)
    }

    @Test
    fun `capacity uses saved action mode and unilateral rule`() {
        val unilateralAssisted = action.copy(bodyweightMode = "ASSISTED", isUnilateral = true)
        val entries = listOf(
            EntryEntity("a", "2026-12-01", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("b", "2026-12-02", actionId = action.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("a1", "a", 0, reps = 5, weightKg = 20.0),
            StageEntity("a2", "a", 1, reps = 10, weightKg = 10.0),
            StageEntity("b1", "b", 0, reps = 5, weightKg = 30.0),
            StageEntity("b2", "b", 1, reps = 3, weightKg = 30.0)
        )

        val history = ActionHistoryRules.sessions(unilateralAssisted, entries, stages)

        // 辅助组不再产生负容量，改用总次数 / 平均辅助衡量。
        assertEquals(0.0, history.last().totalVolumeKg, 0.001)
        assertEquals(0.0, history.first().totalVolumeKg, 0.001)
        assertEquals(15, history.last().totalReps)
        assertEquals(8, history.first().totalReps)
        assertEquals(200.0, history.last().assistVolumeKg, 0.001)
        assertEquals(240.0, history.first().assistVolumeKg, 0.001)
        assertEquals(13.33, history.last().averageAssistKg, 0.001)
        assertEquals(30.0, history.first().averageAssistKg, 0.001)
        assertEquals(-7, history.first().deltaFromPreviousReps)
        assertEquals(16.67, history.first().deltaFromPreviousAssistKg!!, 0.001)
        assertEquals(30.0, history.first().maxWeightKg, 0.001)
        assertEquals(5, history.first().maxReps)
        assertEquals(35.0, history.first().estimatedOneRmKg, 0.001)
        assertEquals("5次(-20kg)+10次(-10kg)", history.last().entries.single().displayText)
    }

    @Test
    fun `bodyweight and assisted trend modes switch to reps and assistance volume`() {
        assertEquals(
            listOf(ActionHistoryTrendMode.VOLUME, ActionHistoryTrendMode.ONE_RM),
            ActionHistoryTrendMode.forBodyweightMode(BodyweightMode.EXTERNAL)
        )
        assertEquals(
            listOf(ActionHistoryTrendMode.VOLUME, ActionHistoryTrendMode.ONE_RM),
            ActionHistoryTrendMode.forBodyweightMode(BodyweightMode.WEIGHTED)
        )
        assertEquals(
            listOf(ActionHistoryTrendMode.REPS),
            ActionHistoryTrendMode.forBodyweightMode(BodyweightMode.BODYWEIGHT)
        )
        assertEquals(
            listOf(ActionHistoryTrendMode.REPS, ActionHistoryTrendMode.ASSIST_VOLUME),
            ActionHistoryTrendMode.forBodyweightMode(BodyweightMode.ASSISTED)
        )
        val assisted = action.copy(bodyweightMode = "ASSISTED")
        val entries = listOf(
            EntryEntity("a", "2026-12-01", actionId = assisted.id, position = 0, type = "NORMAL"),
            EntryEntity("b", "2026-12-02", actionId = assisted.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("a1", "a", 0, reps = 5, weightKg = 20.0),
            StageEntity("a2", "a", 1, reps = 10, weightKg = 10.0),
            StageEntity("b1", "b", 0, reps = 5, weightKg = 30.0),
            StageEntity("b2", "b", 1, reps = 3, weightKg = 30.0)
        )
        val history = ActionHistoryRules.sessions(assisted, entries, stages)
        val today = LocalDate.of(2026, 12, 15)

        val reps = ActionHistoryRules.trend(history, ActionHistoryTrendMode.REPS, ActionHistoryRange.THREE_MONTHS, today)
        val assist = ActionHistoryRules.trend(history, ActionHistoryTrendMode.ASSIST_VOLUME, ActionHistoryRange.THREE_MONTHS, today)

        assertEquals(listOf(15.0, 8.0), reps.map { it.valueKg })
        assertTrue(reps.first().isPersonalRecord)
        assertEquals(false, reps.last().isPersonalRecord)
        // 辅助量越低越好：较早一天 200 kg·次 是区间新低，较晚一天 240 不是。
        assertEquals(listOf(200.0, 240.0), assist.map { it.valueKg })
        assertTrue(assist.first().isPersonalRecord)
        assertEquals(false, assist.last().isPersonalRecord)
    }

    @Test
    fun `estimated one rep maximum uses the best saved stage like the strength record summary`() {
        val entries = listOf(
            EntryEntity("heavy-single", "2026-12-13", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("lighter-high-reps", "2026-12-13", actionId = action.id, position = 1, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("heavy-single-stage", "heavy-single", 0, reps = 1, weightKg = 100.0),
            StageEntity("lighter-high-reps-stage", "lighter-high-reps", 0, reps = 15, weightKg = 80.0)
        )

        val history = ActionHistoryRules.sessions(action, entries, stages)
        val strengthRecord = Analytics.strengthRecords(entries, stages, listOf(action)).single()

        assertEquals(120.0, strengthRecord.oneRm, 0.001)
        assertEquals(strengthRecord.oneRm, history.single().estimatedOneRmKg, 0.001)
    }

    @Test
    fun `history only includes facts that are valid effective strength training`() {
        val validDate = "2026-12-13"
        val restDate = "2026-12-12"
        val linkedAerobicDate = "2026-12-11"
        val aerobicOnlyDate = "2026-12-10"
        val entries = listOf(
            EntryEntity("valid", validDate, actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("rest", restDate, actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("linked-aerobic", linkedAerobicDate, "aerobic-linked", action.id, position = 0, type = "NORMAL"),
            EntryEntity("aerobic-only", aerobicOnlyDate, actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("bad-date", "2026-99-99", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("infinite-volume", "2026-12-09", actionId = action.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("valid-stage", "valid", 0, reps = 8, weightKg = 50.0),
            StageEntity("rest-stage", "rest", 0, reps = 8, weightKg = 60.0),
            StageEntity("linked-aerobic-stage", "linked-aerobic", 0, reps = 8, weightKg = 70.0),
            StageEntity("aerobic-only-stage", "aerobic-only", 0, reps = 8, weightKg = 80.0),
            StageEntity("bad-date-stage", "bad-date", 0, reps = 8, weightKg = 90.0),
            StageEntity("infinite-stage", "infinite-volume", 0, reps = 10, weightKg = Double.MAX_VALUE)
        )

        val history = ActionHistoryRules.sessions(
            action = action,
            entries = entries,
            stages = stages,
            days = listOf(
                DayEntity(validDate),
                DayEntity(restDate, isRestDay = true),
                DayEntity(linkedAerobicDate),
                DayEntity(aerobicOnlyDate),
                DayEntity("2026-12-09")
            ),
            dayTemplates = listOf(
                DayTemplateEntity("strength", validDate, "力量", "#112233"),
                DayTemplateEntity("aerobic-linked", linkedAerobicDate, "跑步", "#445566", isAerobic = true),
                DayTemplateEntity("aerobic-only-template", aerobicOnlyDate, "单车", "#778899", isAerobic = true)
            )
        )

        assertEquals(listOf(validDate), history.map { it.date })
        assertEquals(400.0, history.single().totalVolumeKg, 0.001)
        assertEquals(listOf("valid"), history.single().entries.map { it.entryId })
    }

    @Test
    fun `trend supports volume and estimated one rep maximum over the selected trailing months`() {
        val entries = listOf(
            EntryEntity("1", "2026-11-30", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("2", "2026-09-01", actionId = action.id, position = 0, type = "NORMAL"),
            EntryEntity("3", "2025-12-01", actionId = action.id, position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("1s", "1", 0, reps = 8, weightKg = 50.0),
            StageEntity("2s", "2", 0, reps = 5, weightKg = 60.0),
            StageEntity("3s", "3", 0, reps = 5, weightKg = 80.0)
        )
        val history = ActionHistoryRules.sessions(action, entries, stages)
        val today = LocalDate.of(2026, 12, 15)

        val volume = ActionHistoryRules.trend(history, ActionHistoryTrendMode.VOLUME, ActionHistoryRange.SIX_MONTHS, today)
        val oneRm = ActionHistoryRules.trend(history, ActionHistoryTrendMode.ONE_RM, ActionHistoryRange.SIX_MONTHS, today)
        val recent = ActionHistoryRules.trend(history, ActionHistoryTrendMode.ONE_RM, ActionHistoryRange.ONE_MONTH, today)

        assertEquals(listOf("2026-09-01", "2026-11-30"), volume.map { it.date })
        assertEquals(listOf(300.0, 400.0), volume.map { it.valueKg })
        assertEquals(listOf(70.0, 63.33), oneRm.map { it.valueKg })
        assertEquals(listOf("2026-11-30"), recent.map { it.date })
        assertTrue(volume.first().isPersonalRecord)
        assertTrue(volume.last().isPersonalRecord)
        assertTrue(oneRm.first().isPersonalRecord)
        assertEquals(false, oneRm.last().isPersonalRecord)
    }

    @Test
    fun `copy text follows the saved display wording and skips placeholders`() {
        val entries = listOf(
            EntryEntity("drop", "2026-12-13", actionId = action.id, position = 0, type = "DROP"),
            EntryEntity("normal", "2026-12-13", actionId = action.id, position = 1, type = "NORMAL"),
            EntryEntity("compound", "2026-12-10", actionId = action.id, position = 0, type = "COMPOUND"),
            EntryEntity("skip", "2026-12-10", actionId = action.id, position = 1, type = "NORMAL", isPlaceholder = true)
        )
        val stages = listOf(
            StageEntity("s1", "drop", 0, reps = 30, weightKg = 20.0),
            StageEntity("s2", "normal", 0, reps = 8, weightKg = 0.0),
            StageEntity("s3", "compound", 0, reps = 5, weightKg = 60.0),
            StageEntity("s4", "compound", 1, reps = 8, weightKg = 50.0),
            StageEntity("s5", "compound", 2, reps = 10, weightKg = 40.0),
            StageEntity("s6", "skip", 0, reps = 99, weightKg = 99.0)
        )
        val history = ActionHistoryRules.sessions(action.copy(name = "上斜卧推"), entries, stages)

        val text = ActionHistoryRules.copyText(
            actionName = "上斜卧推",
            sessions = history,
            selectedDates = setOf("2026-12-10", "2026-12-13")
        )

        assertEquals(
            "上斜卧推：\n" +
                "2026/12/13\n" +
                "第1组：30×20kg 递减\n" +
                "第2组：8次\n" +
                "\n" +
                "2026/12/10\n" +
                "第1组：5×60kg+8×50kg+10×40kg(递减)\n",
            text
        )
        assertEquals("", ActionHistoryRules.copyText("上斜卧推", history, emptySet()))
    }

    @Test
    fun `pagination reaches every saved session in stable pages`() {
        assertEquals(10, ActionHistoryRules.nextVisibleCount(total = 23, current = 0, pageSize = 10))
        assertEquals(20, ActionHistoryRules.nextVisibleCount(total = 23, current = 10, pageSize = 10))
        assertEquals(23, ActionHistoryRules.nextVisibleCount(total = 23, current = 20, pageSize = 10))
        assertEquals(23, ActionHistoryRules.nextVisibleCount(total = 23, current = 23, pageSize = 10))
    }

    @Test
    fun `unilateral history pairs left and right entries into the same set number`() {
        val row = action.copy(name = "哑铃划船", isUnilateral = true)
        val date = "2026-12-23"
        val entries = listOf(
            EntryEntity("r1", date, actionId = row.id, position = 0, type = "NORMAL", side = "RIGHT"),
            EntryEntity("l1", date, actionId = row.id, position = 1, type = "NORMAL", side = "LEFT"),
            EntryEntity("r2", date, actionId = row.id, position = 2, type = "NORMAL", side = "RIGHT"),
            EntryEntity("l2", date, actionId = row.id, position = 3, type = "NORMAL", side = "LEFT")
        )
        val stages = listOf(
            StageEntity("r1-s", "r1", 0, reps = 12, weightKg = 40.0),
            StageEntity("l1-s", "l1", 0, reps = 11, weightKg = 40.0),
            StageEntity("r2-s", "r2", 0, reps = 10, weightKg = 40.0),
            StageEntity("l2-s", "l2", 0, reps = 9, weightKg = 40.0)
        )

        val history = ActionHistoryRules.sessions(row, entries, stages)

        val sets = history.single().entries
        assertEquals(listOf(1, 1, 2, 2), sets.map { it.setNumber })
        assertEquals(listOf(SetSide.RIGHT, SetSide.LEFT, SetSide.RIGHT, SetSide.LEFT), sets.map { it.side })
        assertEquals(listOf("12×40kg", "11×40kg", "10×40kg", "9×40kg"), sets.map { it.displayText })
        // 带侧别的记录各算一次，不再额外 ×2：两侧合计即当天真实容量。
        assertEquals(1680.0, history.single().totalVolumeKg, 0.001)
        assertEquals(
            "哑铃划船：\n" +
                "2026/12/23\n" +
                "第1组右侧：12×40kg\n" +
                "第1组左侧：11×40kg\n" +
                "第2组右侧：10×40kg\n" +
                "第2组左侧：9×40kg\n",
            ActionHistoryRules.copyText("哑铃划船", history, setOf(date))
        )
    }

    @Test
    fun `unilateral history starts on left and keeps legacy records sequentially numbered`() {
        val row = action.copy(name = "哑铃划船", isUnilateral = true)
        val entries = listOf(
            EntryEntity("l", "2026-12-23", actionId = row.id, position = 0, type = "NORMAL", side = "LEFT"),
            EntryEntity("r", "2026-12-23", actionId = row.id, position = 1, type = "NORMAL", side = "RIGHT"),
            EntryEntity("legacy", "2026-12-22", actionId = row.id, position = 0, type = "NORMAL"),
            EntryEntity("old2", "2026-12-22", actionId = row.id, position = 1, type = "NORMAL"),
            EntryEntity("mixed-legacy", "2026-12-21", actionId = row.id, position = 0, type = "NORMAL"),
            EntryEntity("mixed-r", "2026-12-21", actionId = row.id, position = 1, type = "NORMAL", side = "RIGHT"),
            EntryEntity("mixed-l", "2026-12-21", actionId = row.id, position = 2, type = "NORMAL", side = "LEFT")
        )
        val stages = listOf(
            StageEntity("l-s", "l", 0, reps = 10, weightKg = 30.0),
            StageEntity("r-s", "r", 0, reps = 11, weightKg = 30.0),
            StageEntity("legacy-s", "legacy", 0, reps = 8, weightKg = 40.0),
            StageEntity("old2-s", "old2", 0, reps = 8, weightKg = 40.0),
            StageEntity("mixed-legacy-s", "mixed-legacy", 0, reps = 8, weightKg = 40.0),
            StageEntity("mixed-r-s", "mixed-r", 0, reps = 10, weightKg = 40.0),
            StageEntity("mixed-l-s", "mixed-l", 0, reps = 9, weightKg = 40.0)
        )

        val history = ActionHistoryRules.sessions(row, entries, stages).associateBy { it.date }

        // 先从左侧开始：左1、右1 同属第 1 组。
        val leftFirst = history.getValue("2026-12-23").entries
        assertEquals(listOf(1, 1), leftFirst.map { it.setNumber })
        assertEquals(listOf(SetSide.LEFT, SetSide.RIGHT), leftFirst.map { it.side })
        // 未开启单边休息的旧记录保持 1、2 顺序，不显示侧别。
        val legacy = history.getValue("2026-12-22").entries
        assertEquals(listOf(1, 2), legacy.map { it.setNumber })
        assertEquals(listOf(null, null), legacy.map { it.side })
        // 同一天先旧记录后开启单侧：旧记录占第 1 组，左右新记录顺延为第 2 组右侧/左侧。
        val mixed = history.getValue("2026-12-21").entries
        assertEquals(listOf(1, 2, 2), mixed.map { it.setNumber })
        assertEquals(listOf(null, SetSide.RIGHT, SetSide.LEFT), mixed.map { it.side })
        assertEquals(
            "哑铃划船：\n" +
                "2026/12/21\n" +
                "第1组：8×40kg\n" +
                "第2组右侧：10×40kg\n" +
                "第2组左侧：9×40kg\n",
            ActionHistoryRules.copyText("哑铃划船", history.values.toList(), setOf("2026-12-21"))
        )
    }
}
