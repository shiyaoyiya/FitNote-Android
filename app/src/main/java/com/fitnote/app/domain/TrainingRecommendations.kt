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
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToLong

enum class TrainingVolumeDirection {
    NO_DATA,
    NEW,
    INCREASED,
    DECREASED,
    UNCHANGED
}

data class TrainingVolumeEvidence(
    val currentSevenDaysKg: Double,
    val previousSevenDaysKg: Double,
    val changePercent: Double?,
    val direction: TrainingVolumeDirection
)

data class TrainingPartCount(
    val partId: String,
    val partName: String,
    val occurrences: Int
)

data class TrainingPatternPart(
    val partId: String,
    val partName: String
)

data class ActionVolumeBalance(
    val actionId: String,
    val actionName: String,
    val signedVolumeKg: Double,
    val absoluteVolumeKg: Double,
    val sharePercent: Double
)

data class TrainingRecommendation(
    val conclusion: String,
    val reason: String,
    val recommendedTemplateId: String?,
    val trainedParts: List<TrainingPartCount>,
    val missedParts: List<TrainingPatternPart>,
    val categoryCounts: Map<String, Int>,
    val volume: TrainingVolumeEvidence,
    val actionBalance: List<ActionVolumeBalance>,
    val partStatuses: List<StatBaselineAssessment>
)

/**
 * Combines the original 28-day complementary-template pattern with the current unified
 * strength facts, weekly volume evidence, action-volume distribution and baseline status.
 *
 * The source analyzer counted planned actions by name. This native contract counts each
 * saved dated template/action occurrence instead, so editing or deleting a completed set
 * changes the advice and a removed template can never be offered as executable.
 */
object TrainingRecommendationCalculator {
    const val LOOKBACK_DAYS = 28

    private data class OriginalCategory(val id: String, val name: String)

    private val originalCategories = listOf(
        OriginalCategory("chest", "胸部"),
        OriginalCategory("back", "背部"),
        OriginalCategory("shoulders", "肩部"),
        OriginalCategory("arms", "手臂"),
        OriginalCategory("legs", "腿部"),
        OriginalCategory("abs", "腹部")
    )
    private val categoryNames = originalCategories.associate { it.id to it.name }

    fun calculate(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        templates: List<TemplateEntity>,
        templateActions: List<TemplateActionEntity>,
        categories: List<CategoryEntity>,
        subcategories: List<SubcategoryEntity>,
        actionCategories: List<ActionCategoryEntity>,
        actionSubcategories: List<ActionSubcategoryEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>,
        baselineConfig: StatBaselineConfig?,
        referenceDate: LocalDate = LocalDate.now()
    ): TrainingRecommendation {
        val facts = TrainingSummaryCalculator.strengthFacts(entries, stages, actions, days, dayTemplates)
        val entryById = entries.associateBy { it.id }
        val actionById = actions.associateBy { it.id }
        val start = referenceDate.minusDays(LOOKBACK_DAYS.toLong())
        val recentOccurrences = facts.asSequence()
            .filter { it.date in start..referenceDate }
            .map { fact ->
                val templateId = entryById[fact.entryId]?.templateId.orEmpty()
                Occurrence(fact.date, templateId, fact.actionId)
            }
            .distinct()
            .toList()

        val counts = linkedMapOf<String, Int>()
        originalCategories.forEach { counts[it.id] = 0 }
        recentOccurrences.forEach { occurrence ->
            val category = categoryFor(
                actionById[occurrence.actionId],
                actionCategories
            )
            counts[category] = counts.getValue(category) + 1
        }
        val sortedCounts = counts.entries.sortedByDescending { it.value }
        val trainedParts = sortedCounts.mapNotNull { (id, count) ->
            count.takeIf { it > 0 }?.let {
                TrainingPartCount(id, categoryNames.getValue(id), it)
            }
        }
        val missedParts = sortedCounts.mapNotNull { (id, count) ->
            originalCategories.single { it.id == id }.takeIf { count == 0 }?.let {
                TrainingPatternPart(it.id, it.name)
            }
        }

        val recommended = recommendTemplate(
            templates,
            templateActions,
            actions.filter { it.deletedAt == null && !it.archived }.associateBy { it.id },
            actionCategories,
            counts,
            missedParts.mapTo(mutableSetOf()) { it.partId }
        )
        val reason = when {
            missedParts.isNotEmpty() ->
                "最近${LOOKBACK_DAYS}天未训练：${missedParts.joinToString("、") { it.partName }}"
            trainedParts.isNotEmpty() -> {
                val least = sortedCounts.last()
                "${categoryNames.getValue(least.key)}训练次数最少（${least.value}次），建议加强"
            }
            else -> "暂无训练记录，建议开始第一次训练"
        }

        return TrainingRecommendation(
            conclusion = recommended?.template?.name ?: "暂无推荐",
            reason = reason,
            recommendedTemplateId = recommended?.template?.id,
            trainedParts = trainedParts,
            missedParts = missedParts,
            categoryCounts = counts,
            volume = volumeEvidence(facts, referenceDate),
            actionBalance = actionBalance(facts, actionById, start, referenceDate),
            partStatuses = StatBaselineCalculator.calculate(
                entries, stages, actions, categories, subcategories,
                actionCategories, actionSubcategories, days, dayTemplates, baselineConfig
            )
        )
    }

    private data class Occurrence(
        val date: LocalDate,
        val templateId: String,
        val actionId: String
    )

    private data class RankedTemplate(
        val template: TemplateEntity,
        val score: Double
    )

    private fun recommendTemplate(
        templates: List<TemplateEntity>,
        links: List<TemplateActionEntity>,
        activeActions: Map<String, ActionEntity>,
        actionCategories: List<ActionCategoryEntity>,
        counts: Map<String, Int>,
        missed: Set<String>
    ): RankedTemplate? {
        val linksByTemplate = links.groupBy { it.templateId }
        val ordered = templates
            .filter { it.deletedAt == null }
            .sortedWith(compareBy<TemplateEntity> { it.position }.thenBy { it.id })
        var best: RankedTemplate? = null
        ordered.forEach { template ->
            val executableActions = linksByTemplate[template.id].orEmpty()
                .asSequence()
                .filter { it.targetSets > 0 }
                .mapNotNull { activeActions[it.actionId] }
                .toList()
            if (executableActions.isEmpty()) return@forEach
            var score = 0.0
            executableActions.forEach { action ->
                val category = categoryFor(action, actionCategories)
                score += if (category in missed) {
                    3.0
                } else {
                    max(0.0, 1.0 - counts.getValue(category) * 0.1)
                }
            }
            val previousBest = best
            if (previousBest == null || score > previousBest.score) {
                best = RankedTemplate(template, score)
            }
        }
        return best
    }

    private fun volumeEvidence(
        facts: List<TrainingSummaryCalculator.StrengthFact>,
        referenceDate: LocalDate
    ): TrainingVolumeEvidence {
        val currentStart = referenceDate.minusDays(6)
        val previousStart = referenceDate.minusDays(13)
        val previousEnd = referenceDate.minusDays(7)
        val current = roundTwo(
            facts.filter { it.date in currentStart..referenceDate }.sumOf { it.volumeKg }
        )
        val previous = roundTwo(
            facts.filter { it.date in previousStart..previousEnd }.sumOf { it.volumeKg }
        )
        val difference = current - previous
        val change = if (abs(previous) < 0.000_001) null else roundOne(difference / abs(previous) * 100.0)
        val direction = when {
            abs(previous) < 0.000_001 && abs(current) < 0.000_001 -> TrainingVolumeDirection.NO_DATA
            abs(previous) < 0.000_001 -> TrainingVolumeDirection.NEW
            abs(difference) < 0.000_001 -> TrainingVolumeDirection.UNCHANGED
            difference > 0 -> TrainingVolumeDirection.INCREASED
            else -> TrainingVolumeDirection.DECREASED
        }
        return TrainingVolumeEvidence(current, previous, change, direction)
    }

    private fun actionBalance(
        facts: List<TrainingSummaryCalculator.StrengthFact>,
        actions: Map<String, ActionEntity>,
        start: LocalDate,
        end: LocalDate
    ): List<ActionVolumeBalance> {
        val signedByAction = facts.asSequence()
            .filter { it.date in start..end }
            .groupBy { it.actionId }
            .mapValues { (_, values) -> roundTwo(values.sumOf { it.volumeKg }) }
            .filterValues { abs(it) >= 0.000_001 }
        val totalMagnitude = signedByAction.values.sumOf { abs(it) }
        if (totalMagnitude < 0.000_001) return emptyList()
        return signedByAction.map { (actionId, signed) ->
            val magnitude = roundTwo(abs(signed))
            ActionVolumeBalance(
                actionId = actionId,
                actionName = actions[actionId]?.name ?: actionId,
                signedVolumeKg = signed,
                absoluteVolumeKg = magnitude,
                sharePercent = roundTwo(magnitude / totalMagnitude * 100.0)
            )
        }.sortedWith(
            compareByDescending<ActionVolumeBalance> { it.absoluteVolumeKg }
                .thenBy { it.actionId }
        )
    }

    private fun categoryFor(
        action: ActionEntity?,
        actionCategories: List<ActionCategoryEntity>
    ): String {
        if (action == null) return "abs"
        val memberships = ActionLibrary.categoryIdsFor(action, actionCategories)
        return originalCategories.firstOrNull { it.id in memberships }?.id
            ?: detectLegacyCategory(action.name)
    }

    private fun detectLegacyCategory(name: String): String {
        categoryKeywords.forEach { (category, keywords) ->
            if (keywords.any { keyword -> keyword.isNotEmpty() && name.contains(keyword) }) return category
        }
        return "abs"
    }

    private val categoryKeywords: List<Pair<String, List<String>>> = listOf(
        "chest" to listOf(
            "哑铃卧推", "杠铃卧推", "上斜卧推", "下斜卧推", "史密斯卧推", "卧推", "哑铃飞鸟",
            "龙门架飞鸟", "蝴蝶机夹胸", "夹胸", "飞鸟", "上斜", "下斜", "胸"
        ),
        "back" to listOf(
            "引体向上", "引体", "高位下拉", "坐姿划船", "杠铃划船", "哑铃划船", "单臂划船", "划船",
            "硬拉", "罗马尼亚硬拉", "山羊挺身", "挺身", "下拉", "大剪刀", "Keslo", "梅多斯", "直臂下压",
            "T杠", "背"
        ),
        "shoulders" to listOf(
            "哑铃推举", "杠铃推举", "阿诺德推举", "推举", "侧平举", "前平举", "面拉", "直立划船", "耸肩",
            "实力推", "Y举", "肩"
        ),
        "arms" to listOf(
            "杠铃弯举", "哑铃弯举", "锤式弯举", "牧师凳弯举", "弯举", "臂屈伸", "绳索下压", "三头下压",
            "锤式", "绳索", "肱二", "肱三", "手臂", "二头", "三头", "窄距卧推", "JM推举"
        ),
        "legs" to listOf(
            "杠铃深蹲", "哑铃深蹲", "高脚杯深蹲", "深蹲", "腿举", "腿弯举", "腿屈伸", "直腿硬拉", "弓箭步",
            "臀推", "臀桥", "保加利亚", "倒蹬", "提踵", "髋外展", "髋内收", "后踢腿", "腿"
        ),
        "abs" to listOf(
            "卷腹", "平板支撑", "平板", "举腿", "悬垂举腿", "俄罗斯转体", "俄罗斯", "核心", "腹", "仰卧",
            "两头起", "龙门架卷腹"
        )
    ).map { (category, words) -> category to words.sortedByDescending { it.length } }
}

private fun roundTwo(value: Double): Double = (value * 100.0).roundToLong() / 100.0
private fun roundOne(value: Double): Double = (value * 10.0).roundToLong() / 10.0
