package com.fitnote.app

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.core.content.FileProvider
import androidx.test.espresso.intent.Intents
import androidx.test.espresso.intent.Intents.intended
import androidx.test.espresso.intent.Intents.intending
import androidx.test.espresso.intent.matcher.IntentMatchers.hasAction
import androidx.test.espresso.intent.matcher.IntentMatchers.hasType
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.AppDatabase
import java.io.File
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.hamcrest.CoreMatchers.allOf
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingCsvExportUiTest {
    private val targetContext get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val date = LocalDate.now().toString()
    private val exportFile by lazy { File(targetContext.cacheDir, "shared_backups/training-export-test.csv") }

    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun seedTraining() {
        Intents.init()
        exportFile.parentFile?.mkdirs()
        exportFile.writeText("")
        val backup = """{"version":"1.0","backupType":"full","data":{"fitness_actions":[{"id":"a:ui-csv","name":"卧推"}],"fitness_templates":[{"id":"t:ui-csv","name":"胸日","actionOrder":["卧推"],"actionSets":{"卧推":2}}],"fitness_daydata":{"$date":{"templates":{"胸日":{"actionOrder":["卧推"],"actionSets":{"卧推":2}}},"entries":{"卧推":[{"stages":[{"reps":8,"weight":60}]},{"stages":[{"reps":10,"weight":50}]}]}}}}}"""
        val gateway = BackupGateway(AppDatabase.get(targetContext))
        runBlocking {
            gateway.restore(gateway.preview(backup), overwrite = true)
        }
    }

    @After
    fun tearDown() {
        Intents.release()
        exportFile.delete()
    }

    @Test
    fun profileExportsTheCompleteCsvThroughTheSystemCreateDocumentPicker() {
        val uri = FileProvider.getUriForFile(
            targetContext,
            "${targetContext.packageName}.fileprovider",
            exportFile
        )
        intending(hasAction(Intent.ACTION_CREATE_DOCUMENT)).respondWith(
            Instrumentation.ActivityResult(Activity.RESULT_OK, Intent().setData(uri))
        )

        // CSV 导出已从“训练偏好与设置”迁到“备份 → 文本备份 → 导出训练 CSV”。
        compose.onNodeWithText("备份").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("文本备份").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("text-backup-export").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("text-backup-export-csv").performClick()
        compose.waitUntil(10_000) {
            compose.onAllNodesWithText("导出个人训练 CSV").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("training-csv-export").performClick()

        compose.waitUntil(10_000) {
            runCatching { exportFile.readBytes().size > 3 }.getOrDefault(false)
        }
        intended(allOf(hasAction(Intent.ACTION_CREATE_DOCUMENT), hasType("text/csv")))
        val intent = Intents.getIntents().last { it.action == Intent.ACTION_CREATE_DOCUMENT }
        assertTrue(intent.getStringExtra(Intent.EXTRA_TITLE)!!.matches(Regex("""FitNote训练记录-\d{8}-\d{6}\.csv""")))
        val text = exportFile.readText(Charsets.UTF_8)
        assertEquals('\uFEFF', text.first())
        assertEquals(
            "日期,模板,动作,组数,总容量(kg),总次数,侧别,模式\n" +
                "$date,胸日,卧推,2,980,18,双侧,常规负重",
            text.removePrefix("\uFEFF")
        )
    }
}
