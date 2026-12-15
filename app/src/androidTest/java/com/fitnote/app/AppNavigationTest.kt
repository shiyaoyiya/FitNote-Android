package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.SettingsStore
import com.fitnote.app.domain.ThemeSettings
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun fiveDestinationsOpenAndRenderTheirRealScreens() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("我的").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("兼容备份").assertIsDisplayed()

        compose.onNodeWithText("训练").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("开始训练").assertIsDisplayed()

        compose.onNodeWithText("动作").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("动作库").assertIsDisplayed()

        compose.onNodeWithText("统计").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("训练统计").assertIsDisplayed()

        compose.onNodeWithText("日历").performClick()
        compose.mainClock.advanceTimeBy(300)
        compose.onNodeWithText("训练日历").assertIsDisplayed()
    }

    @Test
    fun themeAndEntryOrderSettingsPersistAndCanBeRestored() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        val store = SettingsStore(InstrumentationRegistry.getInstrumentation().targetContext)
        click(compose.onNodeWithText("我的"))
        scrollAndClick(compose.onNodeWithText("浅色"))
        waitForStored(store) { it.themeMode == "light" }
        waitForSelected("浅色")
        scrollAndClick(compose.onNodeWithText("次数 → 重量"))
        waitForStored(store) { it.entryOrder == "repsFirst" }
        waitForSelected("次数 → 重量")

        compose.activityRule.scenario.recreate()
        click(compose.onNode(hasText("我的") and hasClickAction()))
        scrollTo(compose.onNodeWithText("浅色"))
        compose.onNodeWithText("浅色").assertIsSelected()
        scrollTo(compose.onNodeWithText("次数 → 重量"))
        compose.onNodeWithText("次数 → 重量").assertIsSelected()

        scrollAndClick(compose.onNodeWithText("跟随系统"))
        scrollAndClick(compose.onNodeWithText("重量 → 次数"))
        waitForStored(store) { it.themeMode == "system" && it.entryOrder == "weightFirst" }
        waitForSelected("跟随系统")
        waitForSelected("重量 → 次数")
    }

    private fun scrollTo(node: SemanticsNodeInteraction) {
        withAutoAdvance {
            node.performScrollTo()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun scrollAndClick(node: SemanticsNodeInteraction) {
        withAutoAdvance {
            node.performScrollTo().performClick()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun click(node: SemanticsNodeInteraction) {
        withAutoAdvance {
            node.performClick()
            compose.waitForIdle()
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun waitForStored(
        store: SettingsStore,
        condition: (ThemeSettings) -> Boolean
    ) {
        withAutoAdvance {
            compose.waitUntil(5_000) {
                condition(runBlocking { store.settings.first() })
            }
        }
    }

    private fun waitForSelected(text: String) {
        withAutoAdvance {
            compose.waitUntil(5_000) {
                runCatching {
                    compose.onNodeWithText(text).assertIsSelected()
                    true
                }.getOrDefault(false)
            }
        }
    }

    private fun withAutoAdvance(block: () -> Unit) {
        val previous = compose.mainClock.autoAdvance
        compose.mainClock.autoAdvance = true
        try {
            block()
        } finally {
            compose.mainClock.autoAdvance = previous
        }
    }
}
