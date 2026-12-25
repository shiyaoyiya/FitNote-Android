package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceStatBaselineTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun configureValidatePersistAdaptiveRestartAndBackupBaseline() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val today = LocalDate.now()
        val actionId = "a:stat-baseline-device"
        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearDayActions()
                dao.clearActions()
                dao.clearActionCategories()
                dao.clearActionSubcategories()
                dao.clearStatBaselines()
                dao.clearStatConfig()
                dao.putCategories(listOf(CategoryEntity("chest", "胸部", true, 0)))
                dao.putSubcategories(listOf(SubcategoryEntity("chest", "upper_chest", "上胸", 0)))
                dao.putAction(
                    ActionEntity(
                        actionId,
                        "基线固定样本",
                        categories = "chest",
                        subcategories = "chest:upper_chest",
                        categoryName = "chest",
                        bodyweightMode = "EXTERNAL"
                    )
                )
                dao.putActionCategories(listOf(ActionCategoryEntity(actionId, "chest")))
                dao.putActionSubcategories(listOf(ActionSubcategoryEntity(actionId, "chest", "upper_chest")))
                val entries = listOf(
                    EntryEntity("baseline-set-1", today.toString(), actionId = actionId, position = 0, type = "NORMAL"),
                    EntryEntity("baseline-set-2", today.toString(), actionId = actionId, position = 1, type = "NORMAL")
                )
                dao.putEntries(entries)
                dao.putStages(entries.mapIndexed { index, entry ->
                    StageEntity("baseline-stage-$index", entry.id, 0, 8, 50.0)
                })
            }
        }
        openPartStatus()
        waitForTag("stat-baseline-unconfigured")
        compose.onNodeWithTag("stat-baseline-status-chest").assertTextEquals("未知")
        compose.onNodeWithTag("stat-baseline-status-biceps").assertTextEquals("未知")

        replace("stat-baseline-low-chest", "9")
        replace("stat-baseline-high-chest", "3")
        compose.onNodeWithTag("stat-baseline-save").performClick()
        waitForText("stat-baseline-message", "胸部下限不能大于上限")
        runBlocking { assertNull(dao.statConfig()) }
        compose.onNodeWithTag("stat-baseline-status-chest").assertTextEquals("未知")

        replace("stat-baseline-low-chest", "1")
        replace("stat-baseline-high-chest", "3")
        compose.onNodeWithTag("stat-baseline-save").performClick()
        waitForText("stat-baseline-message", "固定基线已保存")
        waitForText("stat-baseline-status-chest", "正常")
        runBlocking {
            val config = requireNotNull(dao.statConfig())
            assertFalse(config.adaptive)
            val chest = dao.statBaselines().single { it.bodyPartId == "chest" }
            assertEquals(1.0, chest.low, 0.0)
            assertEquals(3.0, chest.high, 0.0)
            assertEquals(9, dao.statBaselines().size)
        }

        compose.activityRule.scenario.recreate()
        openPartStatus()
        waitForText("stat-baseline-status-chest", "正常")
        compose.onNodeWithTag("stat-baseline-low-chest").assertTextEquals("下限", "1")
        compose.onNodeWithTag("stat-baseline-high-chest").assertTextEquals("上限", "3")

        // Editing the saved facts recomputes the visible badge without reopening or resaving settings.
        runBlocking {
            dao.deleteStagesForEntry("baseline-set-2")
            dao.deleteEntry("baseline-set-2")
        }
        waitForText("stat-baseline-status-chest", "偏低")
        runBlocking {
            val restored = EntryEntity("baseline-set-2", today.toString(), actionId = actionId, position = 1, type = "NORMAL")
            dao.putEntry(restored)
            dao.putStage(StageEntity("baseline-stage-restored", restored.id, 0, 8, 50.0))
        }
        waitForText("stat-baseline-status-chest", "正常")

        compose.onNodeWithTag("stat-baseline-adaptive").performScrollTo().performClick()
        compose.onNodeWithTag("stat-baseline-save").performClick()
        waitForText("stat-baseline-message", "基线已保存：优先自适应，历史不足时回退固定区间")
        waitForTag("stat-baseline-status-chest")
        compose.onNodeWithTag("stat-baseline-status-chest").assertTextEquals("正常")
        runBlocking { assertTrue(dao.statConfig()!!.adaptive) }

        val exported = runBlocking { BackupGateway(db).export() }
        val parsed = BackupFormat.parse(exported)
        assertTrue(requireNotNull(parsed.statConfig).adaptive)
        assertEquals(1.0, parsed.statBaselines.single { it.bodyPartId == "chest" }.low, 0.0)
        assertEquals(3.0, parsed.statBaselines.single { it.bodyPartId == "chest" }.high, 0.0)
        runBlocking {
            dao.putStatConfig(com.fitnote.app.data.StatConfigEntity(adaptive = false, sourceVersion = 2))
            BackupGateway(db).restore(parsed, overwrite = false)
            assertTrue(dao.statConfig()!!.adaptive)
            assertEquals(1.0, dao.statBaselines().single { it.bodyPartId == "chest" }.low, 0.0)
        }
    }

    private fun openPartStatus() {
        waitForTextNode("统计")
        compose.onNode(hasText("统计") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("部位状态") and hasClickAction()).performClick()
        compose.waitForIdle()
        waitForTag("stat-baseline-settings-open")
        compose.onNodeWithTag("stat-baseline-settings-open").performClick()
        compose.waitForIdle()
        waitForTag("stat-baseline-save")
    }

    private fun replace(tag: String, value: String) {
        compose.onNodeWithTag(tag).performScrollTo().performTextReplacement(value)
    }

    private fun waitForTextNode(text: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (runCatching { compose.onNode(hasText(text) and hasClickAction()).fetchSemanticsNode() }.isSuccess) return
            Thread.sleep(50)
        }
        throw AssertionError("未等待到可点击节点：$text")
    }

    private fun waitForTag(tag: String) {
        waitForText(tag, null)
    }

    private fun waitForText(tag: String, expected: String?) {
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            val matches = runCatching {
                val result = compose.onNodeWithTag(tag).fetchSemanticsNode()
                expected == null || result.config.toString().contains(expected)
            }.getOrDefault(false)
            if (matches) return
            Thread.sleep(50)
        }
        throw AssertionError("未等待到 $tag=${expected ?: "<present>"}")
    }
}
