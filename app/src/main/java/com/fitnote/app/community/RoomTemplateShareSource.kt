package com.fitnote.app.community

import com.fitnote.app.data.AppDatabase
import com.google.gson.JsonArray
import com.google.gson.JsonObject

/**
 * Converts current editable templates into the original community template document. The text
 * is created once when the form starts, so later edits to a local template cannot change a
 * pending submission.
 */
class RoomTemplateShareSource(
    private val db: AppDatabase
) : LocalTemplateShareSource {
    override suspend fun list(): List<LocalShareTemplate> {
        val dao = db.dao()
        val templates = dao.templates()
            .filter { it.deletedAt == null }
            .sortedWith(compareBy({ it.position }, { it.name }, { it.id }))
        val links = dao.templateActions()
        val actions = dao.actions().associateBy { it.id }
        return templates.map { template ->
            val ordered = links.filter { it.templateId == template.id }
                .sortedWith(compareBy({ it.position }, { it.actionId }))
            val rows = ordered.map { link ->
                val actionName = actions[link.actionId]?.name?.trim()
                    ?.takeIf { it.isNotEmpty() }
                    ?: "未知动作"
                actionName to link.targetSets.coerceIn(1, 20)
            }
            val data = JsonObject().apply {
                addProperty("name", template.name.trim())
                addProperty("desc", "")
                addProperty("color", normalizeColor(template.color))
                add("actions", JsonArray().apply { rows.forEach { add(it.first) } })
                add("actionSets", JsonObject().apply { rows.forEach { addProperty(it.first, it.second) } })
            }
            LocalShareTemplate(
                id = template.id,
                name = template.name.trim(),
                color = normalizeColor(template.color),
                actionCount = rows.size,
                totalSets = rows.sumOf { it.second },
                templateData = data.toString()
            )
        }
    }

    private fun normalizeColor(raw: String): String {
        val color = raw.trim().uppercase()
        return if (HEX_COLOR.matches(color)) color else DEFAULT_COLOR
    }

    private companion object {
        const val DEFAULT_COLOR = "#378BFF"
        val HEX_COLOR = Regex("^#[0-9A-F]{6}$")
    }
}
