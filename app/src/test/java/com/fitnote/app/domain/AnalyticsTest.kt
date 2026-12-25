package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class AnalyticsTest {
    private val actions = listOf(
        ActionEntity("a", "卧推", categories = "chest|arms", bodyweightMode = "EXTERNAL"),
        ActionEntity("b", "辅助引体", categories = "back", bodyweightMode = "EXTERNAL", isUnilateral = true)
    )
    private val entries = listOf(
        EntryEntity("e1", "2026-12-13", actionId = "a", position = 0, type = "NORMAL"),
        EntryEntity("e2", "2026-12-13", actionId = "a", position = 1, type = "DROP"),
        EntryEntity("e3", "2026-12-10", actionId = "b", position = 0, type = "NORMAL"),
        EntryEntity("p", "2026-12-14", actionId = "a", position = 0, type = "NORMAL", isPlaceholder = true)
    )
    private val stages = listOf(
        StageEntity("s1", "e1", 0, 8, 50.0), StageEntity("s2", "e1", 1, 6, 40.0),
        StageEntity("s3", "e2", 0, 10, 30.0), StageEntity("s4", "e3", 0, 8, 10.0),
        StageEntity("sp", "p", 0, 99, 99.0)
    )

    @Test fun `volume sets and reps ignore placeholders and include every stage`() {
        val daily = Analytics.dailyTraining(entries, stages, actions)
        val d13 = daily.first { it.date == "2026-12-13" }
        assertEquals(400.0 + 240.0 + 300.0, d13.volumeKg, 0.001)
        assertEquals(2, d13.sets)
        assertEquals(24, d13.reps)
    }

    @Test fun `assisted and bodyweight sets count sets and reps but contribute no kg volume`() {
        val assisted = Analytics.dailyTraining(entries, stages, actions.map { if (it.id == "b") it.copy(bodyweightMode = "ASSISTED") else it })
        val assistedDay = assisted.first { it.date == "2026-12-10" }
        assertEquals(0.0, assistedDay.volumeKg, 0.001)
        assertEquals(1, assistedDay.sets)
        assertEquals(8, assistedDay.reps)
        val bodyweight = Analytics.dailyTraining(entries, stages, actions.map { if (it.id == "b") it.copy(bodyweightMode = "BODYWEIGHT") else it })
        assertEquals(0.0, bodyweight.first { it.date == "2026-12-10" }.volumeKg, 0.001)
    }

    @Test fun `strength best remains attached to a deleted action identity`() {
        val records = Analytics.strengthRecords(entries, stages, actions.map { if (it.id == "a") it.copy(deletedAt = 1L) else it })
        val record = records.first { it.actionId == "a" }
        assertEquals(50.0 * (1 + 8.0 / 30), record.oneRm, 0.001)
        assertEquals("2026-12-13", record.date)
    }

    @Test fun `multi part action contributes to each part and custom baseline wins`() {
        val result = Analytics.partAssessments(entries, stages, actions, LocalDate.of(2026, 12, 14), mapOf("chest" to 1000.0, "back" to 50.0))
        assertEquals(940.0, result.first { it.part == "chest" }.loadKg, 0.001)
        assertEquals(940.0, result.first { it.part == "arms" }.loadKg, 0.001)
        assertEquals("正常", result.first { it.part == "chest" }.status)
        assertEquals("明显偏高", result.first { it.part == "back" }.status)
        assertTrue(result.first { it.part == "legs" }.status == "暂无训练")
    }
}
