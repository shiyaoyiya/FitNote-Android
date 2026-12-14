package com.fitnote.app.domain

import java.time.LocalDate
import java.time.YearMonth

enum class WeightDayStatus {
    RECORDED,
    MISSING,
    FUTURE
}

data class WeightCalendarDay(
    val date: LocalDate,
    val weightKg: Double?,
    val status: WeightDayStatus
) {
    val selectable: Boolean get() = status != WeightDayStatus.FUTURE
}

/**
 * Presentation rules for the weight-entry calendar. Facts are read through the same
 * last-value-wins normalization as [WeightTrendRules], so the calendar and trend cannot
 * disagree about whether a calendar date has a record.
 */
object WeightEntryRules {
    fun status(
        date: LocalDate,
        records: List<WeightPoint>,
        today: LocalDate
    ): WeightCalendarDay {
        if (date.isAfter(today)) {
            return WeightCalendarDay(date, null, WeightDayStatus.FUTURE)
        }
        val value = valuesByDate(records)[date]
        return WeightCalendarDay(
            date = date,
            weightKg = value,
            status = if (value == null) WeightDayStatus.MISSING else WeightDayStatus.RECORDED
        )
    }

    fun daysForMonth(
        month: YearMonth,
        records: List<WeightPoint>,
        today: LocalDate
    ): List<WeightCalendarDay> {
        val values = valuesByDate(records)
        return (1..month.lengthOfMonth()).map { day ->
            val date = month.atDay(day)
            when {
                date.isAfter(today) -> WeightCalendarDay(date, null, WeightDayStatus.FUTURE)
                values[date] != null -> WeightCalendarDay(date, values[date], WeightDayStatus.RECORDED)
                else -> WeightCalendarDay(date, null, WeightDayStatus.MISSING)
            }
        }
    }

    fun canShowMonth(month: YearMonth, today: LocalDate): Boolean =
        !month.isAfter(YearMonth.from(today))

    private fun valuesByDate(records: List<WeightPoint>): Map<LocalDate, Double> =
        WeightTrendRules.history(records).associate { it.date to it.weightKg }
}
