package com.fitnote.app

import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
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
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class DeviceAnnualOverviewTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun yearOverviewShowsRealTypesInFourByThreeMonthsAndNavigatesYearsAndMonths() {
        val today = LocalDate.now()
        val year = today.year
        val month = today.monthValue
        val strengthDate = LocalDate.of(year, month, 1).toString()
        val aerobicDate = LocalDate.of(year, month, 2).toString()
        val restDate = LocalDate.of(year, month, 3).toString()
        val mixedDate = LocalDate.of(year, month, 4).toString()
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val actionId = "a:annual-overview-device"
        val strengthEntry = EntryEntity(
            id = "annual-strength-entry",
            date = strengthDate,
            templateId = "annual-strength-template",
            actionId = actionId,
            position = 0,
            type = "NORMAL"
        )
        val mixedEntry = EntryEntity(
            id = "annual-mixed-entry",
            date = mixedDate,
            templateId = "annual-mixed-strength-template",
            actionId = actionId,
            position = 0,
            type = "NORMAL"
        )

        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearDayActions()
                dao.putAction(ActionEntity(actionId, "年度固定样本", bodyweightMode = "EXTERNAL"))
                dao.putDays(
                    listOf(
                        DayEntity(strengthDate, color = "#336699"),
                        DayEntity(restDate, isRestDay = true, color = "#cc8844", restReason = "恢复")
                    )
                )
                dao.putDayTemplates(
                    listOf(
                        DayTemplateEntity(
                            "annual-strength-template",
                            strengthDate,
                            "力量固定样本",
                            "#336699"
                        ),
                        DayTemplateEntity(
                            "annual-aerobic-template",
                            aerobicDate,
                            "有氧固定样本",
                            "#01847f",
                            isAerobic = true,
                            aerobicMinutes = 35.0
                        ),
                        DayTemplateEntity(
                            "annual-mixed-strength-template",
                            mixedDate,
                            "混合力量",
                            "#663399",
                            position = 0
                        ),
                        DayTemplateEntity(
                            "annual-mixed-aerobic-template",
                            mixedDate,
                            "混合有氧",
                            "#01847f",
                            position = 1,
                            isAerobic = true,
                            aerobicMinutes = 15.0
                        )
                    )
                )
                dao.putEntries(listOf(strengthEntry, mixedEntry))
                dao.putStages(
                    listOf(
                        StageEntity("annual-strength-stage", strengthEntry.id, 0, reps = 5, weightKg = 80.0),
                        StageEntity("annual-mixed-stage", mixedEntry.id, 0, reps = 10, weightKg = 40.0)
                    )
                )
            }
        }

        compose.onNodeWithText("日历").performClick()
        compose.onNodeWithTag("calendar-year-entry").performClick()
        waitForText("annual-training-total", "全年共训练 3 天")
        compose.onNodeWithTag("annual-year-label").assertTextEquals("$year 年")
        // 年页面是独立全屏页：不显示主顶栏（含「我的」头像）和底栏
        compose.onNodeWithTag("header-me").assertDoesNotExist()
        compose.onNodeWithText("模板").assertDoesNotExist()
        compose.onNodeWithText("力量 2 天 · 有氧 2 天 · 休息 1 天，其中 1 天同时有力量和氧").assertExists()
        compose.onNodeWithTag("annual-month-$month")
            .assertContentDescriptionContains("力量 2 天，有氧 2 天，休息 1 天", substring = true)

        val firstRow = (1..3).map { compose.onNodeWithTag("annual-month-$it").fetchSemanticsNode().boundsInRoot }
        val fourthMonth = compose.onNodeWithTag("annual-month-4").fetchSemanticsNode().boundsInRoot
        assertTrue(abs(firstRow[0].top - firstRow[1].top) < 1f && abs(firstRow[1].top - firstRow[2].top) < 1f)
        assertTrue(firstRow[0].left < firstRow[1].left && firstRow[1].left < firstRow[2].left)
        assertTrue(fourthMonth.top > firstRow[0].top)
        listOf(1, 4, 7, 10).forEach { rowStart ->
            val tops = (rowStart until rowStart + 3)
                .map { compose.onNodeWithTag("annual-month-$it").fetchSemanticsNode().boundsInRoot.top }
            assertTrue(tops.max() - tops.min() < 1f)
        }

        compose.onNodeWithText("上一年").performClick()
        waitForText("annual-training-total", "全年共训练 0 天")
        compose.onNodeWithTag("annual-year-label").assertTextEquals("${year - 1} 年")
        compose.onNodeWithText("${year - 1} 年没有训练或休息记录；空白日期不表示训练。")
            .performScrollTo()
            .assertIsDisplayed()

        compose.onNodeWithTag("annual-overview").performTouchInput { swipeLeft() }
        waitForText("annual-training-total", "全年共训练 3 天")
        compose.onNodeWithTag("annual-year-label").assertTextEquals("$year 年")
        // 年页面是独立全屏页：不显示主顶栏（含「我的」头像）和底栏
        compose.onNodeWithTag("header-me").assertDoesNotExist()
        compose.onNodeWithText("模板").assertDoesNotExist()

        compose.onNodeWithTag("annual-month-$month").performScrollTo().performClick()
        compose.onNodeWithTag("calendar-year-entry").assertTextEquals("$year")
        compose.onNodeWithTag("calendar-day-$strengthDate").assertIsDisplayed()
        compose.onNodeWithTag("header-me").assertExists()
    }

    private fun waitForText(tag: String, expected: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            val matches = runCatching {
                compose.onNodeWithTag(tag).assertTextEquals(expected)
                true
            }.getOrDefault(false)
            if (matches) return
            check(System.currentTimeMillis() < deadline) { "等待 $tag 更新为 $expected 超时" }
            Thread.sleep(80)
        }
    }
}
