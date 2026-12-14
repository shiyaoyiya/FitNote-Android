package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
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
    fun `capacity uses saved action mode and unilateral rule while one rep maximum uses the heaviest stage`() {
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

        assertEquals(-400.0, history.last().totalVolumeKg, 0.001)
        assertEquals(-480.0, history.first().totalVolumeKg, 0.001)
        assertEquals(30.0, history.first().maxWeightKg, 0.001)
        assertEquals(5, history.first().maxReps)
        assertEquals(35.0, history.first().estimatedOneRmKg, 0.001)
        assertEquals("5次(-20kg)+10次(-10kg)", history.last().entries.single().displayText)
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
}
