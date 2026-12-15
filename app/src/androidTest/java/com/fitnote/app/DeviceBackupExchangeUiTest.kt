package com.fitnote.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.net.Uri
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.platform.copyBackupText
import com.fitnote.app.platform.readClipboardText
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceBackupExchangeUiTest {
    private val directoryPreferences = "fitnote_backup_directory"
    private val targetContext get() = InstrumentationRegistry.getInstrumentation().targetContext

    @get:Rule(order = 0)
    val clearSavedDirectory = object : ExternalResource() {
        override fun before() {
            targetContext.getSharedPreferences(directoryPreferences, 0).edit().clear().commit()
        }
    }

    @get:Rule(order = 1)
    val compose = createAndroidComposeRule<MainActivity>()

    private val gateway by lazy { BackupGateway(AppDatabase.get(targetContext)) }

    @Before
    fun setUp() {
        Intents.init()
        runBlocking { gateway.restore(gateway.preview(localBaseline()), overwrite = true) }
    }

    @After
    fun tearDown() {
        Intents.release()
    }

    @Test
    fun textPreviewRejectsInvalidInputAndCancelRestoresNothing() {
        val before = stableExport()
        openProfile()

        compose.onNodeWithTag("backup-text-input").performScrollTo().performTextReplacement("not a backup")
        compose.onNodeWithTag("backup-text-preview").performScrollTo().performClick()
        waitForText("备份文本校验失败")
        assertEquals(before, stableExport())
        assertTrue(compose.onAllNodesWithText("确认导入这份备份？").fetchSemanticsNodes().isEmpty())
        waitForNoText("备份文本校验失败")

        compose.onNodeWithTag("backup-text-input").performScrollTo().performTextReplacement(incomingBackup())
        compose.onNodeWithTag("backup-text-preview").performScrollTo().performClick()
        waitForText("确认导入这份备份？")
        assertEquals(before, stableExport())

        compose.onNodeWithText("取消").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("确认导入这份备份？").fetchSemanticsNodes().isEmpty()
        }
        assertEquals(before, stableExport())

        compose.onNodeWithTag("backup-text-preview").performScrollTo().performClick()
        waitForText("确认导入这份备份？")
        compose.onNodeWithText("合并").performClick()
        compose.waitUntil(10_000) {
            runBlocking {
                val restored = BackupFormat.parse(gateway.export())
                restored.days.any { it.date == "2026-12-20" } && restored.days.any { it.date == "2026-12-01" }
            }
        }
    }

    @Test
    fun copyAndShareBothContainTheCurrentCompleteExport() {
        openProfile()
        val expected = stableExport()
        copyBackupText(compose.activity, "stale clipboard value")
        compose.onNodeWithTag("backup-copy").performScrollTo().performClick()
        compose.onNodeWithText("复制明文 JSON").performClick()
        compose.waitUntil(10_000) {
            runCatching { readClipboardText(compose.activity)?.let(::stableExport) == expected }.getOrDefault(false)
        }
        val copied = readClipboardText(compose.activity)
        assertEquals(expected, stableExport(requireNotNull(copied)))
        assertEquals(1, BackupFormat.parse(requireNotNull(copied)).summary.days)
        waitForNoText("完整备份 JSON 已复制到剪贴板")

        intending(hasAction(Intent.ACTION_CHOOSER)).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
        )
        compose.onNodeWithTag("backup-share").performScrollTo().performClick()
        waitForText("继续分享")
        compose.onNodeWithText("继续分享").performClick()
        compose.waitUntil(10_000) { Intents.getIntents().any { it.action == Intent.ACTION_CHOOSER } }
        val chooser = Intents.getIntents().last { it.action == Intent.ACTION_CHOOSER }
        val send = chooser.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        assertNotNull(send)
        assertEquals(Intent.ACTION_SEND, send!!.action)
        assertEquals("application/json", send.type)
        assertTrue((send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION) != 0)
        val stream = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        assertNotNull(stream)
        val shared = targetContext.contentResolver.openInputStream(stream!!)!!.bufferedReader().use { it.readText() }
        assertEquals(expected, stableExport(shared))
        assertTrue(BackupFormat.parse(shared).summary.days == 1)
    }

    @Test
    fun clipboardTextDoesNotTruncateALargeBackup() {
        val largeBackup = """{"version":"1.0","backupType":"full","padding":"${"x".repeat(2_000_000)}","data":{}}"""

        copyBackupText(compose.activity, largeBackup)

        val clipboardItem = compose.activity.getSystemService(android.content.ClipboardManager::class.java)
            .primaryClip!!.getItemAt(0)
        assertEquals("${compose.activity.packageName}.fileprovider", clipboardItem.uri?.authority)
        assertEquals(largeBackup, readClipboardText(compose.activity))
    }

    @Test
    fun directoryButtonUsesSystemTreePickerAndCancellationKeepsNoSelection() {
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT_TREE)).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_CANCELED, null)
        )
        openProfile()
        compose.onNodeWithTag("backup-directory-select").performScrollTo().performClick()

        intended(hasAction(Intent.ACTION_OPEN_DOCUMENT_TREE))
        compose.waitForIdle()
        compose.onNodeWithTag("backup-directory-count").assertDoesNotExist()
        compose.onNodeWithText("尚未选择备份目录").assertExists()
    }

    @Test
    fun directoryWithoutPersistableGrantReportsFailureAndKeepsNoSelection() {
        val ungranted = Uri.parse("content://com.fitnote.invalid.documents/tree/unreadable")
        intending(hasAction(Intent.ACTION_OPEN_DOCUMENT_TREE)).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(ungranted))
        )
        openProfile()
        compose.onNodeWithTag("backup-directory-select").performScrollTo().performClick()

        waitForText("无法使用所选备份目录")
        compose.onNodeWithTag("backup-directory-count").assertDoesNotExist()
    }

    private fun openProfile() {
        compose.onNodeWithText("我的").performClick()
        compose.onNodeWithText("兼容备份").assertExists()
    }

    private fun waitForText(text: String) {
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForNoText(text: String) {
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isEmpty()
        }
    }

    private fun stableExport(json: String = runBlocking { gateway.export() }): String {
        val root = JsonParser.parseString(json).asJsonObject
        root.remove("backupTime")
        return root.toString()
    }

    private fun localBaseline(): String =
        """{"version":"1.0","backupType":"full","data":{"fitness_actions":[{"id":"local-only","name":"本地合成动作","categories":["chest"]}],"fitness_templates":[{"id":"local-template","name":"本地合成训练","actionOrder":["本地合成动作"],"actionSets":{"本地合成动作":1}}],"fitness_daydata":{"2026-12-01":{"templates":{"本地合成训练":{"actionOrder":["本地合成动作"],"actionSets":{"本地合成动作":1}}},"entries":{"本地合成动作":[{"stages":[{"reps":5,"weight":10}]}]}}}}}"""

    private fun incomingBackup(): String =
        """{"version":"1.0","backupType":"full","data":{"fitness_actions":[{"id":"incoming-only","name":"导入合成动作","categories":["chest"]}],"fitness_templates":[{"id":"incoming-template","name":"导入合成训练","actionOrder":["导入合成动作"],"actionSets":{"导入合成动作":1}}],"fitness_daydata":{"2026-12-20":{"templates":{"导入合成训练":{"actionOrder":["导入合成动作"],"actionSets":{"导入合成动作":1}}},"entries":{"导入合成动作":[{"stages":[{"reps":8,"weight":30}]}]}}}}}"""
}
