package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToLong

data class WeekVolumeSummary(
    val start: LocalDate,
    val endExclusive: LocalDate,
    val currentWeekKg: Double,
    val previousWeekKg: Double,
    val differenceKg: Double,
    val percentChange: Double?
)

data class CalendarTrainingOverview(
    val dailyVolumeKg: Map<String, Double>,
    val currentWeek: WeekVolumeSummary
)

/**
 * Calendar-facing projection of the same effective strength facts used by summaries,
 * history and recommendations. Rest days, aerobic-only days, placeholders and malformed
 * stages never contribute strength capacity here.
 */
object CalendarTrainingOverviewCalculator {
    fun calculate(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>,
        referenceDate: LocalDate
    ): CalendarTrainingOverview {
        val facts = TrainingSummaryCalculator.strengthFacts(
            entries, stages, actions, days, dayTemplates
        )
        val daily = facts.groupBy { it.date }.toSortedMap().mapValues { (_, items) ->
            roundTwo(items.sumOf { it.volumeKg })
        }.mapKeys { (date, _) -> date.toString() }

        val currentStart = referenceDate.with(
            TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)
        )
        val currentEnd = currentStart.plusDays(7)
        val previousStart = currentStart.minusDays(7)
        val current = roundTwo(facts.filter { it.date >= currentStart && it.date < currentEnd }.sumOf { it.volumeKg })
        val previous = roundTwo(facts.filter { it.date >= previousStart && it.date < currentStart }.sumOf { it.volumeKg })
        val difference = roundTwo(current - previous)
        val percent = if (abs(previous) < 0.000_001) {
            null
        } else {
            roundOne(difference / abs(previous) * 100.0)
        }
        return CalendarTrainingOverview(
            dailyVolumeKg = daily,
            currentWeek = WeekVolumeSummary(
                start = currentStart,
                endExclusive = currentEnd,
                currentWeekKg = current,
                previousWeekKg = previous,
                differenceKg = difference,
                percentChange = percent
            )
        )
    }
}

private fun roundTwo(value: Double): Double = (value * 100.0).roundToLong() / 100.0
private fun roundOne(value: Double): Double = (value * 10.0).roundToLong() / 10.0
