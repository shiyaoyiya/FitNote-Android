package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.time.LocalDate
import kotlin.math.abs

enum class SetComparisonOutcome(val label: String) {
    IMPROVED("进步"),
    REGRESSED("退步"),
    UNCHANGED("持平"),
    NO_HISTORY("暂无有效历史"),
    NO_CORRESPONDING_SET("上次无对应组")
}

enum class ComparisonUnit(val label: String) {
    LOAD_KG("kg"),
    REPS("次")
}

data class HistoricalTrainingSet(
    val entryId: String,
    val date: String,
    val type: SetType,
    val stages: List<Stage>,
    val comparableAmount: Double,
    val unit: ComparisonUnit
)

data class TrainingSetComparison(
    val entryId: String,
    val setNumber: Int,
    val outcome: SetComparisonOutcome,
    val currentAmount: Double,
    val previousAmount: Double?,
    val unit: ComparisonUnit
)

data class TrainingCardComparison(
    val actionId: String,
    val trainingDate: String,
    val latestDate: String?,
    val latestSets: List<HistoricalTrainingSet>,
    val sets: List<TrainingSetComparison>
)

/**
 * Resolves the previous effective training session for one action card and compares
 * saved sets by their stable ordinal after placeholders have been removed.
 *
 * The comparable amount follows the original entry-total direction:
 * - external and added-weight training use reps × recorded load;
 * - assisted training keeps the original negative-work amount for display, while the
 *   outcome compares average assistance per rep first and total reps second;
 * - sets without an external/assistance load fall back to reps, as bodyweight sets do;
 * - unilateral work is doubled only when a load is present.
 */
object TrainingCardComparisonRules {
    fun calculate(
        action: ActionEntity?,
        trainingDate: String,
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        days: List<DayEntity> = emptyList(),
        dayTemplates: List<DayTemplateEntity> = emptyList(),
        actionId: String? = null
    ): TrainingCardComparison {
        val resolvedActionId = actionId ?: action?.id ?: entries.firstOrNull()?.actionId.orEmpty()
        val currentDate = runCatching { LocalDate.parse(trainingDate) }.getOrNull()
        val actionEntries = entries.filter { it.actionId == resolvedActionId }
        val facts = if (resolvedActionId.isBlank()) emptyList() else {
            TrainingSummaryCalculator.strengthFacts(
                entries = actionEntries,
                stages = stages,
                actions = listOfNotNull(action),
                days = days,
                dayTemplates = dayTemplates
            ).filter { it.actionId == resolvedActionId }
        }
        if (currentDate == null) {
            return TrainingCardComparison(resolvedActionId, trainingDate, null, emptyList(), emptyList())
        }

        val entriesById = actionEntries.associateBy { it.id }
        val stagesByEntry = stages.groupBy { it.entryId }
        val mode = runCatching { BodyweightMode.valueOf(action?.bodyweightMode.orEmpty()) }
            .getOrDefault(BodyweightMode.EXTERNAL)
        val unilateral = action?.isUnilateral == true

        fun savedSet(entry: EntryEntity): HistoricalTrainingSet? {
            val validStages = stagesByEntry[entry.id].orEmpty()
                .sortedWith(compareBy<StageEntity> { it.position }.thenBy { it.id })
                .filter { it.reps > 0 && it.weightKg.isFinite() }
                .map { Stage(it.id, it.position, it.reps, it.weightKg) }
            if (validStages.isEmpty()) return null
            val amount = TrainingRules.roundWeight(comparableAmount(validStages, mode, unilateral))
            if (!amount.isFinite()) return null
            return HistoricalTrainingSet(
                entryId = entry.id,
                date = entry.date,
                type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL),
                stages = validStages,
                comparableAmount = amount,
                unit = comparisonUnit(validStages, mode)
            )
        }

        fun orderedSets(entryIds: Set<String>): List<HistoricalTrainingSet> =
            entryIds.asSequence()
                .mapNotNull(entriesById::get)
                .sortedWith(
                    compareBy<EntryEntity> { it.position }
                        .thenBy { it.createdAt }
                        .thenBy { it.id }
                )
                .mapNotNull(::savedSet)
                .toList()

        val factsByDate = facts.groupBy { it.date }
        val latest = factsByDate.keys.filter { it.isBefore(currentDate) }.maxOrNull()
        val latestIds = latest?.let { date ->
            factsByDate.getValue(date).mapTo(mutableSetOf()) { it.entryId }
        }.orEmpty()
        val latestSets = orderedSets(latestIds)
        val currentIds = factsByDate[currentDate]?.mapTo(mutableSetOf()) { it.entryId }.orEmpty()
        val currentSets = orderedSets(currentIds)

        val comparisons = currentSets.mapIndexed { index, current ->
            val previous = if (latest == null) null else latestSets.getOrNull(index)
            val outcome = when {
                latest == null -> SetComparisonOutcome.NO_HISTORY
                previous == null -> SetComparisonOutcome.NO_CORRESPONDING_SET
                else -> compareOutcome(current, previous, mode)
            }
            TrainingSetComparison(
                entryId = current.entryId,
                setNumber = index + 1,
                outcome = outcome,
                currentAmount = current.comparableAmount,
                previousAmount = previous?.comparableAmount,
                unit = current.unit
            )
        }
        return TrainingCardComparison(
            actionId = resolvedActionId,
            trainingDate = trainingDate,
            latestDate = latest?.toString(),
            latestSets = latestSets,
            sets = comparisons
        )
    }

    internal fun comparableAmount(
        stages: List<Stage>,
        mode: BodyweightMode,
        unilateral: Boolean
    ): Double {
        val valid = stages.filter { it.reps > 0 && it.weightKg.isFinite() }
        val hasLoad = mode != BodyweightMode.BODYWEIGHT && valid.any { abs(it.weightKg) > 0.0 }
        if (!hasLoad) return valid.sumOf { it.reps.toDouble() }
        val multiplier = if (unilateral) 2.0 else 1.0
        return valid.sumOf { stage ->
            val load = when (mode) {
                BodyweightMode.ASSISTED -> -abs(stage.weightKg)
                else -> stage.weightKg
            }
            load * stage.reps * multiplier
        }
    }

    private fun compareOutcome(
        current: HistoricalTrainingSet,
        previous: HistoricalTrainingSet,
        mode: BodyweightMode
    ): SetComparisonOutcome {
        if (mode == BodyweightMode.ASSISTED) {
            val currentReps = current.stages.sumOf { it.reps }.coerceAtLeast(1)
            val previousReps = previous.stages.sumOf { it.reps }.coerceAtLeast(1)
            val currentAverageAssistance = current.stages.sumOf { abs(it.weightKg) * it.reps } / currentReps
            val previousAverageAssistance = previous.stages.sumOf { abs(it.weightKg) * it.reps } / previousReps
            if (abs(currentAverageAssistance - previousAverageAssistance) > 0.000_001) {
                return if (currentAverageAssistance < previousAverageAssistance) {
                    SetComparisonOutcome.IMPROVED
                } else {
                    SetComparisonOutcome.REGRESSED
                }
            }
            return when {
                currentReps > previousReps -> SetComparisonOutcome.IMPROVED
                currentReps < previousReps -> SetComparisonOutcome.REGRESSED
                else -> SetComparisonOutcome.UNCHANGED
            }
        }
        return when {
            current.comparableAmount > previous.comparableAmount -> SetComparisonOutcome.IMPROVED
            current.comparableAmount < previous.comparableAmount -> SetComparisonOutcome.REGRESSED
            else -> SetComparisonOutcome.UNCHANGED
        }
    }

    private fun comparisonUnit(stages: List<Stage>, mode: BodyweightMode): ComparisonUnit =
        if (mode != BodyweightMode.BODYWEIGHT && stages.any { abs(it.weightKg) > 0.0 }) {
            ComparisonUnit.LOAD_KG
        } else {
            ComparisonUnit.REPS
        }
}
