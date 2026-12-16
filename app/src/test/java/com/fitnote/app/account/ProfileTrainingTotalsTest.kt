package com.fitnote.app.account

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileTrainingTotalsTest {
    @Test
    fun cumulativeTotalsReuseValidStrengthFactsAndIgnoreRestAerobicPlaceholderAndBadRows() {
        val actions = listOf(
            ActionEntity("bench", "卧推"),
            ActionEntity("run", "跑步")
        )
        val days = listOf(DayEntity("2026-12-12", isRestDay = true))
        val templates = listOf(
            DayTemplateEntity("aerobic", "2026-12-10", "跑步", "", isAerobic = true, aerobicMinutes = 30.0)
        )
        val entries = listOf(
            EntryEntity("e1", "2026-12-11", actionId = "bench", position = 0, type = "NORMAL"),
            EntryEntity("e2", "2026-12-11", actionId = "bench", position = 1, type = "NORMAL"),
            EntryEntity("e3", "2026-12-12", actionId = "bench", position = 0, type = "NORMAL"),
            EntryEntity("e4", "2026-12-10", actionId = "bench", templateId = "aerobic", position = 0, type = "NORMAL"),
            EntryEntity("e5", "2026-12-09", actionId = "bench", position = 0, type = "NORMAL", isPlaceholder = true),
            EntryEntity("bad-date", "not-a-date", actionId = "bench", position = 0, type = "NORMAL"),
            EntryEntity("e6", "2026-12-08", actionId = "bench", position = 0, type = "NORMAL")
        )
        val stages = listOf(
            StageEntity("s1", "e1", 0, 5, 20.0),
            StageEntity("s2", "e2", 0, 5, 10.0),
            StageEntity("s3", "e3", 0, 5, 30.0),
            StageEntity("s4", "e4", 0, 5, 30.0),
            StageEntity("s5", "e5", 0, 5, 30.0),
            StageEntity("sbad", "bad-date", 0, 5, 30.0),
            StageEntity("s6", "e6", 0, 0, 30.0)
        )

        val result = ProfileTrainingTotalsCalculator.calculate(entries, stages, actions, days, templates)

        assertEquals(1, result.trainingDays)
        assertEquals(150.0, result.volumeKg, 0.0)
    }
}
