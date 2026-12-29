package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToLong

enum class SummaryPeriod(val label: String) {
    MONTH("月"),
    YEAR("年")
}

enum class SummaryDimension(val label: String) {
    TRAINING_DAYS("训练天数"),
    EFFECTIVE_SETS("有效组"),
    VOLUME("容量")
}

data class TrainingSummaryTotals(
    val trainingDays: Int = 0,
    val effectiveSets: Int = 0,
    val volumeKg: Double = 0.0
)

data class TrainingSummaryChange(
    val absolute: Double,
    val percent: Double?
)

data class TrainingSummaryDay(
    val date: String,
    val effectiveSets: Int,
    val volumeKg: Double
)

data class TrainingPeriodSummary(
    val start: LocalDate,
    val endExclusive: LocalDate,
    val totals: TrainingSummaryTotals,
    val previousTotals: TrainingSummaryTotals,
    val days: List<TrainingSummaryDay>,
    val previousDays: List<TrainingSummaryDay>
) {
    fun value(dimension: SummaryDimension): Double = when (dimension) {
        SummaryDimension.TRAINING_DAYS -> totals.trainingDays.toDouble()
        SummaryDimension.EFFECTIVE_SETS -> totals.effectiveSets.toDouble()
        SummaryDimension.VOLUME -> totals.volumeKg
    }

    fun previousValue(dimension: SummaryDimension): Double = when (dimension) {
        SummaryDimension.TRAINING_DAYS -> previousTotals.trainingDays.toDouble()
        SummaryDimension.EFFECTIVE_SETS -> previousTotals.effectiveSets.toDouble()
        SummaryDimension.VOLUME -> previousTotals.volumeKg
    }

    fun change(dimension: SummaryDimension): TrainingSummaryChange {
        val current = value(dimension)
        val previous = previousValue(dimension)
        val difference = current - previous
        val absolute = when (dimension) {
            SummaryDimension.VOLUME -> roundSummaryTwo(difference)
            else -> difference
        }
        val percent = if (abs(previous) < 0.000_001) null else {
            roundSummaryOne(difference / abs(previous) * 100.0)
        }
        return TrainingSummaryChange(absolute, percent)
    }
}

/**
 * Rebuilds month/year totals directly from saved training facts.
 *
 * A valid strength set is a non-placeholder entry with at least one positive-rep,
 * finite-weight stage. Its capacity is calculated with [TrainingRules], so unilateral,
 * bodyweight, assisted and multi-stage rules stay identical to workout entry and history.
 * Rest days, aerobic-only template days and malformed facts are not strength statistics.
 */
object TrainingSummaryCalculator {
    fun calculate(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>,
        period: SummaryPeriod,
        year: Int,
        month: Int
    ): TrainingPeriodSummary {
        val selected = periodRange(period, year, month)
        val previous = when (period) {
            SummaryPeriod.MONTH -> selected.copy(
                start = selected.start.minusMonths(1),
                endExclusive = selected.start
            )
            SummaryPeriod.YEAR -> selected.copy(
                start = selected.start.minusYears(1),
                endExclusive = selected.start
            )
        }
        val facts = strengthFacts(entries, stages, actions, days, dayTemplates)
        val selectedDays = aggregate(facts.filter { it.date in selected })
        val previousDays = aggregate(facts.filter { it.date in previous })
        return TrainingPeriodSummary(
            start = selected.start,
            endExclusive = selected.endExclusive,
            totals = totals(selectedDays),
            previousTotals = totals(previousDays),
            days = selectedDays,
            previousDays = previousDays
        )
    }

    fun earliestTrainingMonth(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>
    ): YearMonth? = strengthFacts(entries, stages, actions, days, dayTemplates)
        .minOfOrNull { it.date }?.let(YearMonth::from)

    internal data class StrengthFact(
        val date: LocalDate,
        val actionId: String,
        val entryId: String,
        val volumeKg: Double,
        val side: String? = null
    )

    private data class DateRange(val start: LocalDate, val endExclusive: LocalDate) {
        operator fun contains(date: LocalDate): Boolean = date >= start && date < endExclusive
    }

    private fun periodRange(period: SummaryPeriod, year: Int, month: Int): DateRange =
        when (period) {
            SummaryPeriod.MONTH -> {
                val selected = YearMonth.of(year, month)
                DateRange(selected.atDay(1), selected.plusMonths(1).atDay(1))
            }
            SummaryPeriod.YEAR -> {
                require(year in 1..9998) { "Unsupported summary year: $year" }
                DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1))
            }
        }

    internal fun strengthFacts(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>
    ): List<StrengthFact> {
        val actionMap = actions.associateBy { it.id }
        val stagesByEntry = stages
            .asSequence()
            .filter { it.reps > 0 && it.weightKg.isFinite() }
            .sortedWith(compareBy<StageEntity> { it.position }.thenBy { it.id })
            .groupBy { it.entryId }
        val restDates = days.asSequence().filter { it.isRestDay }.map { it.date }.toSet()
        val templatesByDate = dayTemplates.groupBy { it.date }
        val templateById = dayTemplates.associateBy { it.id }

        return entries.asSequence().mapNotNull { entry ->
            if (entry.isPlaceholder || entry.date in restDates) return@mapNotNull null
            val templates = templatesByDate[entry.date].orEmpty()
            val linkedTemplate = entry.templateId?.let(templateById::get)
            val aerobicOnlyDay = linkedTemplate == null && templates.isNotEmpty() && templates.none { !it.isAerobic }
            if (linkedTemplate?.isAerobic == true || aerobicOnlyDay) return@mapNotNull null

            val date = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return@mapNotNull null
            val validStages = stagesByEntry[entry.id].orEmpty()
            if (validStages.isEmpty()) return@mapNotNull null
            val action = actionMap[entry.actionId]
            val mode = TrainingRules.entryMode(entry.mode, action?.bodyweightMode)
            val side = TrainingRules.normalizeSide(entry.side)
            val total = TrainingRules.entryTotal(
                Entry(
                    id = entry.id,
                    actionId = entry.actionId,
                    type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL),
                    isPlaceholder = false,
                    stages = validStages.map { Stage(it.id, it.position, it.reps, it.weightKg) },
                    side = side,
                    mode = mode
                ),
                mode,
                action.resolvedRecordMode().doublesWholeEntryVolume
            )
            if (!total.isFinite()) return@mapNotNull null
            StrengthFact(date, entry.actionId, entry.id, total, side)
        }.toList()
    }

    private fun aggregate(facts: List<StrengthFact>): List<TrainingSummaryDay> =
        facts.groupBy { it.date }.toSortedMap().map { (date, items) ->
            // 单边休息开启后的左右侧记录按完整组计数（左右各一次 = 1 组），与目标组数口径一致。
            val effectiveSets = items.groupBy { it.actionId }.values.sumOf { actionFacts ->
                TrainingRules.recordedSetCount(actionFacts.map { it.side })
            }
            TrainingSummaryDay(
                date = date.toString(),
                effectiveSets = effectiveSets,
                volumeKg = roundSummaryTwo(items.sumOf { it.volumeKg })
            )
        }

    private fun totals(days: List<TrainingSummaryDay>) = TrainingSummaryTotals(
        trainingDays = days.size,
        effectiveSets = days.sumOf { it.effectiveSets },
        volumeKg = roundSummaryTwo(days.sumOf { it.volumeKg })
    )
}

private fun roundSummaryTwo(value: Double): Double = (value * 100.0).roundToLong() / 100.0
private fun roundSummaryOne(value: Double): Double = (value * 10.0).roundToLong() / 10.0
