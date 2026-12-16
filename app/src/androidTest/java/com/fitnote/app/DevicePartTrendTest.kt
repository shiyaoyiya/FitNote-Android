package com.fitnote.app

import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DevicePartTrendTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun partsSubpartsPeriodsWindowsMetricsAndLiveFactsStayInSync() {
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val dao = db.dao()
        val today = LocalDate.now()
        val categories = listOf(
            CategoryEntity("chest", "胸部", true, 0),
            CategoryEntity("back", "背部", true, 1),
            CategoryEntity("shoulders", "肩部", true, 2),
            CategoryEntity("arms", "手臂", true, 3),
            CategoryEntity("legs", "腿部", true, 4),
            CategoryEntity("abs", "腹部", true, 5),
            CategoryEntity("c:device", "握力", false, 6)
        )
        val subcategories = listOf(
            SubcategoryEntity("chest", "upper_chest", "上胸", 0),
            SubcategoryEntity("chest", "mid_lower_chest", "中下胸", 1),
            SubcategoryEntity("back", "teres_major", "大圆", 0),
            SubcategoryEntity("back", "upper_traps", "上斜方", 1),
            SubcategoryEntity("back", "mid_lower_traps", "中下斜方", 2),
            SubcategoryEntity("back", "lats", "背阔", 3),
            SubcategoryEntity("back", "erector_spinae", "竖脊肌", 4),
            SubcategoryEntity("shoulders", "front_delt", "前束", 0),
            SubcategoryEntity("shoulders", "side_delt", "中束", 1),
            SubcategoryEntity("shoulders", "rear_delt", "后束", 2),
            SubcategoryEntity("arms", "biceps", "二头", 0),
            SubcategoryEntity("arms", "triceps", "三头", 1),
            SubcategoryEntity("legs", "quads", "股四头", 0),
            SubcategoryEntity("legs", "hamstrings", "腘绳", 1),
            SubcategoryEntity("legs", "calves", "小腿", 2),
            SubcategoryEntity("legs", "glutes", "臀部", 3),
            SubcategoryEntity("abs", "abs", "腹部", 0),
            SubcategoryEntity("c:device", "sub:grip", "前臂握力", 0)
        )
        val actions = listOf(
            ActionEntity(
                "trend-main", "卧推", categories = "chest|arms",
                subcategories = "chest:upper_chest|chest:mid_lower_chest|arms:triceps"
            ),
            ActionEntity(
                "trend-mid", "夹胸", categories = "chest",
                subcategories = "chest:mid_lower_chest"
            ),
            ActionEntity(
                "trend-custom", "握力器", categories = "c:device",
                subcategories = "c:device:sub:grip"
            )
        )
        data class Sample(val id: String, val daysAgo: Long, val action: String, val weight: Double)
        val samples = listOf(
            Sample("main-1", 1, "trend-main", 50.0),
            Sample("mid-1", 1, "trend-mid", 20.0),
            Sample("main-8", 8, "trend-main", 40.0),
            Sample("mid-10", 10, "trend-mid", 20.0),
            Sample("main-15", 15, "trend-main", 20.0),
            Sample("custom-20", 20, "trend-custom", 10.0),
            Sample("custom-40", 40, "trend-custom", 30.0),
            Sample("custom-older", 42, "trend-custom", 60.0)
        )
        val entries = samples.mapIndexed { index, sample ->
            EntryEntity(
                id = sample.id,
                date = today.minusDays(sample.daysAgo).toString(),
                actionId = sample.action,
                position = index,
                type = "NORMAL"
            )
        }
        val stages = samples.map { sample ->
            StageEntity(
                id = "${sample.id}-stage",
                entryId = sample.id,
                position = 0,
                reps = 10,
                weightKg = sample.weight
            )
        }

        runBlocking {
            db.withTransaction {
                dao.clearStages()
                dao.clearEntries()
                dao.clearDayActions()
                dao.clearDayTemplates()
                dao.clearDays()
                dao.clearActionSubcategories()
                dao.clearActionCategories()
                dao.clearSubcategories()
                dao.clearCategories()
                dao.clearActions()
                dao.putCategories(categories)
                dao.putSubcategories(subcategories)
                dao.putActions(actions)
                dao.putActionCategories(
                    listOf(
                        ActionCategoryEntity("trend-main", "chest"),
                        ActionCategoryEntity("trend-main", "arms"),
                        ActionCategoryEntity("trend-mid", "chest"),
                        ActionCategoryEntity("trend-custom", "c:device")
                    )
                )
                dao.putActionSubcategories(
                    listOf(ActionSubcategoryEntity("trend-custom", "c:device", "sub:grip"))
                )
                dao.putEntries(entries)
                dao.putStages(stages)
            }
        }
        settle()
        compose.onNode(hasText("统计") and hasClickAction()).performClick()
        settle()
        compose.onNode(hasText("部位状态") and hasClickAction()).performClick()
        waitForTag("part-trend-window-volume-value")

        compose.onNodeWithTag("part-trend-window-volume").performScrollTo()
        compose.onNodeWithTag("part-trend-window-14").performScrollTo().performClick()
        waitForText("part-trend-window-volume-value", "1300 kg")
        compose.onNodeWithTag("part-trend-window-sets-value").assertTextEquals("4")
        compose.onNodeWithTag("part-trend-window-weekly")
            .assertTextEquals("平均每周折算 2 组/周 · 650 kg/周")

        compose.onNodeWithTag("part-trend-window-7").performScrollTo().performClick()
        waitForText("part-trend-window-volume-value", "700 kg")
        compose.onNodeWithTag("part-trend-window-30").performScrollTo().performClick()
        waitForText("part-trend-window-volume-value", "1500 kg")

        compose.onNodeWithTag("part-trend-section").performScrollTo()
        compose.onNodeWithTag("part-trend-sub-sub:chest:mid_lower_chest").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        settle()
        compose.onNodeWithTag("part-trend-sub-sub:chest:mid_lower_chest").assertIsSelected()
        waitForText("part-trend-window-volume-value", "400 kg")
        compose.onNodeWithTag("part-trend-window-sets-value").assertTextEquals("2")

        compose.onNodeWithTag("part-trend-section").performScrollTo()
        compose.onNodeWithTag("part-trend-part-part:chest").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("part-trend-period-YEAR").performScrollTo().performClick()
        compose.onNodeWithTag("part-trend-metric-EFFECTIVE_SETS").performScrollTo().performClick()
        waitForText("part-trend-period-value", "有效组 5 组")
        compose.onNodeWithTag("part-trend-metric-TRAINING_DAYS").performClick()
        waitForText("part-trend-period-value", "训练天数 4 天")

        compose.onNodeWithTag("part-trend-section").performScrollTo()
        compose.onNodeWithTag("part-trend-part-part:c:device").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        compose.onNodeWithTag("part-trend-window-30").performScrollTo().performClick()
        waitForText("part-trend-window-volume-value", "100 kg")
        compose.onNodeWithTag("part-trend-section").performScrollTo()
        compose.onNodeWithTag("part-trend-sub-sub:c:device:sub:grip").performScrollTo()
            .performSemanticsAction(SemanticsActions.OnClick)
        waitForText("part-trend-window-volume-value", "100 kg")

        runBlocking {
            dao.putStages(listOf(StageEntity("custom-20-stage", "custom-20", 0, 12, 10.0)))
        }
        waitForText("part-trend-window-volume-value", "120 kg")
        compose.onNodeWithTag("part-trend-window-7").performScrollTo().performClick()
        waitForText("part-trend-window-volume-value", "0 kg")
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitForTag(tag: String) {
        val deadline = System.currentTimeMillis() + 8_000
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            if (runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess) return
            check(System.currentTimeMillis() < deadline) { "等待 $tag 超时" }
            Thread.sleep(80)
        }
    }

    private fun waitForText(tag: String, expected: String) {
        val deadline = System.currentTimeMillis() + 8_000
        var actual = "<缺失>"
        while (true) {
            compose.mainClock.advanceTimeBy(100)
            val matches = runCatching {
                compose.onNodeWithTag(tag).assertTextEquals(expected)
                true
            }.getOrDefault(false)
            if (matches) return
            actual = runCatching {
                compose.onNodeWithTag(tag).fetchSemanticsNode().config.toString()
            }.getOrElse { actual }
            check(System.currentTimeMillis() < deadline) { "等待 $tag 更新为 $expected 超时，实际=$actual" }
            Thread.sleep(80)
        }
    }
}
