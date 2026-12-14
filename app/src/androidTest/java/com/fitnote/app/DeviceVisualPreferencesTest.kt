package com.fitnote.app

import androidx.activity.compose.setContent
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextClearance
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
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.ui.FitNoteRoot
import com.fitnote.app.ui.WorkoutScreen
import com.fitnote.app.ui.theme.FitNoteTheme
import java.time.LocalDate
import kotlin.math.absoluteValue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceVisualPreferencesTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun manualGlassAndSystemFallbackRemainClickableAndReportTheirMode() {
        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    FitNoteRoot(vm, dark = false, SystemVisualState())
                }
            }
        }
        updateSettings(vm, { it.liquidGlassEnabled && it.glassAutoDegrade && it.bubbleFill }) {
            it.copy(liquidGlassEnabled = true, glassAutoDegrade = true, bubbleFill = true)
        }
        waitForState("玻璃：完整")
        compose.onNodeWithTag("tab-actions").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-actions").assertIsDisplayed()

        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    FitNoteRoot(vm, dark = false, SystemVisualState(reduceMotion = true))
                }
            }
        }
        waitForState("玻璃：纯色降级")
        compose.onNodeWithTag("tab-actions").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-actions").assertIsDisplayed()

        compose.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    FitNoteRoot(vm, dark = false, SystemVisualState(reduceTransparency = true))
                }
            }
        }
        waitForState("玻璃：纯色降级")
        compose.onNodeWithTag("tab-actions").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-actions").assertIsDisplayed()

        updateSettings(vm, { !it.liquidGlassEnabled }) { it.copy(liquidGlassEnabled = false) }
        waitForState("玻璃：已关闭")
        compose.onNodeWithTag("tab-calendar").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("tab-calendar").assertIsDisplayed()
    }

    @Test
    fun bubbleFillShowsThePreviousSetAndCanBeTurnedOffWithoutLosingInputs() {
        val suffix = System.nanoTime().absoluteValue.toString().takeLast(8)
        val actionId = "a:bubble-$suffix"
        val target = LocalDate.now().plusDays((suffix.toLongOrNull() ?: 1L) % 20_000L + 200L)
        val snapshot = "snapshot-bubble-$suffix"
        val dao = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext).dao()
        runBlocking {
            dao.putAction(ActionEntity(actionId, "气泡固定样本$suffix", categories = "chest", bodyweightMode = "EXTERNAL"))
            dao.putDay(DayEntity(target.toString()))
            dao.putDayTemplates(listOf(DayTemplateEntity(snapshot, target.toString(), "气泡训练", "#378BFF")))
            dao.putDayActions(listOf(DayActionEntity(target.toString(), snapshot, actionId, 0, 3)))
            dao.putEntry(EntryEntity("bubble-prior-$suffix", target.minusDays(1).toString(), actionId = actionId, position = 0, type = "NORMAL"))
            dao.putStage(StageEntity("bubble-stage-$suffix", "bubble-prior-$suffix", 0, 8, 50.0))
        }
        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val nav = rememberNavController()
                    NavHost(nav, startDestination = "workout") {
                        composable("workout") { WorkoutScreen(vm, nav, target.toString()) }
                    }
                }
            }
        }
        updateSettings(vm, { it.bubbleFill && !it.autoFill }) { it.copy(bubbleFill = true, autoFill = false) }
        waitForTag("workout-last-set-$actionId-1")
        compose.onNodeWithTag("weight-$actionId").performScrollTo().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("workout-suggestion-$actionId").assertIsDisplayed()
            .assertTextContains("上次：8×50kg，点击填入")
        compose.onNodeWithTag("workout-suggestion-$actionId").performClick()
        compose.onNodeWithTag("weight-$actionId").assertTextContains("50")
        compose.onNodeWithTag("reps-$actionId").assertTextContains("8")

        updateSettings(vm, { !it.bubbleFill }) { it.copy(bubbleFill = false) }
        compose.onNodeWithTag("weight-$actionId").performTextClearance()
        compose.onNodeWithTag("reps-$actionId").performTextClearance()
        compose.onNodeWithTag("weight-$actionId").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("workout-suggestion-$actionId").assertDoesNotExist()
        compose.onNodeWithTag("weight-$actionId").assertIsDisplayed()
        compose.onNodeWithTag("reps-$actionId").assertIsDisplayed()
        compose.onNodeWithTag("confirm-$actionId").assertIsDisplayed()
    }

    private fun updateSettings(
        vm: FitNoteViewModel,
        persisted: (com.fitnote.app.data.TrainingPreferencesEntity) -> Boolean,
        transform: (ThemeSettings) -> ThemeSettings
    ) {
        compose.runOnUiThread { vm.updateSettings(transform) }
        val deadline = System.currentTimeMillis() + 8_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runBlocking { vm.dao.preferences()?.let(persisted) == true }) return
            check(System.currentTimeMillis() < deadline) { "等待视觉偏好写入真实 Room 超时" }
            Thread.sleep(40)
        }
    }

    private fun waitForState(expected: String) {
        val matcher = SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, expected)
        val deadline = System.currentTimeMillis() + 8_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching {
                    compose.onNodeWithTag("glass-bottom-bar").assert(matcher)
                    true
                }.getOrDefault(false)
            ) return
            check(System.currentTimeMillis() < deadline) { "等待底部栏状态 $expected 超时" }
            Thread.sleep(50)
        }
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 10_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess) return
            check(System.currentTimeMillis() < deadline) { "等待节点 $tag 超时" }
            Thread.sleep(50)
        }
    }
}
