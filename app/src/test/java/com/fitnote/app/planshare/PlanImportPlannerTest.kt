package com.fitnote.app.planshare

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.TemplateEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanImportPlannerTest {

    private fun snapshot(templates: List<Pair<String, List<SnapshotAction>>>) = PlanSnapshot(
        version = 1,
        mode = "cycle",
        length = templates.size,
        days = templates.mapIndexed { index, (name, actions) ->
            SnapshotDay(index + 1, SnapshotDay.KIND_TRAINING, name, "#378BFF", actions)
        }
    )

    @Test
    fun reusesUniqueActionAndCreatesUnknownAndDuplicate() {
        val localActions = listOf(
            ActionEntity("a1", "卧推", archived = false),
            ActionEntity("a2", "飞鸟", archived = false),
            ActionEntity("a3", "飞鸟", archived = false),
            ActionEntity("a4", "划船", archived = false)
        )
        val localTemplates = listOf(TemplateEntity("x1", "旧模板", "#378BFF", 0, null))
        val snapshot = snapshot(
            listOf(
                "胸部" to listOf(SnapshotAction("卧推", 4), SnapshotAction("飞鸟", 3)),
                "背部" to listOf(SnapshotAction("划船", 5))
            )
        )

        val plan = PlanImportPlanner.plan(snapshot, localActions, localTemplates)
        val chest = plan.templates[0]
        val back = plan.templates[1]

        assertEquals("胸部（共享）", chest.snapshotName)
        val chestActions = chest.actions
        assertTrue(chestActions[0].createsAction.not())
        assertEquals("a1", chestActions[0].localActionId)
        assertTrue(chestActions[1].createsAction)
        assertEquals("背部（共享）", back.snapshotName)
        assertTrue(back.actions[0].createsAction.not())
        assertEquals("a4", back.actions[0].localActionId)
        assertEquals(1, plan.newActionIds.size)
    }

    @Test
    fun copyNameIsSuffixesWhenSharedNameAlreadyExists() {
        val occupied = setOf("胸部（共享）", "胸部（共享 2）")
        assertEquals("胸部（共享 3）", PlanImportPlanner.nextCopyName("胸部", occupied))
        assertEquals("胸部（共享）", PlanImportPlanner.nextCopyName("胸部", emptySet()))
    }

    @Test
    fun plannerDoesNotMutateLocalInputs() {
        val localActions = listOf(ActionEntity("a1", "卧推", archived = false))
        val localTemplates = listOf(TemplateEntity("x1", "旧模板", "#378BFF", 0, null))
        val snapshot = snapshot(listOf("胸部" to listOf(SnapshotAction("卧推", 4))))

        val beforeActions = localActions.map { it.copy() }
        val beforeTemplates = localTemplates.map { it.copy() }
        PlanImportPlanner.plan(snapshot, localActions, localTemplates)

        assertEquals(beforeActions, localActions)
        assertEquals(beforeTemplates, localTemplates)
    }

    @Test
    fun archivedActionIsNotMatchedForReuse() {
        val localActions = listOf(
            ActionEntity("a1", "卧推", archived = true),
            ActionEntity("a2", "飞鸟", archived = false)
        )
        val snapshot = snapshot(listOf("胸部" to listOf(SnapshotAction("卧推", 4))))
        val plan = PlanImportPlanner.plan(snapshot, localActions, emptyList())
        assertTrue(plan.templates[0].actions[0].createsAction)
        assertFalse(plan.templates[0].actions[0].localActionId == "a1")
    }
}
