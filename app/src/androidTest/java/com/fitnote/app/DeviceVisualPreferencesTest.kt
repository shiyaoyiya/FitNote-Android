package com.fitnote.app

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TrainingPreferencesEntity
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
    fun manualPreferencesControlRealSurfacesAndSurviveActivityRestart() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        runBlocking {
            dao.putPreferences(
                (dao.preferences() ?: TrainingPreferencesEntity()).copy(
                    themeMode = "dark",
                    liquidGlassEnabled = true,
                    bubbleFill = true,
                    glassAutoDegrade = true
                )
            )
        }
        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        compose.onNode(hasText("日历") and hasClickAction()).performClick()

        waitForState("液态玻璃已启用")
        waitForState("气泡填充已启用")

        runBlocking {
            val current = dao.preferences()!!
            dao.putPreferences(current.copy(bubbleFill = false))
        }
        waitForState("气泡填充已关闭")
        waitForState("液态玻璃已启用")

        runBlocking {
            val current = dao.preferences()!!
            dao.putPreferences(current.copy(liquidGlassEnabled = false))
        }
        waitForState("实体表面降级")
        compose.waitForIdle()

        val restored = runBlocking { dao.preferences()!! }
        assertEquals("dark", restored.themeMode)
        assertFalse(restored.liquidGlassEnabled)
        assertFalse(restored.bubbleFill)
        assertTrue(restored.glassAutoDegrade)
    }

    private fun waitForState(value: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodes(
                SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value),
                useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
