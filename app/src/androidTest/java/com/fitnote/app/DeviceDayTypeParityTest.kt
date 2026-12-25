package com.fitnote.app

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.longClick
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class DeviceDayTypeParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val database by lazy {
        AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
    }
    private val date: String = YearMonth.now().atDay(14).toString()
    private val currentMonth = YearMonth.now().monthValue

    @Before
    fun clearTrainingFacts() = runBlocking {
        database.withTransaction {
            val dao = database.dao()
            dao.clearStages()
            dao.clearEntries()
            dao.clearDayActions()
            dao.clearDayTemplates()
            dao.clearDays()
        }
    }

    @Test
    fun restReasonAndColorAreEditableDistinctInCalendarsAndSurviveActivityRestart() {
        openDayTypeFromMonth()
        replaceText("day-type-rest-reason", "腿伤休整")
        selectColor("E56388")
        save("day-type-save-rest")
        waitForTagGone("day-type-dialog")
        compose.onNodeWithTag("calendar-day-$date").performClick()
        waitForText("day-type-rest-detail", "主动休息日")
        compose.onNodeWithTag("day-type-rest-reason").assertTextContains("腿伤休整", substring = true)
        compose.onNodeWithTag("day-type-rest-color").assertTextContains("#E56388", substring = true)

        compose.activityRule.scenario.recreate()
        waitForTag("day-type-rest-detail")
        compose.onNodeWithTag("day-type-rest-reason").assertTextContains("腿伤休整", substring = true)
        compose.onNodeWithTag("day-type-rest-color").assertTextContains("#E56388", substring = true)

        backToMonth()
        compose.onNodeWithTag("calendar-day-$date").assertContentDescriptionContains("休息日", substring = true)
        compose.onNodeWithTag("calendar-year-entry").performClick()
        waitForTag("annual-overview")
        compose.onNodeWithTag("annual-month-$currentMonth")
            .assertContentDescriptionContains("休息 1 天", substring = true)
    }

    @Test
    fun aerobicIsEditableDistinctFromStrengthAndCanBeCancelledWithoutDeletingStrength() {
        runBlocking {
            database.withTransaction {
                val dao = database.dao()
                dao.putAction(ActionEntity("ui-day-type-bench", "卧推"))
                dao.putDay(DayEntity(date))
                dao.putDayTemplates(listOf(DayTemplateEntity("ui-strength", date, "胸日", "#378BFF")))
                dao.putDayActions(listOf(DayActionEntity(date, "ui-strength", "ui-day-type-bench", 0, 2)))
                dao.putEntry(EntryEntity("ui-strength-entry", date, "ui-strength", "ui-day-type-bench", 0, "NORMAL"))
                dao.putStage(StageEntity("ui-strength-stage", "ui-strength-entry", 0, 10, 50.0))
            }
        }
        openDayTypeFromMonth()
        compose.onNodeWithTag("day-type-choose-aerobic").performClick()
        replaceText("day-type-aerobic-name", "慢跑")
        replaceText("day-type-aerobic-minutes", "35")
        selectColor("E56388")
        save("day-type-save-aerobic")
        waitForTagGone("day-type-dialog")
        compose.onNodeWithTag("calendar-day-$date").performClick()
        waitForText("day-type-aerobic-detail", "有氧 · 35 分钟")
        compose.onNodeWithText("慢跑").assertTextContains("慢跑")
        compose.onNodeWithText("卧推").assertTextContains("卧推")

        backToMonth()
        compose.onNodeWithTag("calendar-day-$date")
            .assertContentDescriptionContains("力量和有氧训练", substring = true)
        compose.onNodeWithTag("calendar-year-entry").performClick()
        waitForTag("annual-overview")
        compose.onNodeWithTag("annual-month-$currentMonth")
            .assertContentDescriptionContains("力量 1 天，有氧 1 天，休息 0 天", substring = true)

        compose.onNodeWithTag("annual-month-$currentMonth").performScrollTo().performClick()
        compose.onNodeWithTag("calendar-day-$date").performTouchInput { longClick() }
        waitForTag("day-type-dialog")
        compose.onNodeWithTag("day-type-clear").performScrollTo().performClick()
        waitForTagGone("day-type-dialog")
        compose.onNodeWithTag("calendar-day-$date").performClick()
        waitForTextPresent("卧推")
        compose.onNodeWithTag("day-type-aerobic-detail").assertDoesNotExist()
        compose.onNodeWithText("卧推").assertTextContains("卧推")
        runBlocking {
            assertTrue(database.dao().dayTemplates().none { it.isAerobic })
            assertTrue(database.dao().entries().any { it.id == "ui-strength-entry" })
        }
    }

    private fun openDayTypeFromMonth() {
        compose.onNode(hasText("日历") and hasClickAction()).performClick()
        waitForTag("calendar-day-$date")
        compose.onNodeWithTag("calendar-day-$date").performTouchInput { longClick() }
        waitForTag("day-type-dialog")
    }

    private fun backToMonth() {
        compose.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
        waitForTag("calendar-day-$date")
    }

    private fun replaceText(tag: String, value: String) {
        val node = compose.onNodeWithTag(tag)
        node.performScrollTo().performClick()
        node.performTextInput(value)
    }

    private fun selectColor(hex: String) {
        compose.onNodeWithTag("day-type-color-$hex").performScrollTo().performClick()
    }

    private fun save(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching { compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
                    .getOrDefault(false)) return
            check(System.currentTimeMillis() < deadline) { "等待 $tag 超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForText(tag: String, expected: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            val matches = runCatching {
                compose.onNodeWithTag(tag).assertTextContains(expected, substring = true)
                true
            }.getOrDefault(false)
            if (matches) return
            check(System.currentTimeMillis() < deadline) { "等待 $tag 更新为 $expected 超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForTagGone(tag: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()) return
            check(System.currentTimeMillis() < deadline) { "等待 $tag 消失超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForTextPresent(text: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (compose.onAllNodes(hasText(text)).fetchSemanticsNodes().isNotEmpty()) return
            check(System.currentTimeMillis() < deadline) { "等待文本 $text 超时" }
            Thread.sleep(80)
        }
    }
}
