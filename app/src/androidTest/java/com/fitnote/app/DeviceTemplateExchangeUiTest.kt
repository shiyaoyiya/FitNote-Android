package com.fitnote.app

import android.net.Uri
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.lifecycle.ViewModelProvider
import com.fitnote.app.backup.ExchangedAction
import com.fitnote.app.backup.ExchangedTemplate
import com.fitnote.app.backup.ExchangedTemplateAction
import com.fitnote.app.backup.TemplateExchangeDocument
import com.fitnote.app.backup.TemplateExchangeFormat
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DeviceTemplateExchangeUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()

    @Before
    fun seed() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        runBlocking {
            db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
            db.withTransaction {
                dao.clearTemplateActions(); dao.clearTemplates(); dao.clearActions()
                dao.putActions(listOf(
                    ActionEntity("a:bench", "卧推", categories = "chest", bodyweightMode = "EXTERNAL"),
                    ActionEntity("a:row", "划船", categories = "back", bodyweightMode = "EXTERNAL")
                ))
                dao.putTemplates(listOf(
                    TemplateEntity("local-chest", "胸日", "#111111", 0),
                    TemplateEntity("local-back", "背日", "#222222", 1)
                ))
                dao.putTemplateActions(listOf(
                    TemplateActionEntity("local-chest", "a:bench", 0, 2),
                    TemplateActionEntity("local-back", "a:row", 0, 3)
                ))
            }
        }
        settle()
        compose.onNodeWithText("训练").performClick()
        settle()
        compose.onNodeWithText("训练模板").performClick()
        settle()
    }

    @Test
    fun selectTemplatesThenPreviewConflictAndMapUnknownActionBeforeRealRoomImport() {
        compose.onNodeWithTag("select-template-local-chest").performScrollTo().performClick()
        compose.onNodeWithTag("select-template-local-back").performScrollTo().performClick()
        settle()
        compose.onNodeWithText("导出所选 (2)").assertIsEnabled()

        val previewText = TemplateExchangeFormat.encode(
            TemplateExchangeDocument(
                actions = listOf(
                    ExchangedAction("a:bench", "卧推", listOf("chest"), bodyweightMode = "EXTERNAL"),
                    ExchangedAction("new:pull", "高位下拉", listOf("back"), bodyweightMode = "EXTERNAL")
                ),
                templates = listOf(
                    ExchangedTemplate(
                        "in:chest", "胸日", "#ABCDEF",
                        listOf(ExchangedTemplateAction("a:bench", "卧推", 4))
                    ),
                    ExchangedTemplate(
                        "in:new", "新计划", "#E56388",
                        listOf(ExchangedTemplateAction("new:pull", "高位下拉", 5))
                    )
                )
            )
        )
        val vm = ViewModelProvider(compose.activity)[FitNoteViewModel::class.java]
        compose.runOnUiThread { vm.previewTemplateExchangeText(previewText) }
        waitFor {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("template-import-dialog"))
                .fetchSemanticsNodes().isNotEmpty()
        }

        compose.onNodeWithTag("template-import-dialog").assertIsDisplayed()
        compose.onNodeWithTag("confirm-template-import").assertIsNotEnabled()
        compose.onNodeWithTag("map-action-new:pull").performClick()
        settle()
        compose.onNodeWithTag("map-to-a:row").performClick()
        settle()
        compose.onNodeWithTag("confirm-template-import").assertIsEnabled().performClick()
        waitFor { runBlocking { dao.templates().any { it.name == "新计划" } } }

        // 默认跳过的同名胸日保持不变；未知动作通过对话框明确映射到已有划船。
        assertEquals("#111111", runBlocking { dao.templates().single { it.id == "local-chest" }.color })
        val imported = runBlocking { dao.templates().single { it.name == "新计划" } }
        assertEquals("#E56388", imported.color)
        assertEquals(listOf("a:row" to 5), runBlocking {
            dao.templateActions().filter { it.templateId == imported.id }.sortedBy { it.position }
                .map { it.actionId to it.targetSets }
        })
        assertNull(runBlocking { dao.actions().firstOrNull { it.id == "new:pull" } })
    }

    @Test
    fun conflictDefaultsToSkipAndCanBeExplicitlyOverwrittenBeforeConfirm() {
        val previewText = TemplateExchangeFormat.encode(
            TemplateExchangeDocument(
                actions = listOf(
                    ExchangedAction("a:bench", "卧推", listOf("chest"), bodyweightMode = "EXTERNAL")
                ),
                templates = listOf(
                    ExchangedTemplate(
                        "in:chest", "胸日", "#ABCDEF",
                        listOf(ExchangedTemplateAction("a:bench", "卧推", 4))
                    )
                )
            )
        )
        val vm = ViewModelProvider(compose.activity)[FitNoteViewModel::class.java]
        compose.runOnUiThread { vm.previewTemplateExchangeText(previewText) }
        waitFor {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("template-import-dialog"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("overwrite-template-in:chest").performClick()
        compose.onNodeWithTag("confirm-template-import").performClick()
        waitFor { runBlocking { dao.templates().single { it.id == "local-chest" }.color == "#ABCDEF" } }
        assertEquals(listOf("a:bench" to 4), runBlocking {
            dao.templateActions().filter { it.templateId == "local-chest" }.sortedBy { it.position }
                .map { it.actionId to it.targetSets }
        })
    }

    @Test
    fun fileImportReadsOnlyAndNeverModifiesSourceFileOrTrainingHistory() {
        val previewText = TemplateExchangeFormat.encode(
            TemplateExchangeDocument(
                actions = listOf(
                    ExchangedAction("a:bench", "卧推", listOf("chest"), bodyweightMode = "EXTERNAL"),
                    ExchangedAction("a:squat", "深蹲", listOf("legs"), bodyweightMode = "WEIGHTED")
                ),
                templates = listOf(
                    ExchangedTemplate(
                        "in:chest", "胸日", "#ABCDEF",
                        listOf(ExchangedTemplateAction("a:bench", "卧推", 4))
                    ),
                    ExchangedTemplate(
                        "in:legs", "腿日", "#F59E42",
                        listOf(ExchangedTemplateAction("a:squat", "深蹲", 5))
                    )
                )
            )
        )
        val file = File(compose.activity.cacheDir, "template-exchange-source-${System.nanoTime()}.json")
        file.writeText(previewText)
        val before = file.readBytes()
        val modifiedBefore = file.lastModified()
        val vm = ViewModelProvider(compose.activity)[FitNoteViewModel::class.java]
        compose.runOnUiThread { vm.previewTemplateExchange(Uri.fromFile(file)) }
        waitFor {
            compose.onAllNodes(androidx.compose.ui.test.hasTestTag("template-import-dialog"))
                .fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("create-action-a:squat").performScrollTo().performClick()
        settle()
        compose.onNodeWithTag("confirm-template-import").performClick()
        waitFor { runBlocking { dao.templates().any { it.name == "腿日" } } }

        assertArrayEquals(before, file.readBytes())
        assertEquals(modifiedBefore, file.lastModified())
        assertEquals("#111111", runBlocking { dao.templates().single { it.id == "local-chest" }.color })
        assertEquals("腿日", runBlocking { dao.templates().single { it.name == "腿日" }.name })
        file.delete()
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(200)
        compose.mainClock.advanceTimeBy(millis)
    }
    private fun waitFor(timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待真机模板导入状态超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}
