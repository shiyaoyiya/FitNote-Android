package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AnniversaryEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.SettingsStore
import com.fitnote.app.data.TrainingPreferencesEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceHomeWorkbenchTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private lateinit var settings: SettingsStore
    private val dao get() = db.dao()
    private val today: String = LocalDate.now().toString()

    @Before
    fun prepareWorkbench() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = AppDatabase.get(context)
        settings = SettingsStore(context)
        runBlocking {
            settings.update { it.copy(showTodayEntry = true) }
            db.withTransaction {
                dao.putPreferences(
                    (dao.preferences() ?: TrainingPreferencesEntity()).copy(showTodayEntry = true)
                )
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearAnniversaries()
                dao.putDays(listOf(DayEntity(today)))
                dao.putDayTemplates(
                    listOf(
                        DayTemplateEntity(
                            id = "home-workbench-template",
                            date = today,
                            name = "首页保留训练",
                            color = "#378BFF"
                        )
                    )
                )
                dao.putAnniversaries(
                    listOf(
                        AnniversaryEntity(
                            id = "home-workbench-anniversary",
                            title = "重要日子",
                            date = LocalDate.now().plusDays(3).toString()
                        )
                    )
                )
            }
        }
        compose.waitForIdle()
    }

    @Test
    fun homeShowsAllWorkbenchSectionsAndHidingTodayKeepsStoredTraining() {
        waitForTag("home-today-training")

        compose.onNodeWithTag("home-today-training").assertIsDisplayed()
        compose.onNodeWithTag("home-weight-card").assertExists()
        compose.onNodeWithTag("home-today-suggestion").assertExists()
        compose.onNodeWithTag("home-anniversary-home-workbench-anniversary").assertExists()
        compose.onNodeWithTag("home-shortcut-templates").assertExists()
        compose.onNodeWithTag("home-shortcut-backup").assertExists()
        compose.onNodeWithTag("home-shortcut-stats").assertExists()
        compose.onNodeWithTag("home-shortcut-actions").assertExists()

        compose.onNodeWithTag("home-hide-today").performScrollTo().performClick()
        compose.waitUntil(5_000) {
            runBlocking {
                !settings.settings.first().showTodayEntry &&
                    dao.preferences()?.showTodayEntry == false
            }
        }
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag("home-today-training").fetchSemanticsNodes().isEmpty()
        }

        assertFalse(runBlocking { settings.settings.first().showTodayEntry })
        assertEquals(listOf("首页保留训练"), runBlocking { dao.dayTemplates().map { it.name } })
        assertEquals(listOf(today), runBlocking { dao.days().map { it.date } })
        compose.onNodeWithTag("home-today-suggestion").assertExists()
        compose.onNodeWithTag("home-shortcut-templates").assertExists()
    }

    @Test
    fun shortcutsAndSuggestionOpenTheirTargetedScreens() {
        waitForTag("home-shortcut-templates")

        openFromHome("home-shortcut-templates")
        waitForTag("create-template")
        compose.onNodeWithTag("create-template").assertIsDisplayed()
        assertBottomNavigationIsFixed()

        backHome()
        openFromHome("home-shortcut-backup")
        waitForTag("profile-backup-section")
        compose.onNodeWithTag("profile-backup-section").assertIsDisplayed()
        compose.onNodeWithText("兼容备份").assertIsDisplayed()

        backHome()
        openFromHome("home-shortcut-stats")
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("训练统计").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("训练统计").assertIsDisplayed()

        backHome()
        openFromHome("home-shortcut-actions")
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText("动作库").fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText("动作库").assertIsDisplayed()

        backHome()
        openFromHome("home-today-suggestion")
        waitForTag("training-recommendation-result")
        compose.onNodeWithTag("training-recommendation-result").assertIsDisplayed()
    }

    @Test
    fun emptyWorkbenchIsTruthfulAndLocalLinksOpenTheirObjects() {
        runBlocking {
            db.withTransaction {
                dao.clearDays()
                dao.clearDayTemplates()
                dao.clearTemplates()
                dao.clearTemplateActions()
            }
        }
        waitForTag("home-today-training")
        compose.waitUntil(5_000) {
            runCatching {
                compose.onNodeWithTag("home-today-training").assertTextContains("选择一个模板开始")
                compose.onNodeWithTag("home-today-suggestion").assertTextContains("暂无推荐")
            }.isSuccess
        }

        openFromHome("home-today-training")
        waitForText("选择今天要用的模板")
        compose.onNodeWithText("选择今天要用的模板").assertIsDisplayed()
        compose.onNodeWithText("返回").performClick()
        waitForTag("home-open-weight")

        compose.onNodeWithTag("home-open-weight").performScrollTo().performClick()
        waitForTag("profile-body-section")
        compose.onNodeWithTag("profile-body-section").assertIsDisplayed()
        compose.onNodeWithText("身体档案与体重").assertIsDisplayed()
        backHome()

        openFromHome("home-anniversary-home-workbench-anniversary")
        waitForTag("profile-anniversary-section")
        compose.onNodeWithTag("profile-anniversary-section").assertIsDisplayed()
        compose.onNodeWithText("保存纪念日").performScrollTo().assertIsDisplayed()
    }

    private fun openFromHome(tag: String) {
        compose.onNodeWithTag(tag).performScrollTo().performClick()
        compose.waitForIdle()
    }

    private fun backHome() {
        compose.onNodeWithText("FitNote").performClick()
        waitForTag("home-shortcut-templates")
    }

    private fun assertBottomNavigationIsFixed() {
        listOf("日历", "训练", "动作", "统计", "我的").forEach { label ->
            compose.onNode(hasText(label) and hasClickAction()).assertExists()
        }
    }

    private fun waitForTag(tag: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun waitForText(text: String) {
        compose.waitUntil(5_000) {
            compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
        }
    }
}
