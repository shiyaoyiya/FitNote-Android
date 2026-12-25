package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import java.math.BigDecimal
import java.time.LocalDate

enum class ActionHistoryTrendMode(val label: String, val unit: String, val lowerIsBetter: Boolean = false) {
    VOLUME("容量", "kg"),
    ONE_RM("估算 1RM", "kg"),
    REPS("总次数", "次"),
    ASSIST_VOLUME("辅助量", "kg·次", lowerIsBetter = true);

    companion object {
        /** 各负重模式可看的趋势维度；自重/辅助没有 1RM 与 kg 容量。 */
        fun forBodyweightMode(mode: BodyweightMode): List<ActionHistoryTrendMode> = when (mode) {
            BodyweightMode.EXTERNAL, BodyweightMode.WEIGHTED -> listOf(VOLUME, ONE_RM)
            BodyweightMode.BODYWEIGHT -> listOf(REPS)
            BodyweightMode.ASSISTED -> listOf(REPS, ASSIST_VOLUME)
        }
    }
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
    val displayText: String,
    /** 单边休息开启时记录的侧别；未开启单边休息的旧记录为 null。 */
    val side: SetSide? = null,
    /** 组序号：无侧别按当天顺序，有侧别按同侧出现次数（左右各一次算同一组）。 */
    val setNumber: Int = 0
)

data class ActionHistorySession(
    val date: String,
    val displayDate: String,
    val entries: List<ActionHistorySet>,
    val totalVolumeKg: Double,
    val deltaFromPreviousKg: Double?,
    val maxWeightKg: Double,
    val maxReps: Int,
    val estimatedOneRmKg: Double,
    val totalReps: Int = 0,
    val averageAssistKg: Double = 0.0,
    val assistVolumeKg: Double = 0.0,
    val deltaFromPreviousReps: Int? = null,
    val deltaFromPreviousAssistKg: Double? = null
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
                val entryMode = TrainingRules.entryMode(entry.mode, action.bodyweightMode)
                Triple(
                    entry,
                    fact.volumeKg,
                    ActionHistorySet(
                        entryId = entry.id,
                        type = type,
                        stages = stages,
                        volumeKg = round(fact.volumeKg),
                        displayText = stageText(type, stages, entryMode),
                        side = SetSide.fromKey(entry.side)
                    )
                )
            }
            .groupBy { it.first.date }

        val ordered = dated.keys.sortedDescending().map { date ->
            val dayRecords = dated.getValue(date)
                .sortedWith(compareBy<Triple<EntryEntity, Double, ActionHistorySet>> { it.first.position }
                    .thenBy { it.first.createdAt }.thenBy { it.first.id })
            // 单侧动作开启单边休息后左右各记一条：同侧各自编号（右1、左1 同属第1组），
            // 无侧别的旧记录照旧按当天顺序从 1 开始；同一天混有旧记录时，侧别组号顺延在旧组之后。
            val legacyCount = dayRecords.count { it.third.side == null }
            var legacySeen = 0
            val sideSeen = mutableMapOf<SetSide, Int>()
            val dayEntries = dayRecords.map { record ->
                val item = record.third
                val side = item.side
                val setNumber = if (side == null) {
                    legacySeen += 1
                    legacySeen
                } else {
                    val next = (sideSeen[side] ?: 0) + 1
                    sideSeen[side] = next
                    legacyCount + next
                }
                item.copy(setNumber = setNumber)
            }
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
            val estimatedOneRm = allStages
                .maxOfOrNull { TrainingRules.estimatedOneRm(it.weightKg, it.reps) }
                ?: 0.0
            val totalReps = allStages.sumOf { it.reps.coerceAtLeast(0) }
            val assistVolume = allStages.sumOf { kotlin.math.abs(it.weightKg) * it.reps.coerceAtLeast(0) }
            val averageAssist = if (totalReps > 0) assistVolume / totalReps else 0.0
            ActionHistorySession(
                date = date,
                displayDate = date.replace('-', '/'),
                entries = dayEntries,
                totalVolumeKg = total,
                deltaFromPreviousKg = null,
                maxWeightKg = maxWeight,
                maxReps = maxReps,
                estimatedOneRmKg = round(estimatedOneRm),
                totalReps = totalReps,
                averageAssistKg = round(averageAssist),
                assistVolumeKg = round(assistVolume)
            )
        }
        return ordered.mapIndexed { index, session ->
            val previous = ordered.getOrNull(index + 1)
            session.copy(
                deltaFromPreviousKg = previous?.let { round(session.totalVolumeKg - it.totalVolumeKg) },
                deltaFromPreviousReps = previous?.let { session.totalReps - it.totalReps },
                deltaFromPreviousAssistKg = previous?.let { round(session.averageAssistKg - it.averageAssistKg) }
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
        var best = if (mode.lowerIsBetter) Double.POSITIVE_INFINITY else Double.NEGATIVE_INFINITY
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
                    ActionHistoryTrendMode.REPS -> session.totalReps.toDouble()
                    ActionHistoryTrendMode.ASSIST_VOLUME -> session.assistVolumeKg
                }
                val record = if (mode.lowerIsBetter) value < best else value > best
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
                    val number = entry.setNumber.takeIf { it > 0 } ?: (entryIndex + 1)
                    append("第").append(number).append("组")
                    entry.side?.let { append(it.label) }
                    append("：").append(entry.displayText).append('\n')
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
            val amount = number(kotlin.math.abs(stage.weightKg))
            when (mode) {
                BodyweightMode.BODYWEIGHT -> "${stage.reps}次"
                BodyweightMode.ASSISTED -> if (kotlin.math.abs(stage.weightKg) > 0) "${stage.reps}次(-${amount}kg)" else "${stage.reps}次"
                BodyweightMode.WEIGHTED -> if (kotlin.math.abs(stage.weightKg) > 0) "${stage.reps}次(+${amount}kg)" else "${stage.reps}次"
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
