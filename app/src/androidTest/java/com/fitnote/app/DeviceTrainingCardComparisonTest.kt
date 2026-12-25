package com.fitnote.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.SetType
import com.fitnote.app.ui.WorkoutScreen
import com.fitnote.app.ui.theme.FitNoteTheme
import java.time.LocalDate
import kotlin.math.absoluteValue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingCardComparisonTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun recentTrainingPerSetResultsAndHistoryCorrectionsRecalculateImmediately() {
        val suffix = System.nanoTime().absoluteValue.toString().takeLast(8)
        val actionId = "a:card-compare-$suffix"
        val actionName = "训练卡比较固定样本$suffix"
        val targetDate = LocalDate.now().plusDays((suffix.toLongOrNull() ?: 1L) % 20_000L + 100L)
        val priorDate = targetDate.minusDays(2)
        val snapshotId = "snapshot-card-$suffix"
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()

        runBlocking {
            dao.putAction(ActionEntity(actionId, actionName, categories = "chest", bodyweightMode = "EXTERNAL"))
            dao.putDay(DayEntity(targetDate.toString()))
            dao.putDayTemplates(listOf(DayTemplateEntity(snapshotId, targetDate.toString(), "比较训练", "#378BFF")))
            dao.putDayActions(listOf(DayActionEntity(targetDate.toString(), snapshotId, actionId, 0, 3)))
            dao.putEntries(
                listOf(
                    EntryEntity("prior-1-$suffix", priorDate.toString(), actionId = actionId, position = 0, type = "NORMAL"),
                    EntryEntity("prior-2-$suffix", priorDate.toString(), actionId = actionId, position = 1, type = "NORMAL")
                )
            )
            dao.putStages(
                listOf(
                    StageEntity("prior-stage-1-$suffix", "prior-1-$suffix", 0, 8, 50.0),
                    StageEntity("prior-stage-2-$suffix", "prior-2-$suffix", 0, 10, 40.0)
                )
            )
        }

        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val nav = rememberNavController()
                    NavHost(navController = nav, startDestination = "workout") {
                        composable("workout") { WorkoutScreen(vm, nav, targetDate.toString()) }
                    }
                }
            }
        }

        waitForTag("workout-last-set-$actionId-2")
        compose.onNodeWithTag("workout-last-set-$actionId-1")
            .assertTextEquals("上次第1组：8×50kg")
        compose.onNodeWithTag("workout-last-set-$actionId-2")
            .assertTextEquals("上次第2组：10×40kg")

        addSet(actionId, targetDate.toString(), weight = "50", reps = "9", expectedCount = 1)
        waitForText("workout-set-summary-$actionId-1", "9×50kg 450")
        waitForText("workout-comparison-$actionId-1", "+50kg")
        addSet(actionId, targetDate.toString(), weight = "40", reps = "8", expectedCount = 2)
        waitForText("workout-comparison-$actionId-2", "-80kg")
        addSet(actionId, targetDate.toString(), weight = "45", reps = "8", expectedCount = 3)
        waitFor { runCatching { compose.onNodeWithTag("workout-comparison-$actionId-3", useUnmergedTree = true).fetchSemanticsNode() }.isFailure }

        val current = runBlocking {
            dao.entries().filter { it.date == targetDate.toString() && it.actionId == actionId }
                .sortedBy { it.position }
        }
        compose.runOnUiThread {
            vm.saveEntry(
                targetDate.toString(),
                actionId,
                SetType.NORMAL,
                listOf(8 to 50.0),
                editingId = current[0].id
            )
        }
        waitFor {
            runBlocking { dao.stages().first { it.entryId == current[0].id }.reps == 8 }
        }
        waitForText("workout-comparison-$actionId-1", "±0kg")

        compose.runOnUiThread { vm.deleteEntry(current[1].id) }
        waitFor { runBlocking { dao.entries().none { it.id == current[1].id } } }
        waitForText("workout-comparison-$actionId-2", "-40kg")
        compose.onNodeWithTag("workout-comparison-$actionId-3", useUnmergedTree = true).assertDoesNotExist()

        val newerHistoryDate = targetDate.minusDays(1)
        runBlocking {
            dao.putEntry(
                EntryEntity(
                    "newer-$suffix",
                    newerHistoryDate.toString(),
                    actionId = actionId,
                    position = 0,
                    type = "NORMAL"
                )
            )
            dao.putStage(StageEntity("newer-stage-$suffix", "newer-$suffix", 0, 5, 50.0))
        }
        waitForText("workout-last-set-$actionId-1", "上次第1组：5×50kg")
        compose.onNodeWithTag("workout-last-set-$actionId-2").assertDoesNotExist()
        waitForText("workout-comparison-$actionId-1", "+150kg")
        waitFor { runCatching { compose.onNodeWithTag("workout-comparison-$actionId-2", useUnmergedTree = true).fetchSemanticsNode() }.isFailure }
    }

    private fun addSet(actionId: String, date: String, weight: String, reps: String, expectedCount: Int) {
        compose.onNodeWithTag("weight-$actionId").performScrollTo().performTextReplacement(weight)
        compose.onNodeWithTag("reps-$actionId").performScrollTo().performTextReplacement(reps)
        compose.onNodeWithTag("confirm-$actionId").performScrollTo().performClick()
        waitFor {
            runBlocking {
                AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
                    .entries().count { it.date == date && it.actionId == actionId && !it.isPlaceholder } >= expectedCount
            }
        }
    }

    private fun waitFor(timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "等待训练卡真实数据库状态超时" }
            Thread.sleep(60)
            compose.mainClock.advanceTimeBy(100)
        }
        Thread.sleep(80)
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess) return
            check(System.currentTimeMillis() < deadline) { "等待节点 $tag 超时" }
            Thread.sleep(60)
        }
    }

    private fun waitForText(tag: String, expected: String) {
        val deadline = System.currentTimeMillis() + 10_000
        var actual = "<节点不存在>"
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching {
                    compose.onNodeWithTag(tag, useUnmergedTree = true).assertTextEquals(expected)
                    true
                }.getOrDefault(false)
            ) return
            actual = runCatching {
                compose.onNodeWithTag(tag, useUnmergedTree = true).fetchSemanticsNode().config.toString()
            }.getOrElse { actual }
            check(System.currentTimeMillis() < deadline) { "等待 $tag 更新为 $expected 超时，实际=$actual" }
            Thread.sleep(60)
        }
    }
}
