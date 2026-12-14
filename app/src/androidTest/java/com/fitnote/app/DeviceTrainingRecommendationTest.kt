package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.withTransaction
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.StatBaselineEntity
import com.fitnote.app.data.StatConfigEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingRecommendationTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun recommendsOnlyActiveTemplatesAndRecomputesAfterFactOrTemplateChanges() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val today = LocalDate.now().toString()
        val press = ActionEntity(
            "dev-press", "杠铃卧推", categories = "chest",
            subcategories = "chest:upper_chest"
        )
        val fly = ActionEntity(
            "dev-fly", "哑铃飞鸟", categories = "chest",
            subcategories = "chest:upper_chest"
        )
        val raise = ActionEntity(
            "dev-raise", "侧平举", categories = "shoulders",
            subcategories = "shoulders:side_delt"
        )
        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearDayActions()
                dao.clearTemplateActions()
                dao.clearTemplates()
                dao.clearActions()
                dao.clearActionCategories()
                dao.clearActionSubcategories()
                dao.clearCategories()
                dao.clearSubcategories()
                dao.clearStatBaselines()
                dao.clearStatConfig()
                dao.putCategories(listOf(
                    CategoryEntity("chest", "胸部", true, 0),
                    CategoryEntity("back", "背部", true, 1),
                    CategoryEntity("shoulders", "肩部", true, 2),
                    CategoryEntity("arms", "手臂", true, 3),
                    CategoryEntity("legs", "腿部", true, 4),
                    CategoryEntity("abs", "腹部", true, 5)
                ))
                dao.putSubcategories(listOf(
                    SubcategoryEntity("chest", "upper_chest", "上胸", 0),
                    SubcategoryEntity("shoulders", "side_delt", "中束", 0)
                ))
                dao.putActions(listOf(press, fly, raise))
                dao.putTemplates(listOf(
                    TemplateEntity("dev-deleted", "已删除高分模板", "", position = 0, deletedAt = 10),
                    TemplateEntity("dev-shoulders", "肩部日", "", position = 1),
                    TemplateEntity("dev-chest", "胸部日", "", position = 2)
                ))
                dao.putTemplateActions(listOf(
                    TemplateActionEntity("dev-deleted", "dev-raise", 0, 3),
                    TemplateActionEntity("dev-shoulders", "dev-raise", 0, 3),
                    TemplateActionEntity("dev-chest", "dev-press", 0, 3),
                    TemplateActionEntity("dev-chest", "dev-fly", 1, 3)
                ))
                val entry = EntryEntity("dev-press-set", today, actionId = press.id, position = 0, type = "NORMAL")
                dao.putEntries(listOf(entry))
                dao.putStages(listOf(StageEntity("dev-press-stage", entry.id, 0, 5, 10.0)))
                dao.putStatConfig(StatConfigEntity(adaptive = false, sourceVersion = 2))
                dao.putStatBaselines(listOf(StatBaselineEntity("chest", 1.0, 3.0)))
            }
        }

        openRecommendations()
        waitForText("training-recommendation-conclusion", "肩部日")
        compose.onNodeWithTag("training-recommendation-reason")
            .assertTextEquals("最近28天未训练：背部、肩部、手臂、腿部、腹部")
        compose.onNodeWithText("已删除高分模板").assertDoesNotExist()
        waitForText("training-recommendation-volume-current", "近7天 50 kg")
        waitForText("training-recommendation-action-dev-press", "100%")
        waitForText("training-recommendation-status-chest", "偏低")
        compose.onNodeWithTag("training-recommendation-result")
            .performScrollTo()
        compose.onNodeWithTag("training-recommendation-open-template")
            .performScrollTo().performClick()
        waitForText("template-preview-content", null)
        compose.onNodeWithText("肩部日").fetchSemanticsNode()
        Espresso.pressBack()
        compose.waitForIdle()

        openRecommendations()
        runBlocking {
            dao.putStage(StageEntity("dev-press-stage", "dev-press-set", 0, 8, 10.0))
        }
        waitForText("training-recommendation-volume-current", "近7天 80 kg")
        compose.onNodeWithTag("training-recommendation-conclusion").assertTextEquals("肩部日")

        runBlocking {
            dao.deleteStagesForEntry("dev-press-set")
            dao.deleteEntry("dev-press-set")
        }
        waitForText("training-recommendation-conclusion", "胸部日")
        waitForText("training-recommendation-volume-current", "近7天 0 kg")
        waitForText("training-recommendation-status-chest", "未知")

        val restored = EntryEntity("dev-press-set", today, actionId = press.id, position = 0, type = "NORMAL")
        runBlocking {
            dao.putEntry(restored)
            dao.putStage(StageEntity("dev-press-stage", restored.id, 0, 5, 10.0))
        }
        waitForText("training-recommendation-conclusion", "肩部日")
        runBlocking {
            dao.putTemplate(TemplateEntity("dev-shoulders", "肩部日", "", position = 1, deletedAt = 20))
        }
        waitForText("training-recommendation-conclusion", "胸部日")
    }

    private fun openRecommendations() {
        waitForTextNode("统计")
        compose.onNode(hasText("统计") and hasClickAction()).performClick()
        compose.waitForIdle()
        compose.onNode(hasText("训练建议") and hasClickAction()).performClick()
        compose.waitForIdle()
        waitForText("training-recommendation-conclusion", null)
    }

    private fun waitForTextNode(text: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (System.currentTimeMillis() < deadline) {
            compose.waitForIdle()
            if (runCatching {
                    compose.onNode(hasText(text) and hasClickAction()).fetchSemanticsNode()
                }.isSuccess
            ) return
            Thread.sleep(50)
        }
        throw AssertionError("未等待到可点击节点：$text")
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
