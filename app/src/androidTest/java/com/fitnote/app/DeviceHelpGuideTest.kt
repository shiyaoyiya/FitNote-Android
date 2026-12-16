package com.fitnote.app

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.Density
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitnote.app.ui.HelpGuideScreen
import com.fitnote.app.ui.theme.FitNoteTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceHelpGuideTest {
    @get:Rule
    val app = createAndroidComposeRule<MainActivity>()

    @Test
    fun guideOpensFromProfileScrollsOfflineAndReturns() {
        app.onNodeWithText("我的").performClick()
        app.onNodeWithText("查看新手指引").performScrollTo().performClick()

        app.onNodeWithText("新手指引").assertIsDisplayed()
        app.onNodeWithText("有效组与容量").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("统计怎么读").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("备份与恢复").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("账号与离线边界").performScrollTo().assertIsDisplayed()
        app.onNodeWithText("估算边界").performScrollTo().assertIsDisplayed()

        Espresso.pressBack()
        app.onNodeWithText("兼容备份").assertIsDisplayed()
    }
}

@RunWith(AndroidJUnit4::class)
class HelpGuideLargeTextTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun guideRemainsReadableAndScrollableAtTwoHundredPercentFont() {
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 2f)) {
                FitNoteTheme(darkTheme = false) {
                    HelpGuideScreen(onBack = {})
                }
            }
        }

        compose.onNodeWithText("新手指引").assertIsDisplayed()
        compose.onNodeWithText("有效组与容量").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText("估算边界").performScrollTo().assertIsDisplayed()
    }
}
