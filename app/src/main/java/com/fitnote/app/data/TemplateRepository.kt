package com.fitnote.app.data

import androidx.room.withTransaction
import java.util.UUID

data class TemplateLinkDraft(
    val actionId: String,
    val targetSets: Int
)

/**
 * Owns every write to the editable template definition. Training days only receive copied
 * snapshot rows, so editing or soft-deleting a definition can never rewrite recorded days.
 */
class TemplateRepository(private val db: AppDatabase) {
    suspend fun save(
        id: String?,
        name: String,
        color: String,
        links: List<TemplateLinkDraft>
    ): String = db.withTransaction {
        val dao = db.dao()
        val cleanName = name.trim()
        require(cleanName.isNotEmpty()) { "模板名称不能为空" }
        require(links.isNotEmpty()) { "至少选择一个动作" }
        require(links.map { it.actionId }.distinct().size == links.size) { "模板动作不能重复" }
        val cleanColor = normalizeColor(color)
        val knownActions = dao.actions().map { it.id }.toSet()
        require(links.all { it.actionId in knownActions }) { "模板包含不存在的动作" }

        val allTemplates = dao.templates()
        val current = id?.let { existingId -> allTemplates.firstOrNull { it.id == existingId } }
        if (id != null) {
            requireNotNull(current) { "模板不存在" }
            require(current.deletedAt == null) { "已删除模板不能编辑" }
        }
        val duplicateName = allTemplates.any {
            it.deletedAt == null && it.id != current?.id &&
                it.name.trim().equals(cleanName, ignoreCase = true)
        }
        require(!duplicateName) { "已存在同名模板“$cleanName”，请换一个名称" }
        // 旧备份导入 / 跨设备云备份合并可能让多个模板共用同一个 position；先按当前展示顺序
        // （DAO 已按 position, rowid 排好）压紧成 0..n-1，让被编辑的模板保持原来的槽位。
        val activeOrdered = allTemplates.filter { it.deletedAt == null }
        val dense = activeOrdered.mapIndexed { index, template ->
            if (template.position == index) template else template.copy(position = index)
        }
        if (dense != activeOrdered) dao.putTemplates(dense)
        val templateId = current?.id ?: "u:${UUID.randomUUID()}"
        val position = dense.firstOrNull { it.id == templateId }?.position ?: dense.size
        dao.putTemplate(
            TemplateEntity(
                id = templateId,
                name = cleanName,
                color = cleanColor,
                position = position,
                deletedAt = null
            )
        )
        dao.deleteTemplateActions(templateId)
        dao.putTemplateActions(
            links.mapIndexed { index, link ->
                TemplateActionEntity(
                    templateId = templateId,
                    actionId = link.actionId,
                    position = index,
                    targetSets = link.targetSets.coerceIn(1, 20)
                )
            }
        )
        templateId
    }

    suspend fun duplicate(id: String): String = db.withTransaction {
        val dao = db.dao()
        val allTemplates = dao.templates()
        val source = allTemplates.firstOrNull { it.id == id }
        requireNotNull(source) { "模板不存在" }
        require(source.deletedAt == null) { "已删除模板不能复制" }
        val copyName = nextCopyName(
            source.name,
            allTemplates.filter { it.deletedAt == null }.map { it.name }
        )
        val copyId = "u:${UUID.randomUUID()}"
        dao.putTemplate(
            TemplateEntity(
                id = copyId,
                name = copyName,
                color = source.color,
                position = nextPosition(allTemplates),
                deletedAt = null
            )
        )
        val sourceLinks = dao.templateActions()
            .filter { it.templateId == source.id }
            .sortedBy { it.position }
            .mapIndexed { index, link ->
                link.copy(templateId = copyId, position = index)
            }
        dao.putTemplateActions(sourceLinks)
        copyId
    }

    /** Persists the local-template list order. Unknown / deleted ids are ignored. */
    suspend fun reorder(orderedIds: List<String>) = db.withTransaction {
        val dao = db.dao()
        val byId = dao.templates().filter { it.deletedAt == null }.associateBy { it.id }
        val ordered = orderedIds.mapNotNull { byId[it] }.distinctBy { it.id }
        if (ordered.isEmpty()) return@withTransaction
        dao.putTemplates(ordered.mapIndexed { index, template -> template.copy(position = index) })
    }

    suspend fun softDelete(id: String): Boolean = db.withTransaction {
        val dao = db.dao()
        val current = dao.templates().firstOrNull { it.id == id }
            ?: throw IllegalArgumentException("模板不存在")
        if (current.deletedAt != null) {
            false
        } else {
            dao.putTemplate(current.copy(deletedAt = System.currentTimeMillis()))
            true
        }
    }

    suspend fun restore(id: String): Boolean = db.withTransaction {
        val dao = db.dao()
        val current = dao.templates().firstOrNull { it.id == id } ?: return@withTransaction false
        if (current.deletedAt == null) return@withTransaction false
        dao.putTemplate(current.copy(deletedAt = null))
        true
    }

    suspend fun applyToDay(date: String, templateId: String): Boolean = db.withTransaction {
        val dao = db.dao()
        val template = dao.templates().firstOrNull { it.id == templateId && it.deletedAt == null }
            ?: return@withTransaction false
        val aerobicIds = dao.dayTemplates()
            .filter { it.date == date && it.isAerobic }
            .mapTo(mutableSetOf()) { it.id }
        if (dao.entries().any {
                it.date == date && !it.isPlaceholder &&
                    (it.templateId == null || it.templateId !in aerobicIds)
            }
        ) {
            throw IllegalStateException("该日已有训练记录，不能直接替换模板")
        }
        val day = dao.days().firstOrNull { it.date == date }
        dao.putDay(
            day?.copy(isRestDay = false, color = template.color, restReason = "")
                ?: DayEntity(date, color = template.color)
        )
        dao.deleteDayActionsForDay(date)
        dao.deleteStrengthDayTemplatesForDay(date)
        val aerobic = dao.dayTemplates().filter { it.date == date && it.isAerobic }
        if (aerobic.isNotEmpty()) {
            dao.putDayTemplates(aerobic.map { it.copy(position = it.position + 1) })
        }
        val snapshot = DayTemplateEntity(
            id = "s:$date:${UUID.randomUUID()}",
            date = date,
            name = template.name,
            color = template.color,
            position = 0
        )
        dao.putDayTemplates(listOf(snapshot))
        val links = dao.templateActions()
            .filter { it.templateId == template.id }
            .sortedBy { it.position }
        dao.putDayActions(
            links.mapIndexed { index, link ->
                DayActionEntity(date, snapshot.id, link.actionId, index, link.targetSets)
            }
        )
        true
    }

    private fun normalizeColor(raw: String): String {
        val color = raw.trim().ifEmpty { DEFAULT_COLOR }.uppercase()
        require(HEX_COLOR.matches(color)) { "模板颜色需为 #RRGGBB" }
        return color
    }

    private fun nextPosition(templates: List<TemplateEntity>): Int =
        templates.filter { it.deletedAt == null }.maxOfOrNull { it.position }?.plus(1) ?: 0

    private fun nextCopyName(sourceName: String, activeNames: List<String>): String {
        val base = "${sourceName.trim()} 副本"
        val occupied = activeNames.map { it.trim().lowercase() }.toSet()
        var candidate = base
        var suffix = 2
        while (candidate.lowercase() in occupied) {
            candidate = "$base ($suffix)"
            suffix++
        }
        return candidate
    }

    companion object {
        private const val DEFAULT_COLOR = "#378BFF"
        private val HEX_COLOR = Regex("^#[0-9A-F]{6}$")
    }
}
