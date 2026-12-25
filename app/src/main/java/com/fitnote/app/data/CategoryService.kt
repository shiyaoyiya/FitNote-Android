package com.fitnote.app.data

import androidx.room.withTransaction
import java.util.UUID

data class CategoryCommandResult(
    val ok: Boolean,
    val message: String,
    val needsMigration: Boolean = false,
    val affectedActions: Int = 0
)

fun linkedActionIds(
    categoryId: String,
    actions: List<ActionEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>
): Set<String> = buildSet {
    addAll(actionCategories.filter { it.categoryId == categoryId }.map { it.actionId })
    addAll(actionSubcategories.filter { it.categoryId == categoryId }.map { it.actionId })
    addAll(actions.filter { action ->
        action.categories.split('|').any { it.trim() == categoryId }
    }.map { it.id })
}

class CategoryService(private val db: AppDatabase) {
    private val dao = db.dao()

    suspend fun ensureDefaults() {
        db.withTransaction {
            if (dao.categories().isEmpty()) {
                dao.putCategories(DEFAULT_CATEGORIES)
                dao.putSubcategories(DEFAULT_SUBCATEGORIES)
            }
            migrateTricepsSubcategories()
            migrateLegAdductorSubcategory()
            backfillLegacyActionReferences()
        }
    }

    /**
     * 三头在动作库里合并回单个「三头」子部位：把旧版本拆分出来的
     * 「三头长头」「三头外侧头」关系与动作上的子部位标记都归并到「arms:triceps」。
     */
    private suspend fun migrateTricepsSubcategories() {
        val armsSubs = dao.subcategories().filter { it.categoryId == "arms" }
        val legacyIds = setOf("triceps_long", "triceps_lateral")
        val legacyDefs = armsSubs.filter { it.id in legacyIds }
        if (legacyDefs.isEmpty()) return
        val existing = armsSubs.firstOrNull { it.id == "triceps" }
        val position = existing?.position ?: legacyDefs.minOf { it.position }
        val affectedIds = dao.actionSubcategories()
            .filter { it.categoryId == "arms" && it.subcategoryId in legacyIds }
            .map { it.actionId }
            .toMutableSet()
        dao.actions().forEach { action ->
            val tokens = action.subcategories.split('|').map { it.trim() }.filter { it.isNotEmpty() }
            val rewritten = tokens.map { token ->
                when {
                    token.startsWith("arms:") && token.removePrefix("arms:") in legacyIds -> "arms:triceps"
                    token == "triceps_long" || token == "triceps_lateral" -> "triceps"
                    token == "三头长头" || token == "三头外侧头" -> "三头"
                    else -> token
                }
            }.distinct()
            if (rewritten == tokens) return@forEach
            affectedIds += action.id
            dao.putAction(action.copy(subcategories = rewritten.joinToString("|")))
        }
        legacyDefs.forEach { legacy ->
            dao.deleteActionSubcategoriesForSubcategory("arms", legacy.id)
            dao.deleteSubcategory("arms", legacy.id)
        }
        if (existing == null) {
            dao.putSubcategories(listOf(SubcategoryEntity("arms", "triceps", "三头", position)))
        }
        if (affectedIds.isNotEmpty()) {
            dao.putActionSubcategories(
                affectedIds.map { ActionSubcategoryEntity(it, "arms", "triceps") }
            )
        }
    }

    /** 旧版本动作库没有「腿部 → 内收肌」，这里给已有安装补上默认子部位。 */
    private suspend fun migrateLegAdductorSubcategory() {
        if (dao.categories().none { it.id == "legs" }) return
        val legsSubs = dao.subcategories().filter { it.categoryId == "legs" }
        if (legsSubs.any { it.id == "adductors" || it.name == "内收肌" }) return
        val position = (legsSubs.maxOfOrNull { it.position } ?: -1) + 1
        dao.putSubcategories(
            listOf(SubcategoryEntity("legs", "adductors", "内收肌", position))
        )
    }

    suspend fun addCategory(rawName: String): CategoryCommandResult {
        val name = rawName.trim()
        if (name.isBlank()) return failure("名称不能为空")
        return db.withTransaction {
            val categories = dao.categories()
            if (categories.any { it.name == name }) return@withTransaction failure("已存在同名部位")
            val item = CategoryEntity(
                id = "c:${UUID.randomUUID()}",
                name = name,
                isDefault = false,
                position = (categories.maxOfOrNull { it.position } ?: -1) + 1
            )
            dao.putCategories(listOf(item))
            CategoryCommandResult(true, "部位已新增")
        }
    }

    suspend fun renameCategory(id: String, rawName: String): CategoryCommandResult {
        val name = rawName.trim()
        if (name.isBlank()) return failure("名称不能为空")
        return db.withTransaction {
            val categories = dao.categories()
            val current = categories.firstOrNull { it.id == id } ?: return@withTransaction failure("部位不存在")
            if (categories.any { it.id != id && it.name == name }) return@withTransaction failure("已存在同名部位")
            dao.putCategories(listOf(current.copy(name = name)))
            dao.actions().filter { it.categories.split('|').firstOrNull() == id }.forEach { action ->
                dao.putAction(action.copy(categoryName = name))
            }
            CategoryCommandResult(true, "部位已重命名")
        }
    }

    suspend fun deleteCategory(id: String, migrateToId: String? = null): CategoryCommandResult =
        db.withTransaction {
            val categories = dao.categories()
            val current = categories.firstOrNull { it.id == id } ?: return@withTransaction failure("部位不存在")
            if (categories.size <= 1) return@withTransaction failure("至少保留一个部位")
            val affectedActions = affectedActions(id)
            if (affectedActions.isNotEmpty() && migrateToId == null) {
                return@withTransaction CategoryCommandResult(
                    ok = false,
                    message = "仍有 ${affectedActions.size} 个动作使用该部位，请选择目标部位迁移或取消删除",
                    needsMigration = true,
                    affectedActions = affectedActions.size
                )
            }
            if (migrateToId != null) {
                val target = categories.firstOrNull { it.id == migrateToId }
                    ?: return@withTransaction failure("目标部位不存在")
                if (target.id == id) return@withTransaction failure("不能迁移到正在删除的部位")
                migrateActions(current, target, affectedActions)
            }
            dao.deleteActionSubcategoriesForCategory(id)
            dao.deleteSubcategoriesForCategory(id)
            dao.deleteCategory(id)
            CategoryCommandResult(true, "部位已删除")
        }

    suspend fun addSubcategory(categoryId: String, rawName: String): CategoryCommandResult {
        val name = rawName.trim()
        if (name.isBlank()) return failure("名称不能为空")
        return db.withTransaction {
            if (dao.categories().none { it.id == categoryId }) return@withTransaction failure("部位不存在")
            val siblings = dao.subcategories().filter { it.categoryId == categoryId }
            if (siblings.any { it.name == name }) return@withTransaction failure("已存在同名子部位")
            dao.putSubcategories(listOf(SubcategoryEntity(
                categoryId = categoryId,
                id = "sub:${UUID.randomUUID()}",
                name = name,
                position = (siblings.maxOfOrNull { it.position } ?: -1) + 1
            )))
            CategoryCommandResult(true, "子部位已新增")
        }
    }

    suspend fun renameSubcategory(categoryId: String, id: String, rawName: String): CategoryCommandResult {
        val name = rawName.trim()
        if (name.isBlank()) return failure("名称不能为空")
        return db.withTransaction {
            val siblings = dao.subcategories().filter { it.categoryId == categoryId }
            val current = siblings.firstOrNull { it.id == id } ?: return@withTransaction failure("子部位不存在")
            if (siblings.any { it.id != id && it.name == name }) return@withTransaction failure("已存在同名子部位")
            dao.putSubcategories(listOf(current.copy(name = name)))
            CategoryCommandResult(true, "子部位已重命名")
        }
    }

    suspend fun deleteSubcategory(categoryId: String, id: String): CategoryCommandResult =
        db.withTransaction {
            val current = dao.subcategories().firstOrNull { it.categoryId == categoryId && it.id == id }
                ?: return@withTransaction failure("子部位不存在")
            val affected = dao.actionSubcategories()
                .filter { it.categoryId == categoryId && it.subcategoryId == id }
                .map { it.actionId }.toMutableSet()
            val token = "$categoryId:$id"
            affected += dao.actions().filter { token in it.subcategories.split('|') }.map { it.id }
            dao.deleteActionSubcategoriesForSubcategory(categoryId, id)
            dao.deleteSubcategory(categoryId, id)
            val remaining = dao.actionSubcategories()
            dao.actions().filter { it.id in affected }.forEach { action ->
                val refs = remaining.filter { it.actionId == action.id }
                val mapped = refs.map { "${it.categoryId}:${it.subcategoryId}" }.toSet()
                val other = action.subcategories.split('|').filter { token ->
                    token.isNotBlank() && token != "$categoryId:${id}" && token !in mapped &&
                        !(refs.isNotEmpty() && token.contains(':'))
                }
                dao.putAction(action.copy(subcategories = (mapped + other).joinToString("|")))
            }
            CategoryCommandResult(true, "子部位已删除")
        }

    private suspend fun migrateActions(
        source: CategoryEntity,
        target: CategoryEntity,
        affectedActions: List<String>
    ) {
        val actionsById = dao.actions().associateBy { it.id }
        val categoryNames = dao.categories().associate { it.id to it.name }
        affectedActions.forEach { actionId ->
            val action = actionsById[actionId] ?: return@forEach
            val replaced = action.categories.split('|').filter { it.isNotBlank() }
                .map { if (it == source.id) target.id else it }
                .distinct()
            dao.deleteActionCategory(actionId, source.id)
            dao.putActionCategories(listOf(ActionCategoryEntity(actionId, target.id)))
            val subcategoryRefs = dao.actionSubcategories()
                .filter { it.actionId == actionId && it.categoryId != source.id }
                .map { "${it.categoryId}:${it.subcategoryId}" }
            val mapped = subcategoryRefs.toSet()
            val legacy = action.subcategories.split('|').filter { token ->
                token.isNotBlank() && token !in mapped && !token.startsWith("${source.id}:") &&
                    !(subcategoryRefs.isNotEmpty() && token.contains(':'))
            }
            dao.putAction(
                action.copy(
                    categories = replaced.joinToString("|"),
                    subcategories = (mapped + legacy).joinToString("|"),
                    categoryName = replaced.firstOrNull()?.let { categoryNames[it].orEmpty() }.orEmpty()
                )
            )
        }
    }

    private suspend fun backfillLegacyActionReferences() {
        val categoryIds = dao.categories().mapTo(mutableSetOf()) { it.id }
        val subcategoryKeys = dao.subcategories().mapTo(mutableSetOf()) { it.categoryId to it.id }
        val actionCategoryRefs = dao.actionCategories().mapTo(mutableSetOf()) { it.actionId to it.categoryId }
        val actionSubcategoryRefs = dao.actionSubcategories()
            .mapTo(mutableSetOf()) { Triple(it.actionId, it.categoryId, it.subcategoryId) }
        dao.actions().forEach { action ->
            action.categories.split('|').map { it.trim() }.filter { it in categoryIds }.forEach { categoryId ->
                if (actionCategoryRefs.add(action.id to categoryId)) {
                    dao.putActionCategories(listOf(ActionCategoryEntity(action.id, categoryId)))
                }
            }
            action.subcategories.split('|').map { it.trim() }.filter { it.contains(':') }.forEach { token ->
                val categoryId = token.substringBefore(':')
                val subcategoryId = token.substringAfter(':')
                val key = categoryId to subcategoryId
                if (categoryId in categoryIds && key in subcategoryKeys &&
                    actionSubcategoryRefs.add(Triple(action.id, categoryId, subcategoryId))
                ) {
                    dao.putActionSubcategories(listOf(ActionSubcategoryEntity(action.id, categoryId, subcategoryId)))
                }
            }
        }
    }

    private suspend fun affectedActions(categoryId: String): List<String> =
        linkedActionIds(categoryId, dao.actions(), dao.actionCategories(), dao.actionSubcategories()).toList()

    private fun failure(message: String) = CategoryCommandResult(false, message)

    companion object {
        val DEFAULT_CATEGORIES = listOf(
            CategoryEntity("chest", "胸部", true, 0),
            CategoryEntity("back", "背部", true, 1),
            CategoryEntity("shoulders", "肩部", true, 2),
            CategoryEntity("arms", "手臂", true, 3),
            CategoryEntity("legs", "腿部", true, 4),
            CategoryEntity("abs", "腹部", true, 5)
        )
        val DEFAULT_SUBCATEGORIES = listOf(
            SubcategoryEntity("chest", "upper_chest", "上胸", 0),
            SubcategoryEntity("chest", "mid_lower_chest", "中下胸", 1),
            SubcategoryEntity("back", "teres_major", "大圆", 0),
            SubcategoryEntity("back", "upper_traps", "上斜方", 1),
            SubcategoryEntity("back", "mid_lower_traps", "中下斜方", 2),
            SubcategoryEntity("back", "lats", "背阔", 3),
            SubcategoryEntity("back", "erector_spinae", "竖脊肌", 4),
            SubcategoryEntity("shoulders", "front_delt", "前束", 0),
            SubcategoryEntity("shoulders", "side_delt", "中束", 1),
            SubcategoryEntity("shoulders", "rear_delt", "后束", 2),
            SubcategoryEntity("arms", "biceps", "二头", 0),
            SubcategoryEntity("arms", "triceps", "三头", 1),
            SubcategoryEntity("legs", "quads", "股四头", 0),
            SubcategoryEntity("legs", "hamstrings", "腘绳", 1),
            SubcategoryEntity("legs", "calves", "小腿", 2),
            SubcategoryEntity("legs", "glutes", "臀部", 3),
            SubcategoryEntity("legs", "adductors", "内收肌", 4)
        )
    }
}
