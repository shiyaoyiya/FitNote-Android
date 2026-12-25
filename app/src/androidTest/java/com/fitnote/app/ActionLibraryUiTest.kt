package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.CategoryService
import com.fitnote.app.data.SubcategoryEntity
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActionLibraryUiTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun partsAndCountsGroupActionsAndEditingSearchAlwaysReturnsToAll() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val suffix = System.nanoTime().toString().takeLast(7)
        val categoryId = "ui5-$suffix"
        val categoryName = "夜间定位部位$suffix"
        val subcategoryId = "upper-$suffix"
        val subcategoryName = "定位上束$suffix"
        val actionName = "定位卧推动作$suffix"
        val generalActionName = "定位通用动作$suffix"
        runBlocking {
            CategoryService(db).ensureDefaults()
            db.dao().putCategories(listOf(
                CategoryEntity(categoryId, categoryName, isDefault = false, position = (db.dao().categories().maxOfOrNull { it.position } ?: 0) + 1)
            ))
            db.dao().putSubcategories(listOf(
                SubcategoryEntity(categoryId, subcategoryId, subcategoryName, 0)
            ))
            db.dao().putActions(listOf(
                ActionEntity(
                    "a:$categoryId", actionName, categories = categoryId,
                    subcategories = "$categoryId:$subcategoryId", categoryName = categoryName
                ),
                ActionEntity(
                    "a:general-$suffix", generalActionName, categories = categoryId,
                    categoryName = categoryName
                )
            ))
        }

        compose.onNodeWithText("动作").performClick()
        compose.waitUntil(7_000) {
            compose.onAllNodesWithTag("action-category-dropdown").fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodesWithText(actionName).fetchSemanticsNodes().isNotEmpty()
        }
        // 部位筛选已改为搜索框右侧的玻璃下拉选择器：默认显示「全部」，展开菜单后选择自定义部位。
        compose.onNodeWithTag("action-category-dropdown").assertIsDisplayed()
        compose.onNodeWithText("全部", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("action-category-dropdown").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("action-category-$categoryId").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action-category-all").assertIsDisplayed().assertIsSelected()
        compose.onNodeWithTag("action-category-$categoryId").assertIsDisplayed().assertIsNotSelected()
        compose.onNodeWithText("$categoryName 2").assertIsDisplayed()
        compose.onNodeWithTag("action-category-$categoryId").performClick()
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("action-category-$categoryId").fetchSemanticsNodes().isEmpty() &&
                compose.onAllNodesWithText(subcategoryName).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithTag("action-category-dropdown").assertIsDisplayed()
        compose.onNodeWithText("$categoryName 2").assertIsDisplayed()
        compose.onNodeWithText(subcategoryName).assertIsDisplayed()
        compose.onNodeWithTag("action-library-action-a:$categoryId").performScrollTo().assertIsDisplayed()
        compose.onNodeWithText(generalActionName).assertIsDisplayed()

        compose.onNodeWithTag("action-library-search").performTextReplacement(actionName)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("action-library-action-a:$categoryId").fetchSemanticsNodes().isNotEmpty()
        }
        // 编辑搜索词会强制回到「全部」。
        compose.onNodeWithText("全部", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("action-library-action-a:$categoryId").performScrollTo().assertIsDisplayed()

        compose.onNodeWithTag("action-library-search").performTextReplacement(categoryName)
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("未找到包含“$categoryName”的动作").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("未找到包含“$categoryName”的动作").assertIsDisplayed()
    }
}
