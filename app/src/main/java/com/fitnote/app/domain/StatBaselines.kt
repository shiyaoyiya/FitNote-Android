package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import java.time.LocalDate
import kotlin.math.floor

data class StatBaselineRange(val low: Double, val high: Double) {
    val isValid: Boolean get() = low.isFinite() && high.isFinite() && low >= 0.0 && low <= high
}

data class StatBaselinePart(
    val id: String,
    val name: String,
    val defaultRange: StatBaselineRange
)

data class StatBaselineConfig(
    val adaptive: Boolean,
    val ranges: Map<String, StatBaselineRange>
)

data class StatBaselineInput(
    val low: String,
    val high: String
)

sealed interface StatBaselineValidation {
    data class Valid(val config: StatBaselineConfig) : StatBaselineValidation
    data class Invalid(val message: String, val partId: String? = null) : StatBaselineValidation
}

data class StatWindowTotals(
    val sets: Int,
    val days: Int
)

enum class StatTrainingStatus(val label: String) {
    LOW("偏低"),
    NORMAL("正常"),
    HIGH("偏高"),
    UNKNOWN("未知")
}

enum class StatRangeMode {
    FIXED_WEEKLY,
    ADAPTIVE_PER_TRAINING_DAY
}

data class StatBaselineAssessment(
    val partId: String,
    val partName: String,
    val status: StatTrainingStatus,
    val window: StatWindowTotals,
    val adaptiveHistory: StatWindowTotals,
    val metricValue: Double?,
    val rangeLow: Double?,
    val rangeHigh: Double?,
    val rangeMode: StatRangeMode?,
    val reason: String?
)

/**
 * Original FitNote training-baseline rules. These values describe training distribution only;
 * they are not health or medical conclusions.
 */
object StatBaselineRules {
    const val STATUS_WINDOW_DAYS = 14
    const val ADAPTIVE_HISTORY_DAYS = 56
    const val MIN_ADAPTIVE_DAYS = 2
    private const val BOUNDARY_EPSILON = 0.000_000_1

    val parts = listOf(
        StatBaselinePart("chest", "胸部", StatBaselineRange(10.0, 20.0)),
        StatBaselinePart("back", "背部", StatBaselineRange(12.0, 32.0)),
        StatBaselinePart("legs", "腿部", StatBaselineRange(10.0, 24.0)),
        StatBaselinePart("glutes", "臀部", StatBaselineRange(8.0, 24.0)),
        StatBaselinePart("abs", "腹部", StatBaselineRange(6.0, 18.0)),
        StatBaselinePart("front_delt", "前束", StatBaselineRange(0.0, 6.0)),
        StatBaselinePart("side_delt", "中束", StatBaselineRange(8.0, 20.0)),
        StatBaselinePart("rear_delt", "后束", StatBaselineRange(6.0, 14.0)),
        StatBaselinePart("biceps", "二头", StatBaselineRange(6.0, 18.0)),
        StatBaselinePart("triceps", "三头", StatBaselineRange(6.0, 18.0))
    )
    val partsById: Map<String, StatBaselinePart> = parts.associateBy { it.id }

    fun defaultConfig(adaptive: Boolean = false): StatBaselineConfig =
        StatBaselineConfig(adaptive, parts.associate { it.id to it.defaultRange })

    fun validateInputs(
        adaptive: Boolean,
        inputs: Map<String, StatBaselineInput>
    ): StatBaselineValidation {
        val unknown = inputs.keys.firstOrNull { it !in partsById }
        if (unknown != null) {
            return StatBaselineValidation.Invalid("未知训练部位：$unknown", unknown)
        }
        val ranges = linkedMapOf<String, StatBaselineRange>()
        for (part in parts) {
            val input = inputs[part.id] ?: StatBaselineInput(
                part.defaultRange.low.toInt().toString(),
                part.defaultRange.high.toInt().toString()
            )
            val low = parseAndNormalize(input.low)
                ?: return StatBaselineValidation.Invalid("${part.name}下限必须是非负数字", part.id)
            val high = parseAndNormalize(input.high)
                ?: return StatBaselineValidation.Invalid("${part.name}上限必须是非负数字", part.id)
            if (low > high) {
                return StatBaselineValidation.Invalid("${part.name}下限不能大于上限", part.id)
            }
            ranges[part.id] = StatBaselineRange(low, high)
        }
        return StatBaselineValidation.Valid(StatBaselineConfig(adaptive, ranges))
    }

    fun evaluate(
        partId: String,
        window: StatWindowTotals,
        config: StatBaselineConfig?,
        adaptiveHistory: StatWindowTotals = StatWindowTotals(0, 0)
    ): StatBaselineAssessment {
        val part = partsById[partId]
        if (part == null) {
            return unknown(partId, partId, window, adaptiveHistory, "不是有效的原版判定部位")
        }
        if (config == null) {
            return unknown(partId, part.name, window, adaptiveHistory, "尚未保存训练基线")
        }
        if (window.days < 1 || window.sets < 0) {
            return unknown(partId, part.name, window, adaptiveHistory, "暂无近期训练")
        }

        val fixed = config.ranges[partId] ?: part.defaultRange
        if (!fixed.isValid) {
            return unknown(partId, part.name, window, adaptiveHistory, "固定基线区间无效")
        }

        if (config.adaptive && adaptiveHistory.days >= MIN_ADAPTIVE_DAYS && adaptiveHistory.sets >= 0) {
            val averagePerTrainingDay = adaptiveHistory.sets.toDouble() / adaptiveHistory.days
            val low = averagePerTrainingDay * 0.7
            val high = averagePerTrainingDay * 1.3
            val observed = window.sets.toDouble() / window.days
            return StatBaselineAssessment(
                partId = partId,
                partName = part.name,
                status = judge(observed, low, high),
                window = window,
                adaptiveHistory = adaptiveHistory,
                metricValue = observed,
                rangeLow = low,
                rangeHigh = high,
                rangeMode = StatRangeMode.ADAPTIVE_PER_TRAINING_DAY,
                reason = "按前 8 周每训练日均值 ±30%"
            )
        }

        val weeklySets = window.sets * 7.0 / STATUS_WINDOW_DAYS
        return StatBaselineAssessment(
            partId = partId,
            partName = part.name,
            status = judge(weeklySets, fixed.low, fixed.high),
            window = window,
            adaptiveHistory = adaptiveHistory,
            metricValue = weeklySets,
            rangeLow = fixed.low,
            rangeHigh = fixed.high,
            rangeMode = StatRangeMode.FIXED_WEEKLY,
            reason = if (config.adaptive) "历史训练日不足 2 天，回退固定基线" else null
        )
    }

    private fun parseAndNormalize(raw: String): Double? {
        val value = raw.trim().toDoubleOrNull() ?: return null
        if (!value.isFinite() || value < 0.0) return null
        // The original storage normalizer rounds half upward after validating a non-negative number.
        return floor(value + 0.5).takeIf { it.isFinite() }
    }

    private fun judge(value: Double, low: Double, high: Double): StatTrainingStatus = when {
        value < low - BOUNDARY_EPSILON -> StatTrainingStatus.LOW
        value > high + BOUNDARY_EPSILON -> StatTrainingStatus.HIGH
        else -> StatTrainingStatus.NORMAL
    }

    private fun unknown(
        id: String,
        name: String,
        window: StatWindowTotals,
        history: StatWindowTotals,
        reason: String
    ) = StatBaselineAssessment(
        partId = id,
        partName = name,
        status = StatTrainingStatus.UNKNOWN,
        window = window,
        adaptiveHistory = history,
        metricValue = null,
        rangeLow = null,
        rangeHigh = null,
        rangeMode = null,
        reason = reason
    )
}

data class StatPartDisplayConfig(
    val order: List<String> = emptyList(),
    val hidden: Set<String> = emptySet()
)

/** Ordering/visibility rules for the part-status list; unknown or removed part ids are ignored. */
object StatPartDisplayRules {
    fun orderedParts(
        config: StatPartDisplayConfig,
        parts: List<StatBaselinePart> = StatBaselineRules.parts
    ): List<StatBaselinePart> {
        val byId = parts.associateBy { it.id }
        val ordered = config.order.mapNotNull { byId[it] }.distinctBy { it.id }
        val seen = ordered.mapTo(mutableSetOf()) { it.id }
        return ordered + parts.filter { it.id !in seen }
    }

    fun visibleParts(
        config: StatPartDisplayConfig,
        parts: List<StatBaselinePart> = StatBaselineRules.parts
    ): List<StatBaselinePart> = orderedParts(config, parts).filter { it.id !in config.hidden }

    fun mergeVisibleOrder(
        newVisibleOrder: List<String>,
        currentOrderedIds: List<String>
    ): List<String> {
        val visible = newVisibleOrder.distinct()
        val visibleSet = visible.toSet()
        return visible + currentOrderedIds.filter { it !in visibleSet }
    }
}

object StatBaselineCalculator {
    fun calculate(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        categories: List<CategoryEntity>,
        subcategories: List<SubcategoryEntity>,
        actionCategories: List<ActionCategoryEntity>,
        actionSubcategories: List<ActionSubcategoryEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>,
        config: StatBaselineConfig?,
        referenceDate: LocalDate? = null
    ): List<StatBaselineAssessment> {
        val facts = TrainingSummaryCalculator.strengthFacts(entries, stages, actions, days, dayTemplates)
        val anchor = referenceDate ?: facts.maxOfOrNull { it.date }
        if (anchor == null) {
            return StatBaselineRules.parts.map {
                StatBaselineRules.evaluate(it.id, StatWindowTotals(0, 0), config)
            }
        }

        val attributed = PartTrendCalculator.attributeFacts(
            facts, actions, categories, subcategories, actionCategories, actionSubcategories
        )
        val records = attributed.flatMap { fact ->
            baselinePartsFor(fact.targets).map { partId -> fact.date to partId }
        }
        val windowStart = anchor.minusDays((StatBaselineRules.STATUS_WINDOW_DAYS - 1).toLong())
        val historyEnd = anchor.minusDays(StatBaselineRules.STATUS_WINDOW_DAYS.toLong())
        val historyStart = anchor.minusDays(
            (StatBaselineRules.STATUS_WINDOW_DAYS + StatBaselineRules.ADAPTIVE_HISTORY_DAYS - 1).toLong()
        )
        return StatBaselineRules.parts.map { part ->
            val forPart = records.filter { it.second == part.id }
            val recent = forPart.filter { it.first in windowStart..anchor }
            val history = forPart.filter { it.first in historyStart..historyEnd }
            StatBaselineRules.evaluate(
                partId = part.id,
                window = StatWindowTotals(recent.size, recent.map { it.first }.distinct().size),
                config = config,
                adaptiveHistory = StatWindowTotals(history.size, history.map { it.first }.distinct().size)
            )
        }
    }

    private fun baselinePartsFor(targets: Set<String>): Set<String> = buildSet {
        targets.forEach { target ->
            when (target) {
                "sub:chest:upper_chest", "sub:chest:mid_lower_chest" -> add("chest")
                "sub:back:teres_major", "sub:back:mid_lower_traps", "sub:back:lats" -> add("back")
                "sub:legs:quads", "sub:legs:hamstrings" -> add("legs")
                "sub:legs:glutes" -> add("glutes")
                "sub:shoulders:front_delt" -> add("front_delt")
                "sub:shoulders:side_delt" -> add("side_delt")
                "sub:shoulders:rear_delt" -> add("rear_delt")
                "sub:arms:biceps" -> add("biceps")
                "sub:arms:triceps" -> add("triceps")
                "sub:arms:triceps_long", "sub:arms:triceps_lateral" -> add("triceps")
                "part:abs" -> add("abs")
                else -> if (target.startsWith("sub:abs:")) add("abs")
            }
        }
    }
}
