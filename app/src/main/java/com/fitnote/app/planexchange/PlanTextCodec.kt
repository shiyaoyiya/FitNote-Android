package com.fitnote.app.planexchange

import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules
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
 * Versioned, human-readable exchange format. Stable template ids make same-device round trips
 * lossless; a unique template name is the portable fallback when the same text is pasted on
 * another installation whose Room ids differ.
 */
object PlanTextCodec {
    const val FORMAT_VERSION = 1
    private const val BANNER = "FitNote 分化计划文本 v$FORMAT_VERSION（复制下方全部内容）"
    private val gson = GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create()

    fun export(
        plan: PlanEntity?,
        slots: List<PlanSlotEntity>,
        templates: List<TemplateEntity>
    ): Result<String> = runCatching {
        requireNotNull(plan) { "当前还没有已保存的分化计划" }
        val mode = TrainingPlanRules.normalizeMode(plan.mode)
        val length = TrainingPlanRules.planLength(mode, plan.cycleLength)
        val activeById = templates.filter { it.deletedAt == null }.associateBy { it.id }
        val slotsByDay = slots.filter { TrainingPlanRules.normalizeMode(it.mode) == mode }
            .associateBy { it.dayIndex }
        val root = JsonObject().apply {
            addProperty("version", FORMAT_VERSION)
            addProperty("mode", mode)
            addProperty("length", length)
            add("days", JsonArray().apply {
                repeat(length) { index ->
                    val slot = slotsByDay[index]
                    val active = slot?.takeIf { it.enabled }?.templateId?.let(activeById::get)
                    add(JsonObject().apply {
                        addProperty("day", index + 1)
                        if (slot?.enabled == true && active == null) {
                            addProperty("kind", "unavailable")
                            addProperty("templateId", slot.templateId.orEmpty())
                            addProperty("templateName", slot.templateName)
                        } else if (active == null) {
                            addProperty("kind", "rest")
                        } else {
                            addProperty("kind", "training")
                            addProperty("templateId", active.id)
                            addProperty("templateName", active.name)
                        }
                    })
                }
            })
        }
        "$BANNER\n${gson.toJson(root)}"
    }

    fun parse(text: String, templates: List<TemplateEntity>): PlanImportResult {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return PlanImportResult.Invalid("请先粘贴计划文本")
        val jsonStart = trimmed.indexOf('{')
        if (jsonStart < 0) return PlanImportResult.Invalid("没有找到计划内容")
        if (jsonStart > 0 && !trimmed.substring(0, jsonStart).contains("FitNote 分化计划文本")) {
            return PlanImportResult.Invalid("无法识别文本标题")
        }
        val root = runCatching { JsonParser.parseString(trimmed.substring(jsonStart)) }
            .getOrNull()
            ?.takeIf { it.isJsonObject }
            ?.asJsonObject
            ?: return PlanImportResult.Invalid("计划文本不是完整的 JSON 内容")
        val version = root.int("version")
            ?: return PlanImportResult.Invalid("缺少格式版本")
        if (version != FORMAT_VERSION) return PlanImportResult.Invalid("不支持的计划文本版本：$version")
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

    private fun JsonObject.string(name: String): String? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(name: String): Int? =
        get(name)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }?.let {
            runCatching { it.asInt }.getOrNull()
        }
}
