package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.math.BigDecimal
import java.time.LocalDate

enum class ActionHistoryTrendMode(val label: String) {
    VOLUME("容量"),
    ONE_RM("估算 1RM")
}

enum class ActionHistoryRange(val months: Long, val label: String) {
    ONE_MONTH(1, "1月"),
    THREE_MONTHS(3, "3月"),
    SIX_MONTHS(6, "6月"),
    ONE_YEAR(12, "1年")
}

data class ActionHistorySet(
    val entryId: String,
    val type: SetType,
    val stages: List<Stage>,
    val volumeKg: Double,
    val displayText: String
)

data class ActionHistorySession(
    val date: String,
    val displayDate: String,
    val entries: List<ActionHistorySet>,
    val totalVolumeKg: Double,
    val deltaFromPreviousKg: Double?,
    val maxWeightKg: Double,
    val maxReps: Int,
    val estimatedOneRmKg: Double
)

data class ActionHistoryPoint(
    val date: String,
    val valueKg: Double,
    val isPersonalRecord: Boolean
)

object ActionHistoryRules {
    fun sessions(
        action: ActionEntity,
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        days: List<DayEntity> = emptyList(),
        dayTemplates: List<DayTemplateEntity> = emptyList()
    ): List<ActionHistorySession> {
        val mode = enumOrDefault(action.bodyweightMode, BodyweightMode.EXTERNAL)
        val actionEntries = entries.filter { it.actionId == action.id }
        val facts = TrainingSummaryCalculator.strengthFacts(
            entries = actionEntries,
            stages = stages,
            actions = listOf(action),
            days = days,
            dayTemplates = dayTemplates
        )
        val stagesByEntry = stages.groupBy { it.entryId }
        val entriesById = actionEntries.associateBy { it.id }
        val dated = facts.asSequence()
            .mapNotNull { fact ->
                val entry = entriesById[fact.entryId] ?: return@mapNotNull null
                val saved = stagesByEntry[entry.id].orEmpty()
                    .sortedWith(compareBy<StageEntity> { it.position }.thenBy { it.id })
                    .filter { it.reps > 0 && it.weightKg.isFinite() }
                if (saved.isEmpty()) return@mapNotNull null
                val type = enumOrDefault(entry.type, SetType.NORMAL)
                val stages = saved.map { Stage(it.id, it.position, it.reps, it.weightKg) }
                Triple(
                    entry,
                    fact.volumeKg,
                    ActionHistorySet(
                        entryId = entry.id,
                        type = type,
                        stages = stages,
                        volumeKg = round(fact.volumeKg),
                        displayText = stageText(type, stages, mode)
                    )
                )
            }
            .groupBy { it.first.date }

        val ordered = dated.keys.sortedDescending().map { date ->
            val dayRecords = dated.getValue(date)
                .sortedWith(compareBy<Triple<EntryEntity, Double, ActionHistorySet>> { it.first.position }
                    .thenBy { it.first.createdAt }.thenBy { it.first.id })
            val dayEntries = dayRecords
                .map { it.third }
            val total = round(dayRecords.sumOf { it.second })
            val allStages = dayEntries.asSequence()
                .flatMap { it.stages.asSequence() }
            val heaviest = allStages
                .filter { it.weightKg > 0 && it.reps > 0 }
                .fold(null as Stage?) { best, stage ->
                    if (best == null || stage.weightKg > best.weightKg) stage else best
                }
            val maxWeight = heaviest?.weightKg ?: 0.0
            val maxReps = heaviest?.reps ?: 0
            val estimatedOneRm = dayEntries.asSequence()
                .flatMap { it.stages.asSequence() }
                .maxOfOrNull { TrainingRules.estimatedOneRm(it.weightKg, it.reps) }
                ?: 0.0
            ActionHistorySession(
                date = date,
                displayDate = date.replace('-', '/'),
                entries = dayEntries,
                totalVolumeKg = total,
                deltaFromPreviousKg = null,
                maxWeightKg = maxWeight,
                maxReps = maxReps,
                estimatedOneRmKg = round(estimatedOneRm)
            )
        }
        return ordered.mapIndexed { index, session ->
            val previous = ordered.getOrNull(index + 1)
            session.copy(
                deltaFromPreviousKg = previous?.let { round(session.totalVolumeKg - it.totalVolumeKg) }
            )
        }
    }

    fun trend(
        sessions: List<ActionHistorySession>,
        mode: ActionHistoryTrendMode,
        range: ActionHistoryRange,
        today: LocalDate
    ): List<ActionHistoryPoint> {
        val cutoff = today.minusMonths(range.months)
        var best = Double.NEGATIVE_INFINITY
        return sessions.asSequence()
            .mapNotNull { session ->
                val date = runCatching { LocalDate.parse(session.date) }.getOrNull()
                    ?: return@mapNotNull null
                if (date.isBefore(cutoff) || date.isAfter(today)) return@mapNotNull null
                session to date
            }
            .sortedBy { it.second }
            .map { (session, _) ->
                val value = when (mode) {
                    ActionHistoryTrendMode.VOLUME -> session.totalVolumeKg
                    ActionHistoryTrendMode.ONE_RM -> session.estimatedOneRmKg
                }
                val record = value > best
                if (record) best = value
                ActionHistoryPoint(session.date, value, record)
            }
            .toList()
    }

    fun copyText(
        actionName: String,
        sessions: List<ActionHistorySession>,
        selectedDates: Set<String>
    ): String {
        val selected = sessions.filter { it.date in selectedDates }
        if (selected.isEmpty()) return ""
        return buildString {
            append(actionName).append("：\n")
            selected.forEachIndexed { sessionIndex, session ->
                append(session.displayDate).append('\n')
                session.entries.forEachIndexed { entryIndex, entry ->
                    append("第").append(entryIndex + 1).append("组：")
                        .append(entry.displayText).append('\n')
                }
                if (sessionIndex < selected.lastIndex) append('\n')
            }
        }
    }

    fun nextVisibleCount(total: Int, current: Int, pageSize: Int = 10): Int {
        if (total <= 0) return 0
        val safeCurrent = current.coerceAtLeast(0)
        if (safeCurrent >= total) return total
        return (safeCurrent + pageSize.coerceAtLeast(1)).coerceAtMost(total)
    }

    private fun stageText(type: SetType, stages: List<Stage>, mode: BodyweightMode): String {
        val body = stages.joinToString("+") { stage ->
            val weight = number(stage.weightKg)
            when (mode) {
                BodyweightMode.BODYWEIGHT -> "${stage.reps}次"
                BodyweightMode.ASSISTED -> "${stage.reps}次(-${number(kotlin.math.abs(stage.weightKg))}kg)"
                BodyweightMode.WEIGHTED -> "${stage.reps}次(+${number(kotlin.math.abs(stage.weightKg))}kg)"
                BodyweightMode.EXTERNAL ->
                    if (stage.weightKg > 0) "${stage.reps}×${weight}kg" else "${stage.reps}次"
            }
        }
        val suffix = when (type) {
            SetType.NORMAL -> ""
            SetType.DROP -> " 递减"
            SetType.INCREASING -> " 递增"
            SetType.REST_PAUSE -> " 暂停"
            SetType.COMPOUND -> compositeSuffix(stages)
        }
        return body + suffix
    }

    private fun compositeSuffix(stages: List<Stage>): String {
        if (stages.size < 2) return ""
        val main = stages.first().weightKg
        val comparisons = stages.drop(1).map { it.weightKg.compareTo(main) }
        return when {
            comparisons.all { it == 0 } -> "(暂停)"
            comparisons.all { it < 0 } -> "(递减)"
            comparisons.all { it > 0 } -> "(递增)"
            else -> "(复合)"
        }
    }

    private fun number(value: Double): String =
        BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

    private fun round(value: Double): Double = TrainingRules.roundWeight(value)

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String, fallback: T): T =
        runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)
}
