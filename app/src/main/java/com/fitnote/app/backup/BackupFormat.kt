package com.fitnote.app.backup

import com.fitnote.app.data.*
import com.fitnote.app.domain.*
import com.google.gson.*
import java.security.MessageDigest

data class ParsedBackup(
    val actions: List<ActionEntity>,
    val templates: List<TemplateEntity>,
    val templateActions: List<TemplateActionEntity>,
    val days: List<DayEntity>,
    val dayTemplates: List<DayTemplateEntity>,
    val dayActions: List<DayActionEntity>,
    val entries: List<EntryEntity>,
    val stages: List<StageEntity>,
    val profile: BodyProfileEntity?,
    val weights: List<WeightRecordEntity>,
    val anniversaries: List<AnniversaryEntity>,
    val legacyDarkTheme: Boolean?,
    val summary: BackupSummary
)

object BackupFormat {
    private val gson = GsonBuilder().setPrettyPrinting().serializeNulls().create()
    private val supportedDayKeys = setOf("templates", "actions", "entries", "color", "isRestDay", "session")

    fun parse(text: String): ParsedBackup {
        if (text.length > 30_000_000) error("备份文件超过 30 MB 限制")
        val root = try { JsonParser.parseString(text).asJsonObject } catch (_: Exception) { error("文件不是有效的 JSON") }
        require(root.str("version") == "1.0") { "仅支持版本 1.0 的 FitNote 备份" }
        val data = root.obj("data") ?: error("备份缺少 data")
        val warnings = linkedSetOf<String>()
        val actions = data.arr("fitness_actions").mapNotNull(::parseAction).distinctBy { it.id }.toMutableList()
        val byName = actions.associateBy { it.name }.toMutableMap()
        val templates = data.arr("fitness_templates").mapNotNull { parseTemplate(it, byName) }.distinctBy { it.id }
        val templateActions = mutableListOf<TemplateActionEntity>()
        templates.forEach { template -> templateActions += parseTemplateActions(template.id, data, byName) }

        val days = mutableListOf<DayEntity>()
        val snapshots = mutableListOf<DayTemplateEntity>()
        val dayActions = mutableListOf<DayActionEntity>()
        val entries = mutableListOf<EntryEntity>()
        val stages = mutableListOf<StageEntity>()
        var explicitStageCount = 0
        var ignoredDays = 0
        var archived = 0
        data.obj("fitness_daydata")?.entrySet()?.forEach { (date, raw) ->
            if (!raw.isJsonObject || !Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) return@forEach
            val day = raw.asJsonObject
            (day.keySet() - supportedDayKeys).forEach { if (it !in setOf("totalWeight", "actionWeights", "finishedAt", "timestamp")) warnings += it }
            val isRest = day.bool("isRestDay")
            val dayTemplates = day.obj("templates")
            val dayEntries = day.obj("entries")
            val hasRealContent = isRest || dayTemplates?.size()?.let { it > 0 } == true || dayEntries?.size()?.let { it > 0 } == true
            if (!hasRealContent) { ignoredDays++; return@forEach }
            val session = day.obj("session")
            days += DayEntity(
                date = date,
                isRestDay = isRest,
                color = day.str("color"),
                startedAt = session?.long("startedAt"),
                lastActiveAt = session?.long("lastActiveAt"),
                finishedAt = session?.long("finishedAt"),
                reopenedAt = session?.long("reopenedAt")
            )
            dayTemplates?.entrySet()?.forEachIndexed { templateIndex, (name, value) ->
                if (!value.isJsonObject) return@forEachIndexed
                val tpl = value.asJsonObject
                val snapshotId = "s:${date}:${hash(name)}:$templateIndex"
                snapshots += DayTemplateEntity(snapshotId, date, name, tpl.str("color").ifBlank { day.str("color") }, templateIndex, tpl.bool("isAerobic"))
                val order = tpl.arr("actionOrder").mapNotNull { it.stringOrNull() }
                    .ifEmpty { tpl.obj("actionWeights")?.keySet()?.toList().orEmpty() }
                    .ifEmpty { tpl.arr("actions").mapNotNull { it.stringOrNull() }.orEmpty() }
                val targetMap = tpl.obj("actionSets")
                order.forEachIndexed { index, actionName ->
                    val action = ensureAction(actionName, byName, actions)
                    if (action.archived) archived++
                    val targets = targetMap?.get(actionName)?.numberOrNull()?.toInt()
                        ?: dayEntries?.get(actionName)?.takeIf { it.isJsonArray }?.asJsonArray?.size()
                        ?: 0
                    dayActions += DayActionEntity(date, snapshotId, action.id, index, targets.coerceAtLeast(0))
                }
            }
            val primaryTemplate = snapshots.lastOrNull { it.date == date }
            dayEntries?.entrySet()?.forEach { (actionName, rawEntries) ->
                if (!rawEntries.isJsonArray) return@forEach
                val action = ensureAction(actionName, byName, actions)
                if (action.archived) archived++
                rawEntries.asJsonArray.forEachIndexed { index, value ->
                    if (!value.isJsonObject) return@forEachIndexed
                    val obj = value.asJsonObject
                    val entryId = obj.str("fitnoteId").ifBlank { "e:${date}:${hash(actionName)}:$index" }
                    val isPlaceholder = obj.bool("isPlaceholder")
                    explicitStageCount += obj.arr("stages").size()
                    entries += EntryEntity(
                        id = entryId, date = date, templateId = primaryTemplate?.id, actionId = action.id,
                        position = index, type = normalizeType(obj.str("type")), isPlaceholder = isPlaceholder,
                        createdAt = obj.long("createdAt") ?: session?.long("startedAt") ?: 0,
                        updatedAt = obj.long("updatedAt") ?: session?.long("lastActiveAt") ?: 0
                    )
                    if (!isPlaceholder) {
                        val parsedStages = parseStages(obj)
                        parsedStages.forEachIndexed { stageIndex, stage ->
                            stages += StageEntity("${entryId}:g:$stageIndex", entryId, stageIndex, stage.first, stage.second)
                        }
                    }
                }
            }
        }
        val profile = parseProfile(data.obj("fitness_user_profile"))
        val weights = parseWeights(data.obj("fitness_user_profile"))
        val anniversaries = data.arr("fitness_annivs").mapIndexedNotNull { index, value ->
            val o = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
            val title = o.str("title").ifBlank { o.str("name") }
            val date = o.str("date").ifBlank { o.str("anniversaryDate") }
            if (title.isBlank() || !Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) null
            else AnniversaryEntity(o.str("id").ifBlank { "n:${hash(title + date)}:$index" }, title, date, o.boolOr("showOnHome", true))
        }
        return ParsedBackup(
            actions.distinctBy { it.id }, templates, templateActions.distinctBy { it.templateId + it.actionId },
            days.distinctBy { it.date }, snapshots, dayActions.distinctBy { it.date + it.templateId + it.actionId },
            entries.distinctBy { it.id }, stages.distinctBy { it.id }, profile, weights, anniversaries,
            data.obj("fitness_day_settings")?.let { if (it.has("isDarkMode")) it.bool("isDarkMode") else null }
                ?: data.obj("fitness_settings")?.let { if (it.has("isDarkMode")) it.bool("isDarkMode") else null },
            BackupSummary(days.size, actions.count { !it.archived && it.deletedAt == null }, templates.size,
                entries.size, explicitStageCount, actions.count { it.archived }, ignoredDays,
                warnings.toList(), root.str("backupType") != "incremental")
        )
    }

    private fun parseAction(el: JsonElement): ActionEntity? {
        if (!el.isJsonObject) return null
        val o = el.asJsonObject
        val name = o.str("name").trim()
        if (name.isEmpty()) return null
        val rawId = o.str("fitnoteId").ifBlank { o.str("id") }
        val categories = listValues(o.get("categories")).ifEmpty { listOfNotNull(o.str("categoryName").takeIf { it.isNotBlank() }) }
        return ActionEntity(
            id = stable("a:", rawId.ifBlank { "name:$name" }),
            name = name,
            categories = categories.joinToString("|"),
            subcategories = listValues(o.get("subcategories")).joinToString("|"),
            categoryName = o.str("categoryName").ifBlank { categories.firstOrNull().orEmpty() },
            createdAt = o.long("createdAt") ?: 0,
            isUnilateral = o.bool("isUnilateral"),
            bodyweightMode = normalizeMode(o.str("bodyweightMode")),
            deletedAt = o.long("deletedAt"), archived = o.bool("archived")
        )
    }

    private fun parseTemplate(el: JsonElement, actions: Map<String, ActionEntity>): TemplateEntity? {
        if (!el.isJsonObject) return null
        val o = el.asJsonObject
        val name = o.str("name").trim().ifBlank { o.str("title").trim() }
        if (name.isBlank()) return null
        return TemplateEntity(
            stable("t:", o.str("fitnoteId").ifBlank { o.str("id").ifBlank { "name:$name" } }),
            name, o.str("color").ifBlank { "#378BFF" }, o.int("position") ?: 0, o.long("deletedAt")
        )
    }

    private fun parseTemplateActions(templateId: String, data: JsonObject, actions: Map<String, ActionEntity>): List<TemplateActionEntity> {
        val o = data.arr("fitness_templates").firstOrNull {
            if (!it.isJsonObject) return@firstOrNull false
            val raw = it.asJsonObject
            stable("t:", raw.str("fitnoteId").ifBlank { raw.str("id").ifBlank { "name:${raw.str("name").ifBlank { raw.str("title") }}" } }) == templateId
        }?.asJsonObject ?: return emptyList()
        val order = o.arr("actionOrder").mapNotNull { it.stringOrNull() }
            .ifEmpty { o.arr("actions").mapNotNull { it.stringOrNull() } }
            .ifEmpty { o.obj("actionWeights")?.keySet()?.toList().orEmpty() }
        val targets = o.obj("actionSets")
        return order.mapIndexedNotNull { index, name ->
            val action = actions[name] ?: return@mapIndexedNotNull null
            TemplateActionEntity(templateId, action.id, index, targets?.get(name)?.numberOrNull()?.toInt() ?: targets?.get(name)?.takeIf { it.isJsonObject }?.asJsonObject?.int("sets") ?: 0)
        }
    }

    private fun ensureAction(name: String, byName: MutableMap<String, ActionEntity>, actions: MutableList<ActionEntity>): ActionEntity {
        return byName[name] ?: ActionEntity(
            id = stable("a:", "name:$name"), name = name, archived = true
        ).also { actions += it; byName[name] = it }
    }

    private fun parseStages(entry: JsonObject): List<Pair<Int, Double>> {
        val stages = entry.arr("stages")
        if (stages.size() > 0) {
            return stages.mapNotNull { value ->
                if (!value.isJsonObject) return@mapNotNull null
                val stage = value.asJsonObject
                val reps = stage.int("reps") ?: stage.int("count") ?: return@mapNotNull null
                val weight = stage.number("weight") ?: stage.number("weightKg") ?: 0.0
                reps to weight
            }.ifEmpty { parseInput(entry.str("input")) }
        }
        return parseInput(entry.str("input"))
    }

    private fun parseInput(input: String): List<Pair<Int, Double>> {
        if (input.isBlank()) return emptyList()
        val regex = Regex("(\\d+)\\s*[×xX*✖]\\s*(\\d+(?:\\.\\d+)?)")
        return regex.findAll(input).map { it.groupValues[1].toInt() to it.groupValues[2].toDouble() }.toList()
    }

    private fun parseProfile(o: JsonObject?): BodyProfileEntity? {
        if (o == null) return null
        val weight = o.number("weight") ?: 0.0
        if (o.size() == 0) return null
        return BodyProfileEntity(
            gender = normalizeGender(o.str("gender")),
            birthYearMonth = o.str("birthDate").ifBlank { o.str("birthYearMonth") },
            heightCm = o.number("height") ?: 0.0,
            weightKg = weight,
            activityFactor = o.number("activityFactor") ?: 1.375,
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun parseWeights(o: JsonObject?): List<WeightRecordEntity> {
        val history = o?.arr("weightHistory") ?: return emptyList()
        return history.mapNotNull {
            val item = it.takeIf { v -> v.isJsonObject }?.asJsonObject ?: return@mapNotNull null
            val date = item.str("date")
            val weight = item.number("weight") ?: return@mapNotNull null
            if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) null else WeightRecordEntity(date, weight, System.currentTimeMillis())
        }
    }

    fun export(
        actions: List<ActionEntity>, templates: List<TemplateEntity>, templateActions: List<TemplateActionEntity>,
        days: List<DayEntity>, dayTemplates: List<DayTemplateEntity>, dayActions: List<DayActionEntity>,
        entries: List<EntryEntity>, stages: List<StageEntity>, profile: BodyProfileEntity?,
        weights: List<WeightRecordEntity>, anniversaries: List<AnniversaryEntity>, backupType: String = "full"
    ): String {
        val actionMap = actions.associateBy { it.id }
        val stagesByEntry = stages.groupBy { it.entryId }
        val root = JsonObject()
        root.addProperty("version", "1.0")
        root.addProperty("backupType", backupType)
        root.addProperty("backupTime", System.currentTimeMillis())
        val data = JsonObject()
        data.add("fitness_actions", JsonArray().apply {
            actions.forEach { action ->
                add(JsonObject().apply {
                    addProperty("id", action.id)
                    addProperty("fitnoteId", action.id)
                    addProperty("name", action.name)
                    add("categories", JsonArray().apply { action.categories.split('|').filter { it.isNotBlank() }.forEach { add(it) } })
                    add("subcategories", JsonArray().apply { action.subcategories.split('|').filter { it.isNotBlank() }.forEach { add(it) } })
                    addProperty("categoryName", action.categoryName)
                    addProperty("createdAt", action.createdAt)
                    addProperty("isUnilateral", action.isUnilateral)
                    addProperty("bodyweightMode", action.bodyweightMode.lowercase())
                    addProperty("archived", action.archived)
                    action.deletedAt?.let { addProperty("deletedAt", it) }
                })
            }
        })
        data.add("fitness_templates", JsonArray().apply {
            templates.forEach { template ->
                val links = templateActions.filter { it.templateId == template.id }.sortedBy { it.position }
                val snapshotIds = dayTemplates.filter { it.name == template.name }.map { it.id }.toSet()
                val actionWeights = JsonObject()
                links.forEach { link ->
                    val action = actionMap[link.actionId] ?: return@forEach
                    val total = entries.filter { it.templateId in snapshotIds && it.actionId == action.id }.sumOf { entry ->
                        val mode = runCatching { BodyweightMode.valueOf(action.bodyweightMode) }.getOrElse { BodyweightMode.EXTERNAL }
                        TrainingRules.entryTotal(
                            Entry(entry.id, entry.actionId, runCatching { SetType.valueOf(entry.type) }.getOrElse { SetType.NORMAL },
                                entry.isPlaceholder, stagesByEntry[entry.id].orEmpty().map { Stage(it.id, it.position, it.reps, it.weightKg) }),
                            mode, action.isUnilateral
                        )
                    }
                    actionWeights.addProperty(action.name, TrainingRules.roundWeight(total))
                }
                add(JsonObject().apply {
                    addProperty("id", template.id)
                    addProperty("fitnoteId", template.id)
                    addProperty("name", template.name)
                    addProperty("color", template.color)
                    addProperty("isDeleted", template.deletedAt != null)
                    add("actions", JsonArray().apply { links.forEach { link -> actionMap[link.actionId]?.name?.let { add(it) } } })
                    add("actionOrder", JsonArray().apply { links.forEach { link -> actionMap[link.actionId]?.name?.let { add(it) } } })
                    add("actionSets", JsonObject().apply { links.forEach { link -> actionMap[link.actionId]?.name?.let { addProperty(it, link.targetSets) } } })
                    add("actionWeights", actionWeights)
                    addProperty("totalWeight", actionWeights.entrySet().sumOf { it.value.asDouble })
                })
            }
        })
        data.add("fitness_annivs", JsonArray().apply {
            anniversaries.forEach { a ->
                add(JsonObject().apply { addProperty("id", a.id); addProperty("title", a.title); addProperty("date", a.date); addProperty("showOnHome", a.showOnHome) })
            }
        })
        val dayData = JsonObject()
        days.sortedBy { it.date }.forEach { day ->
            val snapshots = dayTemplates.filter { it.date == day.date }.sortedBy { it.position }
            val dayEntries = entries.filter { it.date == day.date }
            val o = JsonObject()
            o.addProperty("color", day.color)
            if (day.isRestDay) o.addProperty("isRestDay", true)
            val tplObj = JsonObject()
            snapshots.forEach { snapshot ->
                val links = dayActions.filter { it.date == day.date && it.templateId == snapshot.id }.sortedBy { it.position }
                val weightsMap = JsonObject()
                links.forEach { link ->
                    val action = actionMap[link.actionId] ?: return@forEach
                    val total = dayEntries.filter { it.actionId == link.actionId && it.templateId == snapshot.id }.sumOf { entry ->
                        val mode = runCatching { BodyweightMode.valueOf(action.bodyweightMode) }.getOrElse { BodyweightMode.EXTERNAL }
                        TrainingRules.entryTotal(
                            Entry(entry.id, entry.actionId, runCatching { SetType.valueOf(entry.type) }.getOrElse { SetType.NORMAL }, entry.isPlaceholder,
                                stagesByEntry[entry.id].orEmpty().map { Stage(it.id, it.position, it.reps, it.weightKg) }), mode, action.isUnilateral
                        )
                    }
                    weightsMap.addProperty(action.name, TrainingRules.roundWeight(total))
                }
                tplObj.add(snapshot.name, JsonObject().apply {
                    addProperty("color", snapshot.color)
                    if (snapshot.isAerobic) addProperty("isAerobic", true)
                    add("actionOrder", JsonArray().apply { links.forEach { actionMap[it.actionId]?.name?.let { name -> add(name) } } })
                    add("actionWeights", weightsMap)
                    add("actionSets", JsonObject().apply { links.forEach { link -> actionMap[link.actionId]?.name?.let { addProperty(it, link.targetSets) } } })
                    addProperty("totalWeight", weightsMap.entrySet().sumOf { it.value.asDouble })
                })
            }
            o.add("templates", tplObj)
            val entObj = JsonObject()
            dayEntries.groupBy { it.actionId }.forEach { (actionId, list) ->
                val action = actionMap[actionId] ?: return@forEach
                entObj.add(action.name, JsonArray().apply {
                    list.sortedBy { it.position }.forEach { entry ->
                        add(JsonObject().apply {
                            addProperty("fitnoteId", entry.id)
                            addProperty("type", entry.type.lowercase())
                            addProperty("isPlaceholder", entry.isPlaceholder)
                            addProperty("createdAt", entry.createdAt)
                            addProperty("updatedAt", entry.updatedAt)
                            add("stages", JsonArray().apply {
                                stagesByEntry[entry.id].orEmpty().sortedBy { it.position }.forEach { stage ->
                                    add(JsonObject().apply { addProperty("reps", stage.reps); addProperty("weight", stage.weightKg) })
                                }
                            })
                        })
                    }
                })
            }
            o.add("entries", entObj)
            if (listOfNotNull(day.startedAt, day.lastActiveAt, day.finishedAt, day.reopenedAt).isNotEmpty()) {
                o.add("session", JsonObject().apply {
                    day.startedAt?.let { addProperty("startedAt", it) }
                    day.lastActiveAt?.let { addProperty("lastActiveAt", it) }
                    day.finishedAt?.let { addProperty("finishedAt", it) }
                    day.reopenedAt?.let { addProperty("reopenedAt", it) }
                })
            }
            dayData.add(day.date, o)
        }
        data.add("fitness_daydata", dayData)
        if (profile != null || weights.isNotEmpty()) {
            data.add("fitness_user_profile", JsonObject().apply {
                if (profile != null) {
                    addProperty("gender", profile.gender)
                    addProperty("birthDate", profile.birthYearMonth)
                    addProperty("height", profile.heightCm)
                    addProperty("weight", profile.weightKg)
                    addProperty("activityFactor", profile.activityFactor)
                }
                add("weightHistory", JsonArray().apply { weights.forEach { w -> add(JsonObject().apply { addProperty("date", w.date); addProperty("weight", w.weightKg) }) } })
            })
        }
        root.add("data", data)
        return gson.toJson(root)
    }

    private fun normalizeType(raw: String): String = when (raw.lowercase()) {
        "drop", "dropset", "递减" -> "DROP"
        "pause", "rest_pause", "restpause", "暂停" -> "REST_PAUSE"
        "compound", "超级组", "复合" -> "COMPOUND"
        else -> "NORMAL"
    }
    private fun normalizeMode(raw: String): String = when (raw.lowercase()) {
        "bodyweight", "self", "自重" -> "BODYWEIGHT"
        "assisted", "assist", "辅助" -> "ASSISTED"
        "weighted", "负重自重" -> "WEIGHTED"
        else -> "EXTERNAL"
    }
    private fun normalizeGender(raw: String): String = when (raw.lowercase()) {
        "male", "男", "m" -> "male"
        "female", "女", "f" -> "female"
        else -> ""
    }
    private fun listValues(el: JsonElement?): List<String> {
        if (el == null || el.isJsonNull) return emptyList()
        if (el.isJsonPrimitive) return listOf(el.asString).filter { it.isNotBlank() }
        if (el.isJsonArray) return el.asJsonArray.flatMap { child ->
            when {
                child.isJsonPrimitive -> listOf(child.asString)
                child.isJsonObject -> listOfNotNull(child.asJsonObject.str("name").takeIf { it.isNotBlank() })
                else -> emptyList()
            }
        }
        return emptyList()
    }
    private fun stable(prefix: String, raw: String): String = if (raw.startsWith(prefix)) raw else prefix + runCatching {
        if (raw.all { it.isLetterOrDigit() || it in "-_:" } && raw.length < 80) raw else hash(raw)
    }.getOrThrow()
    private fun hash(text: String): String = MessageDigest.getInstance("SHA-256")
        .digest(text.toByteArray()).take(8).joinToString("") { "%02x".format(it) }
}

private fun JsonObject.valueOrNull(name: String): JsonElement? = get(name)?.takeUnless { it.isJsonNull }
private fun JsonObject.str(name: String): String = valueOrNull(name)?.takeIf { it.isJsonPrimitive }?.asString.orEmpty()
private fun JsonObject.int(name: String): Int? = valueOrNull(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString.toDouble().toInt() }.getOrNull() }
private fun JsonObject.long(name: String): Long? = valueOrNull(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString.toDouble().toLong() }.getOrNull() }
private fun JsonObject.number(name: String): Double? = valueOrNull(name)?.takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString.toDouble() }.getOrNull() }
private fun JsonObject.bool(name: String): Boolean = boolOr(name, false)
private fun JsonObject.boolOr(name: String, default: Boolean): Boolean = valueOrNull(name)?.takeIf { it.isJsonPrimitive }?.asString?.toBooleanStrictOrNull() ?: default
private fun JsonObject.obj(name: String): JsonObject? = valueOrNull(name)?.takeIf { it.isJsonObject }?.asJsonObject
private fun JsonObject.arr(name: String): JsonArray = valueOrNull(name)?.takeIf { it.isJsonArray }?.asJsonArray ?: JsonArray()
private fun JsonElement.stringOrNull(): String? = takeIf { it.isJsonPrimitive }?.asString
private fun JsonElement.numberOrNull(): Double? = takeIf { it.isJsonPrimitive }?.let { runCatching { it.asString.toDouble() }.getOrNull() }
