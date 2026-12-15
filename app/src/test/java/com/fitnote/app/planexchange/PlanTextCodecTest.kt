package com.fitnote.app.planexchange

import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanTextCodecTest {
    private val push = TemplateEntity("push-id", "推日 \"A\"\n强化", "#112233")
    private val pull = TemplateEntity("pull-id", "拉日|背", "#223344", position = 1)
    private val deleted = TemplateEntity("old-id", "旧日", "#000000", deletedAt = 5)

    @Test
    fun cycleExportRoundTripsTrainingAndExplicitRestIncludingSpecialNames() {
        val plan = PlanEntity(mode = "cycle", cycleLength = 4)
        val slots = listOf(
            PlanSlotEntity("cycle", 0, 0, true, push.id, "旧名称"),
            PlanSlotEntity("cycle", 1, 1, false),
            PlanSlotEntity("cycle", 2, 2, true, pull.id, pull.name),
            PlanSlotEntity("cycle", 3, 3, false)
        )

        val text = PlanTextCodec.export(plan, slots, listOf(push, pull, deleted)).getOrThrow()
        val result = PlanTextCodec.parse(text, listOf(push, pull, deleted))

        assertTrue(text.contains("推日"))
        assertTrue(text.contains("\"version\": 1"))
        val ready = result as PlanImportResult.Ready
        assertEquals("cycle", ready.mode)
        assertEquals(4, ready.length)
        assertEquals(listOf(0 to push.id, 2 to pull.id), ready.slots)
        assertEquals(listOf("推日 \"A\"\n强化", "休息日", "拉日|背", "休息日"), ready.days.map { it.label })
    }

    @Test
    fun weeklyAlwaysExportsSevenOrderedDaysAndMarksMissingSlotsRest() {
        val plan = PlanEntity(mode = "week", cycleLength = 99)
        val slots = listOf(
            PlanSlotEntity("weekly", 6, 6, true, pull.id, pull.name),
            PlanSlotEntity("cycle", 0, 0, true, push.id, push.name)
        )

        val text = PlanTextCodec.export(plan, slots, listOf(push, pull)).getOrThrow()
        val ready = PlanTextCodec.parse(text, listOf(push, pull)) as PlanImportResult.Ready

        assertEquals("weekly", ready.mode)
        assertEquals(7, ready.length)
        assertEquals(listOf(6 to pull.id), ready.slots)
        assertEquals(List(6) { "休息日" } + listOf("拉日|背"), ready.days.map { it.label })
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
    fun invalidIncompleteDuplicateAndUnknownInputsNeverBecomeReady() {
        val valid = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 2),
            listOf(
                PlanSlotEntity("cycle", 0, 0, true, push.id, push.name),
                PlanSlotEntity("cycle", 1, 1, true, pull.id, pull.name)
            ),
            listOf(push, pull)
        ).getOrThrow()
        val duplicateDay = valid.replace("\"day\": 2", "\"day\": 1")
        val missingDay = valid.substringBeforeLast("\n  },", "").trimEnd() + "\n"
        val duplicateNames = listOf(push, pull, pull.copy(id = "pull-2"))
        val portableTextWithAmbiguousName = valid.replace(pull.id, "unknown-pull-id")
        val unknown = valid.replace(pull.id, "no-such-id").replace(pull.name, "不存在")
        val wrongBanner = valid.replace("FitNote 分化计划文本", "任意文本")

        listOf(
            PlanTextCodec.parse("", listOf(push, pull)),
            PlanTextCodec.parse("{not-json", listOf(push, pull)),
            PlanTextCodec.parse(duplicateDay, listOf(push, pull)),
            PlanTextCodec.parse(missingDay, listOf(push, pull)),
            PlanTextCodec.parse(unknown, listOf(push, pull)),
            PlanTextCodec.parse(wrongBanner, listOf(push, pull)),
            PlanTextCodec.parse(valid, listOf(push, pull.copy(name = "不存在", id = "other")))
        ).forEach { assertTrue(it is PlanImportResult.Invalid) }
        assertTrue(PlanTextCodec.parse(portableTextWithAmbiguousName, duplicateNames) is PlanImportResult.Invalid)
    }

    @Test
    fun unavailableSavedSlotIsReportedInsteadOfSilentlyBecomingRest() {
        val text = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 1),
            listOf(PlanSlotEntity("cycle", 0, enabled = true, templateId = deleted.id, templateName = deleted.name)),
            listOf(push)
        ).getOrThrow()

        val result = PlanTextCodec.parse(text, listOf(push))

        assertTrue(text.contains("\"kind\": \"unavailable\""))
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

    @Test
    fun exportWithoutSavedPlanIsAnErrorAndDoesNotInventPlan() {
        assertTrue(PlanTextCodec.export(null, emptyList(), listOf(push)).isFailure)
    }
}
