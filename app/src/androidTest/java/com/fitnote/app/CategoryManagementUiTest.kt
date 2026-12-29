package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoryManagementUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun categoryManagerExplainsDuplicatesAndOffersMigrationOrCancel() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val customName = "界面测试部位${System.nanoTime().toString().takeLast(6)}"
        runBlocking {
            CategoryService(db).ensureDefaults()
        }
        compose.mainClock.autoAdvance = false
        advance()
        compose.onNodeWithText("动作").performClick()
        advance()
        // 管理部位入口已收进部位选择器菜单底部（Mochi 下拉菜单项，按文字点击）。
        compose.onNodeWithTag("action-category-dropdown").performClick()
        advance()
        compose.onAllNodesWithText("管理身体部位")[0].performClick()
        advance()
        compose.onAllNodesWithText("管理身体部位")[0].assertIsDisplayed()

        scrollAndClick(compose.onNodeWithText("新增部位"))
        compose.onNodeWithTag("category-name-input").performTextInput(customName)
        compose.onNodeWithText("保存").performClick()
        var categoryId = ""
        waitForDb {
            db.dao().categories().firstOrNull { it.name == customName }?.let { categoryId = it.id } != null
        }
        scrollAndClick(compose.onNodeWithTag("rename-category-$categoryId"))
        val renamed = "${customName}改"
        compose.onNodeWithTag("category-name-input").performTextReplacement(renamed)
        compose.onNodeWithText("保存").performClick()
        waitForDb { db.dao().categories().any { it.id == categoryId && it.name == renamed } }

        scrollAndClick(compose.onNodeWithTag("add-subcategory-$categoryId"))
        compose.onNodeWithTag("category-name-input").performTextInput("恢复训练")
        compose.onNodeWithText("保存").performClick()
        var subcategoryId = ""
        waitForDb {
            db.dao().subcategories().firstOrNull { it.categoryId == categoryId }?.let { subcategoryId = it.id } != null
        }
        scrollAndClick(compose.onNodeWithTag("rename-subcategory-$categoryId-$subcategoryId"))
        compose.onNodeWithTag("category-name-input").performTextReplacement("恢复训练二")
        compose.onNodeWithText("保存").performClick()
        waitForDb {
            db.dao().subcategories().any { it.id == subcategoryId && it.name == "恢复训练二" }
        }
        scrollAndClick(compose.onNodeWithTag("delete-subcategory-$categoryId-$subcategoryId"))
        waitForDb { db.dao().subcategories().none { it.id == subcategoryId } }

        runBlocking {
            db.dao().putAction(ActionEntity(
                id = "a:ui-category", name = "界面迁移动作", categories = categoryId, categoryName = renamed
            ))
        }
        advance()

        scrollAndClick(compose.onNodeWithText("新增部位"))
        compose.onNodeWithTag("category-name-input").performTextInput("胸部")
        compose.onNodeWithText("保存").performClick()
        advance()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("已存在同名部位").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("取消").performClick()
        advance()

        scrollAndClick(compose.onNodeWithTag("delete-category-$categoryId"))
        compose.onNodeWithText("迁移动作后删除 $renamed？").assertIsDisplayed()
        compose.onNodeWithText("取消删除").performClick()
        advance()
        compose.onNodeWithTag("delete-category-$categoryId").assertExists()
        assertTrue(runBlocking { db.dao().actions().single { it.id == "a:ui-category" }.categories == categoryId })
        scrollAndClick(compose.onNodeWithTag("delete-category-$categoryId"))
        scrollAndClick(compose.onNodeWithTag("migrate-$categoryId-to-back"))
        compose.waitUntil(5_000) {
            runBlocking {
                db.dao().actions().single { it.id == "a:ui-category" }.categories == "back"
            }
        }
        advance()
        compose.onNodeWithTag("delete-category-$categoryId").assertDoesNotExist()
        // 弹层关闭按钮已统一为右上角 ×（原底部「完成」文字按钮）。
        compose.onNodeWithTag("category-manager-close").performClick()
        advance()
        compose.onNodeWithText("动作库").assertIsDisplayed()
    }

    private fun advance() {
        compose.mainClock.advanceTimeBy(400)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(400)
    }

    private fun scrollAndClick(node: SemanticsNodeInteraction) {
        compose.mainClock.autoAdvance = true
        node.performScrollTo().performClick()
        compose.waitForIdle()
        compose.mainClock.autoAdvance = false
        advance()
    }

    private fun waitForDb(condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!runBlocking { condition() }) {
            if (System.currentTimeMillis() >= deadline) error("等待分类 Room 状态超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
    }
}
