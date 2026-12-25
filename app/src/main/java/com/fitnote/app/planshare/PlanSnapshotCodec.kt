package com.fitnote.app.planshare

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser

/** planData 快照的 JSON 编解码；解码即校验，颜色归一到 #RRGGBB。 */
object PlanSnapshotCodec {
    private val gson = GsonBuilder().disableHtmlEscaping().create()

    fun encode(snapshot: PlanSnapshot): String = gson.toJson(snapshot)

    fun decode(raw: String): Result<PlanSnapshot> = runCatching {
        val trimmed = raw.trim()
        require(trimmed.isNotEmpty()) { "缺少计划快照内容" }
        val parsed = kotlin.runCatching { com.google.gson.JsonParser.parseString(trimmed) }.getOrNull()
            ?: throw IllegalArgumentException("计划快照不是有效的 JSON")
        val element = if (parsed.isJsonPrimitive && parsed.asJsonPrimitive.isString) {
            kotlin.runCatching { com.google.gson.JsonParser.parseString(parsed.asString) }.getOrNull()
                ?: throw IllegalArgumentException("计划快照不是有效的 JSON")
        } else {
            parsed
        }
        val root = element.takeIf { it.isJsonObject }?.asJsonObject
            ?: throw IllegalArgumentException("计划快照缺少对象结构")

        val version = root.int("version") ?: PlanSnapshot.VERSION
        val mode = root.string("mode") ?: throw IllegalArgumentException("计划快照缺少模式")
        val length = root.int("length") ?: throw IllegalArgumentException("计划快照缺少天数")
        val daysArray = root.get("days")?.takeIf { it.isJsonArray }?.asJsonArray
            ?: throw IllegalArgumentException("计划快照缺少逐日安排")

        val days = daysArray.map { dayElement ->
            val day = dayElement.takeIf { it.isJsonObject }?.asJsonObject
                ?: throw IllegalArgumentException("逐日安排包含无效记录")
            val number = day.int("day") ?: throw IllegalArgumentException("逐日安排缺少日号")
            val kind = day.string("kind") ?: throw IllegalArgumentException("第 $number 天缺少类型")
            if (kind != SnapshotDay.KIND_TRAINING && kind != SnapshotDay.KIND_REST) {
                throw IllegalArgumentException("第 $number 天的类型无效")
            }
            if (kind == SnapshotDay.KIND_REST) {
                SnapshotDay(number, kind, null, null, emptyList())
            } else {
                val name = day.string("templateName")?.trim().orEmpty()
                val color = PlanSnapshotRules.normalizeColor(day.string("color"))
                val actionsArray = day.get("actions")?.takeIf { it.isJsonArray }?.asJsonArray
                val actions = actionsArray?.map { actionElement ->
                    val action = actionElement.takeIf { it.isJsonObject }?.asJsonObject
                        ?: throw IllegalArgumentException("第 $number 天包含无效动作")
                    val actionName = action.string("name")?.trim().orEmpty()
                    val sets = action.int("targetSets") ?: 0
                    SnapshotAction(actionName, sets)
                } ?: emptyList()
                SnapshotDay(number, kind, name, color, actions)
            }
        }

        val snapshot = PlanSnapshot(version = version, mode = mode, length = length, days = days)
        PlanSnapshotRules.validate(snapshot).getOrThrow()
        snapshot
    }

    private fun JsonObject.string(key: String): String? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isString }?.asString

    private fun JsonObject.int(key: String): Int? =
        get(key)?.takeIf { it.isJsonPrimitive && it.asJsonPrimitive.isNumber }
            ?.let { kotlin.runCatching { it.asInt }.getOrNull() }
}

