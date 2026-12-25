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
    val unit: ComparisonUnit,
    /** 该记录按自己的模式（每组可切自重/负重/辅助）计算。 */
    val mode: BodyweightMode = BodyweightMode.EXTERNAL,
    /** 单边休息记录的侧别；null 表示常规整组或旧记录。 */
    val side: String? = null,
    /** 同一侧内的序号（从 1 开始）；无侧别时为 0。 */
    val sideOrdinal: Int = 0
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
        actionId: String? = null,
        /** 当前训练页是否开启单边休息；历史参考需要与今天的记录口径一致（整组 ↔ 整组、单侧 ↔ 单侧）。 */
        sideRestEnabled: Boolean = false
    ): TrainingCardComparison {
        val resolvedActionId = actionId ?: action?.id ?: entries.firstOrNull()?.actionId.orEmpty()
        val currentDate = runCatching { LocalDate.parse(trainingDate) }.getOrNull()
        if (currentDate == null) {
            return TrainingCardComparison(resolvedActionId, trainingDate, null, emptyList(), emptyList())
        }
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
        return calculatePrepared(
            actionId = resolvedActionId,
            trainingDate = trainingDate,
            currentDate = currentDate,
            action = action,
            entries = entries,
            stagesByEntry = stages.groupBy { it.entryId },
            facts = facts,
            sideMode = sideRestEnabled && action?.isUnilateral == true
        )
    }

    /**
     * 训练页一次组合多张动作卡的批量版本：strengthFacts 和阶段分组只做一次全量扫描，
     * 避免每个动作各自把全部 stages/entries 重新排序一遍（debug 包首帧卡顿的主要来源之一）。
     */
    fun calculateAll(
        trainingDate: String,
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity?>,
        days: List<DayEntity> = emptyList(),
        dayTemplates: List<DayTemplateEntity> = emptyList(),
        sideRestEnabled: Boolean = false
    ): Map<String, TrainingCardComparison> {
        val ids = actions.mapNotNull { it?.id }.distinct()
        if (ids.isEmpty()) return emptyMap()
        val currentDate = runCatching { LocalDate.parse(trainingDate) }.getOrNull()
            ?: return ids.associateWith {
                TrainingCardComparison(it, trainingDate, null, emptyList(), emptyList())
            }
        val stagesByEntry = stages.groupBy { it.entryId }
        val factsByAction = TrainingSummaryCalculator.strengthFacts(
            entries = entries,
            stages = stages,
            actions = actions.filterNotNull().distinctBy { it.id },
            days = days,
            dayTemplates = dayTemplates
        ).groupBy { it.actionId }
        return ids.associateWith { id ->
            val action = actions.firstOrNull { it?.id == id }
            calculatePrepared(
                actionId = id,
                trainingDate = trainingDate,
                currentDate = currentDate,
                action = action,
                entries = entries,
                stagesByEntry = stagesByEntry,
                facts = factsByAction[id].orEmpty(),
                sideMode = sideRestEnabled && action?.isUnilateral == true
            )
        }
    }

    private fun calculatePrepared(
        actionId: String,
        trainingDate: String,
        currentDate: LocalDate,
        action: ActionEntity?,
        entries: List<EntryEntity>,
        stagesByEntry: Map<String, List<StageEntity>>,
        facts: List<TrainingSummaryCalculator.StrengthFact>,
        sideMode: Boolean
    ): TrainingCardComparison {
        val resolvedActionId = actionId
        val actionEntries = entries.filter { it.actionId == resolvedActionId }
        val entriesById = actionEntries.associateBy { it.id }
        val unilateral = action?.isUnilateral == true

        fun savedSet(entry: EntryEntity, side: String?, sideOrdinal: Int): HistoricalTrainingSet? {
            val validStages = stagesByEntry[entry.id].orEmpty()
                .sortedWith(compareBy<StageEntity> { it.position }.thenBy { it.id })
                .filter { it.reps > 0 && it.weightKg.isFinite() }
                .map { Stage(it.id, it.position, it.reps, it.weightKg) }
            if (validStages.isEmpty()) return null
            val mode = TrainingRules.entryMode(entry.mode, action?.bodyweightMode)
            // 单边休息开启后左右各记一条，每条只算自己这一侧一次；旧的无侧别单侧记录仍按 ×2。
            val amount = TrainingRules.roundWeight(comparableAmount(validStages, mode, unilateral && side == null))
            if (!amount.isFinite()) return null
            return HistoricalTrainingSet(
                entryId = entry.id,
                date = entry.date,
                type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL),
                stages = validStages,
                comparableAmount = amount,
                unit = comparisonUnit(validStages, mode),
                mode = mode,
                side = side,
                sideOrdinal = sideOrdinal
            )
        }

        fun orderedSets(entryIds: Set<String>): List<HistoricalTrainingSet> {
            val ordered = entryIds.asSequence()
                .mapNotNull(entriesById::get)
                .sortedWith(
                    compareBy<EntryEntity> { it.position }
                        .thenBy { it.createdAt }
                        .thenBy { it.id }
                )
                .toList()
            val counters = mutableMapOf<String, Int>()
            return ordered.mapNotNull { entry ->
                val side = TrainingRules.normalizeSide(entry.side)
                val ordinal = if (side == null) 0 else (counters[side] ?: 0) + 1
                val set = savedSet(entry, side, ordinal)
                if (set != null && side != null) counters[side] = ordinal
                set
            }
        }

        val factsByDate = facts.groupBy { it.date }
        // 参考训练必须与今天这张卡的记录口径一致：
        // - 今天没开单边休息（整组记录）→ 只看还没有侧别的整组历史，跳过单边休息期间“左右各一条”的那几天；
        // - 今天开了单边休息（单侧记录）→ 只看带侧别的单侧历史，避免把整组记录当成某一侧。
        // 这样今天 第1/2/3 组 的“上次第 N 组”气泡会一一对应前天同口径的三组，而不会串到昨天单边记录的右1、左1、右2。
        val dateHasSide = factsByDate.mapValues { (_, list) ->
            list.any { fact -> TrainingRules.normalizeSide(entriesById[fact.entryId]?.side) != null }
        }
        val latest = factsByDate.keys
            .filter { it.isBefore(currentDate) && dateHasSide[it] == sideMode }
            .maxOrNull()
        val latestIds = latest?.let { date ->
            factsByDate.getValue(date).mapTo(mutableSetOf()) { it.entryId }
        }.orEmpty()
        val latestSets = orderedSets(latestIds)
        val currentIds = factsByDate[currentDate]?.mapTo(mutableSetOf()) { it.entryId }.orEmpty()
        val currentSets = orderedSets(currentIds)

        val comparisons = currentSets.mapIndexed { index, current ->
            // 单侧记录按“同侧同序号”对比上次（这次右侧第 2 组对比上次右侧第 2 组）；常规记录沿用整体序号。
            val previous = if (latest == null) {
                null
            } else if (current.side != null) {
                latestSets.firstOrNull { it.side == current.side && it.sideOrdinal == current.sideOrdinal }
            } else {
                latestSets.getOrNull(index)
            }
            val outcome = when {
                latest == null -> SetComparisonOutcome.NO_HISTORY
                previous == null -> SetComparisonOutcome.NO_CORRESPONDING_SET
                else -> compareOutcome(current, previous)
            }
            TrainingSetComparison(
                entryId = current.entryId,
                setNumber = if (current.side != null) current.sideOrdinal else index + 1,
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
        previous: HistoricalTrainingSet
    ): SetComparisonOutcome {
        if (current.mode == BodyweightMode.ASSISTED) {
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
