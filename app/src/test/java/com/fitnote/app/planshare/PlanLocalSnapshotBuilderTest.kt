package com.fitnote.app.planshare

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanLocalSnapshotBuilderTest {

    private fun entities(
        enabled: Boolean = true,
        mode: String = "cycle",
        cycleLength: Int = 3
    ): BuilderSet {
        val templates = listOf(
            TemplateEntity("t1", "胸部", "#378BFF", 0, null),
            TemplateEntity("t2", "归档模板", "#18B68C", 1, 1L),
            TemplateEntity("t3", "背部", "#8B6CE8", 2, null)
        )
        val actions = listOf(
            ActionEntity("a1", "卧推", createdAt = 0, archived = false),
            ActionEntity("a2", "飞鸟", createdAt = 0, archived = false),
            ActionEntity("a3", "下拉", createdAt = 0, archived = false),
            ActionEntity("a4", "坐姿划船", createdAt = 0, archived = true)
        )
        val links = listOf(
            TemplateActionEntity("t1", "a1", 0, 4),
            TemplateActionEntity("t1", "a2", 1, 3),
            TemplateActionEntity("t2", "a4", 0, 4),
            TemplateActionEntity("t3", "a3", 0, 5)
        )
        val plan = PlanEntity(enabled = enabled, mode = mode, cycleLength = cycleLength)
        return BuilderSet(plan, templates, actions, links)
    }

    private data class BuilderSet(
        val plan: PlanEntity,
        val templates: List<TemplateEntity>,
        val actions: List<ActionEntity>,
        val links: List<TemplateActionEntity>
    )

    @Test
    fun disabledPlanIsRejected() {
        val set = entities(enabled = false)
        val result = PlanLocalSnapshotBuilder.build(
            set.plan, emptyList(), set.templates, set.actions, set.links
        )
        assertTrue(result.isFailure)
    }

    @Test
    fun cycleLongerThanFourteenIsRejected() {
        val set = entities(cycleLength = 15)
        val result = PlanLocalSnapshotBuilder.build(
            set.plan, emptyList(), set.templates, set.actions, set.links
        )
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("14") == true)
    }

    @Test
    fun missingTemplateIsRejected() {
        val set = entities()
        val slots = listOf(PlanSlotEntity("cycle", 0, enabled = true, templateId = "missing", templateName = "幻影"))
        val result = PlanLocalSnapshotBuilder.build(set.plan, slots, set.templates, set.actions, set.links)
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message?.contains("幻影") == true)
    }

    @Test
    fun templateWithNoValidActionsIsRejected() {
        val set = entities()
        val slots = listOf(PlanSlotEntity("cycle", 0, enabled = true, templateId = "t2", templateName = "归档模板"))
        val result = PlanLocalSnapshotBuilder.build(set.plan, slots, set.templates, set.actions, set.links)
        assertTrue(result.isFailure)
    }

    @Test
    fun allRestPlanIsRejected() {
        val set = entities()
        val slots = (0 until 3).map { PlanSlotEntity("cycle", it, enabled = false, templateId = null, templateName = "") }
        val result = PlanLocalSnapshotBuilder.build(set.plan, slots, set.templates, set.actions, set.links)
        assertTrue(result.isFailure)
    }

    @Test
    fun validPlanFreezesSnapshotWithOrderedActions() {
        val set = entities()
        val slots = listOf(
            PlanSlotEntity("cycle", 0, enabled = true, templateId = "t1", templateName = "胸部"),
            PlanSlotEntity("cycle", 1, enabled = false, templateId = null, templateName = ""),
            PlanSlotEntity("cycle", 2, enabled = true, templateId = "t3", templateName = "背部")
        )
        val result = PlanLocalSnapshotBuilder.build(set.plan, slots, set.templates, set.actions, set.links).getOrThrow()
        assertEquals("cycle", result.mode)
        assertEquals(3, result.length)
        assertEquals(2, result.snapshot.trainingDayCount)
        assertEquals(4, result.snapshot.days[0].actions[0].targetSets)
        assertTrue(result.snapshot.days[1].isTraining.not())
        assertEquals("背部", result.snapshot.days[2].templateName)
        assertEquals("下拉", result.snapshot.days[2].actions[0].name)
    }
}
