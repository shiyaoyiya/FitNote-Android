package com.fitnote.app

import androidx.room.withTransaction
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryCommandResult
import com.fitnote.app.data.CategoryService
import com.fitnote.app.data.TemplateLinkDraft
import com.fitnote.app.data.TemplateRepository
import com.fitnote.app.domain.ActionRecordMode
import com.fitnote.app.domain.BodyweightMode
import java.util.UUID

/** Category, action and reusable-template commands. */
class TrainingCatalogUseCases(
    private val db: AppDatabase,
    private val notify: (String) -> Unit
) {
    private val dao = db.dao()
    private val categories = CategoryService(db)
    private val templates = TemplateRepository(db)

    suspend fun ensureDefaultCategories() = categories.ensureDefaults()

    suspend fun addCategory(name: String): CategoryCommandResult =
        categories.addCategory(name).also { notify(it.message) }

    suspend fun renameCategory(id: String, name: String): CategoryCommandResult =
        categories.renameCategory(id, name).also { notify(it.message) }

    suspend fun deleteCategory(id: String, migrateToId: String?): CategoryCommandResult =
        categories.deleteCategory(id, migrateToId).also { notify(it.message) }

    suspend fun addSubcategory(categoryId: String, name: String): CategoryCommandResult =
        categories.addSubcategory(categoryId, name).also { notify(it.message) }

    suspend fun renameSubcategory(categoryId: String, id: String, name: String): CategoryCommandResult =
        categories.renameSubcategory(categoryId, id, name).also { notify(it.message) }

    suspend fun deleteSubcategory(categoryId: String, id: String): CategoryCommandResult =
        categories.deleteSubcategory(categoryId, id).also { notify(it.message) }

    suspend fun saveAction(
        id: String?,
        name: String,
        categoriesValue: String,
        subcategories: String,
        recordMode: ActionRecordMode,
        mode: BodyweightMode,
        createdAt: Long
    ) {
        if (name.isBlank()) {
            notify("动作名称不能为空")
            return
        }
        val existing = dao.actions().firstOrNull { it.id == id }
        val actionId = id ?: "u:${UUID.randomUUID()}"
        val categoryIds = categoriesValue.split('|').map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (categoryIds.isEmpty()) {
            notify("请至少选择一个身体部位")
            return
        }
        val subcategoryRefs = subcategories.split('|').map { it.trim() }.filter { it.contains(':') }.mapNotNull { token ->
            val categoryId = token.substringBefore(':')
            val subcategoryId = token.substringAfter(':')
            if (categoryId in categoryIds && subcategoryId.isNotBlank()) categoryId to subcategoryId else null
        }.distinct()
        db.withTransaction {
            dao.putAction(
                ActionEntity(
                    id = actionId,
                    name = name.trim(),
                    categories = categoryIds.joinToString("|"),
                    subcategories = subcategoryRefs.joinToString("|") { "${it.first}:${it.second}" },
                    categoryName = categoriesValue.substringBefore('|').substringBefore(',').trim(),
                    createdAt = existing?.createdAt ?: createdAt,
                    isUnilateral = recordMode.doublesWholeEntryVolume,
                    recordMode = recordMode.key,
                    bodyweightMode = mode.name,
                    deletedAt = existing?.deletedAt,
                    archived = false
                )
            )
            dao.deleteActionCategoriesForAction(actionId)
            dao.deleteActionSubcategoriesForAction(actionId)
            dao.putActionCategories(categoryIds.map { ActionCategoryEntity(actionId, it) })
            dao.putActionSubcategories(subcategoryRefs.map { (categoryId, subcategoryId) ->
                ActionSubcategoryEntity(actionId, categoryId, subcategoryId)
            })
        }
        notify("动作已保存")
    }

    suspend fun deleteAction(id: String) {
        val action = dao.actions().firstOrNull { it.id == id } ?: return
        dao.putAction(action.copy(deletedAt = System.currentTimeMillis()))
        notify("已从当前动作库移除，历史记录保留")
    }

    suspend fun saveTemplate(
        id: String?,
        name: String,
        color: String,
        links: List<Pair<String, Int>>,
        quiet: Boolean = false
    ): String? {
        return try {
            val savedId = templates.save(id, name, color, links.map { (actionId, sets) -> TemplateLinkDraft(actionId, sets) })
            if (!quiet) notify("模板已保存")
            savedId
        } catch (error: IllegalArgumentException) {
            notify(error.message ?: "模板保存失败")
            null
        } catch (error: IllegalStateException) {
            notify(error.message ?: "模板保存失败")
            null
        }
    }

    suspend fun reorderTemplates(orderedIds: List<String>) {
        try {
            templates.reorder(orderedIds)
        } catch (error: RuntimeException) {
            notify(error.message ?: "模板排序失败")
        }
    }

    suspend fun deleteTemplate(id: String) {
        try {
            if (templates.softDelete(id)) notify("模板已删除，历史训练日不受影响")
        } catch (error: IllegalArgumentException) {
            notify(error.message ?: "模板不存在")
        }
    }

    suspend fun restoreTemplate(id: String) {
        try {
            if (templates.restore(id)) notify("模板已恢复")
        } catch (_: RuntimeException) {}
    }

    suspend fun duplicateTemplate(id: String) {
        try {
            templates.duplicate(id)
            notify("模板已复制")
        } catch (error: IllegalArgumentException) {
            notify(error.message ?: "模板复制失败")
        }
    }

    suspend fun applyTemplate(date: String, templateId: String) {
        try {
            if (templates.applyToDay(date, templateId)) {
                notify("已应用模板：${dao.templates().firstOrNull { it.id == templateId }?.name.orEmpty()}")
            }
        } catch (error: IllegalStateException) {
            notify(error.message ?: "模板应用失败")
        }
    }
}
