package com.fitnote.app.domain

import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.SubcategoryEntity

data class ActionLibraryCategory(
    val id: String,
    val name: String,
    val count: Int
)

data class ActionLibrarySubgroup(
    val id: String,
    val name: String,
    val actions: List<ActionEntity>
)

data class ActionLibraryGroup(
    val categoryId: String,
    val categoryName: String,
    val totalCount: Int,
    val subgroups: List<ActionLibrarySubgroup>
)

data class ActionLibraryView(
    val categories: List<ActionLibraryCategory>,
    val groups: List<ActionLibraryGroup>
) {
    val totalCount: Int get() = categories.first { it.id == ActionLibrary.ALL_CATEGORY_ID }.count
}

/**
 * Projects the active action library into the original part -> subcategory browser.
 *
 * Category counts are always global for the current library. Search and the selected
 * part only affect the result groups; the UI resets the selected part to "all" while
 * the user edits the search text, matching the original input behavior.
 */
object ActionLibrary {
    const val ALL_CATEGORY_ID = "all"
    const val GENERAL_SUBCATEGORY_ID = "__general__"
    const val GENERAL_SUBCATEGORY_NAME = "通用"

    fun browse(
        actions: List<ActionEntity>,
        categories: List<CategoryEntity>,
        subcategories: List<SubcategoryEntity>,
        actionCategories: List<ActionCategoryEntity>,
        actionSubcategories: List<ActionSubcategoryEntity>,
        selectedCategoryId: String = ALL_CATEGORY_ID,
        query: String = ""
    ): ActionLibraryView {
        val orderedCategories = categories.sortedWith(compareBy<CategoryEntity> { it.position }.thenBy { it.id })
        val visible = actions.filter { !it.archived && it.deletedAt == null }
        val memberships = visible.associate { action ->
            action.id to categoryIdsFor(action, actionCategories)
        }
        val counts = orderedCategories.associate { category ->
            category.id to visible.count { category.id in memberships.getValue(it.id) }
        }
        val tabs = listOf(
            ActionLibraryCategory(ALL_CATEGORY_ID, "全部", visible.size)
        ) + orderedCategories.map { category ->
            ActionLibraryCategory(category.id, category.name, counts.getValue(category.id))
        }

        val activeCategory = selectedCategoryId.takeIf { id ->
            id == ALL_CATEGORY_ID || orderedCategories.any { it.id == id }
        } ?: ALL_CATEGORY_ID
        val needle = query.trim()
        val filtered = visible.filter { action ->
            (needle.isEmpty() || action.name.contains(needle, ignoreCase = true)) &&
                (activeCategory == ALL_CATEGORY_ID || activeCategory in memberships.getValue(action.id))
        }

        val groups = orderedCategories.asSequence()
            .filter { activeCategory == ALL_CATEGORY_ID || it.id == activeCategory }
            .mapNotNull { category ->
            val actionsInCategory = filtered.filter { category.id in memberships.getValue(it.id) }
            if (actionsInCategory.isEmpty()) return@mapNotNull null
            buildGroup(
                category, actionsInCategory, subcategories, actionSubcategories
            )
            }.toList()
        return ActionLibraryView(tabs, groups)
    }

    /**
     * Returns category ids in display order. A non-blank denormalized column is
     * authoritative because editing an action rewrites that column; relation rows
     * are the compatibility fallback for legacy or partially migrated actions.
     */
    fun categoryIdsFor(
        action: ActionEntity,
        actionCategories: List<ActionCategoryEntity>
    ): List<String> {
        val columnIds = splitValues(action.categories)
        return (columnIds.ifEmpty {
            actionCategories.asSequence()
                .filter { it.actionId == action.id }
                .map { it.categoryId }
                .filter { it.isNotBlank() }
                .toList()
        }).distinct()
    }

    /**
     * Returns selected ids for one category. New tokens are "categoryId:subId";
     * plain legacy ids/names are retained so existing actions keep their grouping.
     */
    fun subcategoryIdsFor(
        action: ActionEntity,
        categoryId: String,
        subcategories: List<SubcategoryEntity>,
        actionSubcategories: List<ActionSubcategoryEntity>
    ): List<String> {
        val rawTokens = splitValues(action.subcategories)
        if (rawTokens.isNotEmpty()) {
            val known = subcategories.filter { it.categoryId == categoryId }
            val result = mutableListOf<String>()
            rawTokens.forEach { token ->
                when {
                    ':' in token -> {
                        if (token.substringBefore(':') == categoryId) {
                            token.substringAfter(':').takeIf { it.isNotBlank() }?.let(result::add)
                        }
                    }
                    else -> known.firstOrNull { it.id == token || it.name == token }?.id?.let(result::add)
                }
            }
            return result.distinct()
        }
        return actionSubcategories.asSequence()
            .filter { it.actionId == action.id && it.categoryId == categoryId }
            .map { it.subcategoryId }
            .filter { it.isNotBlank() }
            .distinct()
            .toList()
    }

    private fun buildGroup(
        category: CategoryEntity,
        actions: List<ActionEntity>,
        subcategories: List<SubcategoryEntity>,
        actionSubcategories: List<ActionSubcategoryEntity>
    ): ActionLibraryGroup {
        val definitions = subcategories
            .filter { it.categoryId == category.id }
            .sortedWith(compareBy<SubcategoryEntity> { it.position }.thenBy { it.id })
        val assigned = linkedMapOf<String, MutableList<ActionEntity>>()
        actions.forEach { action ->
            val ids = subcategoryIdsFor(action, category.id, subcategories, actionSubcategories)
            if (ids.isEmpty()) {
                assigned.getOrPut(GENERAL_SUBCATEGORY_ID) { mutableListOf() }.add(action)
            } else {
                ids.forEach { id -> assigned.getOrPut(id) { mutableListOf() }.add(action) }
            }
        }
        val ordered = assigned.entries.sortedWith(
            compareBy<Map.Entry<String, MutableList<ActionEntity>>> { entry ->
                when (entry.key) {
                    GENERAL_SUBCATEGORY_ID -> Int.MAX_VALUE
                    else -> definitions.indexOfFirst { it.id == entry.key }
                }
            }.thenBy { it.key }
        )
        val subgroups = ordered.map { (id, groupedActions) ->
            val name = when (id) {
                GENERAL_SUBCATEGORY_ID -> GENERAL_SUBCATEGORY_NAME
                else -> definitions.firstOrNull { it.id == id }?.name ?: id
            }
            ActionLibrarySubgroup(id, name, groupedActions)
        }
        return ActionLibraryGroup(
            categoryId = category.id,
            categoryName = category.name,
            totalCount = subgroups.sumOf { it.actions.size },
            subgroups = subgroups
        )
    }

    private fun splitValues(raw: String): List<String> =
        raw.split('|').map { it.trim() }.filter { it.isNotBlank() }
}
