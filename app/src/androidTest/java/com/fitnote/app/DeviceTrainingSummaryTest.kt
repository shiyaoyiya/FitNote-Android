package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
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
import java.time.YearMonth

@RunWith(AndroidJUnit4::class)
class DeviceTrainingSummaryTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun periodsDimensionsAndLiveFactEditingRecalculateTheVisibleSummary() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val currentMonth = YearMonth.now()
        val previousMonth = currentMonth.minusMonths(1)
        val currentDate = currentMonth.atDay(1).toString()
        val previousDate = previousMonth.atDay(1).toString()
        val actionId = "a:summary-device"
        val currentEntry = EntryEntity(
            "summary-current", currentDate, actionId = actionId,
            position = 0, type = "NORMAL"
        )
        val previousEntry = EntryEntity(
            "summary-previous", previousDate, actionId = actionId,
            position = 0, type = "NORMAL"
        )

        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearDayActions()
                dao.putAction(ActionEntity(actionId, "统计固定样本", bodyweightMode = "EXTERNAL"))
                dao.putEntries(listOf(currentEntry, previousEntry))
                dao.putStages(
                    listOf(
                        StageEntity("current-stage", currentEntry.id, 0, 10, 50.0),
                        StageEntity("previous-stage", previousEntry.id, 0, 10, 20.0)
                    )
                )

                dao.putDays(listOf(DayEntity(currentMonth.atDay(2).toString(), isRestDay = true)))
                val aerobicDate = currentMonth.atDay(3).toString()
                dao.putDayTemplates(
                    listOf(
                        DayTemplateEntity(
                            "summary-aerobic", aerobicDate, "有氧", "",
                            isAerobic = true, aerobicMinutes = 30.0
                        )
                    )
                )
                val excludedEntries = listOf(
                    EntryEntity("summary-placeholder", currentDate, actionId = actionId, position = 1, type = "NORMAL", isPlaceholder = true),
                    EntryEntity("summary-rest", currentMonth.atDay(2).toString(), actionId = actionId, position = 0, type = "NORMAL"),
                    EntryEntity("summary-cardio", aerobicDate, "summary-aerobic", actionId, 0, "NORMAL")
                )
                dao.putEntries(excludedEntries)
                dao.putStages(
                    excludedEntries.mapIndexed { index, entry ->
                        StageEntity("excluded-$index", entry.id, 0, 10, 100.0)
                    }
                )
            }
        }
        settle()
        compose.onNode(hasText("统计") and hasClickAction()).performClick()
        waitForTag("stats-summary-selected-value")

        compose.onNodeWithTag("stats-summary-selected-value")
            .assertTextEquals("训练天数 1 天")
        compose.onNodeWithTag("stats-summary-dimension-VOLUME").performClick()
        settle()
        compose.onNodeWithTag("stats-summary-selected-value")
            .assertTextEquals("容量 500 kg")
        compose.onNodeWithTag("stats-summary-selected-change").assertTextEquals(
            "较上期 +300 kg · +150% · 对比 ${previousMonth.year}年${previousMonth.monthValue}月"
        )

        compose.onNodeWithTag("stats-summary-period-YEAR").performClick()
        settle()
        compose.onNodeWithTag("stats-summary-period-label")
            .assertTextEquals("${currentMonth.year}年")
        compose.onNodeWithTag("stats-summary-selected-value")
            .assertTextEquals("容量 700 kg")

        compose.onNodeWithTag("stats-summary-period-MONTH").performClick()
        settle()
        runBlocking {
            dao.putStages(listOf(StageEntity("current-stage", currentEntry.id, 0, 10, 60.0)))
        }
        waitForText("stats-summary-selected-value", "容量 600 kg")
        compose.onNodeWithTag("stats-summary-selected-change")
            .assertTextEquals("较上期 +400 kg · +200% · 对比 ${previousMonth.year}年${previousMonth.monthValue}月")

        runBlocking {
            db.withTransaction {
                dao.deleteStagesForEntry(currentEntry.id)
                dao.deleteEntry(currentEntry.id)
            }
        }
        waitForText("stats-summary-selected-value", "容量 0 kg")
        compose.onNodeWithTag("stats-summary-selected-change")
            .assertTextEquals("较上期 -200 kg · -100% · 对比 ${previousMonth.year}年${previousMonth.monthValue}月")
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 7_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching {
                    compose.onNodeWithTag(tag).fetchSemanticsNode()
                }.isSuccess
            ) return
            check(System.currentTimeMillis() < deadline) { "等待统计节点 $tag 超时" }
            Thread.sleep(80)
        }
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
