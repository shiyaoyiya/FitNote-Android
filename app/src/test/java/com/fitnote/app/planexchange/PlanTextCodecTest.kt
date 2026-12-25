package com.fitnote.app.planexchange

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTextCodecTest {
    private val push = TemplateEntity("push-id", "推日 \"A\"\n强化", "#112233")
    private val pull = TemplateEntity("pull-id", "拉日|背", "#223344", position = 1)
    private val deleted = TemplateEntity("old-id", "旧日", "#000000", deletedAt = 5)

    private val bench = ActionEntity("bench", "杠铃卧推")
    private val fly = ActionEntity("fly", "哑铃飞鸟")
    private val row = ActionEntity("row", "高位下拉")
    private val archived = ActionEntity("archived", "已归档动作", archived = true)
    private val links = listOf(
        TemplateActionEntity(push.id, bench.id, 0, 4),
        TemplateActionEntity(push.id, fly.id, 1, 3),
        TemplateActionEntity(push.id, archived.id, 2, 2),
        TemplateActionEntity(pull.id, row.id, 0, 5)
    )
    private val allActions = listOf(bench, fly, row, archived)

    // ---- 新版 v2：中文可读排版 + 一行识别信息 ----

    @Test
    fun cycleExportIsReadableChineseWithActionsAndRoundTripsThroughTheMetaLine() {
        val plan = PlanEntity(mode = "cycle", cycleLength = 4)
        val slots = listOf(
            PlanSlotEntity("cycle", 0, 0, true, push.id, "旧名称"),
            PlanSlotEntity("cycle", 1, 1, false),
            PlanSlotEntity("cycle", 2, 2, true, pull.id, pull.name),
            PlanSlotEntity("cycle", 3, 3, false)
        )

        val text = PlanTextCodec.export(plan, slots, listOf(push, pull, deleted), allActions, links).getOrThrow()
        println("=== export sample ===\n$text")

        // 标题 + 用法说明 + 模式与天数
        assertTrue(text.startsWith("FitNote 分化计划文本 v2"))
        assertTrue(text.contains("用法：整段复制后"))
        assertTrue(text.contains("循环计划 · 共 4 天"))
        // 逐天中文排版：模板名（模板名里的换行/连续空白被压成单个空格，避免撑断一行）+ 动作数与总组数
        assertTrue(text.contains("第 1 天 · 推日 \"A\" 强化（2 个动作 · 7 组）"))
        assertTrue(text.contains("  1. 杠铃卧推 · 4 组"))
        assertTrue(text.contains("  2. 哑铃飞鸟 · 3 组"))
        assertFalse(text.contains("已归档动作"))
        assertTrue(text.contains("第 2 天 · 休息日"))
        assertTrue(text.contains("第 3 天 · 拉日|背（1 个动作 · 5 组）"))
        assertTrue(text.contains("  1. 高位下拉 · 5 组"))
        assertTrue(text.contains("第 4 天 · 休息日"))
        // 末尾只有一行紧凑 JSON（不把大段 pretty JSON 摊给用户）
        val metaLine = text.lines().last()
        assertTrue(metaLine.startsWith("#fitnote-plan:v2 {"))
        assertTrue(metaLine.contains("\"version\":2"))
        assertTrue(metaLine.contains("\"templateId\":\"push-id\""))
        assertFalse("不再导出版本 1 的 pretty JSON", text.contains("\"version\": 1"))

        val ready = PlanTextCodec.parse(text, listOf(push, pull, deleted)) as PlanImportResult.Ready
        assertEquals("cycle", ready.mode)
        assertEquals(4, ready.length)
        assertEquals(listOf(0 to push.id, 2 to pull.id), ready.slots)
        assertEquals(listOf("推日 \"A\"\n强化", "休息日", "拉日|背", "休息日"), ready.days.map { it.label })
    }

    @Test
    fun weeklyExportUsesWeekdayHeadingsAndMarksMissingSlotsRest() {
        val plan = PlanEntity(mode = "week", cycleLength = 99)
        val slots = listOf(
            PlanSlotEntity("weekly", 6, 6, true, pull.id, pull.name),
            PlanSlotEntity("cycle", 0, 0, true, push.id, push.name)
        )

        val text = PlanTextCodec.export(plan, slots, listOf(push, pull), allActions, links).getOrThrow()
        assertTrue(text.contains("周计划 · 共 7 天"))
        assertTrue(text.contains("周一 · 休息日"))
        assertTrue(text.contains("周日 · 拉日|背（1 个动作 · 5 组）"))

        val ready = PlanTextCodec.parse(text, listOf(push, pull)) as PlanImportResult.Ready
        assertEquals("weekly", ready.mode)
        assertEquals(7, ready.length)
        assertEquals(listOf(6 to pull.id), ready.slots)
        assertEquals(List(6) { "休息日" } + listOf("拉日|背"), ready.days.map { it.label })
    }

    @Test
    fun exportWithoutActionInfoStillRendersHeadingWithZeroActionCount() {
        val text = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 1),
            listOf(PlanSlotEntity("cycle", 0, 0, true, push.id, push.name)),
            listOf(push)
        ).getOrThrow()
        assertTrue(text.contains("第 1 天 · 推日 \"A\" 强化（0 个动作 · 0 组）"))
        assertTrue(PlanTextCodec.parse(text, listOf(push)) is PlanImportResult.Ready)
    }

    @Test
    fun crossInstallationMatchesPortableUniqueNameOnlyWhenStableIdIsUnknown() {
        val text = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 2),
            listOf(PlanSlotEntity("cycle", 0, 0, true, push.id, push.name)),
            listOf(push)
        ).getOrThrow()
        val localPush = TemplateEntity("another-random-id", push.name, "#abcdef")

        val ready = PlanTextCodec.parse(text, listOf(localPush)) as PlanImportResult.Ready

        assertEquals(listOf(0 to localPush.id), ready.slots)
        assertEquals("推日 \"A\"\n强化", ready.days.first().label)
    }

    @Test
    fun stableIdWinsOverRenamedTemplate() {
        val text = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 1),
            listOf(PlanSlotEntity("cycle", 0, 0, true, push.id, "旧名称")),
            listOf(push)
        ).getOrThrow()
        val renamed = push.copy(name = "新的推日")

        val ready = PlanTextCodec.parse(text, listOf(renamed)) as PlanImportResult.Ready

        assertEquals(listOf(0 to push.id), ready.slots)
        assertEquals("新的推日", ready.days.single().label)
    }

    @Test
    fun v2MetaLineIsAuthoritativeForMatchingNotTheHumanReadableBody() {
        // 人读正文里写「推日」，但识别信息里的 id 指向 push-id：同设备按 id 匹配（即使模板改了名）。
        val json = """{"version":2,"mode":"cycle","length":1,"days":[{"day":1,"kind":"training","templateId":"push-id","templateName":"推日"}]}"""
        val text = "FitNote 分化计划文本 v2\n循环计划 · 共 1 天\n第 1 天 · 推日\n\n$META_NOTE\n#fitnote-plan:v2 $json"

        val ready = PlanTextCodec.parse(text, listOf(push.copy(name = "改过名"), pull)) as PlanImportResult.Ready
        assertEquals(listOf(0 to push.id), ready.slots)
        assertEquals("改过名", ready.days.single().label)
    }

    @Test
    fun invalidIncompleteDuplicateAndUnknownV2InputsNeverBecomeReady() {
        val valid = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 2),
            listOf(
                PlanSlotEntity("cycle", 0, 0, true, push.id, push.name),
                PlanSlotEntity("cycle", 1, 1, true, pull.id, pull.name)
            ),
            listOf(push, pull)
        ).getOrThrow()
        val metaJsonV2 = valid.lines().last().substringAfter(" ")
        val duplicateDay = valid.replace("\"day\":2", "\"day\":1")
        val missingDay = v2Text("""{"version":2,"mode":"cycle","length":2,"days":[{"day":1,"kind":"rest"}]}""")
        val wrongBanner = valid.replaceFirst("FitNote 分化计划文本", "任意文本") // 只破坏人读标题：识别行还在，仍能解析
        val strippedMeta = valid.substringBefore("\n—— 识别信息")
        val brokenMeta = valid.substringBefore("#fitnote-plan:v2") + "#fitnote-plan:v2 {not-json"
        val unknownVersion = valid.replace("#fitnote-plan:v2", "#fitnote-plan:v3")
        val unknownVersionMeta = valid.replace("\"version\":2", "\"version\":9")
        val emptyNameTraining = v2Text(
            """{"version":2,"mode":"cycle","length":1,"days":[{"day":1,"kind":"training","templateId":"unknown","templateName":"不存在"}]}"""
        )
        val badMode = v2Text("""{"version":2,"mode":"monthly","length":1,"days":[{"day":1,"kind":"rest"}]}""")
        val badLength = v2Text("""{"version":2,"mode":"weekly","length":3,"days":[{"day":1,"kind":"rest"},{"day":2,"kind":"rest"},{"day":3,"kind":"rest"}]}""")
        val badKind = v2Text("""{"version":2,"mode":"cycle","length":1,"days":[{"day":1,"kind":"cardio"}]}""")

        val invalids = listOf(
            PlanTextCodec.parse("", listOf(push, pull)),
            PlanTextCodec.parse("{not-json", listOf(push, pull)),
            PlanTextCodec.parse(duplicateDay, listOf(push, pull)),
            PlanTextCodec.parse(missingDay, listOf(push, pull)),
            PlanTextCodec.parse(emptyNameTraining, listOf(push, pull)),
            PlanTextCodec.parse(strippedMeta, listOf(push, pull)),
            PlanTextCodec.parse(brokenMeta, listOf(push, pull)),
            PlanTextCodec.parse(unknownVersion, listOf(push, pull)),
            PlanTextCodec.parse(unknownVersionMeta, listOf(push, pull)),
            PlanTextCodec.parse(badMode, listOf(push, pull)),
            PlanTextCodec.parse(badLength, listOf(push, pull)),
            PlanTextCodec.parse(badKind, listOf(push, pull)),
            PlanTextCodec.parse(valid, listOf(push, pull.copy(name = "不存在", id = "other")))
        )
        invalids.forEach { assertTrue("应当无效：$it", it is PlanImportResult.Invalid) }

        // 具体文案：不支持的版本、缺失识别行、模板不存在 / 重名 / 已归档都保持清晰
        assertTrue((PlanTextCodec.parse(unknownVersion, listOf(push, pull)) as PlanImportResult.Invalid).message.contains("不支持的计划文本版本：3"))
        assertTrue((PlanTextCodec.parse(unknownVersionMeta, listOf(push, pull)) as PlanImportResult.Invalid).message.contains("不支持的计划文本版本：9"))
        assertTrue((PlanTextCodec.parse(strippedMeta, listOf(push, pull)) as PlanImportResult.Invalid).message.contains("缺少末尾的识别信息行"))
        assertTrue((PlanTextCodec.parse(emptyNameTraining, listOf(push, pull)) as PlanImportResult.Invalid).message.contains("不存在"))
        assertTrue((PlanTextCodec.parse(missingDay, listOf(push, pull)) as PlanImportResult.Invalid).message.contains("正好有 2 天"))

        // 旧逻辑：标题被改坏但仍是 old v1 文本时不允许导入
        val legacyWrongBanner = legacyV1Text("cycle", 1, """[{"day":1,"kind":"rest"}]""").replaceFirst("FitNote 分化计划文本", "任意文本")
        assertTrue((PlanTextCodec.parse(legacyWrongBanner, listOf(push, pull)) as PlanImportResult.Invalid).message.contains("无法识别文本标题"))

        // 换设备（id 对不上）且本机有两个同名模板 → 无法安全匹配
        val portableTextWithAmbiguousName = valid.replace("\"templateId\":\"${pull.id}\"", "\"templateId\":\"unknown-pull-id\"")
        assertTrue(PlanTextCodec.parse(portableTextWithAmbiguousName, listOf(push, pull, pull.copy(id = "pull-2"))) is PlanImportResult.Invalid)

        assertTrue(metaJsonV2.contains("\"mode\":\"cycle\""))
        // v2 的识别行在就不依赖人读标题：标题被改成别的字仍能解析（识别行才是机器读的）
        assertTrue(PlanTextCodec.parse(wrongBanner, listOf(push, pull)) is PlanImportResult.Ready)
    }

    @Test
    fun unavailableSavedSlotIsReportedInsteadOfSilentlyBecomingRest() {
        val text = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 1),
            listOf(PlanSlotEntity("cycle", 0, enabled = true, templateId = deleted.id, templateName = deleted.name)),
            listOf(push)
        ).getOrThrow()

        val result = PlanTextCodec.parse(text, listOf(push))

        assertTrue(text.contains("第 1 天 · 旧日（模板已删除或归档，无法迁移）"))
        assertTrue(text.contains("\"kind\":\"unavailable\""))
        assertTrue(result is PlanImportResult.Invalid)
        assertTrue((result as PlanImportResult.Invalid).message.contains("旧日"))
    }

    @Test
    fun deletedStableIdIsNotReassignedToANewTemplateWithTheSameName() {
        val text = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 1),
            listOf(PlanSlotEntity("cycle", 0, 0, true, deleted.id, deleted.name)),
            listOf(push.copy(id = deleted.id))
        ).getOrThrow()

        val result = PlanTextCodec.parse(text, listOf(deleted, push.copy(id = "replacement")))

        assertTrue(result is PlanImportResult.Invalid)
        assertTrue((result as PlanImportResult.Invalid).message.contains("已删除"))
    }

    // ---- 向后兼容：旧版 v1（标题 + pretty JSON）仍可导入 ----

    @Test
    fun legacyV1JsonTextStillImports() {
        val legacy = legacyV1Text(
            "cycle",
            2,
            """
            [
              { "day": 1, "kind": "training", "templateId": "push-id", "templateName": "旧名称" },
              { "day": 2, "kind": "rest" }
            ]
            """.trimIndent()
        )

        val ready = PlanTextCodec.parse(legacy, listOf(push, pull)) as PlanImportResult.Ready
        assertEquals("cycle", ready.mode)
        assertEquals(2, ready.length)
        assertEquals(listOf(0 to push.id), ready.slots)
        assertEquals(listOf("推日 \"A\"\n强化", "休息日"), ready.days.map { it.label })

        // 旧版里模板已删除（unavailable）依旧报错
        val legacyUnavailable = legacyV1Text(
            "cycle",
            1,
            """[{"day":1,"kind":"unavailable","templateId":"old-id","templateName":"旧日"}]"""
        )
        val invalid = PlanTextCodec.parse(legacyUnavailable, listOf(push)) as PlanImportResult.Invalid
        assertTrue(invalid.message.contains("旧日"))
    }

    @Test
    fun legacyV1UnsupportedVersionIsRejected() {
        val v99 = """
            FitNote 分化计划文本 v1（复制下方全部内容）
            { "version": 99, "mode": "cycle", "length": 1, "days": [ { "day": 1, "kind": "rest" } ] }
        """.trimIndent()
        val invalid = PlanTextCodec.parse(v99, listOf(push)) as PlanImportResult.Invalid
        assertTrue(invalid.message.contains("不支持的计划文本版本：99"))
    }

    @Test
    fun exportWithoutSavedPlanIsAnErrorAndDoesNotInventPlan() {
        assertTrue(PlanTextCodec.export(null, emptyList(), listOf(push)).isFailure)
    }

    // ---- helpers ----

    private fun v2Text(metaJson: String): String =
        "FitNote 分化计划文本 v2\n循环计划 · 共 1 天\n第 1 天 · 休息日\n\n$META_NOTE\n#fitnote-plan:v2 $metaJson"

    private fun legacyV1Text(mode: String, length: Int, daysJson: String): String =
        "FitNote 分化计划文本 v1（复制下方全部内容）\n" +
            "{\n  \"version\": 1,\n  \"mode\": \"$mode\",\n  \"length\": $length,\n  \"days\": $daysJson\n}"

    private companion object {
        const val META_NOTE = "—— 识别信息（导入匹配模板用，请连同上面内容一起复制，不要修改）——"
    }
}