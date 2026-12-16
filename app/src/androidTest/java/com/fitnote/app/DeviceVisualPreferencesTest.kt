package com.fitnote.app

import android.os.ParcelFileDescriptor
import android.provider.Settings
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceVisualPreferencesTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun manualPreferencesControlRealSurfacesAndSurviveActivityRestart() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val dao = AppDatabase.get(instrumentation.targetContext).dao()
        val resolver = instrumentation.targetContext.contentResolver
        val originalAnimatorScale =
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
        if (originalAnimatorScale != 0f) shell("settings put global animator_duration_scale 0")
        try {
            waitForPreferences(dao) { true }
            openTab("我的")

            ensureSwitch(
                dao,
                "减少动态效果时自动降低玻璃",
                expected = true,
                read = TrainingPreferencesEntity::glassAutoDegrade
            )
            ensureSwitch(
                dao,
                "气泡填充",
                expected = false,
                read = TrainingPreferencesEntity::bubbleFill
            )
            clickSwitch(dao, "气泡填充", expected = true, read = TrainingPreferencesEntity::bubbleFill)
            ensureSwitch(
                dao,
                "液态玻璃",
                expected = false,
                read = TrainingPreferencesEntity::liquidGlassEnabled
            )
            clickSwitch(dao, "液态玻璃", expected = true, read = TrainingPreferencesEntity::liquidGlassEnabled)

            openTab("日历")
            waitForState("实体表面降级")
            waitForState("气泡填充已启用")

            openTab("我的")
            clickSwitch(dao, "气泡填充", expected = false, read = TrainingPreferencesEntity::bubbleFill)
            openTab("日历")
            waitForState("实体表面降级")
            waitForState("气泡填充已关闭")

            openTab("我的")
            clickSwitch(
                dao,
                "减少动态效果时自动降低玻璃",
                expected = false,
                read = TrainingPreferencesEntity::glassAutoDegrade
            )
            openTab("日历")
            waitForState("液态玻璃已启用")
            waitForState("气泡填充已关闭")

            recreateOnCalendar()
            waitForState("液态玻璃已启用")
            waitForState("气泡填充已关闭")
            assertPreferences(dao, glass = true, bubble = false, autoDegrade = false)

            openTab("我的")
            clickSwitch(
                dao,
                "减少动态效果时自动降低玻璃",
                expected = true,
                read = TrainingPreferencesEntity::glassAutoDegrade
            )
            openTab("日历")
            waitForState("实体表面降级")
            waitForState("气泡填充已关闭")

            openTab("我的")
            clickSwitch(dao, "气泡填充", expected = true, read = TrainingPreferencesEntity::bubbleFill)
            openTab("日历")
            waitForState("实体表面降级")
            waitForState("气泡填充已启用")

            openTab("我的")
            clickSwitch(dao, "液态玻璃", expected = false, read = TrainingPreferencesEntity::liquidGlassEnabled)
            openTab("日历")
            waitForState("实体表面降级")
            waitForState("气泡填充已启用")

            recreateOnCalendar()
            waitForState("实体表面降级")
            waitForState("气泡填充已启用")
            assertPreferences(dao, glass = false, bubble = true, autoDegrade = true)
        } finally {
            if (originalAnimatorScale != 0f) {
                shell("settings put global animator_duration_scale $originalAnimatorScale")
            }
        }
    }

    private fun openTab(label: String) {
        compose.onNode(hasText(label) and hasClickAction()).performClick()
        compose.waitForIdle()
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

    private fun ensureSwitch(
        dao: FitNoteDao,
        label: String,
        expected: Boolean,
        read: (TrainingPreferencesEntity) -> Boolean
    ) {
        val current = runBlocking { read(dao.preferences() ?: TrainingPreferencesEntity()) }
        val node = scrollToSwitch(label)
        if (current != expected) node.performClick()
        waitForToggle(label, expected)
        waitForPreferences(dao) { read(it) == expected }
    }

    private fun clickSwitch(
        dao: FitNoteDao,
        label: String,
        expected: Boolean,
        read: (TrainingPreferencesEntity) -> Boolean
    ) {
        scrollToSwitch(label).performClick()
        waitForToggle(label, expected)
        waitForPreferences(dao) { read(it) == expected }
    }

    private fun recreateOnCalendar() {
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        openTab("日历")
    }

    private fun assertPreferences(dao: FitNoteDao, glass: Boolean, bubble: Boolean, autoDegrade: Boolean) {
        val restored = runBlocking { dao.preferences()!! }
        assertEquals(glass, restored.liquidGlassEnabled)
        assertEquals(bubble, restored.bubbleFill)
        assertEquals(autoDegrade, restored.glassAutoDegrade)
    }

    private fun waitForToggle(label: String, enabled: Boolean) {
        compose.waitUntil(5_000) {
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
        compose.waitUntil(5_000) {
            runBlocking { dao.preferences()?.let(condition) == true }
        }
    }

    private fun waitForState(value: String) {
        compose.waitUntil(5_000) {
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
