package com.fitnote.app.backup

import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import com.fitnote.app.data.CategoryService
import com.fitnote.app.data.TrainingPreferencesEntity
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
        assertEquals(CategoryService.DEFAULT_CATEGORIES, parsed.categories)
        assertEquals(CategoryService.DEFAULT_SUBCATEGORIES, parsed.subcategories)
        assertEquals(listOf("chest"), parsed.actionCategories.map { it.categoryId })
    }

    @Test fun `original anniversary date formats import as normalized iso dates`() {
        val json = """
            {"version":"1.0","backupType":"full","data":{
              "fitness_annivs":[
                {"title":"第一次下定决心健身","date":"2024.10.10","daysText":"481 天"},
                {"title":"第一次进健身房","date":"2025.1.10"},
                {"title":"第一次杠铃深蹲100kg","date":"2025/6/18"},
                {"title":"中文日期","date":"2024年3月5日"},
                {"title":"横线日期","date":"2023-02-28","showOnHome":false},
                {"title":"非法日期","date":"2024.02.30"},
                {"title":"空日期","date":""}
              ]
            }}
        """.trimIndent()
        val parsed = BackupFormat.parse(json)
        assertEquals(
            listOf(
                Triple("第一次下定决心健身", "2024-10-10", true),
                Triple("第一次进健身房", "2025-01-10", true),
                Triple("第一次杠铃深蹲100kg", "2025-06-18", true),
                Triple("中文日期", "2024-03-05", true),
                Triple("横线日期", "2023-02-28", false)
            ),
            parsed.anniversaries.map { Triple(it.title, it.date, it.showOnHome) }
        )
    }

    @Test fun `invalid version and damaged json fail before persistence`() {
        listOf("not-json", "{}", """{"version":"2.0","data":{}}""").forEach {
            assertTrue(runCatching { BackupFormat.parse(it) }.isFailure)
        }
    }

    @Test fun `supported sections with damaged container types fail instead of silently dropping data`() {
        val damaged = listOf(
            """{"version":"1.0","data":{"fitness_categories":{}}}""",
            """{"version":"1.0","data":{"fitness_actions":"卧推"}}""",
            """{"version":"1.0","data":{"fitness_day_settings":[]}}""",
            """{"version":"1.0","data":{"fitness_day_settings":{"splitPlan":"cycle"}}}""",
            """{"version":"1.0","data":{"training_stat_config":"{broken"}}"""
        )
        damaged.forEach { assertTrue(runCatching { BackupFormat.parse(it) }.isFailure) }
    }

    @Test fun `string encoded original stat config is normalized into weekly ranges`() {
        val text = """{"version":"1.0","data":{"training_stat_config":"{\"adaptive\":true,\"customRanges\":{\"legs\":{\"low\":21,\"high\":9}}}"}}"""
        val parsed = BackupFormat.parse(text)
        val config = requireNotNull(parsed.statConfig)
        assertTrue(config.adaptive)
        assertEquals(1, config.sourceVersion)
        assertEquals(5.0, parsed.statBaselines.single { it.bodyPartId == "legs" }.low, 0.0)
        assertEquals(11.0, parsed.statBaselines.single { it.bodyPartId == "legs" }.high, 0.0)
    }

    @Test fun `legacy placeholder keeps its non-fact meaning while unknown group types still normalize`() {
        val text = """
            {"version":"1.0","data":{
              "fitness_actions":[{"id":"bench","name":"卧推","categories":["chest"]}],
              "fitness_daydata":{"2026-12-14":{"color":"#378BFF",
                "templates":{"胸日":{"actionOrder":["卧推"],"actionSets":{"卧推":2}}},
                "entries":{"卧推":[
                  {"fitnoteId":"old-placeholder","type":"legacy-placeholder-kind","isPlaceholder":true,"stages":[{"reps":8,"weight":100}]},
                  {"fitnoteId":"old-formal","type":"legacy-unknown-kind","stages":[{"reps":5,"weight":40}]}
                ]}
              }}
            }}
        """.trimIndent()

        val first = BackupFormat.parse(text)
        val placeholder = first.entries.single { it.id == "old-placeholder" }
        val formal = first.entries.single { it.id == "old-formal" }
        assertTrue(placeholder.isPlaceholder)
        assertEquals("NORMAL", placeholder.type)
        assertFalse(formal.isPlaceholder)
        assertEquals("NORMAL", formal.type)
        assertEquals(listOf("old-formal"), first.stages.map { it.entryId }.distinct())
        assertEquals(1, first.summary.stages)

        val exported = BackupFormat.export(
            first.actions, first.templates, first.templateActions, first.days, first.dayTemplates,
            first.dayActions, first.entries, first.stages, null, emptyList(), emptyList()
        )
        val second = BackupFormat.parse(exported)
        assertTrue(second.entries.single { it.id == "old-placeholder" }.isPlaceholder)
        assertEquals(listOf("old-formal"), second.stages.map { it.entryId }.distinct())
        assertEquals(1, second.summary.stages)
    }

    @Test fun `synthetic 400-day compatibility baseline round trips counts`() {
        val original = syntheticBaseline()
        val first = BackupFormat.parse(original)
        assertEquals(400, first.summary.rawDayKeys)
        assertEquals(393, first.summary.days)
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
        assertEquals(393, second.summary.rawDayKeys)
        assertEquals(393, second.summary.days)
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
        assertEquals(400, parsed.summary.rawDayKeys)
        assertEquals(393, parsed.summary.days)
        assertEquals(80, parsed.summary.actions)
        assertEquals(3, parsed.summary.templates)
        assertEquals(9068, parsed.summary.entries)
        assertEquals(3282, parsed.summary.stages)
        assertEquals(40, parsed.dayTemplates.map { it.name }.distinct().size)
        assertEquals(5, parsed.days.count { it.isRestDay && it.restReason.isNotBlank() })
        assertEquals(5, parsed.summary.archivedActions)
        assertEquals(7, parsed.summary.ignoredEmptyDays)
        assertEquals(6, parsed.categories.size)
        assertEquals(16, parsed.subcategories.size)
        assertNotNull(parsed.preferences)
        assertTrue(parsed.plan!!.enabled)
        assertEquals(3, parsed.planSlots.count { it.mode == "cycle" })
        assertEquals(7, parsed.planSlots.count { it.mode == "weekly" })
        assertEquals(null, parsed.statConfig)
        val exported = BackupFormat.export(
            parsed.actions, parsed.templates, parsed.templateActions, parsed.days, parsed.dayTemplates,
            parsed.dayActions, parsed.entries, parsed.stages, parsed.profile, parsed.weights, parsed.anniversaries,
            preferences = parsed.preferences, categories = parsed.categories, subcategories = parsed.subcategories,
            actionCategories = parsed.actionCategories, actionSubcategories = parsed.actionSubcategories,
            plan = parsed.plan, planSlots = parsed.planSlots, statConfig = parsed.statConfig, statBaselines = parsed.statBaselines
        )
        val roundTrip = BackupFormat.parse(exported)
        assertEquals(393, roundTrip.summary.rawDayKeys)
        assertEquals(393, roundTrip.summary.days)
        assertEquals(parsed.preferences, roundTrip.preferences)
        assertEquals(parsed.categories, roundTrip.categories)
        assertEquals(parsed.subcategories, roundTrip.subcategories)
        assertEquals(parsed.planSlots, roundTrip.planSlots)
        assertEquals(parsed.days, roundTrip.days)
        assertEquals(parsed.dayTemplates, roundTrip.dayTemplates)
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

    @Test fun `string encoded original profile imports body facts without touching personal data fixtures`() {
        val text = """{"version":"1.0","data":{"fitness_user_profile":"{\"gender\":\"female\",\"birthDate\":\"1990-06\",\"height\":165,\"weight\":55,\"activityFactor\":1.55,\"weightHistory\":[{\"date\":\"2026-12-01\",\"weight\":55}]}"}}"""
        val parsed = BackupFormat.parse(text)
        val profile = requireNotNull(parsed.profile)
        assertEquals("female", profile.gender)
        assertEquals("1990-06", profile.birthYearMonth)
        assertEquals(165.0, profile.heightCm, 0.0)
        assertEquals(listOf("2026-12-01" to 55.0), parsed.weights.map { it.date to it.weightKg })
    }

    @Test fun `original profile without an activity factor keeps the conservative default`() {
        val text = """{"version":"1.0","data":{"fitness_user_profile":"{\"gender\":\"male\",\"birthDate\":\"1990-01\",\"height\":175,\"weight\":70}"}}"""
        val profile = requireNotNull(BackupFormat.parse(text).profile)
        assertEquals(1.2, profile.activityFactor, 0.0)
    }

    @Test fun `native idle thresholds including fifteen minutes survive canonical round trip`() {
        listOf(15, 30, 60, 90, 120).forEach { minutes ->
            val exported = BackupFormat.export(
                actions = emptyList(), templates = emptyList(), templateActions = emptyList(),
                days = emptyList(), dayTemplates = emptyList(), dayActions = emptyList(),
                entries = emptyList(), stages = emptyList(), profile = null,
                weights = emptyList(), anniversaries = emptyList(),
                preferences = TrainingPreferencesEntity(idleMinutes = minutes)
            )
            assertEquals(minutes, BackupFormat.parse(exported).preferences?.idleMinutes)
        }
        val originalWithoutThreshold = BackupFormat.parse(
            """{"version":"1.0","data":{"fitness_day_settings":{"autoFillData":true}}}"""
        )
        assertEquals(15, originalWithoutThreshold.preferences?.idleMinutes)
        val originalWithInvalidThreshold = BackupFormat.parse(
            """{"version":"1.0","data":{"fitness_day_settings":{"idleMinutes":45}}}"""
        )
        assertEquals(15, originalWithInvalidThreshold.preferences?.idleMinutes)
    }

    @Test fun `supported original documents become native facts and survive canonical round trip`() {
        val original = """
            {"version":"1.0","backupType":"full","data":{
              "fitness_categories":[
                {"id":"chest","name":"胸部","isDefault":true,"order":0,"subcategories":[{"id":"upper","name":"上胸"}]},
                {"id":"custom_back","name":"背肌","isDefault":false,"order":9,"subcategories":[]}
              ],
              "fitness_actions":[
                {"id":"bench","name":"卧推","categories":["chest"],"subcategories":{"chest":["upper"]},"categoryName":"胸部","bodyweightMode":"external"},
                {"id":"row","name":"划船","categories":["custom_back"],"subcategories":{},"bodyweightMode":"external"}
              ],
              "fitness_templates":[
                {"id":"t1","name":"胸日","color":"#111111","actions":["卧推"],"actionSets":{"卧推":2}},
                {"id":"t2","name":"背日","color":"#222222","actions":["划船"],"actionSets":{"划船":3}}
              ],
              "fitness_day_settings":{
                "isDarkMode":false,"autoFillData":true,"bubbleFill":false,"weightFirst":true,
                "idleMinutes":60,"todayTrainBtnVisible":false,"liquidGlassEnabled":true,
                "autoStartTimer":true,"heavyTimerDuration":180,"lightTimerDuration":120,
                "splitPlan":{
                  "enabled":true,"mode":"cycle","startOffset":1,"lastActiveDate":"2026-12-12",
                  "cycleDays":[{"template":"胸日","enabled":true},{"template":null,"enabled":false},{"template":"背日","enabled":true}],
                  "weekPlan":[
                    {"template":"胸日","enabled":true},{"template":null,"enabled":false},{"template":null,"enabled":false},
                    {"template":"背日","enabled":true},{"template":null,"enabled":false},{"template":null,"enabled":false},{"template":null,"enabled":false}
                  ]
                }
              },
              "training_stat_config":{
                "adaptive":true,
                "customRanges":{"chest":{"low":20,"high":40},"back":{"low":30,"high":20}}
              },
              "fitness_daydata":{
                "2026-12-10":{
                  "color":"#ABCDEF","isRestDay":true,
                  "templates":{"腿伤休整":{"totalWeight":0,"actionWeights":{}}}
                },
                "2026-12-11":{
                  "color":"#AABBCC",
                  "templates":{"慢跑":{"color":"#CCAA00","isAerobic":true,"totalWeight":35,"actionWeights":{}}},
                  "entries":{}
                },
                "2026-12-12":{
                  "color":"#123456",
                  "templates":{"胸日":{
                    "color":"#123456","actionOrder":["卧推"],"actionSets":{"卧推":2},
                    "actionWeights":{"卧推":9999},"totalWeight":9999
                  }},
                  "entries":{"卧推":[{"type":"normal","stages":[{"reps":8,"weight":50}]}]}
                },
                "2026-12-13":{"heartRate":[120],"durationSec":600}
              }
            }}
        """.trimIndent()

        val parsed = BackupFormat.parse(original)
        assertEquals(4, parsed.summary.rawDayKeys)
        assertEquals(3, parsed.summary.days)
        assertEquals(1, parsed.summary.ignoredEmptyDays)
        assertEquals(listOf("chest", "custom_back"), parsed.categories.map { it.id })
        assertEquals(listOf("upper"), parsed.subcategories.filter { it.categoryId == "chest" }.map { it.id })
        assertEquals(listOf("chest"), parsed.actionCategories.filter { it.actionId == "a:bench" }.map { it.categoryId })
        assertEquals(listOf("upper"), parsed.actionSubcategories.filter { it.actionId == "a:bench" }.map { it.subcategoryId })
        assertEquals(
            listOf("heartRate", "durationSec", "autoStartTimer", "heavyTimerDuration", "lightTimerDuration"),
            parsed.summary.ignoredLegacyFields
        )

        val preferences = requireNotNull(parsed.preferences)
        assertEquals("light", preferences.themeMode)
        assertTrue(preferences.autoFill)
        assertFalse(preferences.bubbleFill)
        assertEquals("repsFirst", preferences.entryOrder)
        assertEquals(60, preferences.idleMinutes)
        assertFalse(preferences.showTodayEntry)
        assertTrue(preferences.liquidGlassEnabled)

        val plan = requireNotNull(parsed.plan)
        assertTrue(plan.enabled)
        assertEquals("cycle", plan.mode)
        assertEquals(1, plan.startOffset)
        assertEquals("2026-12-12", plan.lastActiveDate)
        assertEquals(3, parsed.planSlots.count { it.mode == "cycle" })
        assertEquals(7, parsed.planSlots.count { it.mode == "weekly" })
        assertEquals(parsed.templates.single { it.name == "胸日" }.id,
            parsed.planSlots.single { it.mode == "cycle" && it.dayIndex == 0 }.templateId)
        assertFalse(parsed.planSlots.single { it.mode == "cycle" && it.dayIndex == 1 }.enabled)

        val stat = requireNotNull(parsed.statConfig)
        assertTrue(stat.adaptive)
        assertEquals(10.0, parsed.statBaselines.single { it.bodyPartId == "chest" }.low, 0.0)
        assertEquals(20.0, parsed.statBaselines.single { it.bodyPartId == "chest" }.high, 0.0)
        assertEquals(10.0, parsed.statBaselines.single { it.bodyPartId == "back" }.low, 0.0)
        assertEquals(15.0, parsed.statBaselines.single { it.bodyPartId == "back" }.high, 0.0)

        assertEquals("腿伤休整", parsed.days.single { it.date == "2026-12-10" }.restReason)
        assertEquals("#ABCDEF", parsed.days.single { it.date == "2026-12-10" }.color)
        assertEquals(35.0, parsed.dayTemplates.single { it.date == "2026-12-11" }.aerobicMinutes!!, 0.0)
        assertEquals("#CCAA00", parsed.dayTemplates.single { it.date == "2026-12-11" }.color)

        val exported = BackupFormat.export(
            parsed.actions, parsed.templates, parsed.templateActions, parsed.days, parsed.dayTemplates,
            parsed.dayActions, parsed.entries, parsed.stages, parsed.profile, parsed.weights, parsed.anniversaries,
            preferences = parsed.preferences, categories = parsed.categories, subcategories = parsed.subcategories,
            actionCategories = parsed.actionCategories, actionSubcategories = parsed.actionSubcategories,
            plan = parsed.plan, planSlots = parsed.planSlots, statConfig = parsed.statConfig, statBaselines = parsed.statBaselines
        )
        val exportedRoot = JsonParser.parseString(exported).asJsonObject
        val data = exportedRoot.getAsJsonObject("data")
        assertEquals("上胸", data.getAsJsonArray("fitness_categories").get(0).asJsonObject
            .getAsJsonArray("subcategories").get(0).asJsonObject.get("name").asString)
        assertEquals("upper", data.getAsJsonArray("fitness_actions").first { it.asJsonObject.get("name").asString == "卧推" }
            .asJsonObject.getAsJsonObject("subcategories").getAsJsonArray("chest").get(0).asString)
        val settings = data.getAsJsonObject("fitness_day_settings")
        assertFalse(settings.has("autoStartTimer"))
        assertFalse(settings.has("heavyTimerDuration"))
        assertFalse(settings.has("lightTimerDuration"))
        assertEquals("背日", settings.getAsJsonObject("splitPlan").getAsJsonArray("cycleDays").get(2)
            .asJsonObject.get("template").asString)
        assertEquals("背日", settings.getAsJsonObject("splitPlan").getAsJsonArray("weekPlan").get(3)
            .asJsonObject.get("template").asString)
        val statJson = data.getAsJsonObject("training_stat_config")
        assertEquals(2, statJson.get("version").asInt)
        assertEquals(10.0, statJson.getAsJsonObject("customRanges").getAsJsonObject("chest").get("low").asDouble, 0.0)
        val rest = data.getAsJsonObject("fitness_daydata").getAsJsonObject("2026-12-10")
        assertTrue(rest.getAsJsonObject("templates").has("腿伤休整"))
        val aerobic = data.getAsJsonObject("fitness_daydata").getAsJsonObject("2026-12-11")
            .getAsJsonObject("templates").getAsJsonObject("慢跑")
        assertTrue(aerobic.get("isAerobic").asBoolean)
        assertEquals(35.0, aerobic.get("totalWeight").asDouble, 0.0)
        val strength = data.getAsJsonObject("fitness_daydata").getAsJsonObject("2026-12-12")
            .getAsJsonObject("templates").getAsJsonObject("胸日")
        assertEquals(400.0, strength.get("totalWeight").asDouble, 0.0)
        assertEquals(400.0, strength.getAsJsonObject("actionWeights").get("卧推").asDouble, 0.0)

        val second = BackupFormat.parse(exported)
        assertEquals(parsed.preferences, second.preferences)
        assertEquals(parsed.categories, second.categories)
        assertEquals(parsed.planSlots, second.planSlots)
        assertEquals(parsed.statBaselines, second.statBaselines)
        assertEquals(parsed.days, second.days)
        assertEquals(parsed.dayTemplates, second.dayTemplates)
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
        repeat(393) { d ->
            val date = today.plusDays(d.toLong()).toString()
            val entries = JsonObject()
            val order = JsonArray()
            val sets = JsonObject()
            val count = if (d < 29) 24 else 23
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
