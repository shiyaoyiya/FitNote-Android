package com.fitnote.app.backup

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.fitnote.app.data.WeightRecordEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

class BackupFormatTest {
    @Test fun `minimal old backup imports facts, archives missing action and ignores deprecated-only day`() {
        val json = """
            {"version":"1.0","backupType":"full","data":{
              "fitness_actions":[{"id":"bench","name":"卧推","categories":["chest"],"bodyweightMode":"external","isUnilateral":false}],
              "fitness_templates":[{"id":"t1","name":"胸日","color":"#378BFF","actionOrder":["卧推"],"actionSets":{"卧推":2}}],
              "fitness_daydata":{
                "2026-12-13":{"color":"#378BFF","templates":{"胸日":{"actionOrder":["卧推","不存在的动作"],"actionSets":{"卧推":2}}},"entries":{"卧推":[{"input":"8×50","type":"normal","stages":[{"reps":8,"weight":50,"total":400}]}],"不存在的动作":[{"input":"8×10","stages":[{"reps":8,"weight":10}]}]}},
                "2026-12-12":{"heartRate":[120,121],"durationSec":1800,"futureOptionalField":{"x":1}}
              },
              "unknownRootField":true
            }}
        """.trimIndent()
        val parsed = BackupFormat.parse(json)
        assertEquals(1, parsed.summary.days)
        assertEquals(1, parsed.summary.ignoredEmptyDays)
        assertEquals(1, parsed.summary.archivedActions)
        assertEquals(2, parsed.summary.entries)
        assertEquals(2, parsed.summary.stages)
        assertEquals(listOf("heartRate", "durationSec", "futureOptionalField"), parsed.summary.ignoredLegacyFields)
        assertEquals("#378BFF", parsed.dayTemplates.single().color)
        assertTrue(parsed.actions.any { it.archived && it.name == "不存在的动作" })
        assertEquals(2, parsed.dayActions.single { it.templateId == parsed.dayTemplates.single().id && it.position == 0 }.targetSets)
    }

    @Test fun `invalid version and damaged json fail before persistence`() {
        listOf("not-json", "{}", """{"version":"2.0","data":{}}""").forEach {
            assertTrue(runCatching { BackupFormat.parse(it) }.isFailure)
        }
    }

    @Test fun `synthetic 400-day compatibility baseline round trips counts`() {
        val original = syntheticBaseline()
        val first = BackupFormat.parse(original)
        assertEquals(400, first.summary.days)
        assertEquals(80, first.summary.actions)
        assertEquals(3, first.summary.templates)
        assertEquals(9068, first.summary.entries)
        assertEquals(3282, first.summary.stages)
        assertEquals(41, first.dayTemplates.map { it.name }.distinct().size)
        assertEquals(5, first.summary.archivedActions)
        assertEquals(7, first.summary.ignoredEmptyDays)
        val exported = BackupFormat.export(first.actions, first.templates, first.templateActions, first.days, first.dayTemplates, first.dayActions,
            first.entries, first.stages, null, emptyList(), emptyList())
        val second = BackupFormat.parse(exported)
        assertEquals(first.summary.days, second.summary.days)
        assertEquals(first.summary.actions, second.summary.actions)
        assertEquals(first.summary.entries, second.summary.entries)
        assertEquals(first.stages.size, second.stages.size)
        assertEquals(first.entries.map { Triple(it.date, it.actionId, it.type) }.toSet(), second.entries.map { Triple(it.date, it.actionId, it.type) }.toSet())
    }

    @Test fun `optional real golden backup validation runs only when caller supplies its path`() {
        val path = System.getenv("FITNOTE_REAL_BACKUP") ?: return
        val parsed = BackupFormat.parse(File(path).readText())
        assertNotNull(parsed)
        assertEquals(393, parsed.summary.days)
        assertEquals(80, parsed.summary.actions)
        assertEquals(3, parsed.summary.templates)
        assertEquals(9068, parsed.summary.entries)
        assertEquals(3282, parsed.summary.stages)
        assertEquals(41, parsed.dayTemplates.map { it.name }.distinct().size)
        assertEquals(5, parsed.summary.archivedActions)
        assertEquals(7, parsed.summary.ignoredEmptyDays)
    }

    @Test fun `exported template summaries are recomputed from linked group facts`() {
        val parsed = BackupFormat.parse(syntheticBaseline())
        val exported = BackupFormat.export(
            parsed.actions, parsed.templates, parsed.templateActions, parsed.days, parsed.dayTemplates,
            parsed.dayActions, parsed.entries, parsed.stages, null, emptyList(), emptyList()
        )
        val template = JsonParser.parseString(exported).asJsonObject
            .getAsJsonObject("data").getAsJsonArray("fitness_templates")[0].asJsonObject
        val weights = template.getAsJsonObject("actionWeights")
        assertEquals(336.0, weights.get("动作 2").asDouble, 0.001)
        assertEquals(336.0, weights.get("动作 3").asDouble, 0.001)
        assertEquals(672.0, template.get("totalWeight").asDouble, 0.001)
        assertEquals(672.0, weights.entrySet().sumOf { it.value.asDouble }, 0.001)
    }

    @Test fun `weight history survives export when no body profile was created`() {
        val weights = listOf(WeightRecordEntity("2026-12-14", 70.5, 1))
        val exported = BackupFormat.export(
            emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), emptyList(),
            emptyList(), emptyList(), null, weights, emptyList()
        )
        val parsed = BackupFormat.parse(exported)
        assertEquals(listOf("2026-12-14" to 70.5), parsed.weights.map { it.date to it.weightKg })
        assertNotNull(parsed.profile)
    }

    private fun syntheticBaseline(): String {
        val actions = JsonArray()
        repeat(80) { i ->
            actions.add(JsonObject().apply {
                addProperty("id", "a$i"); addProperty("name", "动作 $i")
                add("categories", JsonArray().apply { add(listOf("chest", "back", "legs")[i % 3]) })
                addProperty("bodyweightMode", if (i % 7 == 0) "assisted" else "external")
                addProperty("isUnilateral", i % 9 == 0)
            })
        }
        val templates = JsonArray()
        repeat(3) { t ->
            templates.add(JsonObject().apply {
                addProperty("id", "t$t"); addProperty("name", "模板 $t"); addProperty("color", "#378BFF")
                add("actionOrder", JsonArray().apply { repeat(4) { add("动作 ${t * 4 + it}") } })
                add("actionSets", JsonObject().apply { repeat(4) { addProperty("动作 ${t * 4 + it}", 3) } })
            })
        }
        val daydata = JsonObject()
        var global = 0
        val today = LocalDate.of(2024, 1, 1)
        repeat(400) { d ->
            val date = today.plusDays(d.toLong()).toString()
            val entries = JsonObject()
            val order = JsonArray()
            val sets = JsonObject()
            val count = if (d < 268) 23 else 22
            repeat(count) { local ->
                val actionName = when {
                    global < 5 -> "缺失动作 $global"
                    else -> "动作 ${(d + local) % 80}"
                }
                if (!order.any { it.asString == actionName }) { order.add(actionName); sets.addProperty(actionName, 3) }
                val array = entries.getAsJsonArray(actionName) ?: JsonArray().also { entries.add(actionName, it) }
                array.add(JsonObject().apply {
                    addProperty("input", if (global < 3282) "8×20" else "")
                    addProperty("type", if (local % 5 == 0) "drop" else "normal")
                    if (global < 3282) add("stages", JsonArray().apply { add(JsonObject().apply { addProperty("reps", 8); addProperty("weight", 20 + d % 30) }) })
                })
                global++
            }
            daydata.add(date, JsonObject().apply {
                addProperty("color", "#378BFF")
                add("templates", JsonObject().apply {
                    add("模板 ${d % 41}", JsonObject().apply {
                        addProperty("color", "#378BFF"); add("actionOrder", order); add("actionSets", sets)
                    })
                })
                add("entries", entries)
            })
        }
        repeat(7) { i ->
            daydata.add("2026-01-0${i + 1}", JsonObject().apply { addProperty("heartRate", 120); addProperty("durationSec", 600) })
        }
        val data = JsonObject().apply {
            add("fitness_actions", actions); add("fitness_templates", templates); add("fitness_daydata", daydata)
        }
        return JsonObject().apply {
            addProperty("version", "1.0"); addProperty("backupType", "full"); add("data", data)
        }.toString()
    }
}
