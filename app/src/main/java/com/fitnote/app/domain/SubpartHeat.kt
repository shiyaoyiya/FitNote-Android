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

enum class SubpartHeatLevel(val label: String) {
    NONE("未练"),
    LIGHT("偏少"),
    MODERATE("适中"),
    HIGH("充足")
}

data class SubpartHeatResult(
    val start: LocalDate?,
    val end: LocalDate?,
    val setsBySubpart: Map<String, Int>
) {
    fun setsFor(subpartId: String): Int = setsBySubpart[subpartId] ?: 0

    fun levelFor(subpartId: String): SubpartHeatLevel =
        SubpartHeatRules.levelFor(setsFor(subpartId))
}

object SubpartHeatRules {
    const val WINDOW_DAYS = 14
    const val LIGHT_MAX_SETS = 6
    const val MODERATE_MAX_SETS = 15

    /**
     * 人体热力图实际能映射到的内置子部位（与 CategoryService.DEFAULT_SUBCATEGORIES 对应）。
     * 分类顺序与分类内顺序即无子部位标注时的兜底顺序；自定义部位/子部位不上图。
     */
    val BUILTIN_SUBPART_IDS: Map<String, List<String>> = linkedMapOf(
        "chest" to listOf("upper_chest", "mid_lower_chest"),
        "back" to listOf("teres_major", "upper_traps", "mid_lower_traps", "lats", "erector_spinae"),
        "shoulders" to listOf("front_delt", "side_delt", "rear_delt"),
        "arms" to listOf("biceps", "triceps"),
        "legs" to listOf("quads", "hamstrings", "calves", "glutes", "adductors"),
        "abs" to listOf("abs")
    )

    fun key(categoryId: String, subcategoryId: String): String = "$categoryId:$subcategoryId"

    fun levelFor(sets: Int): SubpartHeatLevel = when {
        sets <= 0 -> SubpartHeatLevel.NONE
        sets <= LIGHT_MAX_SETS -> SubpartHeatLevel.LIGHT
        sets <= MODERATE_MAX_SETS -> SubpartHeatLevel.MODERATE
        else -> SubpartHeatLevel.HIGH
    }
}

/**
 * 部位概览热力图的数据口径：近 14 个自然日（以最近一次有效训练日为锚点）内，
 * 每个内置子部位分别统计归入它的有效组数。与下方「部位压力状态」的基线判定相互独立。
 *
 * 一个动作属于多个分类时每个分类分别计组；同一分类里勾选多个子部位时每个勾选的子部位
 * 各计整组（不同于 [PartTrendCalculator] 只取第一个子部位的原版口径）。
 */
object SubpartHeatCalculator {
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
        referenceDate: LocalDate? = null
    ): SubpartHeatResult {
        val facts = TrainingSummaryCalculator.strengthFacts(entries, stages, actions, days, dayTemplates)
        val end = referenceDate ?: facts.maxOfOrNull { it.date }
            ?: return SubpartHeatResult(null, null, emptyMap())
        val start = end.minusDays((SubpartHeatRules.WINDOW_DAYS - 1).toLong())
        val windowFacts = facts.filter { it.date in start..end }

        val knownCategoryIds = categories.mapTo(mutableSetOf()) { it.id }
        val orderedDefinitions = subcategories
            .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
            .groupBy { it.categoryId }
        val availableByCategory = SubpartHeatRules.BUILTIN_SUBPART_IDS.mapNotNull { (categoryId, builtinIds) ->
            if (categoryId !in knownCategoryIds) return@mapNotNull null
            val definitions = orderedDefinitions[categoryId].orEmpty().filter { it.id in builtinIds }
            val resolved = if (definitions.isEmpty() && categoryId == "abs") {
                listOf(SubcategoryEntity("abs", "abs", "腹部", 0))
            } else {
                definitions
            }
            if (resolved.isEmpty()) null else categoryId to resolved
        }.toMap()
        if (availableByCategory.isEmpty()) {
            return SubpartHeatResult(start, end, emptyMap())
        }

        val actionById = actions.associateBy { it.id }
        val counts = linkedMapOf<String, Int>()
        windowFacts.forEach { fact ->
            val action = actionById[fact.actionId] ?: return@forEach
            ActionLibrary.categoryIdsFor(action, actionCategories)
                .filter { it in availableByCategory }
                .forEach { categoryId ->
                    val available = availableByCategory.getValue(categoryId)
                    selectedSubcategories(action, categoryId, available, actionSubcategories)
                        .forEach { subcategoryId ->
                            val key = SubpartHeatRules.key(categoryId, subcategoryId)
                            counts[key] = (counts[key] ?: 0) + 1
                        }
                }
        }
        return SubpartHeatResult(start, end, counts)
    }

    private fun selectedSubcategories(
        action: ActionEntity,
        categoryId: String,
        available: List<SubcategoryEntity>,
        relations: List<ActionSubcategoryEntity>
    ): List<String> {
        val tokens = action.subcategories.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (tokens.isNotEmpty()) {
            val matched = linkedSetOf<String>()
            tokens.forEach { token ->
                val value = when {
                    token.startsWith("$categoryId:") -> token.removePrefix("$categoryId:")
                    ':' in token -> return@forEach
                    else -> token
                }
                available.firstOrNull { it.id == value || it.name == value }?.let { matched += it.id }
            }
            if (matched.isNotEmpty()) return matched.toList()
            return listOf(available.first().id)
        }
        val relationIds = relations.asSequence()
            .filter { it.actionId == action.id && it.categoryId == categoryId }
            .map { it.subcategoryId }
            .toSet()
        val fromRelations = available.filter { it.id in relationIds }.map { it.id }
        return fromRelations.ifEmpty { listOf(available.first().id) }
    }
}