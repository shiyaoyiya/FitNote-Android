package com.fitnote.app.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.floor

data class ActivityFactorOption(
    val value: Double,
    val name: String,
    val description: String
)

enum class BodyField {
    GENDER,
    BIRTH_YEAR_MONTH,
    HEIGHT,
    WEIGHT,
    ACTIVITY_FACTOR,
    DATE
}

data class BodyInputError(val field: BodyField, val message: String)

/**
 * Body formulas are kept separate from Compose and Room so the same rules are used by
 * live calculations, persisted edits and fixed parity samples.
 */
object BodyProfileRules {
    val standardActivityFactors = listOf(
        ActivityFactorOption(1.2, "久坐", "几乎不运动，办公室久坐，日常仅少量走动"),
        ActivityFactorOption(1.375, "轻度", "每周轻度运动 1-3 次，如散步、瑜伽、轻度健身"),
        ActivityFactorOption(1.55, "中度", "每周中等强度运动 3-5 次，如慢跑、力量训练、骑车"),
        ActivityFactorOption(1.725, "高强度", "每周高强度运动 6-7 次，如快跑、HIIT、球类竞技"),
        ActivityFactorOption(1.9, "极高", "重体力劳动，或专业运动员每日高强度训练")
    )

    fun standardOption(factor: Double): ActivityFactorOption? =
        standardActivityFactors.firstOrNull { abs(it.value - factor) < 0.000_001 }

    fun validateProfile(profile: BodyProfile, today: LocalDate = LocalDate.now()): List<BodyInputError> {
        val errors = mutableListOf<BodyInputError>()
        if (canonicalGender(profile.gender) == null) {
            errors += BodyInputError(BodyField.GENDER, "性别需为男或女")
        }
        val birth = parsedBirth(profile.birthYearMonth)
        if (birth == null || birth.year !in 1900..today.year) {
            errors += BodyInputError(BodyField.BIRTH_YEAR_MONTH, "出生年月格式应为 YYYY-MM，年份需在 1900 至当前年份之间")
        }
        if (!profile.heightCm.isFinite() || profile.heightCm !in 100.0..250.0) {
            errors += BodyInputError(BodyField.HEIGHT, "身高需在 100-250 cm 之间")
        }
        if (!profile.weightKg.isFinite() || profile.weightKg !in 20.0..300.0) {
            errors += BodyInputError(BodyField.WEIGHT, "体重需在 20-300 kg 之间")
        }
        if (!profile.activityFactor.isFinite() || profile.activityFactor !in 1.0..2.5) {
            errors += BodyInputError(BodyField.ACTIVITY_FACTOR, "活动系数需在 1.0-2.5 之间")
        }
        return errors
    }

    fun validateWeight(date: String, weightKg: Double, today: LocalDate = LocalDate.now()): List<BodyInputError> {
        val errors = mutableListOf<BodyInputError>()
        val parsed = runCatching { LocalDate.parse(date) }.getOrNull()
        if (parsed == null || parsed.isAfter(today)) {
            errors += BodyInputError(BodyField.DATE, "请选择今天或更早的有效日期")
        }
        if (!weightKg.isFinite() || weightKg !in 20.0..300.0) {
            errors += BodyInputError(BodyField.WEIGHT, "体重需在 20-300 kg 之间")
        }
        return errors
    }

    /** Original calendar age: only year and month matter; incomplete/future profiles expose age 0. */
    fun age(birthYearMonth: String, today: LocalDate = LocalDate.now()): Int {
        val birth = parsedBirth(birthYearMonth) ?: return 0
        var age = today.year - birth.year
        if (today.monthValue < birth.monthValue) age--
        return age.coerceAtLeast(0)
    }

    /**
     * Mifflin-St Jeor. The original client rounds BMR to one decimal before deriving TDEE.
     * Missing/invalid inputs are distinguishable from a real zero caloric estimate.
     */
    fun bmr(profile: BodyProfile, today: LocalDate = LocalDate.now()): Double? {
        val gender = canonicalGender(profile.gender) ?: return null
        val age = age(profile.birthYearMonth, today)
        if (age <= 0 || !profile.heightCm.isFinite() || !profile.weightKg.isFinite() ||
            profile.heightCm <= 0.0 || profile.weightKg <= 0.0
        ) return null
        val base = 10.0 * profile.weightKg + 6.25 * profile.heightCm - 5.0 * age
        val raw = if (gender == "male") base + 5.0 else base - 161.0
        return jsRound(raw * 10.0) / 10.0
    }

    fun tdee(profile: BodyProfile, today: LocalDate = LocalDate.now()): Double? {
        val bmr = bmr(profile, today) ?: return null
        if (!profile.activityFactor.isFinite() || profile.activityFactor !in 1.0..2.5) return null
        return jsRound(bmr * profile.activityFactor)
    }

    fun normalizeGender(gender: String): String? = canonicalGender(gender)

    private fun canonicalGender(gender: String): String? = when (gender.trim().lowercase()) {
        "male", "男" -> "male"
        "female", "女" -> "female"
        else -> null
    }

    private fun parsedBirth(value: String): YearMonth? {
        if (!Regex("\\d{4}-\\d{2}").matches(value)) return null
        return runCatching { YearMonth.parse(value) }.getOrNull()
    }
}

data class WeightPoint(val date: LocalDate, val weightKg: Double)

enum class WeightRange(val label: String, val months: Int?) {
    ALL("全部", null),
    ONE_MONTH("1月", 1),
    THREE_MONTHS("3月", 3),
    SIX_MONTHS("6月", 6),
    ONE_YEAR("1年", 12)
}

data class SevenDaySummary(
    val averageKg: Double,
    val sampleCount: Int,
    val insufficient: Boolean,
    val changeFromPreviousWeekKg: Double?,
    val previousWeekSampleCount: Int
)

object WeightTrendRules {
    /**
     * Keeps the last value for a calendar date and sorts chronologically, matching the
     * original chart's map-by-date preparation. Non-finite imported values cannot be plotted.
     */
    fun history(records: List<WeightPoint>): List<WeightPoint> {
        val byDate = linkedMapOf<LocalDate, Double>()
        records.forEach { point ->
            if (point.weightKg.isFinite()) byDate[point.date] = point.weightKg
        }
        return byDate.entries.sortedBy { it.key }.map { WeightPoint(it.key, it.value) }
    }

    fun visible(records: List<WeightPoint>, range: WeightRange, today: LocalDate): List<WeightPoint> {
        val normalized = history(records)
        val cutoff = range.months?.let { originalMonthCutoff(today, it) } ?: return normalized
        return normalized.filter { !it.date.isBefore(cutoff) }
    }

    /**
     * The original page builds `new Date(year, month - range, day)`. JavaScript
     * normalizes a day that does not exist in the target month into the next month
     * (for example Mar 31 minus one month -> Mar 3), unlike LocalDate.minusMonths.
     */
    private fun originalMonthCutoff(today: LocalDate, months: Int): LocalDate {
        val targetMonth = YearMonth.from(today).minusMonths(months.toLong())
        val daysInTarget = targetMonth.lengthOfMonth()
        return if (today.dayOfMonth <= daysInTarget) {
            targetMonth.atDay(today.dayOfMonth)
        } else {
            targetMonth.plusMonths(1).atDay(today.dayOfMonth - daysInTarget)
        }
    }

    /**
     * "Rolling" follows the original page: when today advances, the trailing calendar
     * windows advance with it. If the current 0..6 day window is empty, the original falls
     * back to all past records and marks the average insufficient.
     */
    fun sevenDaySummary(records: List<WeightPoint>, today: LocalDate): SevenDaySummary? {
        val normalized = history(records)
        fun window(startDaysAgo: Int, endDaysAgo: Int): List<WeightPoint> = normalized.filter {
            val daysAgo = ChronoUnit.DAYS.between(it.date, today)
            daysAgo in startDaysAgo.toLong()..endDaysAgo.toLong()
        }

        val current = window(0, 6).ifEmpty { window(0, 9999) }
        if (current.isEmpty()) return null
        val previous = window(7, 13)
        val currentAverage = current.sumOf { it.weightKg } / current.size
        val previousAverage = previous.takeIf { it.isNotEmpty() }?.let { samples ->
            samples.sumOf { it.weightKg } / samples.size
        }
        return SevenDaySummary(
            averageKg = jsRound(currentAverage * 100.0) / 100.0,
            sampleCount = current.size,
            insufficient = current.size < 7,
            changeFromPreviousWeekKg = previousAverage?.let {
                jsRound((currentAverage - it) * 100.0) / 100.0
            },
            previousWeekSampleCount = previous.size
        )
    }

    /**
     * The chart spaces points evenly. [normalizedX] is the clamped horizontal fraction of
     * the plot, and ties round toward the later point as JavaScript Math.round does.
     */
    fun nearestIndex(normalizedX: Double, count: Int): Int {
        if (count <= 1) return 0
        val fraction = normalizedX.coerceIn(0.0, 1.0)
        return floor(fraction * (count - 1) + 0.5).toInt().coerceIn(0, count - 1)
    }
}

private fun jsRound(value: Double): Double = floor(value + 0.5)
