package com.fitnote.app.domain

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import java.time.YearMonth

/**
 * Resolves the cell color for one calendar day with the original app's fallback chain:
 * 1) the day's own custom color, 2) the day template snapshot's stored color,
 * 3) the template library's color matched by template name, 4) aerobic default green,
 * 5) training default soft cyan. Returns "" when the day has no color hint at all.
 */
object CalendarDayColor {
    const val DEFAULT_STRENGTH = "#93d5dc"
    const val DEFAULT_AEROBIC = "#01847f"

    fun resolve(
        day: DayEntity?,
        snapshots: List<DayTemplateEntity>,
        templates: List<TemplateEntity>
    ): String {
        val dayColor = day?.color?.trim().orEmpty()
        if (dayColor.isNotEmpty()) return dayColor
        if (snapshots.isEmpty()) return ""
        val ordered = snapshots.sortedWith(compareBy<DayTemplateEntity> { it.position }.thenBy { it.id })
        val primary = ordered.firstOrNull { !it.isAerobic } ?: ordered.last()
        return resolveTemplate(primary, templates)
    }

    fun resolveTemplate(template: DayTemplateEntity?, templates: List<TemplateEntity>): String {
        if (template == null) return ""
        val own = template.color.trim()
        if (own.isNotEmpty()) return own
        val library = templates
            .asSequence()
            .filter { it.name == template.name && it.color.isNotBlank() }
            .sortedBy { it.deletedAt != null }
            .firstOrNull()
        if (library != null) return library.color.trim()
        return if (template.isAerobic) DEFAULT_AEROBIC else DEFAULT_STRENGTH
    }
}

enum class AnnualDayKind(val label: String) {
    EMPTY("没有记录"),
    STRENGTH("力量训练"),
    AEROBIC("有氧训练"),
    STRENGTH_AND_AEROBIC("力量和有氧训练"),
    REST("休息日");

    val countsAsTraining: Boolean
        get() = this == STRENGTH || this == AEROBIC || this == STRENGTH_AND_AEROBIC
}

data class AnnualDay(
    val date: LocalDate,
    val kind: AnnualDayKind,
    val templateName: String = "",
    val colorHex: String = "",
    /** Aerobic template color for a day that also contains strength training. */
    val secondaryColorHex: String = ""
) {
    val countsAsTraining: Boolean get() = kind.countsAsTraining
}

data class AnnualMonth(
    val month: Int,
    /** Sunday-first cells. Nulls align the first day and complete the final week. */
    val cells: List<AnnualDay?>
)

data class AnnualOverview(
    val year: Int,
    val months: List<AnnualMonth>,
    val totalTrainingDays: Int,
    val strengthDays: Int,
    val aerobicDays: Int,
    val daysWithBoth: Int,
    val restDays: Int,
    /** 出勤率 = 训练天数 / 该年截至今天已过去的天数（0..1）；未来年份无已过去天数时为 null。 */
    val attendanceRate: Float? = null,
    /** 月均训练天数 = 训练天数 / 该年截至今天已过去的月份数；未来年份为 null。 */
    val monthlyAverageTrainingDays: Float? = null
) {
    fun day(date: LocalDate): AnnualDay? {
        if (date.year != year) return null
        return months.getOrNull(date.monthValue - 1)?.cells?.firstOrNull { it?.date == date }
    }
}

/**
 * Builds the yearly calendar from saved facts rather than from its visual output.
 *
 * Strength days use the same valid-stage boundary as training summaries: placeholders,
 * malformed stages, rest days and aerobic templates cannot create strength facts.
 * Aerobic days come from saved aerobic day templates. A day with both remains one
 * training day in the yearly total and is also reported in each contributing count.
 */
object AnnualOverviewCalculator {
    fun calculate(
        year: Int,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>,
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        templates: List<TemplateEntity> = emptyList(),
        today: LocalDate = LocalDate.now()
    ): AnnualOverview {
        require(year in 1..9998) { "Unsupported overview year: $year" }

        val dayByDate = days.filter { it.date.startsWith("$year-") }.associateBy { it.date }
        val templatesByDate = dayTemplates
            .filter { it.date.startsWith("$year-") }
            .groupBy { it.date }
        // 只把这一年的记录交给力量汇总：strengthFacts 内部会对每条记录解析日期、按 entry 归组组数，
        // 传入全部历史数据时单年计算要 20~50ms（年度页前后各一年一起组合时更久）。
        val yearEntries = entries.filter { it.date.startsWith("$year-") }
        val yearEntryIds = yearEntries.mapTo(HashSet()) { it.id }
        val yearStages = stages.filter { it.entryId in yearEntryIds }
        val strengthDates = TrainingSummaryCalculator.strengthFacts(
            entries = yearEntries,
            stages = yearStages,
            actions = actions,
            days = dayByDate.values.toList(),
            dayTemplates = templatesByDate.values.flatten()
        )
            .asSequence()
            .map { it.date }
            .filter { it.year == year }
            .toSet()
        val aerobicDates = templatesByDate
            .filterValues { templates -> templates.any { it.isAerobic } }
            .keys
            .mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
            .filter { it.year == year && dayByDate[it.toString()]?.isRestDay != true }
            .toSet()
        val explicitRestDates = dayByDate.values
            .asSequence()
            .filter { it.isRestDay }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .toSet()
        // 休息日 = 用户自定义的休息日 + 今天（含）往前所有没有训练记录的空白日；未来日期仍保持空白。
        val blankPastRestDates = (1..12)
            .asSequence()
            .flatMap { month -> YearMonth.of(year, month).let { ym -> (1..ym.lengthOfMonth()).asSequence().map { ym.atDay(it) } } }
            .filter { date ->
                !date.isAfter(today) &&
                    date !in explicitRestDates &&
                    date !in strengthDates &&
                    date !in aerobicDates
            }
            .toSet()
        val restDates = explicitRestDates + blankPastRestDates

        val months = (1..12).map { month ->
            val yearMonth = YearMonth.of(year, month)
            val firstOffset = yearMonth.atDay(1).dayOfWeek.value % 7
            val totalCells = ((firstOffset + yearMonth.lengthOfMonth() + 6) / 7) * 7
            val cells = ArrayList<AnnualDay?>(totalCells)
            repeat(firstOffset) { cells += null }
            for (day in 1..yearMonth.lengthOfMonth()) {
                val date = yearMonth.atDay(day)
                val dateKey = date.toString()
                val dayFact = dayByDate[dateKey]
                val dateTemplates = templatesByDate[dateKey].orEmpty()
                val explicitRest = dayFact?.isRestDay == true
                val hasStrength = !explicitRest && date in strengthDates
                val hasAerobic = !explicitRest && date in aerobicDates
                val isRest = explicitRest || date in blankPastRestDates
                val kind = when {
                    isRest -> AnnualDayKind.REST
                    hasStrength && hasAerobic -> AnnualDayKind.STRENGTH_AND_AEROBIC
                    hasStrength -> AnnualDayKind.STRENGTH
                    hasAerobic -> AnnualDayKind.AEROBIC
                    else -> AnnualDayKind.EMPTY
                }
                val strengthTemplate = dateTemplates
                    .filterNot { it.isAerobic }
                    .maxWithOrNull(compareBy<DayTemplateEntity> { it.position }.thenBy { it.id })
                val aerobicTemplate = dateTemplates
                    .filter { it.isAerobic }
                    .maxWithOrNull(compareBy<DayTemplateEntity> { it.position }.thenBy { it.id })
                val template = when (kind) {
                    AnnualDayKind.STRENGTH -> strengthTemplate
                    AnnualDayKind.AEROBIC -> aerobicTemplate
                    AnnualDayKind.STRENGTH_AND_AEROBIC -> strengthTemplate ?: aerobicTemplate
                    else -> null
                }
                val templateName = when (kind) {
                    AnnualDayKind.STRENGTH_AND_AEROBIC -> listOfNotNull(
                        strengthTemplate?.name?.takeIf { it.isNotBlank() },
                        aerobicTemplate?.name?.takeIf { it.isNotBlank() }
                    ).distinct().joinToString(" + ")
                    else -> template?.name.orEmpty()
                }
                val color = when (kind) {
                    AnnualDayKind.REST -> dayFact?.color.orEmpty()
                    AnnualDayKind.EMPTY -> ""
                    AnnualDayKind.STRENGTH, AnnualDayKind.STRENGTH_AND_AEROBIC ->
                        CalendarDayColor.resolve(dayFact, dateTemplates, templates)
                            .ifBlank { CalendarDayColor.DEFAULT_STRENGTH }
                    AnnualDayKind.AEROBIC ->
                        CalendarDayColor.resolve(dayFact, dateTemplates, templates)
                            .ifBlank { CalendarDayColor.DEFAULT_AEROBIC }
                }
                val secondaryColor = if (kind == AnnualDayKind.STRENGTH_AND_AEROBIC) {
                    CalendarDayColor.resolveTemplate(aerobicTemplate, templates)
                } else {
                    ""
                }
                cells += AnnualDay(date, kind, templateName, color, secondaryColor)
            }
            while (cells.size < totalCells) cells += null
            AnnualMonth(month, cells)
        }

        val totalTrainingDays = (strengthDates + aerobicDates).size
        val elapsedDays = when {
            year < today.year -> LocalDate.of(year, 12, 31).dayOfYear
            year == today.year -> today.dayOfYear
            else -> 0
        }
        val elapsedMonths = when {
            year < today.year -> 12
            year == today.year -> today.monthValue
            else -> 0
        }
        return AnnualOverview(
            year = year,
            months = months,
            totalTrainingDays = totalTrainingDays,
            strengthDays = strengthDates.size,
            aerobicDays = aerobicDates.size,
            daysWithBoth = strengthDates.intersect(aerobicDates).size,
            restDays = restDates.size,
            attendanceRate = if (elapsedDays > 0) {
                (totalTrainingDays.toFloat() / elapsedDays).coerceIn(0f, 1f)
            } else {
                null
            },
            monthlyAverageTrainingDays = if (elapsedMonths > 0) {
                totalTrainingDays.toFloat() / elapsedMonths
            } else {
                null
            }
        )
    }
}
