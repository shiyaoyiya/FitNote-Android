package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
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
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceImportedWorkflowTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun importedHistoryCalendarDetailEntryDraftAndCompletionBackupWorkOnDevice() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val text = InstrumentationRegistry.getInstrumentation().context.assets.open("fitnote-smoke-backup.json")
            .bufferedReader().use { it.readText() }
        runBlocking { BackupGateway(db).restore(BackupGateway(db).preview(text), overwrite = true) }
        settle()

        compose.onNodeWithText("合成测试日").assertIsDisplayed()
        compose.onNodeWithText("日历").performClick()
        settle()
        compose.onNodeWithText("训练日历").assertIsDisplayed()
        compose.onAllNodesWithText("13").onFirst().performClick()
        settle()
        compose.onNodeWithText("合成上肢日").assertIsDisplayed()
        compose.onNodeWithText("合成辅助引体").assertIsDisplayed()

        compose.onNodeWithText("训练").performClick()
        settle()
        compose.onNodeWithText("合成上肢日").performClick()
        settle(800)
        scrollIntoView(compose.onNodeWithTag("weight-a:smoke-bench"))
        compose.onNodeWithTag("weight-a:smoke-bench").assertIsDisplayed()
        val today = LocalDate.now().toString()
        compose.onNodeWithTag("weight-a:smoke-bench").performTextInput("50")
        compose.onNodeWithTag("reps-a:smoke-bench").performTextInput("8")
        waitFor { runBlocking { dao.draft(today).let { it?.weightInput == "50" && it.repsInput == "8" } } }
        compose.onNodeWithTag("confirm-a:smoke-bench").performClick()
        waitFor { runBlocking { dao.entries().count { it.date == today && it.actionId == "a:smoke-bench" } == 1 } }
        settle()
        waitFor { compose.onAllNodesWithText("1/2").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("confirm-a:smoke-bench").performClick()
        waitFor { runBlocking { dao.entries().count { it.date == today && it.actionId == "a:smoke-bench" } == 2 } }
        settle()
        scrollIntoView(compose.onNodeWithTag("weight-a:smoke-pullup"))
        compose.onNodeWithTag("weight-a:smoke-pullup").performTextInput("10")
        compose.onNodeWithTag("reps-a:smoke-pullup").performTextInput("8")
        compose.onNodeWithTag("reps-a:smoke-pullup").performImeAction()
        waitFor { runBlocking { dao.entries().count { it.date == today && it.actionId == "a:smoke-pullup" } == 1 } }
        settle()
        compose.onNodeWithTag("reps-a:smoke-pullup").performImeAction()
        waitFor { runBlocking { dao.entries().count { it.date == today && it.actionId == "a:smoke-pullup" } == 2 } }
        settle()
        waitFor(timeoutMs = 8_000) {
            runBlocking { dao.days().firstOrNull { it.date == today }?.finishedAt != null }
        }
        waitFor(timeoutMs = 8_000) {
            runBlocking { dao.backupRecords().any { it.success } }
        }
        val day = runBlocking { dao.days().first { it.date == today } }
        assertTrue(day.startedAt != null)
        assertTrue(day.finishedAt != null)
        val record = runBlocking { dao.backupRecords().first { it.success } }
        assertTrue(File(record.path).exists())
        assertTrue(runBlocking { dao.entries().count { it.date == today && !it.isPlaceholder } == 4 })
        assertTrue(runBlocking { dao.stages().count { it.entryId in dao.entries().filter { e -> e.date == today }.map { e -> e.id } } == 4 })
    }

    @Test
    fun complexSetPanelPersistsTypedMultiStageEntryOnDevice() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val text = instrumentation.context.assets.open("fitnote-smoke-backup.json").bufferedReader().use { it.readText() }
        runBlocking { BackupGateway(db).restore(BackupGateway(db).preview(text), overwrite = true) }
        settle()

        compose.onNodeWithText("训练").performClick()
        settle()
        compose.onNodeWithText("合成上肢日").performClick()
        settle(800)
        compose.onNodeWithTag("complex-a:smoke-bench").performScrollTo().performClick()
        settle()
        // 不再写死默认 8 次 / 20 kg：初始阶段为空，由用户先填再追加阶段（新阶段复制上一阶段）。
        compose.onNodeWithTag("stage-reps-0").performTextReplacement("15")
        compose.onNodeWithTag("stage-weight-0").performTextReplacement("10")
        settle(200)
        compose.onNodeWithTag("add-stage").performClick()
        settle(200)
        compose.onNodeWithTag("stage-weight-1").performTextReplacement("5")
        settle(200)
        compose.onNodeWithTag("save-set").performClick()
        val today = LocalDate.now().toString()
        waitFor {
            runBlocking {
                dao.entries().any { it.date == today && it.actionId == "a:smoke-bench" && it.type == "DROP" }
            }
        }
        val entry = runBlocking { dao.entries().first { it.date == today && it.actionId == "a:smoke-bench" } }
        val savedStages = runBlocking { dao.stages().filter { it.entryId == entry.id }.sortedBy { it.position } }
        assertEquals("DROP", entry.type)
        assertEquals(2, savedStages.size)
        assertEquals(listOf(15 to 10.0, 15 to 5.0), savedStages.map { it.reps to it.weightKg })
        settle()
        compose.onNodeWithText("递减 · 15×10kg + 15×5kg", substring = true).performScrollTo().assertIsDisplayed()
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(250)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun scrollIntoView(node: androidx.compose.ui.test.SemanticsNodeInteraction) {
        compose.mainClock.autoAdvance = true
        try {
            node.performScrollTo()
            compose.waitForIdle()
        } finally {
            compose.mainClock.autoAdvance = false
        }
        compose.mainClock.advanceTimeByFrame()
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
