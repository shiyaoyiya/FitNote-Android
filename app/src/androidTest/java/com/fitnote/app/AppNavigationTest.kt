package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.SettingsStore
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
        compose.onNodeWithText("我的").performClick()
        advance()
        compose.onNodeWithText("浅色").performScrollTo().performClick()
        advance()
        assertEquals("light", runBlocking { store.settings.first().themeMode })
        compose.onNodeWithText("次数 → 重量").performScrollTo().performClick()
        advance()
        assertEquals("repsFirst", runBlocking { store.settings.first().entryOrder })

        compose.onNodeWithText("跟随系统").performScrollTo().performClick()
        compose.onNodeWithText("重量 → 次数").performScrollTo().performClick()
        advance()
        assertEquals("system", runBlocking { store.settings.first().themeMode })
        assertEquals("weightFirst", runBlocking { store.settings.first().entryOrder })
    }

    private fun advance() {
        compose.mainClock.advanceTimeBy(400)
        Thread.sleep(200)
        compose.mainClock.advanceTimeBy(400)
    }
}
