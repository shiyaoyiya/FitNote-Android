package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingPlanParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val push = TemplateEntity("plan-push", "推日", "#112233", position = 0)
    private val pull = TemplateEntity("plan-pull", "拉日", "#223344", position = 1)
    private val legs = TemplateEntity("plan-legs", "腿日", "#334455", position = 2)

    @Before
    fun seedTemplates() {
        db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking {
            db.withTransaction {
                dao.clearPlanSlots()
                dao.clearPlans()
                dao.clearTemplateActions()
                dao.clearTemplates()
                dao.clearActions()
                dao.clearDayActions()
                dao.clearDayTemplates()
                dao.clearDays()
                dao.clearStages()
                dao.clearEntries()
                dao.putTemplates(listOf(push, pull, legs))
            }
        }
        settle()
    }

    @Test
    fun cycleEditorAddsRemovesClearsAndPersistsExplicitRestAndTemplateOrder() {
        openProfile()
        compose.onNodeWithTag("plan-cycle-add").performScrollTo().performClick()
        compose.onNodeWithTag("plan-day-0-training").performScrollTo().performClick()
        compose.onNodeWithTag("plan-day-2-training").performScrollTo().performClick()
        compose.onNodeWithTag("plan-day-2-template").performScrollTo().performClick()
        compose.onNodeWithTag("plan-template-option-${pull.id}").performClick()
        compose.onNodeWithTag("plan-day-3-remove").performScrollTo().performClick()
        compose.onNodeWithTag("plan-save-state").performScrollTo().assertTextEquals("有未保存的更改")
        compose.onNodeWithTag("plan-save").performScrollTo().performClick()
        waitFor {
            runBlocking {
                dao.plan()?.mode == "cycle" &&
                    dao.planSlots().count { it.mode == "cycle" } == 3
            }
        }

        val plan = runBlocking { dao.plan()!! }
        val slots = runBlocking { dao.planSlots().filter { it.mode == "cycle" }.associateBy { it.dayIndex } }
        assertEquals(3, plan.cycleLength)
        assertTrue(plan.enabled)
        assertTrue(slots.getValue(0).enabled)
        assertEquals(push.id, slots.getValue(0).templateId)
        assertFalse(slots.getValue(1).enabled)
        assertTrue(slots.getValue(2).enabled)
        assertEquals(pull.id, slots.getValue(2).templateId)
        compose.onNodeWithTag("plan-save-state").performScrollTo().assertTextEquals("计划已保存")

        compose.activityRule.scenario.recreate()
        settle()
        openProfile()
        compose.onNodeWithTag("plan-day-2-template-name").performScrollTo().assertTextEquals("模板：拉日")
        val exported = runBlocking { BackupGateway(db).export() }
        val parsed = BackupFormat.parse(exported)
        assertEquals("cycle", parsed.plan?.mode)
        assertEquals("", parsed.plan?.lastActiveDate)
        assertEquals(
            parsed.templates.single { it.name == pull.name }.id,
            parsed.planSlots.single { it.mode == "cycle" && it.dayIndex == 2 }.templateId
        )
    }

    @Test
    fun weeklyPlanSavesRestDaysAndNeverRecommendsASoftDeletedTemplate() {
        val today = LocalDate.now()
        val todayIndex = today.dayOfWeek.value - 1
        openProfile()
        compose.onNodeWithTag("plan-mode-week").performScrollTo().performClick()
        compose.onNodeWithTag("plan-day-$todayIndex-training").performScrollTo().performClick()
        compose.onNodeWithTag("plan-template-option-${push.id}").performClick()
        compose.onNodeWithTag("plan-day-$todayIndex-rest").performScrollTo().performClick()
        compose.onNodeWithTag("plan-day-$todayIndex-training").performScrollTo().performClick()
        compose.onNodeWithTag("plan-template-option-${push.id}").performClick()
        compose.onNodeWithTag("plan-save").performScrollTo().performClick()
        waitFor {
            runBlocking {
                dao.plan()?.mode == "weekly" &&
                    dao.planSlots().any {
                        it.mode == "weekly" && it.dayIndex == todayIndex && it.templateId == push.id
                    }
            }
        }
        assertEquals(7, runBlocking { dao.planSlots().count { it.mode == "weekly" } })
        assertEquals(push.id, runBlocking {
            dao.planSlots().single { it.mode == "weekly" && it.dayIndex == todayIndex }.templateId
        })

        runBlocking { dao.putTemplate(push.copy(deletedAt = 100)) }
        waitFor {
            runCatching {
                compose.onNodeWithTag("plan-day-$todayIndex-missing").fetchSemanticsNode()
            }.isSuccess
        }
        compose.onNodeWithTag("plan-day-$todayIndex-missing").performScrollTo()
        compose.onNode(hasText("日历") and hasClickAction()).performClick()
        settle()
        compose.onNodeWithTag("training-plan-panel").assertDoesNotExist()
        compose.onNodeWithText("分化建议").assertDoesNotExist()
        compose.onNodeWithText("已删除模板").assertDoesNotExist()

        val exported = runBlocking { BackupGateway(db).export() }
        val parsed = BackupFormat.parse(exported)
        assertEquals("weekly", parsed.plan?.mode)
        assertEquals(parsed.templates.single { it.name == push.name }.id, parsed.planSlots.single {
            it.mode == "weekly" && it.dayIndex == todayIndex
        }.templateId)
    }

    private fun openProfile() {
        compose.onNode(hasText("我的") and hasClickAction()).performClick()
        settle()
        compose.onNodeWithTag("plan-mode-cycle").performScrollTo()
    }

    private fun settle(millis: Long = 400) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(120)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 6_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待分化计划更新超时")
            Thread.sleep(70)
            compose.mainClock.advanceTimeBy(100)
        }
    }
}
