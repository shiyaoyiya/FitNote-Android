package com.fitnote.app

import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTemplateSharingNavigationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun publishManagementIsReachableFromTemplateSquareWithoutChangingTheFiveTabShell() {
        compose.onNode(hasText("我的") and hasClickAction()).performClick()
        compose.onNodeWithTag("template-square-entry").performScrollTo().performClick()
        waitForTag("template-square-manage-sharing")
        compose.onNodeWithTag("template-square-manage-sharing").performClick()
        waitForTag("template-sharing-screen")
        compose.onNodeWithTag("sharing-back").assertExists()
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
