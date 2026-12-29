package com.fitnote.app.backup

import androidx.room.withTransaction
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.ActionRecordMode
import com.fitnote.app.domain.resolvedRecordMode
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.UUID

const val TEMPLATE_EXCHANGE_FORMAT = "fitnote.templates"
const val TEMPLATE_EXCHANGE_VERSION = 1

data class ExchangedAction(
    val id: String,
    val name: String,
    val categories: List<String> = emptyList(),
    val subcategories: Map<String, List<String>> = emptyMap(),
    val categoryName: String = "",
    /** 旧版字段：是否按单侧记重；新格式同时带 recordMode，缺失时用它回退。 */
    val isUnilateral: Boolean = false,
    val recordMode: String = "",
    val bodyweightMode: String = "EXTERNAL"
) {
    val resolvedMode: ActionRecordMode
        get() = ActionRecordMode.resolve(recordMode, isUnilateral)
}

data class ExchangedTemplateAction(
    val actionId: String,
    val name: String,
    val targetSets: Int
)

data class ExchangedTemplate(
    val id: String,
    val name: String,
    val color: String,
    val actions: List<ExchangedTemplateAction>
)

data class TemplateExchangeDocument(
    val format: String = TEMPLATE_EXCHANGE_FORMAT,
    val version: Int = TEMPLATE_EXCHANGE_VERSION,
    val actions: List<ExchangedAction>,
    val templates: List<ExchangedTemplate>
)

object TemplateExchangeFormat {
    private const val MAX_DOCUMENT_CHARS = 2_000_000
    private val gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()
    private val colorPattern = Regex("^#[0-9A-Fa-f]{6}$")
    private val supportedModes = setOf("EXTERNAL", "BODYWEIGHT", "ASSISTED", "WEIGHTED")

    fun fromLocal(
        templateIds: Set<String>,
        templates: List<TemplateEntity>,
        templateActions: List<TemplateActionEntity>,
        actions: List<ActionEntity>,
        actionCategories: List<ActionCategoryEntity> = emptyList(),
        actionSubcategories: List<ActionSubcategoryEntity> = emptyList()
    ): TemplateExchangeDocument {
        require(templateIds.isNotEmpty()) { "至少选择一个要导出的模板" }
        val selected = templates.filter { it.id in templateIds && it.deletedAt == null }
        require(selected.map { it.id }.toSet() == templateIds) { "所选模板不存在或已删除" }
        val actionsById = actions.associateBy { it.id }
        val categoryIds = actionCategories.groupBy({ it.actionId }, { it.categoryId })
        val subcategoryRefs = actionSubcategories.groupBy({ it.actionId }) {
            it.categoryId to it.subcategoryId
        }
        val exportedTemplates = selected.map { template ->
            val links = templateActions.filter { it.templateId == template.id }
                .sortedWith(compareBy<TemplateActionEntity>({ it.position }, { it.actionId }))
            require(links.isNotEmpty()) { "模板“${template.name}”没有可导出的动作" }
            ExchangedTemplate(
                id = template.id,
                name = template.name.trim(),
                color = normalizeColor(template.color),
                actions = links.map { link ->
                    val action = requireNotNull(actionsById[link.actionId]) {
                        "模板“${template.name}”引用了不存在的动作"
                    }
                    ExchangedTemplateAction(
                        actionId = action.id,
                        name = action.name.trim(),
                        targetSets = link.targetSets.coerceIn(1, 20)
                    )
                }
            )
        }.sortedWith(compareBy<ExchangedTemplate>({ it.name }, { it.id }))

        val referencedIds = exportedTemplates.flatMap { it.actions }.mapTo(linkedSetOf()) { it.actionId }
        val exportedActions = referencedIds.map { id ->
            val action = requireNotNull(actionsById[id])
            val categories = categoryIds[action.id].orEmpty()
                .ifEmpty { action.categories.split('|') }
                .map { it.trim() }
                .filter { it.isNotBlank() }
                .distinct()
                .sorted()
            val subcategories = subcategoryRefs[action.id].orEmpty()
                .ifEmpty {
                    action.subcategories.split('|').mapNotNull { raw ->
                        val categoryId = raw.substringBefore(':').trim()
                        val subcategoryId = raw.substringAfter(':', "").trim()
                        if (categoryId.isNotBlank() && subcategoryId.isNotBlank()) {
                            categoryId to subcategoryId
                        } else {
                            null
                        }
                    }
                }
                .distinct()
                .groupBy({ it.first }, { it.second })
                .toSortedMap()
                .mapValues { (_, values) -> values.distinct().sorted() }
            ExchangedAction(
                id = action.id,
                name = action.name.trim(),
                categories = categories,
                subcategories = subcategories,
                categoryName = action.categoryName.trim().ifBlank { categories.firstOrNull().orEmpty() },
                isUnilateral = action.resolvedRecordMode().doublesWholeEntryVolume,
                recordMode = action.resolvedRecordMode().key,
                bodyweightMode = BackupFormat.normalizeMode(action.bodyweightMode)
            )
        }.sortedBy { it.id }
        return TemplateExchangeDocument(actions = exportedActions, templates = exportedTemplates)
            .also(::validate)
    }

    fun encode(document: TemplateExchangeDocument): String {
        validate(document)
        val root = JsonObject()
        root.addProperty("format", TEMPLATE_EXCHANGE_FORMAT)
        root.addProperty("version", TEMPLATE_EXCHANGE_VERSION)
        root.add("actions", JsonArray().apply {
            document.actions.sortedBy { it.id }.forEach { action ->
                add(JsonObject().apply {
                    addProperty("id", action.id)
                    addProperty("name", action.name)
                    add("categories", JsonArray().apply { action.categories.distinct().sorted().forEach { add(it) } })
                    add("subcategories", JsonObject().apply {
                        action.subcategories.toSortedMap().forEach { (categoryId, values) ->
                            add(categoryId, JsonArray().apply { values.distinct().sorted().forEach { add(it) } })
                        }
                    })
                    addProperty("categoryName", action.categoryName)
                    addProperty("isUnilateral", action.resolvedMode.doublesWholeEntryVolume)
                    addProperty("recordMode", action.resolvedMode.key)
                    addProperty("bodyweightMode", action.bodyweightMode)
                })
            }
        })
        root.add("templates", JsonArray().apply {
            document.templates.sortedWith(compareBy<ExchangedTemplate>({ it.name }, { it.id })).forEach { template ->
                add(JsonObject().apply {
                    addProperty("id", template.id)
                    addProperty("name", template.name)
                    addProperty("color", normalizeColor(template.color))
                    add("actions", JsonArray().apply {
                        template.actions.forEach { link ->
                            add(JsonObject().apply {
                                addProperty("actionId", link.actionId)
                                addProperty("name", link.name)
                                addProperty("targetSets", link.targetSets)
                            })
                        }
                    })
                })
            }
        })
        return gson.toJson(root)
    }

    fun parse(text: String): TemplateExchangeDocument {
        require(text.length <= MAX_DOCUMENT_CHARS) { "模板 JSON 超过 2 MB 限制" }
        val root = try {
            JsonParser.parseString(text).takeIf { it.isJsonObject }?.asJsonObject
                ?: error("模板文件根节点必须是 JSON 对象")
        } catch (e: Exception) {
            if (e.message?.contains("根节点") == true) throw e
            error("模板文件不是有效的 JSON")
        }
        require(root.requiredString("format") == TEMPLATE_EXCHANGE_FORMAT) { "不是 FitNote 模板交换文档" }
        require(root.requiredInt("version") == TEMPLATE_EXCHANGE_VERSION) { "仅支持版本 $TEMPLATE_EXCHANGE_VERSION 的模板文档" }
        val actionsArray = root.requiredArray("actions")
        val templatesArray = root.requiredArray("templates")
        val actions = actionsArray.mapIndexed { index, element ->
            require(element.isJsonObject) { "actions[$index] 必须是对象" }
            val obj = element.asJsonObject
            val id = obj.requiredString("id").trim()
            val name = obj.requiredString("name").trim()
            val categories = obj.optionalStringArray("categories").map { it.trim() }.filter { it.isNotBlank() }
            val subcategories = obj.optionalObject("subcategories")?.entrySet()?.associate { (categoryId, values) ->
                require(values.isJsonArray) { "动作 $id 的子部位必须是数组" }
                categoryId to values.asJsonArray.mapIndexed { subIndex, value ->
                    require(value.isJsonPrimitive && value.asJsonPrimitive.isString) {
                        "动作 $id 的子部位 $subIndex 必须是字符串"
                    }
                    value.asString.trim()
                }.filter { it.isNotBlank() }
            }.orEmpty()
            val categoryName = obj.optionalString("categoryName").trim()
            val isUnilateral = obj.optionalBoolean("isUnilateral")
            val rawRecordMode = obj.optionalString("recordMode").trim()
            require(rawRecordMode.isBlank() || ActionRecordMode.fromKey(rawRecordMode) != null) {
                "动作 $id 的记录方式不受支持"
            }
            val recordMode = ActionRecordMode.resolve(rawRecordMode, isUnilateral)
            val rawMode = obj.optionalString("bodyweightMode").ifBlank { "EXTERNAL" }
            require(
                rawMode.trim().lowercase() in setOf(
                    "external", "bodyweight", "self", "assisted", "assist", "weighted"
                )
            ) { "动作 $id 的负重模式不受支持" }
            val mode = BackupFormat.normalizeMode(rawMode)
            ExchangedAction(
                id = id,
                name = name,
                categories = categories,
                subcategories = subcategories,
                categoryName = categoryName.ifBlank { categories.firstOrNull().orEmpty() },
                isUnilateral = recordMode.doublesWholeEntryVolume,
                recordMode = recordMode.key,
                bodyweightMode = mode
            )
        }
        val templates = templatesArray.mapIndexed { index, element ->
            require(element.isJsonObject) { "templates[$index] 必须是对象" }
            val obj = element.asJsonObject
            val id = obj.requiredString("id").trim()
            val name = obj.requiredString("name").trim()
            val color = normalizeColor(obj.requiredString("color"))
            val links = obj.requiredArray("actions").mapIndexed { linkIndex, child ->
                require(child.isJsonObject) { "模板 $name 的动作 $linkIndex 必须是对象" }
                val link = child.asJsonObject
                ExchangedTemplateAction(
                    actionId = link.requiredString("actionId").trim(),
                    name = link.requiredString("name").trim(),
                    targetSets = link.requiredInt("targetSets")
                )
            }
            ExchangedTemplate(id, name, color, links)
        }
        return TemplateExchangeDocument(actions = actions, templates = templates).also(::validate)
    }

    private fun validate(document: TemplateExchangeDocument) {
        require(document.format == TEMPLATE_EXCHANGE_FORMAT) { "模板文档格式标识不受支持" }
        require(document.version == TEMPLATE_EXCHANGE_VERSION) { "仅支持版本 $TEMPLATE_EXCHANGE_VERSION 的模板文档" }
        require(document.actions.isNotEmpty()) { "模板文档缺少动作定义" }
        require(document.templates.isNotEmpty()) { "模板文档至少需要一个模板" }
        val actionIds = document.actions.map { it.id }
        require(actionIds.none { it.isBlank() }) { "动作标识不能为空" }
        require(actionIds.distinct().size == actionIds.size) { "动作标识不能重复" }
        val actionsById = document.actions.associateBy { it.id }
        document.actions.forEach { action ->
            require(action.name.isNotBlank()) { "动作名称不能为空" }
            require(action.bodyweightMode in supportedModes) { "动作 ${action.name} 的负重模式不受支持" }
            require(action.categories.none { it.isBlank() }) { "动作 ${action.name} 的分类不能为空" }
            require(action.subcategories.keys.none { it.isBlank() }) { "动作 ${action.name} 的子部位分类不能为空" }
            require(action.subcategories.values.all { values -> values.none { it.isBlank() } }) {
                "动作 ${action.name} 的子部位标识不能为空"
            }
        }
        val templateIds = document.templates.map { it.id }
        val templateNames = document.templates.map { it.name.trim() }
        require(templateIds.none { it.isBlank() }) { "模板标识不能为空" }
        require(templateIds.distinct().size == templateIds.size) { "模板标识不能重复" }
        require(templateNames.none { it.isBlank() }) { "模板名称不能为空" }
        require(templateNames.distinct().size == templateNames.size) { "模板名称不能重复" }
        document.templates.forEach { template ->
            require(colorPattern.matches(template.color)) { "模板“${template.name}”颜色需为 #RRGGBB" }
            require(template.actions.isNotEmpty()) { "模板“${template.name}”至少需要一个动作" }
            require(template.actions.map { it.actionId }.distinct().size == template.actions.size) {
                "模板“${template.name}”包含重复动作"
            }
            template.actions.forEach { link ->
                val action = requireNotNull(actionsById[link.actionId]) {
                    "模板“${template.name}”引用了未定义动作 ${link.actionId}"
                }
                require(link.name.isNotBlank() && link.name == action.name) {
                    "模板“${template.name}”中的动作名称与定义不一致"
                }
                require(link.targetSets in 1..20) { "模板“${template.name}”的目标组数需在 1–20 之间" }
            }
        }
    }

    private fun normalizeColor(raw: String): String {
        val color = raw.trim().uppercase()
        require(colorPattern.matches(color)) { "模板颜色需为 #RRGGBB" }
        return color
    }
}

enum class TemplateActionMatch { BY_ID, BY_NAME, UNKNOWN }

data class PreviewTemplateAction(
    val actionId: String,
    val name: String,
    val targetSets: Int,
    val matchedActionId: String?,
    val match: TemplateActionMatch
)

data class PreviewTemplate(
    val sourceId: String,
    val name: String,
    val color: String,
    val actions: List<PreviewTemplateAction>,
    val existingTemplateId: String?
)

sealed interface TemplateActionDecision {
    data object Create : TemplateActionDecision
    data class MapTo(val actionId: String) : TemplateActionDecision
}

data class TemplateImportRequest(
    val overwriteTemplateIds: Set<String> = emptySet(),
    val actionDecisions: Map<String, TemplateActionDecision> = emptyMap()
)

data class TemplateImportPreview(
    val document: TemplateExchangeDocument,
    val templates: List<PreviewTemplate>,
    val unknownActions: List<ExchangedAction>,
    val localActions: List<ActionEntity>,
    val localTemplates: List<TemplateEntity>
) {
    fun includedTemplates(overwriteTemplateIds: Set<String>): List<PreviewTemplate> =
        templates.filter { it.existingTemplateId == null || it.sourceId in overwriteTemplateIds }

    fun requiredUnknownActionIds(overwriteTemplateIds: Set<String>): Set<String> =
        includedTemplates(overwriteTemplateIds)
            .flatMap { it.actions }
            .filter { it.match == TemplateActionMatch.UNKNOWN }
            .mapTo(linkedSetOf()) { it.actionId }

    fun requestErrors(request: TemplateImportRequest): List<String> {
        val errors = mutableListOf<String>()
        val activeActionIds = localActions
            .filter { it.deletedAt == null && !it.archived }
            .mapTo(mutableSetOf()) { it.id }
        val included = includedTemplates(request.overwriteTemplateIds)
        val required = requiredUnknownActionIds(request.overwriteTemplateIds)
        required.forEach { actionId ->
            val action = document.actions.firstOrNull { it.id == actionId }
            val decision = request.actionDecisions[actionId]
            when (decision) {
                null -> errors += "未知动作“${action?.name ?: actionId}”需要选择映射到现有动作或确认新建"
                TemplateActionDecision.Create -> Unit
                is TemplateActionDecision.MapTo -> {
                    if (decision.actionId !in activeActionIds) {
                        errors += "未知动作“${action?.name ?: actionId}”的映射目标不存在"
                    }
                }
            }
        }
        included.forEach { template ->
            val resolved = template.actions.mapNotNull { action ->
                action.matchedActionId ?: when (val decision = request.actionDecisions[action.actionId]) {
                    null -> null
                    TemplateActionDecision.Create -> action.actionId
                    is TemplateActionDecision.MapTo -> decision.actionId
                }
            }
            if (resolved.size != resolved.distinct().size) {
                errors += "模板“${template.name}”映射后包含重复动作，请为未知动作选择不同目标或新建"
            }
        }
        return errors
    }
}

object TemplateImportPlanner {
    fun preview(
        document: TemplateExchangeDocument,
        localActions: List<ActionEntity>,
        localTemplates: List<TemplateEntity>
    ): TemplateImportPreview {
        val activeActionsById = localActions
            .filter { it.deletedAt == null && !it.archived }
            .associateBy { it.id }
        val activeByName = localActions
            .filter { it.deletedAt == null && !it.archived }
            .groupBy { it.name.trim() }
        val actionDefinitions = document.actions.associateBy { it.id }
        val activeTemplates = localTemplates.filter { it.deletedAt == null }
        val templatesByName = activeTemplates
            .sortedWith(compareBy<TemplateEntity>({ it.position }, { it.id }))
            .groupBy { it.name.trim() }
        val unknown = linkedMapOf<String, ExchangedAction>()
        val templates = document.templates.map { template ->
            PreviewTemplate(
                sourceId = template.id,
                name = template.name,
                color = template.color,
                existingTemplateId = templatesByName[template.name.trim()]?.firstOrNull()?.id,
                actions = template.actions.map { link ->
                    val definition = actionDefinitions.getValue(link.actionId)
                    val exactId = activeActionsById[definition.id]
                    val sameName = activeByName[definition.name.trim()].orEmpty()
                    val (matchedId, match) = when {
                        exactId != null -> exactId.id to TemplateActionMatch.BY_ID
                        sameName.size == 1 -> sameName.single().id to TemplateActionMatch.BY_NAME
                        else -> {
                            unknown[definition.id] = definition
                            null to TemplateActionMatch.UNKNOWN
                        }
                    }
                    PreviewTemplateAction(
                        actionId = definition.id,
                        name = definition.name,
                        targetSets = link.targetSets,
                        matchedActionId = matchedId,
                        match = match
                    )
                }
            )
        }
        return TemplateImportPreview(
            document = document,
            templates = templates,
            unknownActions = unknown.values.toList(),
            localActions = localActions,
            localTemplates = localTemplates
        )
    }
}

class TemplateExchangeService(private val db: AppDatabase) {
    private val dao = db.dao()

    suspend fun export(templateIds: Set<String>): String = db.withTransaction {
        TemplateExchangeFormat.encode(
            TemplateExchangeFormat.fromLocal(
                templateIds = templateIds,
                templates = dao.templates(),
                templateActions = dao.templateActions(),
                actions = dao.actions(),
                actionCategories = dao.actionCategories(),
                actionSubcategories = dao.actionSubcategories()
            )
        )
    }

    suspend fun exportText(templateIds: Set<String>): String = db.withTransaction {
        TemplateTextFormat.encode(
            TemplateExchangeFormat.fromLocal(
                templateIds = templateIds,
                templates = dao.templates(),
                templateActions = dao.templateActions(),
                actions = dao.actions(),
                actionCategories = dao.actionCategories(),
                actionSubcategories = dao.actionSubcategories()
            )
        )
    }

    suspend fun preview(text: String): TemplateImportPreview {
        val document = TemplateExchangeFormat.parse(text)
        return TemplateImportPlanner.preview(document, dao.actions(), dao.templates())
    }

    suspend fun previewText(text: String): TemplateImportPreview {
        val document = TemplateTextFormat.parse(text)
        return TemplateImportPlanner.preview(document, dao.actions(), dao.templates())
    }

    suspend fun import(document: TemplateExchangeDocument, request: TemplateImportRequest) =
        importWithFaultInjection(document, request) {}

    internal suspend fun importWithFaultInjection(
        document: TemplateExchangeDocument,
        request: TemplateImportRequest,
        beforeCommit: suspend () -> Unit
    ) {
        db.withTransaction {
            val localActions = dao.actions()
            val localTemplates = dao.templates()
            val preview = TemplateImportPlanner.preview(document, localActions, localTemplates)
            val errors = preview.requestErrors(request)
            require(errors.isEmpty()) { errors.joinToString("；") }
            val included = preview.includedTemplates(request.overwriteTemplateIds)
            val definitions = document.actions.associateBy { it.id }

            val createIds = included.flatMap { it.actions }
                .filter { it.match == TemplateActionMatch.UNKNOWN }
                .filter { request.actionDecisions[it.actionId] == TemplateActionDecision.Create }
                .map { it.actionId }
                .distinct()
                .sorted()
            val usedActionIds = localActions.mapTo(mutableSetOf()) { it.id }
            val createdActionIds = linkedMapOf<String, String>()
            val knownCategoryIds = dao.categories().mapTo(mutableSetOf()) { it.id }
            val knownSubcategories = dao.subcategories().mapTo(mutableSetOf()) { it.categoryId to it.id }
            val now = System.currentTimeMillis()
            createIds.forEach { sourceActionId ->
                val definition = requireNotNull(definitions[sourceActionId])
                val actionId = if (sourceActionId in usedActionIds) {
                    "u:${UUID.randomUUID()}"
                } else {
                    sourceActionId
                }
                require(actionId !in usedActionIds) { "动作标识冲突，无法创建 ${definition.name}" }
                usedActionIds += actionId
                createdActionIds[sourceActionId] = actionId
                val categories = definition.categories.map { it.trim() }.filter { it.isNotBlank() }.distinct()
                val subcategoryPairs = definition.subcategories.flatMap { (categoryId, values) ->
                    values.map { categoryId to it }
                }.distinct()
                dao.putAction(
                    ActionEntity(
                        id = actionId,
                        name = definition.name,
                        categories = categories.joinToString("|"),
                        subcategories = subcategoryPairs.joinToString("|") { "${it.first}:${it.second}" },
                        categoryName = definition.categoryName.ifBlank { categories.firstOrNull().orEmpty() },
                        createdAt = now,
                        isUnilateral = definition.resolvedMode.doublesWholeEntryVolume,
                        recordMode = definition.resolvedMode.key,
                        bodyweightMode = definition.bodyweightMode,
                        archived = false
                    )
                )
                val categoryLinks = categories.filter { it in knownCategoryIds }
                    .map { ActionCategoryEntity(actionId, it) }
                if (categoryLinks.isNotEmpty()) dao.putActionCategories(categoryLinks)
                val subcategoryLinks = subcategoryPairs.filter { it in knownSubcategories }
                    .map { ActionSubcategoryEntity(actionId, it.first, it.second) }
                if (subcategoryLinks.isNotEmpty()) dao.putActionSubcategories(subcategoryLinks)
            }

            fun resolvedActionId(action: PreviewTemplateAction): String =
                action.matchedActionId ?: when (val decision = request.actionDecisions[action.actionId]) {
                    TemplateActionDecision.Create -> requireNotNull(createdActionIds[action.actionId]) {
                        "动作“${action.name}”尚未创建"
                    }
                    is TemplateActionDecision.MapTo -> decision.actionId
                    null -> error("未知动作“${action.name}”尚未决定")
                }

            val allTemplates = dao.templates().toMutableList()
            val usedTemplateIds = allTemplates.mapTo(mutableSetOf()) { it.id }
            var nextPosition = allTemplates.filter { it.deletedAt == null }.maxOfOrNull { it.position }?.plus(1) ?: 0
            included.forEach { imported ->
                val existing = imported.existingTemplateId?.let { id -> allTemplates.firstOrNull { it.id == id } }
                val targetId = if (existing != null) {
                    existing.id
                } else {
                    val candidate = imported.sourceId
                    if (candidate.isNotBlank() && candidate !in usedTemplateIds) {
                        candidate
                    } else {
                        "u:${UUID.randomUUID()}"
                    }
                }
                val position = existing?.position ?: nextPosition++
                usedTemplateIds += targetId
                val stored = TemplateEntity(
                    id = targetId,
                    name = imported.name.trim(),
                    color = imported.color.uppercase(),
                    position = position,
                    deletedAt = null
                )
                dao.putTemplate(stored)
                dao.deleteTemplateActions(targetId)
                dao.putTemplateActions(
                    imported.actions.mapIndexed { index, action ->
                        TemplateActionEntity(
                            templateId = targetId,
                            actionId = resolvedActionId(action),
                            position = index,
                            targetSets = action.targetSets.coerceIn(1, 20)
                        )
                    }
                )
                if (existing == null) allTemplates += stored
            }
            beforeCommit()
        }
    }
}

private fun JsonObject.requiredString(name: String): String {
    val value = get(name)
    require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isString) {
        "字段 $name 必须是字符串"
    }
    return value.asString
}

private fun JsonObject.optionalString(name: String): String {
    val value = get(name) ?: return ""
    require(value.isJsonPrimitive && value.asJsonPrimitive.isString) { "字段 $name 必须是字符串" }
    return value.asString
}

private fun JsonObject.requiredInt(name: String): Int {
    val value = get(name)
    require(value != null && value.isJsonPrimitive && value.asJsonPrimitive.isNumber) {
        "字段 $name 必须是整数"
    }
    val number = value.asString
    require(Regex("^-?\\d+$").matches(number)) { "字段 $name 必须是整数" }
    return number.toIntOrNull() ?: error("字段 $name 超出整数范围")
}

private fun JsonObject.optionalBoolean(name: String): Boolean {
    val value = get(name) ?: return false
    require(value.isJsonPrimitive && value.asJsonPrimitive.isBoolean) { "字段 $name 必须是布尔值" }
    return value.asBoolean
}

private fun JsonObject.requiredArray(name: String): JsonArray {
    val value = get(name)
    require(value != null && value.isJsonArray) { "字段 $name 必须是数组" }
    return value.asJsonArray
}

private fun JsonObject.optionalObject(name: String): JsonObject? {
    val value = get(name) ?: return null
    require(value.isJsonObject) { "字段 $name 必须是对象" }
    return value.asJsonObject
}

private fun JsonObject.optionalStringArray(name: String): List<String> {
    val value = get(name) ?: return emptyList()
    require(value.isJsonArray) { "字段 $name 必须是字符串数组" }
    return value.asJsonArray.mapIndexed { index, element: JsonElement ->
        require(element.isJsonPrimitive && element.asJsonPrimitive.isString) {
            "字段 $name[$index] 必须是字符串"
        }
        element.asString
    }
}
