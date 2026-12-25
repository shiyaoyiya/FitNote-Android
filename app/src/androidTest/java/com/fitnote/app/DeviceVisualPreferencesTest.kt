package com.fitnote.app

import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.FitNoteDao
import com.fitnote.app.data.TrainingPreferencesEntity
import kotlin.math.abs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceVisualPreferencesTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun liquidGlassStaysOnAndFillSwitchesAreMutuallyExclusive() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dao = AppDatabase.get(instrumentation.targetContext).dao()
        val resolver = instrumentation.targetContext.contentResolver
        val originalAnimatorScale =
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (originalAnimatorScale != 0f) shell("settings put global animator_duration_scale 0")
        try {
            waitForPreferences(dao) { true }
            openTab("日历")
            openPreferences()

            // Liquid glass is the single visual style: there is no user-facing switch for it.
            compose.onAllNodesWithText("液态玻璃").assertCountEquals(0)
            compose.onAllNodesWithText("减少动态效果时自动降低玻璃").assertCountEquals(0)

            // 先把「自动带入上一组输入」确保为开启（它开启时会自动关闭气泡填充）。
            if (!runBlocking { dao.preferences()!!.autoFill }) {
                scrollToSwitch("自动带入上一组输入").performClick()
            }
            waitForPreferences(dao) { it.autoFill }
            waitForToggle("自动带入上一组输入", true)
            // 自动带入开启时，气泡填充显示为关闭。
            waitForToggle("气泡填充", false)

            // 打开气泡填充：自动带入自动关闭，气泡填充开启。
            clickSwitch("气泡填充")
            waitForToggle("气泡填充", true)
            waitForToggle("自动带入上一组输入", false)
            waitForPreferences(dao) { it.bubbleFill && !it.autoFill }

            // 底栏气泡样式固定启用：即使系统动画关闭、气泡填充偏好变化，底栏仍是液态玻璃气泡滑块。
            goBack()
            waitForState("液态玻璃已启用")
            waitForState("气泡填充已启用")

            // Activity 重建：偏好持久化；重建后若导航栈仍停在训练偏好页，开关应保持“气泡开、自动带入关”。
            compose.activityRule.scenario.recreate()
            compose.waitForIdle()
            compose.waitUntil(15_000) {
                compose.onAllNodes(hasText("日历") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() ||
                    compose.onAllNodesWithText("外观").fetchSemanticsNodes().isNotEmpty()
            }
            if (compose.onAllNodesWithText("外观").fetchSemanticsNodes().isNotEmpty()) {
                waitForToggle("气泡填充", true)
                waitForToggle("自动带入上一组输入", false)
                goBack()
            }
            waitForState("液态玻璃已启用")
            waitForState("气泡填充已启用")
            val restored = runBlocking { dao.preferences()!! }
            assertTrue(restored.bubbleFill)
            assertFalse(restored.autoFill)

            // 重新打开自动带入：气泡填充自动关闭（双向互斥）。
            openPreferences()
            waitForToggle("气泡填充", true)
            waitForToggle("自动带入上一组输入", false)
            clickSwitch("自动带入上一组输入")
            waitForToggle("自动带入上一组输入", true)
            waitForToggle("气泡填充", false)
            waitForPreferences(dao) { it.autoFill && !it.bubbleFill }

            // 气泡填充偏好为关时，底栏气泡样式依然固定启用。
            goBack()
            waitForState("液态玻璃已启用")
            waitForState("气泡填充已启用")
            assertEquals(false, runBlocking { dao.preferences()!!.bubbleFill })
        } finally {
            if (originalAnimatorScale != 0f) {
                shell("settings put global animator_duration_scale $originalAnimatorScale")
            }
        }
    }

    /** 页面滚动后顶部返回键会移出视口，先滚回顶部再点，避免注入的触摸落在窗口外。 */
    private fun goBack() {
        compose.onNodeWithTag("secondary-back").performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun openTab(label: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodes(hasText(label) and hasClickAction()).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
    }

    /** 训练偏好与设置是二级页：从日历顶部的「更多菜单」进入。 */
    private fun openPreferences() {
        openTab("日历")
        compose.onNodeWithContentDescription("更多菜单").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("训练偏好与设置").performClick()
        compose.waitForIdle()
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText("外观").fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun switchFor(label: String): SemanticsNodeInteraction {
        val labelBounds = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
        val matcher = SemanticsMatcher("与可见文本“$label”同一行的开关") { node ->
            val bounds = node.boundsInRoot
            node.config.contains(SemanticsProperties.ToggleableState) &&
                bounds.left >= labelBounds.right &&
                abs(bounds.center.y - labelBounds.center.y) <= labelBounds.height
        }
        return compose.onNode(matcher)
    }

    private fun scrollToSwitch(label: String): SemanticsNodeInteraction {
        compose.onNodeWithText(label).performScrollTo()
        compose.waitForIdle()
        return switchFor(label)
    }

    private fun clickSwitch(label: String) {
        scrollToSwitch(label).performClick()
        compose.waitForIdle()
    }

    
    private fun waitForToggle(label: String, enabled: Boolean) {
        compose.waitUntil(15_000) {
            runCatching {
                val node = switchFor(label)
                if (enabled) node.assertIsOn() else node.assertIsOff()
                true
            }.getOrDefault(false)
        }
    }

    private fun waitForPreferences(
        dao: FitNoteDao,
        condition: (TrainingPreferencesEntity) -> Boolean
    ) {
        compose.waitUntil(15_000) {
            runBlocking { dao.preferences()?.let(condition) == true }
        }
    }

    private fun waitForState(value: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun shell(command: String) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        ParcelFileDescriptor.AutoCloseInputStream(automation.executeShellCommand(command)).use {
            it.readBytes()
        }
    }
}