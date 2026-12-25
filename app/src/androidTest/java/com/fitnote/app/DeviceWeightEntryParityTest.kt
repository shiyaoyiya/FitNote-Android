package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.WeightRecordEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceWeightEntryParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val today: LocalDate = LocalDate.now()

    @Before
    fun clearWeights() {
        db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        runBlocking { db.withTransaction { dao.clearWeights() } }
        settle()
    }

    @Test
    fun homeQuickEntryWritesTheSameTodayFactShownByBodyTrendAndCalendar() {
        compose.onNodeWithTag("home-weight-value").performScrollTo().performTextInput("71.2")
        compose.onNodeWithTag("home-record-weight").performScrollTo().performClick()
        waitFor { runBlocking { dao.weights().singleOrNull { it.date == today.toString() }?.weightKg == 71.2 } }

        compose.onNode(hasText("我的") and hasClickAction()).performClick()
        settle()
        compose.onNodeWithTag("body-weight-readout").performScrollTo()
            .assertTextContains("最新：$today · 71.2 kg")
        compose.onNodeWithTag("weight-calendar-day-$today").performScrollTo()
        compose.onNodeWithTag("body-weight-selected-date").performScrollTo()
            .assertTextContains("已选日期：$today · 已有 71.2 kg")
    }

    @Test
    fun bodyCalendarMarksFactsBlocksFutureAndOverwritesTheSelectedDay() {
        val recorded = today.minusDays(2)
        val missing = recorded.minusDays(1)
        seed(listOf(WeightRecordEntity(recorded.toString(), 70.4, 1)))
        compose.onNode(hasText("我的") and hasClickAction()).performClick()
        settle()

        compose.onNodeWithTag("body-weight-calendar-month").performScrollTo()
            .assertTextContains("${today.year} 年 ${today.monthValue} 月")
            // The test window stays inside the current month; swiping forward must not enter a future month.
            compose.onNodeWithTag("body-weight-calendar-pager").performScrollTo().performTouchInput { swipeLeft() }
            settle()
            compose.onNodeWithTag("body-weight-calendar-month").assertTextContains("${today.year} 年 ${today.monthValue} 月")
            // Swiping backward flips to the previous month.
            compose.onNodeWithTag("body-weight-calendar-pager").performTouchInput { swipeRight() }
            settle()
            val previousMonth = today.minusMonths(1)
            compose.onNodeWithTag("body-weight-calendar-month")
                .assertTextContains("${previousMonth.year} 年 ${previousMonth.monthValue} 月")
            compose.onNodeWithTag("body-weight-calendar-pager").performTouchInput { swipeLeft() }
            settle()
            compose.onNodeWithTag("body-weight-calendar-month").assertTextContains("${today.year} 年 ${today.monthValue} 月")
            compose.onNodeWithTag("weight-calendar-day-$recorded").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("body-weight-selected-date").performScrollTo()
            .assertTextContains("已选日期：$recorded · 已有 70.4 kg")

        compose.onNodeWithTag("weight-calendar-day-$missing").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("body-weight-selected-date").performScrollTo()
            .assertTextContains("已选日期：$missing · 尚无记录")

        val future = generateSequence(today.plusDays(1)) { it.plusDays(1) }
            .firstOrNull { it.month == today.month && it.year == today.year }
        if (future != null) {
            compose.onNodeWithTag("weight-calendar-day-$future").performScrollTo().assertIsNotEnabled()
        }

        compose.onNodeWithTag("body-weight-value").performScrollTo().performTextInput("68.6")
        compose.onNodeWithTag("body-record-weight").performScrollTo().performClick()
        waitFor { runBlocking { dao.weights().singleOrNull { it.date == missing.toString() }?.weightKg == 68.6 } }
        compose.onNodeWithTag("body-weight-value").performScrollTo().performTextReplacement("68.1")
        compose.onNodeWithTag("body-record-weight").performScrollTo().performClick()
        waitFor { runBlocking { dao.weights().singleOrNull { it.date == missing.toString() }?.weightKg == 68.1 } }
        assertEquals(1, runBlocking { dao.weights().count { it.date == missing.toString() } })
        compose.onNodeWithTag("body-weight-selected-date").performScrollTo()
            .assertTextContains("已选日期：$missing · 已有 68.1 kg")
    }

    private fun seed(records: List<WeightRecordEntity>) = runBlocking {
        db.withTransaction {
            dao.clearWeights()
            dao.putWeights(records)
        }
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待体重事实更新超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}
