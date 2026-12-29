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
    val summary: BackupSummary,
    val preferences: TrainingPreferencesEntity? = null,
    val categories: List<CategoryEntity> = emptyList(),
    val subcategories: List<SubcategoryEntity> = emptyList(),
    val actionCategories: List<ActionCategoryEntity> = emptyList(),
    val actionSubcategories: List<ActionSubcategoryEntity> = emptyList(),
    val plan: PlanEntity? = null,
    val planSlots: List<PlanSlotEntity> = emptyList(),
    val statConfig: StatConfigEntity? = null,
    val statBaselines: List<StatBaselineEntity> = emptyList()
)

object BackupFormat {
    // 紧凑 JSON：备份体积可减少约一半以上，解析结果完全一致，旧版解析器也能正常读取。
    private val gson = GsonBuilder().serializeNulls().create()
    private val supportedDayKeys = setOf("templates", "actions", "entries", "color", "isRestDay", "session", "restReason")
    private val deprecatedSettingKeys = setOf("autoStartTimer", "heavyTimerDuration", "lightTimerDuration")
    private val defaultStatRanges = linkedMapOf(
        "chest" to (10.0 to 20.0), "back" to (12.0 to 32.0), "legs" to (10.0 to 24.0),
        "glutes" to (8.0 to 24.0), "abs" to (6.0 to 18.0), "front_delt" to (0.0 to 6.0), "side_delt" to (8.0 to 20.0),
        "rear_delt" to (6.0 to 14.0), "biceps" to (6.0 to 18.0), "triceps" to (6.0 to 18.0)
    )
    private val legacyActionCategories = mapOf("core" to "abs", "cardio" to "abs", "other" to "abs")

    fun parse(text: String): ParsedBackup {
        BackupTextSize.requireWithinLimit(text)
        val root = try { JsonParser.parseString(text).asJsonObject } catch (_: Exception) { error("文件不是有效的 JSON") }
        require(root.str("version") == "1.0") { "仅支持版本 1.0 的 FitNote 备份" }
        val data = root.obj("data") ?: error("备份缺少 data")
        validateSupportedContainers(data)
        val warnings = linkedSetOf<String>()
        val explicitCategories = parseCategories(data)
        val categories = explicitCategories.ifEmpty { CategoryService.DEFAULT_CATEGORIES }
        val subcategories = if (explicitCategories.isEmpty()) {
            CategoryService.DEFAULT_SUBCATEGORIES
        } else {
            parseSubcategories(data, categories)
        }
        val actions = data.arr("fitness_actions").mapNotNull(::parseAction).distinctBy { it.id }.toMutableList()
        val byName = actions.associateBy { it.name }.toMutableMap()
        val actionCategories = parseActionCategories(data, actions)
        val actionSubcategories = parseActionSubcategories(data, actions)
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
        var rawDayKeys = 0
        var archived = 0
        data.obj("fitness_daydata")?.entrySet()?.forEach { (date, raw) ->
            if (!Regex("\\d{4}-\\d{2}-\\d{2}").matches(date)) return@forEach
            if (!raw.isJsonObject) error("日期 $date 的训练数据格式损坏")
            rawDayKeys++
            val day = raw.asJsonObject
            (day.keySet() - supportedDayKeys).forEach { if (it !in setOf("totalWeight", "actionWeights", "finishedAt", "timestamp")) warnings += it }
            val isRest = day.bool("isRestDay")
            val dayTemplates = day.obj("templates")
            val dayEntries = day.obj("entries")
            val explicitRestReason = day.str("restReason")
            val encodedRestReason = if (isRest && explicitRestReason.isBlank()) restReasonFromTemplate(dayTemplates) else ""
            val restReason = explicitRestReason.ifBlank { encodedRestReason }
            val hasRealContent = isRest || dayTemplates?.size()?.let { it > 0 } == true || dayEntries?.size()?.let { it > 0 } == true
            if (!hasRealContent) { ignoredDays++; return@forEach }
            val session = day.obj("session")
            days += DayEntity(
                date = date,
                isRestDay = isRest,
                color = day.str("color"),
                restReason = restReason,
                startedAt = session?.long("startedAt"),
                lastActiveAt = session?.long("lastActiveAt"),
                finishedAt = session?.long("finishedAt"),
                reopenedAt = session?.long("reopenedAt")
            )
            dayTemplates?.entrySet()?.forEachIndexed { templateIndex, (name, value) ->
                if (!value.isJsonObject) return@forEachIndexed
                if (isRest && name == encodedRestReason) return@forEachIndexed
                val tpl = value.asJsonObject
                val snapshotId = "s:${date}:${hash(name)}:$templateIndex"
                val aerobic = tpl.bool("isAerobic")
                snapshots += DayTemplateEntity(
                    snapshotId, date, name, tpl.str("color").ifBlank { day.str("color") }, templateIndex, aerobic,
                    if (aerobic) tpl.number("totalWeight")?.takeIf { it >= 0 } ?: 0.0 else null
                )
                val order = tpl.arr("actionOrder").mapNotNull { it.stringOrNull() }
                    .ifEmpty { tpl.obj("actionWeights")?.keySet()?.toList().orEmpty() }
                    .ifEmpty { tpl.arr("actions").mapNotNull { it.stringOrNull() }.orEmpty() }
                val targetMap = tpl.obj("actionSets")
                val removed = tpl.arr("fitnoteRemovedActions").mapNotNull { value ->
                    value.takeIf { it.isJsonObject }?.asJsonObject?.let { item ->
                        val name = item.str("name")
                        if (name.isBlank()) null else name to (item.int("targetSets") ?: 0)
                    }
                }
                val removedNames = removed.mapTo(mutableSetOf()) { it.first }
                val activeOrder = order.filter { it !in removedNames }
                activeOrder.forEachIndexed { index, actionName ->
                    val action = ensureAction(actionName, byName, actions)
                    if (action.archived) archived++
                    val targets = targetMap?.get(actionName)?.numberOrNull()?.toInt()
                        ?: dayEntries?.get(actionName)?.takeIf { it.isJsonArray }?.asJsonArray?.size()
                        ?: 0
                    dayActions += DayActionEntity(date, snapshotId, action.id, index, targets.coerceAtLeast(0))
                }
                removed.filter { it.first !in activeOrder }.forEachIndexed { index, (actionName, targetSets) ->
                    val action = ensureAction(actionName, byName, actions)
                    if (action.archived) archived++
                    dayActions += DayActionEntity(
                        date = date,
                        templateId = snapshotId,
                        actionId = action.id,
                        position = activeOrder.size + index,
                        targetSets = targetSets.coerceAtLeast(0),
                        included = false
                    )
                }
            }
            // Group entries belong to strength snapshots. A later aerobic snapshot on
            // the same day must not turn restored strength sets into non-strength facts.
            val primaryTemplate = snapshots.lastOrNull { it.date == date && !it.isAerobic }
                ?: snapshots.lastOrNull { it.date == date }
            dayEntries?.entrySet()?.forEach { (actionName, rawEntries) ->
                if (!rawEntries.isJsonArray) return@forEach
                val action = ensureAction(actionName, byName, actions)
                if (action.archived) archived++
                rawEntries.asJsonArray.forEachIndexed { index, value ->
                    if (!value.isJsonObject) return@forEachIndexed
                    val obj = value.asJsonObject
                    val entryId = obj.str("fitnoteId").ifBlank { "e:${date}:${hash(actionName)}:$index" }
                    val isPlaceholder = obj.bool("isPlaceholder")
                    val rawMode = obj.str("mode").trim()
                    entries += EntryEntity(
                        id = entryId, date = date, templateId = primaryTemplate?.id, actionId = action.id,
                        position = index, type = normalizeType(obj.str("type")), isPlaceholder = isPlaceholder,
                        createdAt = obj.long("createdAt") ?: session?.long("startedAt") ?: 0,
                        updatedAt = obj.long("updatedAt") ?: session?.long("lastActiveAt") ?: 0,
                        side = TrainingRules.normalizeSide(obj.str("side")),
                        mode = rawMode.takeIf { it.isNotEmpty() }?.let(::normalizeMode)?.takeIf { it != "EXTERNAL" || rawMode.equals("external", true) }
                    )
                    if (!isPlaceholder) {
                        explicitStageCount += obj.arr("stages").size()
                        val parsedStages = parseStages(obj)
                        parsedStages.forEachIndexed { stageIndex, stage ->
                            stages += StageEntity("${entryId}:g:$stageIndex", entryId, stageIndex, stage.first, stage.second)
                        }
                    }
                }
            }
        }
        val profileObject = parseEmbeddedObject(data.get("fitness_user_profile"), "fitness_user_profile")
        val profile = parseProfile(profileObject)
        val weights = parseWeights(profileObject)
        val anniversaries = data.arr("fitness_annivs").mapIndexedNotNull { index, value ->
            val o = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
            val title = o.str("title").ifBlank { o.str("name") }
            val date = normalizeAnniversaryDate(o.str("date").ifBlank { o.str("anniversaryDate") })
            if (title.isBlank() || date == null) null
            else AnniversaryEntity(o.str("id").ifBlank { "n:${hash(title + date)}:$index" }, title, date, o.boolOr("showOnHome", true))
        }
        val settings = data.obj("fitness_day_settings") ?: data.obj("fitness_settings")
        val parsedSettings = parseTrainingSettings(settings, templates, warnings)
        val parsedStats = parseStatConfig(data.get("training_stat_config"))
        return ParsedBackup(
            actions.distinctBy { it.id }, templates, templateActions.distinctBy { it.templateId + it.actionId },
            days.distinctBy { it.date }, snapshots, dayActions.distinctBy { it.date + it.templateId + it.actionId },
            entries.distinctBy { it.id }, stages.distinctBy { it.id }, profile, weights, anniversaries,
            parsedSettings.preferences?.let { it.themeMode == "dark" },
            BackupSummary(days.size, actions.count { !it.archived && it.deletedAt == null }, templates.size,
                entries.size, explicitStageCount, actions.count { it.archived }, ignoredDays,
                warnings.toList(), root.str("backupType") != "incremental", rawDayKeys),
            preferences = parsedSettings.preferences,
            categories = categories.distinctBy { it.id },
            subcategories = subcategories.distinctBy { it.categoryId + it.id },
            actionCategories = actionCategories.distinctBy { it.actionId + it.categoryId },
            actionSubcategories = actionSubcategories.distinctBy { it.actionId + ":" + it.categoryId + ":" + it.subcategoryId },
            plan = parsedSettings.plan,
            planSlots = parsedSettings.planSlots,
            statConfig = parsedStats.first,
            statBaselines = parsedStats.second
        )
    }

    private data class ParsedTrainingSettings(
        val preferences: TrainingPreferencesEntity?,
        val plan: PlanEntity?,
        val planSlots: List<PlanSlotEntity>
    )

    private fun validateSupportedContainers(data: JsonObject) {
        listOf("fitness_categories", "fitness_actions", "fitness_templates", "fitness_annivs").forEach { name ->
            val value = data.valueOrNull(name)
            if (value != null && !value.isJsonArray) error("$name 格式损坏")
        }
        listOf("fitness_daydata", "fitness_day_settings", "fitness_settings").forEach { name ->
            val value = data.valueOrNull(name)
            if (value != null && !value.isJsonObject) error("$name 格式损坏")
        }
        data.valueOrNull("fitness_user_profile")?.let { value ->
            if (!value.isJsonObject && !value.isJsonPrimitive) error("fitness_user_profile 格式损坏")
        }
    }

    private fun parseEmbeddedObject(element: JsonElement?, name: String): JsonObject? {
        if (element == null || element.isJsonNull) return null
        if (element.isJsonObject) return element.asJsonObject
        if (element.isJsonPrimitive) {
            return runCatching { JsonParser.parseString(element.asString).asJsonObject }.getOrNull()
                ?: error("$name 格式损坏")
        }
        error("$name 格式损坏")
    }

    private fun parseCategories(data: JsonObject): List<CategoryEntity> =
        data.arr("fitness_categories").mapIndexedNotNull { index, value ->
            val o = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
            val name = o.str("name").trim()
            if (name.isBlank()) return@mapIndexedNotNull null
            CategoryEntity(
                id = o.str("id").ifBlank { stable("c:", name) },
                name = name,
                isDefault = o.boolOr("isDefault", false),
                position = o.int("order") ?: index
            )
        }

    private fun parseSubcategories(data: JsonObject, categories: List<CategoryEntity>): List<SubcategoryEntity> {
        val known = categories.associateBy { it.id }
        return data.arr("fitness_categories").flatMap { value ->
            val o = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@flatMap emptyList()
            val categoryId = o.str("id").ifBlank { stable("c:", o.str("name").trim()) }
            if (categoryId !in known) emptyList() else o.arr("subcategories").mapIndexedNotNull { index, subValue ->
                val sub = subValue.takeIf { it.isJsonObject }?.asJsonObject ?: return@mapIndexedNotNull null
                val name = sub.str("name").trim()
                if (name.isBlank()) return@mapIndexedNotNull null
                SubcategoryEntity(categoryId, sub.str("id").ifBlank { stable("sub:", categoryId + ":" + name) }, name, index)
            }
        }
    }

    private fun parseActionCategories(data: JsonObject, actions: List<ActionEntity>): List<ActionCategoryEntity> {
        val rawActions = data.arr("fitness_actions")
        return actions.flatMap { action ->
            val raw = rawActions.firstOrNull {
                it.isJsonObject && actionId(it.asJsonObject, it.asJsonObject.str("name").trim()) == action.id
            }?.asJsonObject ?: return@flatMap emptyList()
            actionCategoryIds(raw).map { ActionCategoryEntity(action.id, it) }
        }
    }

    private fun parseActionSubcategories(data: JsonObject, actions: List<ActionEntity>): List<ActionSubcategoryEntity> {
        val rawActions = data.arr("fitness_actions")
        return actions.flatMap { action ->
            val raw = rawActions.firstOrNull {
                it.isJsonObject && actionId(it.asJsonObject, it.asJsonObject.str("name").trim()) == action.id
            }?.asJsonObject ?: return@flatMap emptyList()
            val categoryIds = actionCategoryIds(raw)
            val map = raw.obj("subcategories")
            if (map != null) {
                map.entrySet().flatMap { (categoryId, values) ->
                    subcategoryIds(values).map { ActionSubcategoryEntity(action.id, categoryId, it) }
                }
            } else {
                val primary = categoryIds.firstOrNull() ?: return@flatMap emptyList()
                subcategoryIds(raw.get("subcategories")).map { ActionSubcategoryEntity(action.id, primary, it) }
            }
        }
    }

    private fun actionCategoryIds(action: JsonObject): List<String> =
        listValues(action.get("categories")).ifEmpty {
            listOfNotNull(action.str("categoryName").takeIf { it.isNotBlank() })
        }.map { legacyActionCategories[it] ?: it }.distinct()

    private fun subcategoryIds(element: JsonElement?): List<String> {
        if (element == null || element.isJsonNull) return emptyList()
        if (element.isJsonPrimitive) return listOf(element.asString).filter { it.isNotBlank() }
        if (!element.isJsonArray) return emptyList()
        return element.asJsonArray.mapNotNull { child ->
            when {
                child.isJsonPrimitive -> child.asString.takeIf { it.isNotBlank() }
                child.isJsonObject -> child.asJsonObject.str("id").ifBlank { child.asJsonObject.str("name") }.takeIf { it.isNotBlank() }
                else -> null
            }
        }
    }

    private fun restReasonFromTemplate(templates: JsonObject?): String {
        if (templates == null || templates.size() != 1) return ""
        val entry = templates.entrySet().single()
        val template = entry.value.takeIf { it.isJsonObject }?.asJsonObject ?: return ""
        val actionOrder = template.arr("actionOrder").size()
        val actions = template.arr("actions").size()
        val weights = template.obj("actionWeights")?.size() ?: 0
        return entry.key.takeIf { actionOrder == 0 && actions == 0 && weights == 0 }.orEmpty()
    }

    private fun parseTrainingSettings(
        settings: JsonObject?,
        templates: List<TemplateEntity>,
        warnings: MutableSet<String>
    ): ParsedTrainingSettings {
        if (settings == null) return ParsedTrainingSettings(null, null, emptyList())
        deprecatedSettingKeys.filterTo(warnings) { settings.has(it) }
        val theme = if (settings.has("isDarkMode")) {
            if (settings.boolOr("isDarkMode", false)) "dark" else "light"
        } else {
            "dark"
        }
        val idle = TrainingRules.normalizeIdleMinutes(settings.int("idleMinutes") ?: TrainingRules.DEFAULT_IDLE_MINUTES)
        val preferences = TrainingPreferencesEntity(
            themeMode = theme,
            defaultRestSeconds = 90,
            autoFill = settings.boolOr("autoFillData", false),
            entryOrder = if (settings.boolOr("weightFirst", false)) "repsFirst" else "weightFirst",
            showTodayEntry = settings.boolOr("todayTrainBtnVisible", true),
            showQuickWeightEntry = settings.boolOr("fitnoteQuickWeightEntry", false) &&
                settings.boolOr("todayTrainBtnVisible", true),
            glassAutoDegrade = true,
            bubbleFill = settings.boolOr("bubbleFill", true),
            liquidGlassEnabled = settings.boolOr("liquidGlassEnabled", false),
            idleMinutes = idle,
            autoStartRest = settings.boolOr("fitnoteAutoStartRest", true),
            chestBackLegRestSeconds = settings.int("fitnoteRestChestBackLeg") ?: 180,
            shoulderArmRestSeconds = settings.int("fitnoteRestShoulderArm") ?: 120,
            absRestSeconds = settings.int("fitnoteRestAbs") ?: 60,
            sideRestEnabled = settings.boolOr("fitnoteSideRestEnabled", false),
            sideRestSeconds = (settings.int("fitnoteSideRestSeconds") ?: 60).coerceIn(15, 120),
            timerSound = TimerSound.fromKey(settings.str("fitnoteTimerSound")).key
        )
        val splitValue = settings.valueOrNull("splitPlan")
        if (splitValue != null && !splitValue.isJsonObject) error("fitness_day_settings.splitPlan 格式损坏")
        val split = splitValue?.asJsonObject ?: return ParsedTrainingSettings(preferences, null, emptyList())
        val cycleValue = split.valueOrNull("cycleDays")
        if (cycleValue != null && !cycleValue.isJsonArray) error("splitPlan.cycleDays 格式损坏")
        val weekValue = split.valueOrNull("weekPlan")
        if (weekValue != null && !weekValue.isJsonArray) error("splitPlan.weekPlan 格式损坏")
        val mode = if (split.str("mode").equals("week", true) || split.str("mode").equals("weekly", true)) "weekly" else "cycle"
        val cycle = cycleValue?.asJsonArray ?: JsonArray()
        val week = split.valueOrNull("weekPlan")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: JsonArray().apply { repeat(7) { add(JsonObject().apply { add("template", JsonNull.INSTANCE); addProperty("enabled", false) }) } }
        val slots = mutableListOf<PlanSlotEntity>()
        cycle.forEachIndexed { index, value -> slots += parsePlanSlot("cycle", index, value, templates) }
        week.forEachIndexed { index, value -> slots += parsePlanSlot("weekly", index, value, templates) }
        val plan = PlanEntity(
            enabled = split.boolOr("enabled", false),
            mode = mode,
            cycleLength = cycle.size(),
            startOffset = split.int("startOffset") ?: 0,
            lastActiveDate = split.str("lastActiveDate")
        )
        return ParsedTrainingSettings(preferences, plan, slots.distinctBy { it.mode to it.dayIndex })
    }

    private fun parsePlanSlot(mode: String, index: Int, value: JsonElement, templates: List<TemplateEntity>): PlanSlotEntity {
        val o = value.takeIf { it.isJsonObject }?.asJsonObject ?: JsonObject()
        val name = o.str("template").trim()
        return PlanSlotEntity(
            mode = mode,
            dayIndex = index,
            position = index,
            enabled = o.boolOr("enabled", false),
            templateId = templates.firstOrNull { it.name == name }?.id,
            templateName = name
        )
    }

    private fun parseStatConfig(element: JsonElement?): Pair<StatConfigEntity?, List<StatBaselineEntity>> {
        if (element == null || element.isJsonNull) return null to emptyList()
        val raw = when {
            element.isJsonObject -> element.asJsonObject
            element.isJsonPrimitive -> runCatching { JsonParser.parseString(element.asString).asJsonObject }.getOrNull()
                ?: error("training_stat_config 格式损坏")
            else -> error("training_stat_config 格式损坏")
        }
        val version = raw.int("version")
        val ranges = defaultStatRanges.mapValuesTo(linkedMapOf()) { it.value }
        raw.obj("customRanges")?.entrySet()?.forEach { (id, value) ->
            if (id !in defaultStatRanges) return@forEach
            val range = value.takeIf { it.isJsonObject }?.asJsonObject ?: return@forEach
            val rawLow = range.number("low")?.takeIf { it.isFinite() && it >= 0 } ?: return@forEach
            val rawHigh = range.number("high")?.takeIf { it.isFinite() && it >= 0 } ?: return@forEach
            val divisor = if (version == 2) 1.0 else 2.0
            val low = kotlin.math.floor(rawLow / divisor + 0.5)
            val high = kotlin.math.floor(rawHigh / divisor + 0.5)
            ranges[id] = minOf(low, high) to maxOf(low, high)
        }
        val config = StatConfigEntity(adaptive = raw.boolOr("adaptive", false), sourceVersion = if (version == 2) 2 else 1)
        return config to ranges.map { (id, range) -> StatBaselineEntity(id, range.first, range.second) }
    }

    private fun parseAction(el: JsonElement): ActionEntity? {
        if (!el.isJsonObject) return null
        val o = el.asJsonObject
        val name = o.str("name").trim()
        if (name.isEmpty()) return null
        val categories = actionCategoryIds(o)
        val subcategories = o.obj("subcategories")?.entrySet()?.flatMap { (categoryId, values) ->
            subcategoryIds(values).map { "$categoryId:$it" }
        }.orEmpty()
        val legacyUnilateral = o.bool("isUnilateral")
        // 旧备份没有 recordMode：勾过单侧的按单侧计重×2，没勾的按常规。
        val recordMode = ActionRecordMode.resolve(o.str("recordMode"), legacyUnilateral)
        return ActionEntity(
            id = actionId(o, name),
            name = name,
            categories = categories.joinToString("|"),
            subcategories = subcategories.joinToString("|"),
            categoryName = o.str("categoryName").ifBlank { categories.firstOrNull().orEmpty() },
            createdAt = o.long("createdAt") ?: 0,
            isUnilateral = recordMode.doublesWholeEntryVolume,
            recordMode = recordMode.key,
            bodyweightMode = normalizeMode(o.str("bodyweightMode")),
            deletedAt = o.long("deletedAt"), archived = o.bool("archived")
        )
    }

    private fun actionId(action: JsonObject, name: String): String {
        val rawId = action.str("fitnoteId").ifBlank { action.str("id") }
        return stable("a:", rawId.ifBlank { "name:$name" })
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
        // 原 uni-app 备份里 actions 才是模板当前选中的动作；actionOrder 可能是历史遗留顺序，
        // 与 actions 不一致（例如腿腹模板的 actionOrder 是手臂动作）。优先读 actions。
        val order = o.arr("actions").mapNotNull { it.stringOrNull() }
            .ifEmpty { o.arr("actionOrder").mapNotNull { it.stringOrNull() } }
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
            activityFactor = o.number("activityFactor") ?: 1.2,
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
        weights: List<WeightRecordEntity>, anniversaries: List<AnniversaryEntity>, backupType: String = "full",
        preferences: TrainingPreferencesEntity? = null,
        categories: List<CategoryEntity> = emptyList(),
        subcategories: List<SubcategoryEntity> = emptyList(),
        actionCategories: List<ActionCategoryEntity> = emptyList(),
        actionSubcategories: List<ActionSubcategoryEntity> = emptyList(),
        plan: PlanEntity? = null,
        planSlots: List<PlanSlotEntity> = emptyList(),
        statConfig: StatConfigEntity? = null,
        statBaselines: List<StatBaselineEntity> = emptyList()
    ): String {
        val actionMap = actions.associateBy { it.id }
        val stagesByEntry = stages.groupBy { it.entryId }
        val root = JsonObject()
        root.addProperty("version", "1.0")
        root.addProperty("backupType", backupType)
        root.addProperty("backupTime", System.currentTimeMillis())
        val data = JsonObject()
        if (categories.isNotEmpty()) {
            data.add("fitness_categories", JsonArray().apply {
                categories.sortedBy { it.position }.forEach { category ->
                    add(JsonObject().apply {
                        addProperty("id", category.id)
                        addProperty("name", category.name)
                        addProperty("isDefault", category.isDefault)
                        addProperty("order", category.position)
                        add("subcategories", JsonArray().apply {
                            subcategories.filter { it.categoryId == category.id }.sortedBy { it.position }.forEach { sub ->
                                add(JsonObject().apply { addProperty("id", sub.id); addProperty("name", sub.name) })
                            }
                        })
                    })
                }
            })
        }
        data.add("fitness_actions", JsonArray().apply {
            actions.forEach { action ->
                val categoryIds = actionCategories.filter { it.actionId == action.id }.map { it.categoryId }
                    .ifEmpty { action.categories.split('|').filter { it.isNotBlank() } }
                val selectedSubcategories = actionSubcategories.filter { it.actionId == action.id }
                add(JsonObject().apply {
                    addProperty("id", action.id)
                    addProperty("fitnoteId", action.id)
                    addProperty("name", action.name)
                    add("categories", JsonArray().apply { categoryIds.forEach { add(it) } })
                    add("subcategories", JsonObject().apply {
                        selectedSubcategories.groupBy { it.categoryId }.forEach { (categoryId, refs) ->
                            add(categoryId, JsonArray().apply { refs.forEach { add(it.subcategoryId) } })
                        }
                    })
                    addProperty("categoryName", action.categoryName)
                    addProperty("createdAt", action.createdAt)
                    addProperty("isUnilateral", action.resolvedRecordMode().doublesWholeEntryVolume)
                    addProperty("recordMode", action.resolvedRecordMode().key)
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
                        val mode = TrainingRules.entryMode(entry.mode, action.bodyweightMode)
                        TrainingRules.entryTotal(
                            Entry(entry.id, entry.actionId, runCatching { SetType.valueOf(entry.type) }.getOrElse { SetType.NORMAL },
                                entry.isPlaceholder, stagesByEntry[entry.id].orEmpty().map { Stage(it.id, it.position, it.reps, it.weightKg) },
                                side = TrainingRules.normalizeSide(entry.side), mode = mode),
                            mode, action.resolvedRecordMode().doublesWholeEntryVolume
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
        if (preferences != null) {
            data.add("fitness_day_settings", JsonObject().apply {
                addProperty("isDarkMode", preferences.themeMode == "dark")
                addProperty("autoFillData", preferences.autoFill)
                addProperty("bubbleFill", preferences.bubbleFill)
                addProperty("weightFirst", preferences.entryOrder == "repsFirst")
                addProperty("idleMinutes", preferences.idleMinutes)
                addProperty("todayTrainBtnVisible", preferences.showTodayEntry)
                addProperty("fitnoteQuickWeightEntry", preferences.showQuickWeightEntry)
                addProperty("liquidGlassEnabled", preferences.liquidGlassEnabled)
                addProperty("fitnoteAutoStartRest", preferences.autoStartRest)
                addProperty("fitnoteRestChestBackLeg", preferences.chestBackLegRestSeconds)
                addProperty("fitnoteRestShoulderArm", preferences.shoulderArmRestSeconds)
                addProperty("fitnoteRestAbs", preferences.absRestSeconds)
                addProperty("fitnoteSideRestEnabled", preferences.sideRestEnabled)
                addProperty("fitnoteSideRestSeconds", preferences.sideRestSeconds)
                addProperty("fitnoteTimerSound", preferences.timerSound)
                if (plan != null) {
                    val templateMap = templates.associateBy { it.id }
                    val cycleCount = maxOf(
                        plan.cycleLength,
                        planSlots.filter { it.mode == "cycle" }.maxOfOrNull { it.dayIndex + 1 } ?: 0
                    )
                    fun dayArray(mode: String, count: Int) = JsonArray().apply {
                        repeat(count) { index ->
                            val slot = planSlots.firstOrNull { it.mode == mode && it.dayIndex == index }
                            add(JsonObject().apply {
                                val name = slot?.let { it.templateName.ifBlank { templateMap[it.templateId]?.name.orEmpty() } }.orEmpty()
                                if (name.isBlank()) add("template", JsonNull.INSTANCE) else addProperty("template", name)
                                addProperty("enabled", slot?.enabled ?: false)
                            })
                        }
                    }
                    add("splitPlan", JsonObject().apply {
                        addProperty("enabled", plan.enabled)
                        addProperty("mode", if (plan.mode == "weekly") "week" else "cycle")
                        add("cycleDays", dayArray("cycle", cycleCount))
                        add("weekPlan", dayArray("weekly", 7))
                        addProperty("startOffset", plan.startOffset)
                        addProperty("lastActiveDate", plan.lastActiveDate)
                    })
                }
            })
        }
        if (statConfig != null) {
            val ranges = statBaselines.associateBy { it.bodyPartId }
            data.add("training_stat_config", JsonObject().apply {
                addProperty("adaptive", statConfig.adaptive)
                add("customRanges", JsonObject().apply {
                    defaultStatRanges.keys.forEach { id ->
                        val fallback = defaultStatRanges.getValue(id)
                        val range = ranges[id]
                        add(id, JsonObject().apply {
                            addProperty("low", range?.low ?: fallback.first)
                            addProperty("high", range?.high ?: fallback.second)
                        })
                    }
                })
                addProperty("version", 2)
            })
        }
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
                val allLinks = dayActions
                    .filter { it.date == day.date && it.templateId == snapshot.id }
                    .sortedBy { it.position }
                val links = allLinks.filter { it.included }
                val weightsMap = JsonObject()
                links.forEach { link ->
                    val action = actionMap[link.actionId] ?: return@forEach
                    val total = dayEntries.filter { it.actionId == link.actionId && it.templateId == snapshot.id }.sumOf { entry ->
                        val mode = TrainingRules.entryMode(entry.mode, action.bodyweightMode)
                        TrainingRules.entryTotal(
                            Entry(entry.id, entry.actionId, runCatching { SetType.valueOf(entry.type) }.getOrElse { SetType.NORMAL }, entry.isPlaceholder,
                                stagesByEntry[entry.id].orEmpty().map { Stage(it.id, it.position, it.reps, it.weightKg) },
                                side = TrainingRules.normalizeSide(entry.side), mode = mode), mode, action.resolvedRecordMode().doublesWholeEntryVolume
                        )
                    }
                    weightsMap.addProperty(action.name, TrainingRules.roundWeight(total))
                }
                tplObj.add(snapshot.name, JsonObject().apply {
                    addProperty("color", snapshot.color)
                    if (snapshot.isAerobic) addProperty("isAerobic", true)
                    add("actionOrder", JsonArray().apply { links.forEach { actionMap[it.actionId]?.name?.let { name -> add(name) } } })
                    if (snapshot.isAerobic) add("actionWeights", JsonObject()) else add("actionWeights", weightsMap)
                    add("actionSets", JsonObject().apply { links.forEach { link -> actionMap[link.actionId]?.name?.let { addProperty(it, link.targetSets) } } })
                    val removed = allLinks.filterNot { it.included }
                    if (removed.isNotEmpty()) {
                        add("fitnoteRemovedActions", JsonArray().apply {
                            removed.forEach { link ->
                                actionMap[link.actionId]?.name?.let { name ->
                                    add(JsonObject().apply {
                                        addProperty("name", name)
                                        addProperty("targetSets", link.targetSets)
                                    })
                                }
                            }
                        })
                    }
                    addProperty("totalWeight", if (snapshot.isAerobic) snapshot.aerobicMinutes ?: 0.0 else weightsMap.entrySet().sumOf { it.value.asDouble })
                })
            }
            if (day.isRestDay) {
                if (snapshots.isEmpty()) {
                    tplObj.add(day.restReason.ifBlank { "休息" }, JsonObject().apply {
                        addProperty("totalWeight", 0.0)
                        add("actionWeights", JsonObject())
                    })
                } else if (day.restReason.isNotBlank()) {
                    o.addProperty("restReason", day.restReason)
                }
            }
            o.add("templates", tplObj)
            val entObj = JsonObject()
            dayEntries.groupBy { it.actionId }.forEach { (actionId, list) ->
                val action = actionMap[actionId] ?: return@forEach
                entObj.add(action.name, JsonArray().apply {
                    list.sortedBy { it.position }.forEach { entry ->
                        add(JsonObject().apply {
                            addProperty("fitnoteId", entry.id)
                            if (!entry.type.equals("normal", ignoreCase = true)) {
                                addProperty("type", entry.type.lowercase())
                            }
                            if (entry.isPlaceholder) addProperty("isPlaceholder", true)
                            // 新增字段为可选：只有单边休息记录或逐组切过模式时才写出，旧版本解析器会忽略。
                            TrainingRules.normalizeSide(entry.side)?.let { addProperty("side", it) }
                            entry.mode?.takeIf { it.isNotBlank() }?.let { addProperty("mode", it.uppercase()) }
                            if (entry.createdAt != 0L || day.startedAt != null) {
                                addProperty("createdAt", entry.createdAt)
                            }
                            if (entry.updatedAt != 0L || day.lastActiveAt != null) {
                                addProperty("updatedAt", entry.updatedAt)
                            }
                            if (!entry.isPlaceholder) {
                                add("stages", JsonArray().apply {
                                    stagesByEntry[entry.id].orEmpty().sortedBy { it.position }.forEach { stage ->
                                        add(JsonObject().apply { addProperty("reps", stage.reps); addProperty("weight", stage.weightKg) })
                                    }
                                })
                            }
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
        return gson.toJson(root).also { BackupTextSize.requireWithinLimit(it) }
    }

    /** Accepts the original app's anniversary formats: 2024.10.10, 2024/1/5, 2024-10-10, 2024年10月10日. */
    internal fun normalizeAnniversaryDate(raw: String): String? {
        val text = raw.trim()
            .replace('年', '-').replace('月', '-').replace('日', ' ')
            .replace('.', '-').replace('/', '-')
            .trim()
            .trimEnd('-')
            .trim()
        val match = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})(?:[\\sT].*)?$").matchEntire(text) ?: return null
        val year = match.groupValues[1].toIntOrNull() ?: return null
        val month = match.groupValues[2].toIntOrNull() ?: return null
        val day = match.groupValues[3].toIntOrNull() ?: return null
        return runCatching { java.time.LocalDate.of(year, month, day).toString() }.getOrNull()
    }

    private fun normalizeType(raw: String): String = when (raw.lowercase()) {
        "drop", "dropset", "递减" -> "DROP"
        "increasing", "increase", "递增" -> "INCREASING"
        "pause", "rest_pause", "restpause", "暂停" -> "REST_PAUSE"
        "compound", "超级组", "复合" -> "COMPOUND"
        else -> "NORMAL"
    }
    internal fun normalizeMode(raw: String): String = when (raw.lowercase()) {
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
