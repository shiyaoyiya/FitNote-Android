package com.fitnote.app

import android.content.ClipboardManager
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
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
import org.junit.Assert.assertTrue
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

    /** 新版 v2 中文排版：点「复制计划文本」写入真实剪贴板，再把剪贴板内容原样粘回导入框，预览→确认替换后计划保持一致。 */
    @Test
    fun copiedReadableExportRoundTripsThroughClipboardBackIntoTheSamePlan() {
        openProfile()
        compose.onNodeWithTag("plan-exchange-open").performScrollTo().performClick()
        val expected = PlanTextCodec.export(
            PlanEntity(mode = "cycle", cycleLength = 3),
            listOf(PlanSlotEntity("cycle", 0, 0, true, push.id, push.name)),
            listOf(push, pull)
        ).getOrThrow()
        compose.onNodeWithTag("plan-export-text").performScrollTo().assertTextEquals(expected)
        assertTrue("导出应以中文标题开头", expected.startsWith("FitNote 分化计划文本 v2"))
        assertTrue(expected.contains("循环计划 · 共 3 天"))
        assertTrue(expected.contains("第 1 天 · 推日（0 个动作 · 0 组）"))
        assertTrue(expected.contains("第 2 天 · 休息日"))
        assertTrue(expected.lines().last().startsWith("#fitnote-plan:v2 {"))

        compose.onNodeWithTag("plan-export-copy").performScrollTo().performClick()
        settle()
        val clipboard = InstrumentationRegistry.getInstrumentation().targetContext
            .getSystemService(ClipboardManager::class.java)
        val copied = clipboard.primaryClip?.getItemAt(0)?.text?.toString().orEmpty()
        assertEquals(expected, copied)

        // 粘贴回同一个计划：旧计划是 cycle/3 天且第 1 天推日 → 预览应显示一致
        compose.onNodeWithTag("plan-import-text").performScrollTo().performTextReplacement(copied)
        compose.onNodeWithTag("plan-import-preview").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("plan-import-summary").performScrollTo()
            .assertTextEquals("循环 · 3 天 · 尚待确认")
        compose.onNodeWithTag("plan-import-day-0").performScrollTo().assertTextEquals("第 1 天：推日")
        compose.onNodeWithTag("plan-import-day-1").performScrollTo().assertTextEquals("第 2 天：休息日")
        compose.onNodeWithTag("plan-import-day-2").performScrollTo().assertTextEquals("第 3 天：休息日")

        // 确认替换后结果与原来一致（往返一致）
        compose.onNodeWithTag("plan-import-confirm").performClick()
        waitFor {
            runBlocking {
                dao.plan()?.mode == "cycle" &&
                    dao.planSlots().singleOrNull {
                        it.mode == "cycle" && it.dayIndex == 0
                    }?.templateId == push.id
            }
        }
        val slots = runBlocking { dao.planSlots().filter { it.mode == "cycle" }.associateBy { it.dayIndex } }
        assertEquals(3, slots.size)
        assertEquals(listOf(0), slots.values.filter { it.enabled }.map { it.dayIndex })
        assertEquals(push.id, slots.getValue(0).templateId)
    }

    private fun openProfile() {
        // 首次启动会有「第一次训练」引导弹层：勾「不再提示」后点右上角 × 关闭。
        if (compose.onAllNodesWithText("不再提示").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithText("不再提示").performClick()
            compose.waitForIdle()
        }
        if (compose.onAllNodesWithTag("first-workout-guide-ok").fetchSemanticsNodes().isNotEmpty()) {
            compose.onNodeWithTag("first-workout-guide-ok").performClick()
            compose.waitForIdle()
        }
        // 顶栏右侧「我的」按钮（header-me）→ 面板「分化计划」二级页（旧的底栏「我的」tab 已改版）。
        compose.waitUntil(15_000) {
            compose.onAllNodesWithTag("header-me").fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        // 主界面在横向 pager 里会有多份 header-me（邻页在屏幕外），取屏幕上可见的那个。
        visibleNode("header-me").performClick()
        val opened = runCatching {
            compose.waitUntil(4_000) {
                compose.onAllNodesWithTag("menu-account-card").fetchSemanticsNodes().isNotEmpty()
            }
        }.isSuccess
        if (!opened) {
            compose.waitForIdle()
            visibleNode("header-me").performClick()
            compose.waitUntil(10_000) {
                compose.onAllNodesWithTag("menu-account-card").fetchSemanticsNodes().isNotEmpty()
            }
        }
        runCatching { compose.onNodeWithText("分化计划").performScrollTo() }
        compose.onNodeWithText("分化计划").performClick()
        compose.waitUntil(20_000) {
            compose.onAllNodesWithTag("plan-mode-cycle").fetchSemanticsNodes().isNotEmpty()
        }
        settle()
        visibleNode("plan-mode-cycle").performScrollTo()
    }

    private fun visibleNode(tag: String): androidx.compose.ui.test.SemanticsNodeInteraction {
        val all = compose.onAllNodesWithTag(tag)
        val n = all.fetchSemanticsNodes().size
        for (i in 0 until n) {
            if (runCatching { all[i].isDisplayed() }.getOrDefault(false)) return all[i]
        }
        return all[0]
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
