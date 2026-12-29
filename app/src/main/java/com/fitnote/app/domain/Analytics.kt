package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.time.LocalDate
import kotlin.math.max

data class DailyTraining(
    val date: String,
    val volumeKg: Double,
    val sets: Int,
    val reps: Int
)

data class StrengthRecord(
    val actionId: String,
    val oneRm: Double,
    val weightKg: Double,
    val reps: Int,
    val date: String
)

data class PartAssessment(
    val part: String,
    val loadKg: Double,
    val baselineKg: Double,
    val status: String
)

object Analytics {
    val partNames = linkedMapOf(
        "chest" to "胸部", "back" to "背部", "shoulders" to "肩部",
        "arms" to "手臂", "legs" to "腿部", "abs" to "腹部"
    )

    fun dailyTraining(entries: List<EntryEntity>, stages: List<StageEntity>, actions: List<ActionEntity>): List<DailyTraining> {
        val actionMap = actions.associateBy { it.id }
        val byEntry = stages.groupBy { it.entryId }
        data class Row(val date: String, val actionId: String, val side: String?, val total: Double, val reps: Int)
        return entries.asSequence().filter { !it.isPlaceholder }.mapNotNull { entry ->
            val action = actionMap[entry.actionId] ?: return@mapNotNull null
            val mode = TrainingRules.entryMode(entry.mode, action.bodyweightMode)
            val side = TrainingRules.normalizeSide(entry.side)
            val list = byEntry[entry.id].orEmpty()
            val domain = Entry(entry.id, entry.actionId, runCatching { SetType.valueOf(entry.type) }.getOrElse { SetType.NORMAL }, false,
                list.map { Stage(it.id, it.position, it.reps, it.weightKg) }, side = side, mode = mode)
            val total = TrainingRules.entryTotal(domain, mode, action.resolvedRecordMode().doublesWholeEntryVolume)
            Row(entry.date, entry.actionId, side, total, list.sumOf { it.reps.coerceAtLeast(0) })
        }.groupBy { it.date }.map { (date, items) ->
            val sets = items.groupBy { it.actionId }.values.sumOf { actionRows ->
                TrainingRules.recordedSetCount(actionRows.map { it.side })
            }
            DailyTraining(date, TrainingRules.roundWeight(items.sumOf { it.total }), sets, items.sumOf { it.reps })
        }.sortedBy { it.date }
    }

    fun strengthRecords(entries: List<EntryEntity>, stages: List<StageEntity>, actions: List<ActionEntity>): List<StrengthRecord> {
        return GlobalStrengthCalculator.calculate(entries, stages, actions).map { record ->
            val lift = record.bestEstimatedOneRm
            StrengthRecord(record.actionId, lift.estimatedOneRmKg, lift.weightKg, lift.reps, lift.date)
        }
    }

    fun partAssessments(
        entries: List<EntryEntity>, stages: List<StageEntity>, actions: List<ActionEntity>,
        today: LocalDate, customBaselines: Map<String, Double> = emptyMap()
    ): List<PartAssessment> {
        val actionMap = actions.associateBy { it.id }
        val byEntry = stages.groupBy { it.entryId }
        val facts = entries.filter { !it.isPlaceholder }.mapNotNull { entry ->
            val action = actionMap[entry.actionId] ?: return@mapNotNull null
            val date = runCatching { LocalDate.parse(entry.date) }.getOrNull() ?: return@mapNotNull null
            val mode = TrainingRules.entryMode(entry.mode, action.bodyweightMode)
            val domain = Entry(entry.id, entry.actionId, SetType.NORMAL, false, byEntry[entry.id].orEmpty().map { Stage(it.id, it.position, it.reps, it.weightKg) },
                side = TrainingRules.normalizeSide(entry.side), mode = mode)
            val total = max(0.0, TrainingRules.entryTotal(domain, mode, action.resolvedRecordMode().doublesWholeEntryVolume))
            val parts = action.categories.split('|').map { it.trim() }.filter { it in partNames }.ifEmpty { listOf(action.categoryName).filter { it in partNames } }
            Triple(date, parts, total)
        }
        return partNames.map { (part, _) ->
            val recent = facts.filter { it.second.contains(part) && !it.first.isBefore(today.minusDays(13)) && !it.first.isAfter(today) }
            val load = recent.sumOf { it.third }
            val previous = facts.filter { it.second.contains(part) && !it.first.isBefore(today.minusDays(27)) && it.first.isBefore(today.minusDays(13)) }
            val adaptive = previous.sumOf { it.third }.coerceAtLeast(recent.sumOf { it.third })
            val baseline = customBaselines[part]?.takeIf { it > 0 } ?: adaptive
            val ratio = if (baseline > 0) load / baseline else if (load > 0) 1.0 else 0.0
            val status = when {
                load <= 0.0 -> "暂无训练"
                ratio < 0.7 -> "训练较少"
                ratio <= 1.3 -> "正常"
                ratio <= 2.0 -> "偏高"
                else -> "明显偏高"
            }
            PartAssessment(part, TrainingRules.roundWeight(load), TrainingRules.roundWeight(baseline), status)
        }
    }
}
