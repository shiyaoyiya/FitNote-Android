package com.fitnote.app

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.TemporalAdjusters

@RunWith(AndroidJUnit4::class)
class DeviceCalendarParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun calendarShowsWeeklyVolumeDailyCapacitySwipesMonthsAndRecomputesAfterEdits() {
        val today = LocalDate.now()
        val weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val currentDate = today.toString()
        val previousDate = weekStart.minusDays(3).toString()
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val actionId = "a:calendar-device"
        val currentTemplate = "calendar-strength-template"
        val previousTemplate = "calendar-previous-template"
        val currentEntry = EntryEntity("calendar-current-entry", currentDate, currentTemplate, actionId, 0, "NORMAL")
        val previousEntry = EntryEntity("calendar-previous-entry", previousDate, previousTemplate, actionId, 0, "NORMAL")
        val currentStage = StageEntity("calendar-current-stage", currentEntry.id, 0, 10, 50.0)
        val previousStage = StageEntity("calendar-previous-stage", previousEntry.id, 0, 10, 30.0)

        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearDayActions()
                dao.putAction(ActionEntity(actionId, "月历固定动作", bodyweightMode = "EXTERNAL"))
                dao.putDays(listOf(DayEntity(currentDate, color = "#378BFF"), DayEntity(previousDate, color = "#18B68C")))
                dao.putDayTemplates(
                    listOf(
                        DayTemplateEntity(currentTemplate, currentDate, "合成训练", "#378BFF"),
                        DayTemplateEntity(previousTemplate, previousDate, "上周训练", "#18B68C")
                    )
                )
                dao.putEntries(listOf(currentEntry, previousEntry))
                dao.putStages(listOf(currentStage, previousStage))
            }
        }

        compose.onNodeWithText("日历").performClick()
        waitForTag("weekly-current-volume")
        compose.onNodeWithTag("weekly-current-volume").assertTextEquals("500 kg")
        compose.onNodeWithTag("weekly-previous-volume").assertTextEquals("上周 300 kg")
        compose.onNodeWithTag("weekly-volume-change").assertTextEquals("较上周 +200 kg（+66.7%）")
        compose.onNodeWithTag("calendar-volume-$currentDate", useUnmergedTree = true).assertTextEquals("500kg")
        compose.onNodeWithTag("calendar-day-$currentDate")
            .assertContentDescriptionContains("力量训练 合成训练 容量 500 kg", substring = true)
        compose.onNodeWithText("合成训练", useUnmergedTree = true).assertIsDisplayed()

        runBlocking { dao.putStage(currentStage.copy(reps = 14)) }
        waitForText("weekly-current-volume", "700 kg")
        waitForText("weekly-volume-change", "较上周 +400 kg（+133.3%）")
        waitForText("calendar-volume-$currentDate", "700kg", unmerged = true)

        val initialMonth = YearMonth.now()
        val nextMonth = initialMonth.plusMonths(1)
        compose.onNodeWithTag("calendar-month-pager").performTouchInput { swipeLeft() }
        waitForText("", "${nextMonth.year} 年 ${nextMonth.monthValue} 月", useTag = false)
        compose.onNodeWithTag("weekly-current-volume").assertTextEquals("700 kg")
        compose.onNodeWithTag("calendar-month-pager").performTouchInput { swipeRight() }
        waitForText("", "${initialMonth.year} 年 ${initialMonth.monthValue} 月", useTag = false)
        compose.onNodeWithTag("calendar-volume-$currentDate", useUnmergedTree = true).assertTextEquals("700kg")
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode(); true }.getOrDefault(false).not()) {
            check(System.currentTimeMillis() < deadline) { "等待 $tag 出现超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForText(tag: String, expected: String, useTag: Boolean = true, unmerged: Boolean = false) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            val matches = runCatching {
                if (useTag) compose.onNodeWithTag(tag, useUnmergedTree = unmerged).assertTextEquals(expected)
                else compose.onNodeWithText(expected).assertIsDisplayed()
                true
            }.getOrDefault(false)
            if (matches) return
            check(System.currentTimeMillis() < deadline) { "等待 $expected 超时" }
            Thread.sleep(80)
        }
    }
}
