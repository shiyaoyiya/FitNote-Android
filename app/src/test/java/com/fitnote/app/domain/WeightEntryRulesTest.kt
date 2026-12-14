package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class WeightEntryRulesTest {
    @Test
    fun monthGridMarksOnlyUsableFactsAndBlocksFutureDates() {
        val today = LocalDate.of(2026, 12, 15)
        val records = listOf(
            WeightPoint(LocalDate.of(2026, 12, 3), 70.0),
            WeightPoint(LocalDate.of(2026, 12, 3), 69.5),
            WeightPoint(LocalDate.of(2026, 12, 8), Double.NaN),
            WeightPoint(LocalDate.of(2026, 11, 30), 71.0)
        )

        val days = WeightEntryRules.daysForMonth(YearMonth.of(2026, 12), records, today)

        assertEquals(31, days.size)
        assertEquals(69.5, days.single { it.date.dayOfMonth == 3 }.weightKg ?: 0.0, 0.0)
        assertEquals(WeightDayStatus.RECORDED, days.single { it.date.dayOfMonth == 3 }.status)
        assertEquals(WeightDayStatus.MISSING, days.single { it.date.dayOfMonth == 8 }.status)
        assertEquals(WeightDayStatus.MISSING, days.single { it.date.dayOfMonth == 15 }.status)
        assertEquals(WeightDayStatus.FUTURE, days.single { it.date.dayOfMonth == 16 }.status)
        assertFalse(days.single { it.date.dayOfMonth == 16 }.selectable)
        assertTrue(days.single { it.date.dayOfMonth == 15 }.selectable)
    }

    @Test
    fun selectionUsesTheSameLastValueWinsRuleAsTheTrend() {
        val date = LocalDate.of(2026, 12, 3)
        val records = listOf(
            WeightPoint(date, 70.0),
            WeightPoint(date.minusDays(1), 71.0),
            WeightPoint(date, 69.25)
        )

        assertEquals(
            WeightDayStatus.RECORDED,
            WeightEntryRules.status(date, records, LocalDate.of(2026, 12, 15)).status
        )
        assertEquals(69.25, WeightEntryRules.status(date, records, LocalDate.of(2026, 12, 15)).weightKg ?: 0.0, 0.0)
        assertEquals(
            WeightDayStatus.FUTURE,
            WeightEntryRules.status(LocalDate.of(2026, 12, 16), records, LocalDate.of(2026, 12, 15)).status
        )
    }

    @Test
    fun monthNavigationCannotMovePastTheCurrentMonth() {
        val today = LocalDate.of(2026, 12, 15)

        assertTrue(WeightEntryRules.canShowMonth(YearMonth.of(2026, 12), today))
        assertTrue(WeightEntryRules.canShowMonth(YearMonth.of(2025, 1), today))
        assertFalse(WeightEntryRules.canShowMonth(YearMonth.of(2027, 1), today))
        assertNull(WeightEntryRules.status(LocalDate.of(2026, 11, 3), emptyList(), today).weightKg)
    }
}
