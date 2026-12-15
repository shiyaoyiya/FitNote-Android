package com.fitnote.app

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.AppDatabase
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceManagementTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun actionAndTemplateCreatedFromTheirRealScreensArePersistedAndLinked() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val text = instrumentation.context.assets.open("fitnote-smoke-backup.json").bufferedReader().use { it.readText() }
        runBlocking { BackupGateway(db).restore(BackupGateway(db).preview(text), overwrite = true) }
        settle()

        compose.onNodeWithText("动作").performClick()
        settle()
        compose.onNodeWithText("新增").performClick()
        settle(200)
        compose.onNodeWithTag("action-name").performTextInput("合成新动作")
        compose.onNode(hasText("胸部") and hasAnyAncestor(isDialog())).performClick()
        waitForEnabled("save-action")
        compose.onNodeWithTag("save-action").performClick()
        waitFor { runBlocking { dao.actions().any { it.name == "合成新动作" } } }
        val action = runBlocking { dao.actions().first { it.name == "合成新动作" } }
        assertEquals("chest", action.categories)
        assertEquals("EXTERNAL", action.bodyweightMode)
        assertTrue(runBlocking { dao.categories().any { it.id == "chest" && it.name == "胸部" } })
        assertEquals(listOf("chest"), runBlocking {
            dao.actionCategories().filter { it.actionId == action.id }.map { it.categoryId }
        })

        compose.onNodeWithText("训练").performClick()
        settle()
        compose.onNodeWithText("训练模板").performClick()
        settle()
        compose.onNodeWithText("新建模板").performClick()
        settle()
        compose.onNodeWithTag("template-name").performTextInput("合成新模板")
        scrollAndClick(compose.onNodeWithText("合成新动作"))
        waitForEnabled("save-template")
        scrollAndClick(compose.onNodeWithTag("save-template"))
        waitFor { runBlocking { dao.templates().any { it.name == "合成新模板" } } }
        val template = runBlocking { dao.templates().first { it.name == "合成新模板" } }
        val links = runBlocking { dao.templateActions().filter { it.templateId == template.id } }
        assertEquals(listOf(action.id), links.map { it.actionId })
        assertEquals(3, links.single().targetSets)
    }

    private fun scrollAndClick(node: SemanticsNodeInteraction) {
        compose.mainClock.autoAdvance = true
        try {
            node.performScrollTo().performClick()
            compose.waitForIdle()
        } finally {
            compose.mainClock.autoAdvance = false
        }
        compose.mainClock.advanceTimeByFrame()
    }

    private fun waitForEnabled(tag: String) {
        waitFor {
            runCatching {
                compose.onNodeWithTag(tag).assertIsEnabled()
                true
            }.getOrDefault(false)
        }
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(200)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待真机 Room 状态超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}
