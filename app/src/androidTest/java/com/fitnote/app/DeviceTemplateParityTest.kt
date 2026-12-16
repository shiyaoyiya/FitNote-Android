package com.fitnote.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.data.TemplateLinkDraft
import com.fitnote.app.data.TemplateRepository
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTemplateParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()

    @Before
    fun seedActions() = runBlocking {
        db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        db.withTransaction {
            dao.clearTemplateActions()
            dao.clearTemplates()
            dao.clearDayActions()
            dao.clearDayTemplates()
            dao.clearActions()
            dao.putActions((1..10).map { ActionEntity("a$it", "动作 $it", createdAt = it.toLong()) })
            dao.putTemplate(TemplateEntity("long", "长模板", "#378BFF", 0))
            dao.putTemplateActions((1..8).map {
                TemplateActionEntity("long", "a$it", it - 1, it)
            })
            dao.putTemplate(TemplateEntity("sort", "排序模板", "#18B68C", 1))
            dao.putTemplateActions(listOf(
                TemplateActionEntity("sort", "a1", 0, 3),
                TemplateActionEntity("sort", "a2", 1, 4),
                TemplateActionEntity("sort", "a3", 2, 5)
            ))
        }
        settle()
        compose.onNodeWithText("训练").performClick()
        settle()
        compose.onNodeWithText("训练模板").performClick()
        settle()
    }

    @Test
    fun longTemplatePreviewExposesEveryActionAndTarget() {
        compose.onNodeWithText("长模板").assertIsDisplayed()
        compose.onNode(testTag("preview-template-long")).performClick()
        settle()

        compose.onNodeWithText("模板详情").assertIsDisplayed()
        compose.onNodeWithText("动作 8").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("8 组").assertIsDisplayed()
    }

    @Test
    fun actionOrderSupportsDragAndAccessibleButtonAlternative() {
        compose.onNode(testTag("edit-template-sort")).performClick()
        settle()

        val dragDistance = with(compose.density) { 76.dp.toPx() }
        compose.onNodeWithTag("template-action-drag-a1").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, dragDistance))
            advanceEventTime(200)
            up()
        }
        settle()
        compose.onNodeWithTag("save-template").performScrollTo().performClick()
        waitFor { runBlocking {
            dao.templateActions().filter { it.templateId == "sort" }.sortedBy { it.position }.map { it.actionId } ==
                listOf("a2", "a1", "a3")
        } }

        compose.onNode(testTag("edit-template-sort")).performClick()
        settle()
        compose.onNodeWithContentDescription("下移 动作 1").performClick()
        settle()
        compose.onNodeWithTag("save-template").performScrollTo().performClick()
        waitFor { runBlocking {
            dao.templateActions().filter { it.templateId == "sort" }.sortedBy { it.position }.map { it.actionId } ==
                listOf("a2", "a3", "a1")
        } }
        assertEquals(listOf(0, 1, 2), runBlocking {
            dao.templateActions().filter { it.templateId == "sort" }.map { it.position }.sorted()
        })
    }

    @Test
    fun templateCanBeCreatedEditedDuplicatedPreviewedAndSoftDeleted() {
        compose.onNodeWithTag("create-template").performClick()
        settle()
        compose.onNodeWithTag("template-name").performTextInput("自定义计划")
        compose.onNodeWithContentDescription("模板颜色 #8B6CE8").performClick()
        compose.onNodeWithText("动作 1").performScrollTo().performClick()
        compose.onNodeWithText("动作 2").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("template-target-plus-a1").performClick()
        compose.onNodeWithTag("template-target-plus-a1").performClick()
        compose.onNodeWithTag("save-template").performScrollTo().performClick()
        waitFor { runBlocking { dao.templates().any { it.name == "自定义计划" } } }

        val original = runBlocking { dao.templates().first { it.name == "自定义计划" } }
        assertEquals("#8B6CE8", original.color)
        assertEquals(listOf("a1" to 5, "a2" to 3), runBlocking {
            dao.templateActions().filter { it.templateId == original.id }.sortedBy { it.position }
                .map { it.actionId to it.targetSets }
        })

        compose.onNodeWithTag("edit-template-${original.id}").performClick()
        settle()
        compose.onNodeWithTag("template-name").performTextClearance()
        compose.onNodeWithTag("template-name").performTextInput("改良计划")
        compose.onNodeWithContentDescription("模板颜色 #F59E42").performClick()
        compose.onNodeWithTag("template-target-minus-a1").performScrollTo().performClick()
        compose.onNodeWithTag("save-template").performScrollTo().performClick()
        waitFor { runBlocking {
            dao.templates().firstOrNull { it.id == original.id }?.let { it.name == "改良计划" && it.color == "#F59E42" } == true
        } }
        assertEquals(listOf("a1" to 4, "a2" to 3), runBlocking {
            dao.templateActions().filter { it.templateId == original.id }.sortedBy { it.position }
                .map { it.actionId to it.targetSets }
        })

        compose.onNodeWithTag("duplicate-template-${original.id}").performClick()
        waitFor { runBlocking { dao.templates().any { it.name == "改良计划 副本" } } }
        val copy = runBlocking { dao.templates().first { it.name == "改良计划 副本" } }
        assertEquals("#F59E42", copy.color)
        assertEquals(listOf("a1" to 4, "a2" to 3), runBlocking {
            dao.templateActions().filter { it.templateId == copy.id }.sortedBy { it.position }
                .map { it.actionId to it.targetSets }
        })
        assertEquals(0, runBlocking {
            dao.templateActions().filter { it.templateId == copy.id }.minOf { it.position }
        })

        compose.onNodeWithTag("preview-template-${original.id}").performClick()
        settle()
        compose.onNodeWithText("模板详情").assertIsDisplayed()
        compose.onNodeWithText("动作 1").assertIsDisplayed()
        compose.onNodeWithText("4 组").assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        settle()

        compose.onNodeWithTag("delete-template-${original.id}").performClick()
        compose.onNodeWithTag("confirm-delete-template").performClick()
        waitFor { runBlocking { dao.templates().first { it.id == original.id }.deletedAt != null } }
        assertEquals(2, runBlocking {
            dao.templateActions().count { it.templateId == original.id }
        })
        assertEquals(null, runBlocking { dao.templates().first { it.id == copy.id }.deletedAt })
        compose.onNodeWithTag("deleted-template-${original.id}").performScrollTo().assertIsDisplayed()

        compose.onNodeWithText("开始训练").performClick()
        settle()
        assertEquals(0, compose.onAllNodesWithText("改良计划").fetchSemanticsNodes().size)
        compose.onNodeWithText("改良计划 副本").assertIsDisplayed()
    }

    @Test
    fun editingAndSoftDeletingDefinitionPreservesExistingDaySnapshotAndBlocksNewSelection() = runBlocking {
        val repository = TemplateRepository(db)
        val snapshotDate = "2042-01-01"
        val newDate = "2042-01-02"
        val applied = repository.applyToDay(snapshotDate, "sort")
        assertEquals(true, applied)
        val snapshotBefore = dao.dayTemplates().single { it.date == snapshotDate }
        val plannedBefore = dao.dayActions().filter { it.date == snapshotDate }.sortedBy { it.position }

        repository.save(
            id = "sort",
            name = "改名并调整",
            color = "#E56388",
            links = listOf(
                TemplateLinkDraft("a3", 7),
                TemplateLinkDraft("a1", 8)
            )
        )
        assertEquals(snapshotBefore, dao.dayTemplates().single { it.date == snapshotDate })
        assertEquals(plannedBefore, dao.dayActions().filter { it.date == snapshotDate }.sortedBy { it.position })

        val deleted = repository.softDelete("sort")
        assertEquals(true, deleted)
        assertEquals(snapshotBefore, dao.dayTemplates().single { it.date == snapshotDate })
        assertEquals(plannedBefore, dao.dayActions().filter { it.date == snapshotDate }.sortedBy { it.position })
        assertEquals("改名并调整", dao.templates().single { it.id == "sort" }.name)

        val unsafeStart = repository.applyToDay(newDate, "sort")
        assertFalse(unsafeStart)
        assertEquals(emptyList<Any>(), dao.dayTemplates().filter { it.date == newDate })
        assertEquals(emptyList<Any>(), dao.dayActions().filter { it.date == newDate })
    }

    private fun testTag(tag: String) = androidx.compose.ui.test.hasTestTag(tag)

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(200)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待真机 Room 状态超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}
