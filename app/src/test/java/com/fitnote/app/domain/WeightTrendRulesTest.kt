package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class WeightTrendRulesTest {
    private val today = LocalDate.of(2026, 12, 15)

    private fun day(offset: Int, weight: Double): WeightPoint =
        WeightPoint(today.minusDays(offset.toLong()), weight)

    @Test
    fun `history sorts by date and keeps the last value entered for a date`() {
        val history = WeightTrendRules.history(
            listOf(
                day(1, 71.0),
                day(0, 70.0),
                day(1, 72.0),
                WeightPoint(LocalDate.of(2026, 12, 10), 70.5)
            )
        )
        assertEquals(listOf("2026-12-10", "2026-12-14", "2026-12-15"), history.map { it.date.toString() })
        assertEquals(listOf(70.5, 72.0, 70.0), history.map { it.weightKg })
    }

    @Test
    fun `ranges use original inclusive calendar month cutoffs and keep an explicit empty result`() {
        val history = listOf(day(0, 70.0), day(30, 71.0), day(31, 72.0), day(120, 73.0), day(365, 74.0))

        assertEquals(listOf("2026-11-15", "2026-12-15"), WeightTrendRules.visible(history, WeightRange.ONE_MONTH, today).map { it.date.toString() })
        assertEquals(3, WeightTrendRules.visible(history, WeightRange.THREE_MONTHS, today).size)
        assertEquals(4, WeightTrendRules.visible(history, WeightRange.SIX_MONTHS, today).size)
        assertEquals(5, WeightTrendRules.visible(history, WeightRange.ONE_YEAR, today).size)
        assertEquals(history.size, WeightTrendRules.visible(history, WeightRange.ALL, today).size)
        assertTrue(WeightTrendRules.visible(listOf(day(400, 70.0)), WeightRange.ONE_MONTH, today).isEmpty())
    }

    @Test
    fun `month end range cutoff matches original JavaScript date normalization`() {
        val monthEnd = LocalDate.of(2026, 3, 31)
        val records = listOf(
            WeightPoint(LocalDate.of(2026, 3, 2), 70.0),
            WeightPoint(LocalDate.of(2026, 3, 3), 71.0),
            WeightPoint(LocalDate.of(2026, 3, 31), 72.0)
        )
        assertEquals(
            listOf("2026-03-03", "2026-03-31"),
            WeightTrendRules.visible(records, WeightRange.ONE_MONTH, monthEnd).map { it.date.toString() }
        )
    }

    @Test
    fun `seven day average and paired week change use original rolling calendar windows`() {
        val history = listOf(
            day(13, 74.42),
            day(7, 73.21),
            day(6, 72.13),
            day(2, 71.22),
            day(0, 70.11),
            day(14, 99.0)
        )
        val summary = WeightTrendRules.sevenDaySummary(history, today)!!
        assertEquals(71.15, summary.averageKg, 0.0)
        assertEquals(3, summary.sampleCount)
        assertTrue(summary.insufficient)
        assertEquals(-2.66, summary.changeFromPreviousWeekKg!!, 0.0)
        assertEquals(2, summary.previousWeekSampleCount)
    }

    @Test
    fun `change is absent until the preceding seven day window has a record`() {
        val summary = WeightTrendRules.sevenDaySummary(listOf(day(0, 70.0), day(6, 72.0)), today)!!
        assertEquals(71.0, summary.averageKg, 0.0)
        assertNull(summary.changeFromPreviousWeekKg)
        assertTrue(summary.insufficient)
    }

    @Test
    fun `empty current week falls back to all past history like the original page`() {
        val summary = WeightTrendRules.sevenDaySummary(listOf(day(30, 68.12), day(60, 69.22), day(-1, 100.0)), today)!!
        assertEquals(68.67, summary.averageKg, 0.0)
        assertEquals(2, summary.sampleCount)
        assertNull(summary.changeFromPreviousWeekKg)
        assertTrue(summary.insufficient)
        assertNull(WeightTrendRules.sevenDaySummary(listOf(day(-1, 100.0)), today))
        assertNull(WeightTrendRules.sevenDaySummary(emptyList(), today))
    }

    @Test
    fun `crosshair selects the nearest evenly spaced point and clamps at chart edges`() {
        assertEquals(0, WeightTrendRules.nearestIndex(-0.2, 5))
        assertEquals(0, WeightTrendRules.nearestIndex(0.0, 5))
        assertEquals(1, WeightTrendRules.nearestIndex(0.24, 5))
        assertEquals(1, WeightTrendRules.nearestIndex(0.25, 5))
        assertEquals(2, WeightTrendRules.nearestIndex(0.375, 5))
        assertEquals(2, WeightTrendRules.nearestIndex(0.5, 5))
        assertEquals(4, WeightTrendRules.nearestIndex(1.2, 5))
        assertEquals(0, WeightTrendRules.nearestIndex(0.9, 1))
        assertEquals(0, WeightTrendRules.nearestIndex(0.9, 0))
    }

    @Test
    fun `invalid or non finite samples do not enter the chart`() {
        val history = WeightTrendRules.history(
            listOf(
                day(0, 70.0),
                day(1, Double.NaN),
                day(2, Double.POSITIVE_INFINITY)
            )
        )
        assertEquals(1, history.size)
        assertFalse(history.any { !it.weightKg.isFinite() })
    }
}
