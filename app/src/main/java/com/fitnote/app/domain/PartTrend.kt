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
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class PartTrendWindow(val days: Int, val label: String) {
    SEVEN(7, "近 7 天"),
    FOURTEEN(14, "近 14 天"),
    THIRTY(30, "近 30 天")
}

data class PartTrendOption(
    val id: String,
    val name: String
)

data class PartTrendTarget(
    val id: String,
    val name: String,
    val options: List<PartTrendOption> = emptyList()
)

data class PartTrendBucket(
    val label: String,
    val start: LocalDate,
    val endInclusive: LocalDate,
    val trainingDays: Int,
    val effectiveSets: Int,
    val volumeKg: Double
) {
    fun value(dimension: SummaryDimension): Double = when (dimension) {
        SummaryDimension.TRAINING_DAYS -> trainingDays.toDouble()
        SummaryDimension.EFFECTIVE_SETS -> effectiveSets.toDouble()
        SummaryDimension.VOLUME -> volumeKg
    }
}

data class PartTrendTotals(
    val trainingDays: Int,
    val effectiveSets: Int,
    val volumeKg: Double,
    val averageWeeklySets: Int,
    val averageWeeklyVolumeKg: Double
)

data class PartTrendResult(
    val catalog: List<PartTrendTarget>,
    val selectedId: String,
    val start: LocalDate?,
    val endInclusive: LocalDate?,
    val buckets: List<PartTrendBucket>,
    val totals: PartTrendTotals
)

/**
 * Projects the same valid strength facts used by period summaries onto original or
 * custom parts. One action may belong to several categories, but within one category
 * only its first selected subcategory contributes, matching the original stats rule.
 */
object PartTrendCalculator {
    const val ORIGINAL_CHEST = "part:chest"
    const val ORIGINAL_BACK = "part:back"
    const val ORIGINAL_LEGS = "part:legs"

    fun part(categoryId: String): String = "part:$categoryId"

    fun sub(categoryId: String, subcategoryId: String): String = "sub:$categoryId:$subcategoryId"

    fun catalog(
        categories: List<CategoryEntity>,
        subcategories: List<SubcategoryEntity>
    ): List<PartTrendTarget> {
        val orderedCategories = categories.sortedWith(compareBy<CategoryEntity> { it.position }.thenBy { it.id })
        val categoryById = orderedCategories.associateBy { it.id }
        val subcategoriesByCategory = subcategories
            .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
            .groupBy { it.categoryId }

        val original = ORIGINAL_PART_SPECS.mapNotNull { spec ->
            val category = categoryById[spec.categoryId] ?: return@mapNotNull null
            when {
                spec.children != null -> {
                    val children = spec.children.mapNotNull { childId ->
                        val definition = subcategoriesByCategory[category.id].orEmpty()
                            .firstOrNull { it.id == childId }
                            ?: if (category.id == "abs" && childId == "abs") {
                                SubcategoryEntity("abs", "abs", "腹部", 0)
                            } else null
                        definition?.let { PartTrendOption(sub(category.id, childId), it.name) }
                    }
                    if (children.isEmpty()) return@mapNotNull null
                    PartTrendTarget(
                        id = part(category.id),
                        name = category.name,
                        options = listOf(
                            PartTrendOption(part(category.id), "${category.name}（全部）")
                        ) + children
                    )
                }
                else -> {
                    val childId = spec.singleChild ?: return@mapNotNull null
                    val definition = subcategoriesByCategory[category.id].orEmpty()
                        .firstOrNull { it.id == childId }
                        ?: if (category.id == "abs" && childId == "abs") {
                            SubcategoryEntity("abs", "abs", "腹部", 0)
                        } else null
                    definition?.let {
                        PartTrendTarget(
                            id = sub(category.id, childId),
                            name = it.name,
                            options = listOf(PartTrendOption(sub(category.id, childId), it.name))
                        )
                    }
                }
            }
        }
        val custom = orderedCategories
            .filter { it.id !in ORIGINAL_CATEGORY_IDS }
            .map { category ->
                val base = PartTrendOption(part(category.id), "${category.name}（全部）")
                val children = subcategoriesByCategory[category.id].orEmpty()
                    .map { PartTrendOption(sub(category.id, it.id), it.name) }
                PartTrendTarget(part(category.id), category.name, listOf(base) + children)
            }
        return original + custom
    }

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
        selectedTargetId: String?,
        period: SummaryPeriod,
        year: Int,
        month: Int,
        window: PartTrendWindow,
        referenceDate: LocalDate? = null
    ): PartTrendResult {
        val catalog = catalog(categories, subcategories)
        val validIds = catalog.asSequence().flatMap { target ->
            sequenceOf(target.id) + target.options.asSequence().map { it.id }
        }.toSet()
        val selectedId = selectedTargetId?.takeIf { it in validIds }
            ?: catalog.firstOrNull()?.let { it.options.firstOrNull()?.id ?: it.id }
            ?: selectedTargetId.orEmpty()

        val facts = TrainingSummaryCalculator.strengthFacts(entries, stages, actions, days, dayTemplates)
        val attributed = attributeFacts(
            facts, actions, categories, subcategories, actionCategories, actionSubcategories
        )

        val selectedTrendFacts = attributed.filter { selectedId in it.targets }
        val periodRange = periodRange(period, year, month)
        val periodFacts = selectedTrendFacts.filter { it.date in periodRange }
        val buckets = when (period) {
            SummaryPeriod.MONTH -> monthBuckets(periodFacts)
            SummaryPeriod.YEAR -> yearBuckets(periodFacts)
        }

        val end = referenceDate ?: facts.maxOfOrNull { it.date }
        val start = end?.minusDays((window.days - 1).toLong())
        val windowFacts = if (end == null) emptyList() else {
            attributed
                .filter { selectedId in it.windowTargets && it.date in start!!..end }
        }
        val totals = totals(windowFacts, window)
        return PartTrendResult(catalog, selectedId, start, end, buckets, totals)
    }

    internal fun attributeFacts(
        facts: List<TrainingSummaryCalculator.StrengthFact>,
        actions: List<ActionEntity>,
        categories: List<CategoryEntity>,
        subcategories: List<SubcategoryEntity>,
        actionCategories: List<ActionCategoryEntity>,
        actionSubcategories: List<ActionSubcategoryEntity>
    ): List<AttributedFact> {
        val orderedCategories = categories.sortedWith(compareBy<CategoryEntity> { it.position }.thenBy { it.id })
        val categoryIds = orderedCategories.mapTo(mutableSetOf()) { it.id }
        val definitions = subcategories
            .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
            .groupBy { it.categoryId }
        val definitionsById = definitions.mapValues { (_, items) -> items.associateBy { it.id } }
        val actionMap = actions.associateBy { it.id }
        return facts.mapNotNull { fact ->
            val action = actionMap[fact.actionId] ?: return@mapNotNull null
            val memberships = ActionLibrary.categoryIdsFor(action, actionCategories).filter { it in categoryIds }
            val targets = linkedSetOf<String>()
            val windowTargets = linkedSetOf<String>()
            memberships.forEachIndexed { membershipIndex, categoryId ->
                val available = definitions[categoryId].orEmpty()
                val chosen = firstSubcategory(
                    action, categoryId, available, definitionsById[categoryId].orEmpty(), actionSubcategories
                ) ?: if (categoryId == "abs" && available.isEmpty()) "abs" else null
                if (chosen != null) {
                    targets += part(categoryId)
                    targets += sub(categoryId, chosen)
                    if (membershipIndex == 0) {
                        if (belongsToOriginalMergedPart(categoryId, chosen)) {
                            windowTargets += part(categoryId)
                        }
                        windowTargets += sub(categoryId, chosen)
                    }
                } else if (categoryId !in ORIGINAL_CATEGORY_IDS) {
                    targets += part(categoryId)
                    if (membershipIndex == 0) windowTargets += part(categoryId)
                }
            }
            AttributedFact(fact.date, targets, windowTargets, fact.volumeKg)
        }.filter { it.targets.isNotEmpty() }
    }

    internal data class AttributedFact(
        val date: LocalDate,
        val targets: Set<String>,
        val windowTargets: Set<String>,
        val volumeKg: Double
    )

    private fun belongsToOriginalMergedPart(categoryId: String, chosenSubcategoryId: String): Boolean =
        when (categoryId) {
            "back" -> chosenSubcategoryId !in setOf("upper_traps", "erector_spinae")
            "legs" -> chosenSubcategoryId !in setOf("calves", "glutes")
            else -> true
        }

    private data class DateRange(val start: LocalDate, val endExclusive: LocalDate) {
        operator fun contains(date: LocalDate): Boolean = date >= start && date < endExclusive
    }

    private data class OriginalPartSpec(
        val categoryId: String,
        val children: List<String>? = null,
        val singleChild: String? = null
    )

    private fun periodRange(period: SummaryPeriod, year: Int, month: Int): DateRange =
        when (period) {
            SummaryPeriod.MONTH -> YearMonth.of(year, month).let {
                DateRange(it.atDay(1), it.plusMonths(1).atDay(1))
            }
            SummaryPeriod.YEAR -> {
                require(year in 1..9998) { "Unsupported summary year: $year" }
                DateRange(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1))
            }
        }

    private fun firstSubcategory(
        action: ActionEntity,
        categoryId: String,
        available: List<SubcategoryEntity>,
        byId: Map<String, SubcategoryEntity>,
        relations: List<ActionSubcategoryEntity>
    ): String? {
        if (available.isEmpty()) return null
        val raw = action.subcategories.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (raw.isNotEmpty()) {
            for (token in raw) {
                val value = when {
                    token.startsWith("$categoryId:") -> token.removePrefix("$categoryId:")
                    ':' in token -> continue
                    else -> token
                }
                available.firstOrNull { it.id == value || it.name == value }?.let { return it.id }
            }
            return available.first().id
        }
        val ids = relations.asSequence()
            .filter { it.actionId == action.id && it.categoryId == categoryId }
            .map { it.subcategoryId }
            .filter { it in byId }
            .distinct()
            .toSet()
        return available.firstOrNull { it.id in ids }?.id ?: available.first().id
    }

    private fun monthBuckets(facts: List<AttributedFact>): List<PartTrendBucket> =
        facts.groupBy { fact ->
            val monday = fact.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
            val sunday = monday.plusDays(6)
            monday to sunday
        }.toSortedMap(compareBy<Pair<LocalDate, LocalDate>> { it.first }.thenBy { it.second })
            .map { (range, items) ->
                val (start, end) = range
                val label = if (start.month == end.month) {
                    "${start.monthValue}/${start.dayOfMonth}-${end.dayOfMonth}"
                } else {
                    "${start.monthValue}/${start.dayOfMonth}-${end.monthValue}/${end.dayOfMonth}"
                }
                bucket(label, start, end, items)
            }

    private fun yearBuckets(facts: List<AttributedFact>): List<PartTrendBucket> =
        facts.groupBy { YearMonth.from(it.date) }.toSortedMap()
            .map { (month, items) ->
                bucket(
                    "${month.monthValue}月",
                    month.atDay(1),
                    month.atEndOfMonth(),
                    items
                )
            }

    private fun bucket(
        label: String,
        start: LocalDate,
        end: LocalDate,
        facts: List<AttributedFact>
    ) = PartTrendBucket(
        label = label,
        start = start,
        endInclusive = end,
        trainingDays = facts.map { it.date }.distinct().size,
        effectiveSets = facts.size,
        volumeKg = roundTwo(facts.sumOf { it.volumeKg })
    )

    private fun totals(facts: List<AttributedFact>, window: PartTrendWindow): PartTrendTotals {
        val volume = roundTwo(facts.sumOf { it.volumeKg })
        return PartTrendTotals(
            trainingDays = facts.map { it.date }.distinct().size,
            effectiveSets = facts.size,
            volumeKg = volume,
            averageWeeklySets = (facts.size * 7.0 / window.days).roundToInt(),
            averageWeeklyVolumeKg = roundTwo(volume * 7.0 / window.days)
        )
    }

    private val ORIGINAL_CATEGORY_IDS = setOf("chest", "back", "shoulders", "arms", "legs", "abs")
    private val ORIGINAL_PART_SPECS = listOf(
        OriginalPartSpec("chest", children = listOf("upper_chest", "mid_lower_chest")),
        OriginalPartSpec("back", singleChild = "upper_traps"),
        OriginalPartSpec("back", singleChild = "erector_spinae"),
        OriginalPartSpec("back", children = listOf("teres_major", "mid_lower_traps", "lats")),
        OriginalPartSpec("shoulders", singleChild = "front_delt"),
        OriginalPartSpec("shoulders", singleChild = "side_delt"),
        OriginalPartSpec("shoulders", singleChild = "rear_delt"),
        OriginalPartSpec("arms", singleChild = "biceps"),
        OriginalPartSpec("arms", singleChild = "triceps"),
        OriginalPartSpec("legs", children = listOf("quads", "hamstrings")),
        OriginalPartSpec("legs", singleChild = "calves"),
        OriginalPartSpec("legs", singleChild = "glutes"),
        OriginalPartSpec("abs", singleChild = "abs")
    )
}

private fun roundTwo(value: Double): Double = (value * 100.0).roundToLong() / 100.0
