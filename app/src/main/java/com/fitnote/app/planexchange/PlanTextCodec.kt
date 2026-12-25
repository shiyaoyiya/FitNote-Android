package com.fitnote.app.planexchange

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules
import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

data class PlanImportDay(
    val dayIndex: Int,
    val templateId: String?,
    val label: String
)

sealed interface PlanImportResult {
    data class Ready(
        val mode: String,
        val length: Int,
        val slots: List<Pair<Int, String>>,
        val days: List<PlanImportDay>
    ) : PlanImportResult

    data class Invalid(val message: String) : PlanImportResult
}

/**
 * 分化计划交换文本（v2）。
 *
 * 导出的是给人看的中文排版：标题 + 用法 + 模式与天数 + 逐天的模板名、动作与目标组数
 * （休息日单独一行）。末尾只保留**一行**紧凑的机器可读识别信息（`#fitnote-plan:v2 {…}`），
 * 导入时靠它读取模式、天数与模板 id；模板 id 用于同设备无损往返（改名后仍能匹配），
 * 换设备时 id 对不上则退回「唯一同名模板」匹配。
 *
 * 导入同时兼容旧版 v1（`FitNote 分化计划文本 v1` + pretty JSON）。
 * 纯 JVM 逻辑：不触碰 Room / Android，便于单元测试。
 */
object PlanTextCodec {
    const val FORMAT_VERSION = 2

    /** 新旧格式共用的标题前缀（用于识别「这是 FitNote 计划文本」）。 */
    private const val BANNER = "FitNote 分化计划文本"
    private const val TITLE = "$BANNER v$FORMAT_VERSION"
    private const val USAGE =
        "用法：整段复制后，在「分化计划 → 复制 / 导入计划文本」里粘贴 → 解析预览 → 确认替换；确认前不会改动当前计划。"
    private const val META_NOTE = "—— 识别信息（导入匹配模板用，请连同上面内容一起复制，不要修改）——"

    /** v2 识别行前缀；行内格式为 `#fitnote-plan:v2 {紧凑 JSON}`。 */
    private const val META_MARK = "#fitnote-plan"
    private const val META_VERSION_PREFIX = ":v"

    private const val LEGACY_VERSION = 1
    private const val MESSAGE_INCOMPLETE_V2 = "计划文本不完整：缺少末尾的识别信息行，请重新复制全部内容"
    private const val MESSAGE_BROKEN_META = "计划文本的识别信息行已损坏，请重新复制全部内容"

    private val weekdays = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")
    private val whitespace = Regex("\\s+")
    private val compactGson: Gson = GsonBuilder().disableHtmlEscaping().create()

    private data class ExportAction(val name: String, val targetSets: Int)

    private data class ExportDay(
        val kind: String,
        val templateId: String?,
        val templateName: String?,
        val actions: List<ExportAction>
    )

    /**
     * 导出当前已保存的分化计划：中文可读正文 + 末尾一行机器可读识别信息。
     * [actions] / [templateActions] 只用于在正文里展示每天的动作与目标组数，不参与导入匹配。
     */
    fun export(
        plan: PlanEntity?,
        slots: List<PlanSlotEntity>,
        templates: List<TemplateEntity>,
        actions: List<ActionEntity> = emptyList(),
        templateActions: List<TemplateActionEntity> = emptyList()
    ): Result<String> = runCatching {
        requireNotNull(plan) { "当前还没有已保存的分化计划" }
        val mode = TrainingPlanRules.normalizeMode(plan.mode)
        val length = TrainingPlanRules.planLength(mode, plan.cycleLength)
        val activeById = templates.filter { it.deletedAt == null }.associateBy { it.id }
        val activeActions = actions.filter { it.deletedAt == null && !it.archived }.associateBy { it.id }
        val linksByTemplate = templateActions.groupBy { it.templateId }
        val slotsByDay = slots.filter { TrainingPlanRules.normalizeMode(it.mode) == mode }
            .associateBy { it.dayIndex }

        val days = (0 until length).map { index ->
            val slot = slotsByDay[index]
            val active = slot?.takeIf { it.enabled }?.templateId?.let(activeById::get)
            when {
                slot?.enabled != true -> ExportDay("rest", null, null, emptyList())
                active == null -> ExportDay(
                    kind = "unavailable",
                    templateId = slot.templateId.orEmpty(),
                    templateName = slot.templateName.ifBlank { "未知模板" },
                    actions = emptyList()
                )
                else -> {
                    val list = linksByTemplate[active.id].orEmpty()
                        .sortedBy { it.position }
                        .mapNotNull { link ->
                            val action = activeActions[link.actionId] ?: return@mapNotNull null
                            val name = action.name.trim()
                            if (name.isEmpty() || link.targetSets !in 1..20) null
                            else ExportAction(name, link.targetSets)
                        }
                    ExportDay("training", active.id, active.name, list)
                }
            }
        }

        buildString {
            appendLine(TITLE)
            appendLine(USAGE)
            appendLine()
            appendLine("${if (mode == "weekly") "周计划" else "循环计划"} · 共 $length 天")
            days.forEachIndexed { index, day ->
                val label = if (mode == "weekly") weekdays.getOrElse(index) { "周 ${index + 1}" } else "第 ${index + 1} 天"
                when (day.kind) {
                    "rest" -> appendLine("$label · 休息日")
                    "unavailable" -> appendLine("$label · ${displayName(day.templateName.orEmpty())}（模板已删除或归档，无法迁移）")
                    else -> {
                        val sets = day.actions.sumOf { it.targetSets }
                        appendLine("$label · ${displayName(day.templateName.orEmpty())}（${day.actions.size} 个动作 · $sets 组）")
                        day.actions.forEachIndexed { i, action ->
                            appendLine("  ${i + 1}. ${displayName(action.name)} · ${action.targetSets} 组")
                        }
                    }
                }
            }
            appendLine()
            appendLine(META_NOTE)
            append(META_MARK).append(META_VERSION_PREFIX).append(FORMAT_VERSION).append(' ')
            append(metaJson(mode, length, days))
        }
    }

    fun parse(text: String, templates: List<TemplateEntity>): PlanImportResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return PlanImportResult.Invalid("请先粘贴计划文本")
        val metaIndex = trimmed.indexOf(META_MARK)
        if (metaIndex >= 0) return parseMeta(trimmed, metaIndex, templates)
        return parseLegacyV1(trimmed, templates)
    }

    // ---- v2：中文正文 + 末尾一行识别信息 ----

    private fun parseMeta(trimmed: String, metaIndex: Int, templates: List<TemplateEntity>): PlanImportResult {
        val afterMark = trimmed.substring(metaIndex + META_MARK.length).trimStart()
        if (!afterMark.startsWith(META_VERSION_PREFIX)) {
            return PlanImportResult.Invalid(MESSAGE_BROKEN_META)
        }
        val versionDigits = afterMark.drop(META_VERSION_PREFIX.length).takeWhile { it.isDigit() }
        val version = versionDigits.toIntOrNull() ?: return PlanImportResult.Invalid(MESSAGE_BROKEN_META)
        if (version != FORMAT_VERSION) {
            return PlanImportResult.Invalid("不支持的计划文本版本：$version")
        }
        val rest = afterMark.drop(META_VERSION_PREFIX.length + versionDigits.length)
        val jsonStart = rest.indexOf('{')
        if (jsonStart < 0) return PlanImportResult.Invalid(MESSAGE_BROKEN_META)
        val root = runCatching { JsonParser.parseString(rest.substring(jsonStart)) }
            .getOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return PlanImportResult.Invalid(MESSAGE_BROKEN_META)
        val declared = root.int("version") ?: return PlanImportResult.Invalid("缺少格式版本")
        if (declared != FORMAT_VERSION) {
            return PlanImportResult.Invalid("不支持的计划文本版本：$declared")
        }
        return parsePlanJson(root, templates)
    }

    // ---- 旧版 v1：标题 + pretty JSON（继续兼容导入） ----

    private fun parseLegacyV1(trimmed: String, templates: List<TemplateEntity>): PlanImportResult {
        val jsonStart = trimmed.indexOf('{')
        if (jsonStart < 0) {
            return when {
                trimmed.contains(TITLE) -> PlanImportResult.Invalid(MESSAGE_INCOMPLETE_V2)
                trimmed.contains(BANNER) -> PlanImportResult.Invalid("计划文本不完整：没有找到计划内容，请重新复制全部内容")
                else -> PlanImportResult.Invalid("没有找到计划内容")
            }
        }
        if (jsonStart > 0 && !trimmed.substring(0, jsonStart).contains(BANNER)) {
            return PlanImportResult.Invalid("无法识别文本标题")
        }
        val root = runCatching { JsonParser.parseString(trimmed.substring(jsonStart)) }
            .getOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return PlanImportResult.Invalid("计划文本不是完整的 JSON 内容")
        val version = root.int("version")
            ?: return PlanImportResult.Invalid("缺少格式版本")
        if (version != LEGACY_VERSION) return PlanImportResult.Invalid("不支持的计划文本版本：$version")
        return parsePlanJson(root, templates)
    }

    // ---- 两种格式共享的 JSON 结构校验与模板匹配 ----

    private fun parsePlanJson(root: JsonObject, templates: List<TemplateEntity>): PlanImportResult {
        val mode = root.string("mode")
        if (mode != "cycle" && mode != "weekly") return PlanImportResult.Invalid("计划模式必须是 cycle 或 weekly")
        val length = root.int("length") ?: return PlanImportResult.Invalid("缺少计划天数")
        if (length !in 1..TrainingPlanRules.MAX_CYCLE_DAYS || (mode == "weekly" && length != 7)) {
            return PlanImportResult.Invalid("计划天数无效")
        }
        val days = root.get("days")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: return PlanImportResult.Invalid("缺少逐日安排")
        if (days.size() != length) return PlanImportResult.Invalid("逐日安排必须正好有 $length 天")
        val active = templates.filter { it.deletedAt == null }
        val activeById = active.associateBy { it.id }
        val slots = mutableListOf<Pair<Int, String>>()
        val preview = mutableListOf<PlanImportDay>()
        val seen = mutableSetOf<Int>()
        days.forEachIndexed { position, element ->
            if (!element.isJsonObject) return PlanImportResult.Invalid("第 ${position + 1} 日不是有效对象")
            val day = element.asJsonObject
            val number = day.int("day") ?: return PlanImportResult.Invalid("第 ${position + 1} 日缺少日号")
            if (number != position + 1 || !seen.add(number)) {
                return PlanImportResult.Invalid("日号必须从 1 到 $length 连续且不重复")
            }
            when (day.string("kind")) {
                "rest" -> preview += PlanImportDay(position, null, "休息日")
                "training" -> {
                    val sourceId = day.string("templateId")?.takeIf { it.isNotBlank() }
                        ?: return PlanImportResult.Invalid("第 $number 日缺少模板标识")
                    val sourceName = day.string("templateName")?.takeIf { it.isNotBlank() }
                        ?: return PlanImportResult.Invalid("第 $number 日缺少模板名称")
                    val matched = activeById[sourceId] ?: run {
                        if (templates.any { it.deletedAt != null && it.id == sourceId }) {
                            return PlanImportResult.Invalid("第 $number 日的模板“$sourceName”已删除或归档")
                        }
                        val named = active.filter { it.name == sourceName }
                        if (named.size == 1) named.single()
                        else if (named.isEmpty()) {
                            return PlanImportResult.Invalid("第 $number 日的模板“$sourceName”不存在")
                        } else {
                            return PlanImportResult.Invalid("第 $number 日的模板名“$sourceName”不唯一，无法安全匹配")
                        }
                    }
                    slots += position to matched.id
                    preview += PlanImportDay(position, matched.id, matched.name)
                }
                "unavailable" -> {
                    val name = day.string("templateName")?.takeIf { it.isNotBlank() } ?: "未知模板"
                    return PlanImportResult.Invalid("第 $number 日的模板“$name”已删除、归档或无法匹配")
                }
                else -> return PlanImportResult.Invalid("第 $number 日的类型无效")
            }
        }
        return PlanImportResult.Ready(mode, length, slots, preview)
    }

    private fun metaJson(mode: String, length: Int, days: List<ExportDay>): String {
        val root = JsonObject().apply {
            addProperty("version", FORMAT_VERSION)
            addProperty("mode", mode)
            addProperty("length", length)
            add("days", JsonArray().apply {
                days.forEachIndexed { index, day ->
                    add(JsonObject().apply {
                        addProperty("day", index + 1)
                        addProperty("kind", day.kind)
                        if (day.kind != "rest") {
                            addProperty("templateId", day.templateId.orEmpty())
                            addProperty("templateName", day.templateName.orEmpty())
                        }
                    })
                }
            })
        }
        return compactGson.toJson(root)
    }

    /** 人读正文里把模板/动作名中的换行与连续空白压成单个空格，避免一行被撑断。 */
    private fun displayName(name: String): String =
        name.replace(whitespace, " ").trim().ifEmpty { "未命名模板" }

    private fun JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(name: String): Int? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.let {
            runCatching { it.asInt }.getOrNull()
        }
}