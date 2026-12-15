package com.fitnote.app

import android.content.ClipboardManager
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceTrainingTextUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val db by lazy { AppDatabase.get(context) }
    private val today = LocalDate.now()

    @Before
    fun resetFacts() = kotlinx.coroutines.runBlocking {
        db.withTransaction {
            val dao = db.dao()
            dao.clearStages()
            dao.clearEntries()
            dao.clearDayActions()
            dao.clearDayTemplates()
            dao.clearDays()
            dao.clearActionSubcategories()
            dao.clearActionCategories()
            dao.clearCategories()
            dao.clearActions()
            dao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            dao.putAction(ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"))
        }
        compose.waitForIdle()
    }

    @Test
    fun previewRequiresNewActionConfirmationThenWritesAndCopiesCurrentFacts() {
        openToday()
        compose.onNodeWithTag("training-text-open-import").performClick()
        waitForTag("training-text-input")
        compose.onNodeWithTag("training-text-input").performTextReplacement("深蹲 8×80")
        compose.onNodeWithTag("training-text-preview-action").performClick()
        waitForTag("training-text-confirm")
        compose.onNodeWithText("动作库中没有匹配").assertExists()
        compose.onNodeWithTag("training-text-confirm").assertIsNotEnabled()

        compose.onNodeWithText("胸部").performClick()
        compose.onNode(isToggleable()).performClick()
        compose.onNodeWithTag("training-text-confirm").assertIsEnabled().performClick()
        waitUntil {
            kotlinx.coroutines.runBlocking {
                db.dao().entries().size == 1 &&
                    db.dao().actions().any { it.name == "深蹲" && it.categories == "chest" }
            }
        }
        assertEquals(1, kotlinx.coroutines.runBlocking { db.dao().entries().size })
        compose.onNodeWithTag("training-text-copy").assertIsEnabled().performClick()
        val expected = "${today.monthValue}月${today.dayOfMonth}日：导入训练\n" +
            "1. 深蹲\n第1组：8次 × 80kg"
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        waitUntil { clipboard.primaryClip?.getItemAt(0)?.text?.toString() == expected }
        assertEquals(expected, clipboard.primaryClip?.getItemAt(0)?.text?.toString())
    }

    @Test
    fun cancellingAReadyPreviewClosesItWithoutWritingFacts() {
        openToday()
        compose.onNodeWithTag("training-text-open-import").performClick()
        waitForTag("training-text-input")
        compose.onNodeWithTag("training-text-input").performTextReplacement("卧推 10×50")
        compose.onNodeWithTag("training-text-preview-action").performClick()
        waitForTag("training-text-confirm")
        compose.onNodeWithTag("training-text-confirm").assertIsEnabled()
        compose.onNodeWithText("取消").performClick()
        compose.onNodeWithTag("training-text-input").assertDoesNotExist()
        assertEquals(0, kotlinx.coroutines.runBlocking { db.dao().entries().size })
        assertEquals(0, kotlinx.coroutines.runBlocking { db.dao().days().size })
    }

    private fun openToday() {
        compose.onNodeWithText("日历").performClick()
        compose.onNodeWithText(today.dayOfMonth.toString()).performClick()
        waitForTag("training-text-open-import")
    }

    private fun waitForTag(tag: String) {
        waitUntil {
            runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess
        }
    }

    private fun waitUntil(condition: () -> Boolean) {
        compose.waitUntil(timeoutMillis = 10_000) { condition() }
    }
}
