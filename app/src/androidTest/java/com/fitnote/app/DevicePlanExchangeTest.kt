package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.planexchange.PlanTextCodec
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import kotlinx.coroutines.runBlocking

@RunWith(AndroidJUnit4::class)
class DevicePlanExchangeTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val push = TemplateEntity("exchange-push", "推日", "#112233")
    private val pull = TemplateEntity("exchange-pull", "拉日", "#223344", position = 1)

    @Before
    fun seedCurrentPlan() {
        db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking {
            db.withTransaction {
                dao.clearPlanSlots()
                dao.clearPlans()
                dao.clearTemplateActions()
                dao.clearTemplates()
                dao.clearActions()
                dao.putTemplates(listOf(push, pull))
                dao.putPlan(PlanEntity(mode = "cycle", cycleLength = 3))
                dao.putPlanSlots((0 until 3).map { day ->
                    PlanSlotEntity(
                        mode = "cycle",
                        dayIndex = day,
                        enabled = day == 0,
                        templateId = push.id.takeIf { day == 0 },
                        templateName = push.name.takeIf { day == 0 }.orEmpty()
                    )
                })
            }
        }
        settle()
    }

    @Test
    fun previewNeverWritesAndOnlyConfirmationReplacesTheCurrentPlan() {
        openProfile()
        compose.onNodeWithTag("plan-exchange-open").performScrollTo().performClick()
        compose.onNodeWithTag("plan-export-text").assertTextEquals(
            PlanTextCodec.export(
                PlanEntity(mode = "cycle", cycleLength = 3),
                listOf(PlanSlotEntity("cycle", 0, 0, true, push.id, push.name)),
                listOf(push, pull)
            ).getOrThrow()
        )
        val replacement = PlanTextCodec.export(
            PlanEntity(mode = "weekly", cycleLength = 3),
            listOf(PlanSlotEntity("weekly", 2, 2, true, pull.id, pull.name)),
            listOf(push, pull)
        ).getOrThrow()
        compose.onNodeWithTag("plan-import-text").performTextReplacement(replacement)
        compose.onNodeWithTag("plan-import-preview").performScrollTo().performClick()
        compose.onNodeWithTag("plan-import-summary").performScrollTo()
            .assertTextEquals("按周 · 7 天 · 尚待确认")

        assertEquals("cycle", runBlocking { dao.plan()?.mode })
        assertEquals("cycle", runBlocking { dao.planSlots().first().mode })

        compose.onNodeWithTag("plan-import-confirm").performClick()
        waitFor {
            runBlocking {
                dao.plan()?.mode == "weekly" &&
                    dao.planSlots().singleOrNull {
                        it.mode == "weekly" && it.dayIndex == 2
                    }?.templateId == pull.id
            }
        }
        val weekly = runBlocking { dao.planSlots().filter { it.mode == "weekly" }.associateBy { it.dayIndex } }
        assertEquals(7, weekly.size)
        assertEquals(listOf(2), weekly.values.filter { it.enabled }.map { it.dayIndex })
        compose.onNodeWithTag("plan-import-confirm").assertDoesNotExist()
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
            if (System.currentTimeMillis() >= deadline) error("等待计划交换结果超时")
            Thread.sleep(70)
            compose.mainClock.advanceTimeBy(100)
        }
    }
}
