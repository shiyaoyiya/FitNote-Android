package com.fitnote.app

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 模板排序回归：本地模板卡片与模板详情动作卡片都要支持长按拖起、连续跨越多个槽位，
 * 并且保留点击进入详情、左滑露出删除/移出按钮的老能力。
 */
@RunWith(AndroidJUnit4::class)
class DeviceTemplateReorderTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()

    @Before
    fun seed() = runBlocking {
        db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        db.withTransaction {
            dao.clearTemplateActions()
            dao.clearTemplates()
            dao.clearDayActions()
            dao.clearDayTemplates()
            dao.clearActions()
            dao.putActions((1..8).map { ActionEntity("a$it", "动作 $it", createdAt = it.toLong()) })
            dao.putTemplate(TemplateEntity("t1", "模板一", "#378BFF", 0))
            dao.putTemplate(TemplateEntity("t2", "模板二", "#18B68C", 1))
            dao.putTemplate(TemplateEntity("t3", "模板三", "#E56388", 2))
            dao.putTemplateActions((1..5).map { TemplateActionEntity("t1", "a$it", it - 1, 3) })
        }
        settle()
    }

    @Test
    fun localTemplatesDragAcrossMultipleCardsAndStillOpenDetail() {
        openTemplatesTab()
        // 进入模板详情（验证卡片点击依旧可用），然后返回。
        compose.onNodeWithTag("template-card-t2").performClick()
        settle()
        waitFor { compose.onAllNodesWithTag("template-detail-action-a1").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithText("返回").performClick()
        settle()

        val rowHeight = with(compose.density) { 96.dp.toPx() }
        compose.onNodeWithTag("template-card-t1").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, rowHeight))
            advanceEventTime(120)
            moveBy(Offset(0f, rowHeight))
            advanceEventTime(200)
            up()
        }
        // 跨越两张卡：模板一 从第 1 位拖到第 3 位。
        waitFor {
            runBlocking {
                dao.templates().filter { it.deletedAt == null }.sortedBy { it.position }.map { it.id } ==
                    listOf("t2", "t3", "t1")
            }
        }
        compose.onNodeWithTag("template-card-t1").assertIsDisplayed()
    }

    @Test
    fun templateDetailActionsDragAcrossMultipleCardsAndSwipeRemoveStillWorks() {
        openTemplatesTab()
        compose.onNodeWithTag("template-card-t1").performClick()
        settle()
        waitFor { compose.onAllNodesWithTag("template-detail-action-a1").fetchSemanticsNodes().isNotEmpty() }

        val dragDistance = with(compose.density) { 300.dp.toPx() }
        compose.onNodeWithTag("template-detail-action-a1").performTouchInput {
            down(center)
            advanceEventTime(viewConfiguration.longPressTimeoutMillis + 100)
            moveBy(Offset(0f, dragDistance))
            advanceEventTime(200)
            up()
        }
        // 动作 1 从队首连跨 3 张，落到 动作 4 之后。
        waitFor {
            runBlocking {
                dao.templateActions().filter { it.templateId == "t1" }.sortedBy { it.position }.map { it.actionId } ==
                    listOf("a2", "a3", "a4", "a1", "a5")
            }
        }

        // 左滑露出「移出」按钮并点击。
        compose.onNodeWithTag("template-detail-action-a2").performTouchInput { swipeLeft() }
        settle()
        compose.onNodeWithTag("template-action-remove-a2").performClick()
        waitFor {
            runBlocking {
                dao.templateActions().filter { it.templateId == "t1" }.sortedBy { it.position }.map { it.actionId } ==
                    listOf("a3", "a4", "a1", "a5")
            }
        }
    }

    private fun openTemplatesTab() {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText("模板") and androidx.compose.ui.test.hasClickAction())
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText("模板") and androidx.compose.ui.test.hasClickAction()).performClick()
        settle()
        waitFor { compose.onAllNodesWithTag("template-card-t1").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待设备上的状态超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}