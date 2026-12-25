package com.fitnote.app

import android.content.ClipboardManager
import androidx.activity.compose.setContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryService
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.ui.ActionHistoryScreen
import com.fitnote.app.ui.WorkoutScreen
import com.fitnote.app.ui.theme.FitNoteTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class ActionHistoryUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun actionLibraryHistoryPagesChartsCopiesAndRenamesWithStableIdentity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val suffix = System.nanoTime().toString().takeLast(7)
        val actionId = "a:history-ui-$suffix"
        val name = "历史界面卧推$suffix"
        val today = LocalDate.now()
        val dates = (0 until 23).map { today.minusDays(it.toLong()) }
        runBlocking {
            CategoryService(db).ensureDefaults()
            db.dao().putAction(
                ActionEntity(actionId, name, categories = "chest", categoryName = "胸部", bodyweightMode = "EXTERNAL")
            )
            dates.forEachIndexed { index, date ->
                val entryId = "$actionId-$index"
                db.dao().putEntry(
                    EntryEntity(entryId, date.toString(), actionId = actionId, position = 0, type = "NORMAL")
                )
                db.dao().putStage(
                    StageEntity("$entryId-stage", entryId, 0, reps = 8, weightKg = (100 - index).toDouble())
                )
            }
        }

        compose.onNodeWithText("动作").performClick()
        compose.onNodeWithTag("action-library-search").performTextReplacement(name)
        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("action-history-$actionId").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action-history-$actionId").performClick()

        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("history-row-${dates.first()}").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("$name 历史记录").assertIsDisplayed()
        compose.onNodeWithTag("history-action-name").assertDoesNotExist()
        compose.onNodeWithTag("history-rename-save").assertDoesNotExist()
        compose.onNodeWithTag("history-row-${dates.first()}").assertTextContains("8×100kg", substring = true)
        compose.onNodeWithTag("history-row-${dates.first()}").assertTextContains("总容量：800 kg", substring = true)
        compose.onNodeWithTag("history-row-${dates.first()}").assertTextContains("较上次 +8 kg", substring = true)

        fun scrollToTag(tag: String) {
            compose.onNodeWithTag("history-list").performScrollToNode(hasTestTag(tag))
        }

        scrollToTag("history-load-more")
        compose.onNodeWithTag("history-load-more").assertTextContains("加载更多 · 已显示 10/23").performClick()
        scrollToTag("history-load-more")
        compose.onNodeWithTag("history-load-more").assertTextContains("加载更多 · 已显示 20/23")
        compose.onNodeWithTag("history-load-more").performClick()
        scrollToTag("history-no-more")
        compose.onNodeWithTag("history-no-more").assertIsDisplayed()

        scrollToTag("history-point-value")
        compose.onNodeWithTag("history-point-value").assertTextContains("总容量 800 kg", substring = true)
        scrollToTag("history-mode-1rm")
        compose.onNodeWithTag("history-mode-1rm").performClick()
        scrollToTag("history-point-value")
        compose.onNodeWithTag("history-point-value").assertTextContains("估算 1RM 126.67 kg", substring = true)
        scrollToTag("history-chart-canvas")
        compose.onNodeWithTag("history-chart-canvas").performTouchInput {
            click(Offset(2f, centerY))
        }
        scrollToTag("history-point-value")
        compose.onNodeWithTag("history-point-value").assertTextContains("${dates.last()} · 估算 1RM 98.8 kg", substring = true)

        scrollToTag("history-row-${dates.first()}")
        compose.onNodeWithTag("history-row-${dates.first()}").performTouchInput { longClick() }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("history-selection-bar").fetchSemanticsNodes().isNotEmpty()
        }
        scrollToTag("history-selection-bar")
        compose.onNodeWithText("已选 1 项").assertIsDisplayed()
        compose.onNodeWithTag("history-copy-selected").performClick()
        val expectedCopy = "$name：\n${dates.first().toString().replace('-', '/')}\n第1组：8×100kg\n"
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        compose.waitUntil(5_000) {
            clipboard.primaryClip?.getItemAt(0)?.text?.toString() == expectedCopy
        }
        assertEquals(expectedCopy, clipboard.primaryClip?.getItemAt(0)?.text?.toString())

        val renamed = "${name}新"
        compose.onNodeWithTag("history-title-row").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("history-action-name").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("history-action-name").performTextReplacement(renamed)
        compose.onNodeWithTag("history-rename-save").performClick()
        compose.waitUntil(5_000) {
            runBlocking { db.dao().actions().firstOrNull { it.id == actionId }?.name == renamed }
        }
        val saved = runBlocking { db.dao().actions().single { it.id == actionId } }
        assertEquals(renamed, saved.name)
        assertTrue(runBlocking { db.dao().entries().filter { it.actionId == actionId } }.size == 23)
        scrollToTag("history-row-${dates.first()}")
        runBlocking {
            db.dao().putStage(
                StageEntity("$actionId-0-stage", "$actionId-0", 0, reps = 9, weightKg = 100.0)
            )
        }
        compose.waitUntil(5_000) {
            compose.onAllNodes(
                hasTestTag("history-row-${dates.first()}") and hasText("9×100kg", substring = true)
            ).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("history-row-${dates.first()}").assertTextContains("总容量：900 kg", substring = true)
    }

    @Test
    fun trainingActionCardOpensTheSameSingleActionHistory() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val suffix = System.nanoTime().toString().takeLast(7)
        val actionId = "a:training-history-$suffix"
        val actionName = "训练卡历史动作$suffix"
        val date = "2031-04-02"
        val snapshotId = "snapshot-history-$suffix"
        runBlocking {
            db.dao().putAction(
                ActionEntity(actionId, actionName, categories = "chest", categoryName = "胸部")
            )
            db.dao().putDay(DayEntity(date))
            db.dao().putDayTemplates(
                listOf(DayTemplateEntity(snapshotId, date, "历史入口训练", "#378BFF", position = 0))
            )
            db.dao().putDayActions(listOf(DayActionEntity(date, snapshotId, actionId, position = 0, targetSets = 3)))
            db.dao().putEntry(
                EntryEntity("training-entry-$suffix", date, snapshotId, actionId, position = 0, type = "NORMAL")
            )
            db.dao().putStage(
                StageEntity("training-stage-$suffix", "training-entry-$suffix", 0, reps = 10, weightKg = 40.0)
            )
        }

        compose.activityRule.scenario.onActivity { activity ->
            val vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val nav = rememberNavController()
                    NavHost(navController = nav, startDestination = "workout") {
                        composable("workout") { WorkoutScreen(vm, nav, date) }
                        composable("action-history/{actionId}") { back ->
                            ActionHistoryScreen(
                                actionId = back.arguments?.getString("actionId").orEmpty(),
                                onBack = { nav.popBackStack() }
                            )
                        }
                    }
                }
            }
        }

        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("workout-action-history-$actionId").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("workout-action-history-$actionId").performScrollTo().performClick()
        compose.waitUntil(8_000) {
            compose.onAllNodesWithTag("history-row-$date").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("$actionName 历史记录").assertIsDisplayed()
        compose.onNodeWithTag("history-row-$date").assertTextContains("10×40kg", substring = true)
        compose.onNodeWithTag("history-row-$date").assertTextContains("总容量：400 kg", substring = true)
    }
}
