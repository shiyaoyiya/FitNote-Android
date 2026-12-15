package com.fitnote.app

import androidx.activity.compose.setContent
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.TrainingSummaryCalculator
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.ui.WorkoutScreen
import com.fitnote.app.ui.theme.FitNoteTheme
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DevicePlaceholderSetTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Before
    fun resetFacts() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dao = AppDatabase.get(context).dao()
        runBlocking {
            dao.clearStages()
            dao.clearEntries()
            dao.clearDayActions()
            dao.clearDayTemplates()
            dao.clearDays()
            dao.clearTemplateActions()
            dao.clearTemplates()
            dao.clearActions()
        }
    }

    @Test
    fun explicitPlaceholderDoesNotChangeValidSetsVolumeProgressOrSessionActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val today = LocalDate.now().toString()
        val actionId = "a:placeholder-flow"
        val snapshotId = "s:placeholder-flow"
        val todayDate = LocalDate.now()
        val now = System.currentTimeMillis()

        runBlocking {
            dao.putAction(ActionEntity(actionId, "占位组卧推", categories = "chest", bodyweightMode = "EXTERNAL"))
            dao.putDay(
                DayEntity(
                    today,
                    startedAt = now - 180_000,
                    lastActiveAt = now - 120_000
                )
            )
            dao.putDayTemplates(listOf(DayTemplateEntity(snapshotId, today, "占位组训练", "#378BFF")))
            dao.putDayActions(listOf(DayActionEntity(today, snapshotId, actionId, 0, 3)))
            dao.putEntry(EntryEntity("existing-set", today, snapshotId, actionId, 0, "NORMAL"))
            dao.putStage(StageEntity("existing-stage", "existing-set", 0, 8, 50.0))
        }
        val beforeDay = runBlocking { dao.days().single { it.date == today } }
        val beforeSummary = summary(dao, todayDate)

        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val nav = rememberNavController()
                    NavHost(navController = nav, startDestination = "workout") {
                        composable("workout") { WorkoutScreen(vm, nav, today) }
                    }
                }
            }
        }

        waitForTag("add-placeholder-$actionId")
        compose.onNodeWithTag("add-placeholder-$actionId").performScrollTo().performClick()
        waitFor {
            runBlocking {
                dao.entries().count { it.date == today && it.actionId == actionId && it.isPlaceholder } == 1
            }
        }

        val placeholder = runBlocking {
            dao.entries().single { it.date == today && it.actionId == actionId && it.isPlaceholder }
        }
        assertTrue(placeholder.isPlaceholder)
        assertEquals(0, runBlocking { dao.stages().count { it.entryId == placeholder.id } })
        assertEquals(beforeDay, runBlocking { dao.days().single { it.date == today } })
        assertEquals(beforeSummary, summary(dao, todayDate))
        assertEquals(1, runBlocking {
            dao.entries().count { entry ->
                entry.date == today && entry.actionId == actionId && !entry.isPlaceholder &&
                    dao.stages().any { it.entryId == entry.id }
            }
        })
        waitForText("workout-action-progress-$actionId", "1/3")
        waitForText("placeholder-label-$actionId-1", "占位组")
        assertNull(runBlocking { dao.days().single { it.date == today }.finishedAt })
    }

    @Test
    fun placeholderOnlyBecomesFactsAfterValidConversionWithChosenTypeAndCanBeDeletedSafely() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val today = LocalDate.now().toString()
        val actionId = "a:placeholder-convert"
        val snapshotId = "s:placeholder-convert"
        val todayDate = LocalDate.now()
        val now = System.currentTimeMillis()
        runBlocking {
            dao.putAction(ActionEntity(actionId, "占位组硬拉", categories = "back", bodyweightMode = "EXTERNAL"))
            dao.putDay(
                DayEntity(
                    today,
                    startedAt = now - 180_000,
                    lastActiveAt = now - 120_000
                )
            )
            dao.putDayTemplates(listOf(DayTemplateEntity(snapshotId, today, "占位组转换", "#378BFF")))
            dao.putDayActions(listOf(DayActionEntity(today, snapshotId, actionId, 0, 3)))
            dao.putEntry(EntryEntity("conversion-existing", today, snapshotId, actionId, 0, "NORMAL"))
            dao.putStage(StageEntity("conversion-existing-stage", "conversion-existing", 0, 8, 50.0))
        }
        val initialDay = runBlocking { dao.days().single { it.date == today } }

        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val nav = rememberNavController()
                    NavHost(navController = nav, startDestination = "workout") {
                        composable("workout") { WorkoutScreen(vm, nav, today) }
                    }
                }
            }
        }

        waitForTag("add-placeholder-$actionId")
        compose.onNodeWithTag("add-placeholder-$actionId").performScrollTo().performClick()
        waitFor { runBlocking { dao.entries().count { it.isPlaceholder && it.actionId == actionId } == 1 } }
        waitForTag("placeholder-row-$actionId-1")
        compose.onNodeWithTag("placeholder-row-$actionId-1").performScrollTo().performClick()
        waitForTag("stage-reps-0")

        compose.onNodeWithTag("save-set").performClick()
        waitForText("set-editor-error", "请至少填写一个有效阶段；次数需为正整数，重量需为有效数字。")
        val unchanged = runBlocking { dao.entries().single { it.actionId == actionId && it.isPlaceholder } }
        assertTrue(unchanged.isPlaceholder)
        assertEquals(0, runBlocking { dao.stages().count { it.entryId == unchanged.id } })
        assertEquals(initialDay, runBlocking { dao.days().single { it.date == today } })

        compose.onNodeWithTag("set-type-DROP").performClick()
        compose.onNodeWithTag("stage-reps-0").performTextReplacement("8")
        compose.onNodeWithTag("stage-weight-0").performTextReplacement("60")
        compose.onNodeWithTag("save-set").performClick()
        waitFor { runBlocking { dao.entries().single { it.id == unchanged.id }.isPlaceholder.not() } }

        val converted = runBlocking { dao.entries().single { it.id == unchanged.id } }
        assertEquals("DROP", converted.type)
        val convertedStages = runBlocking { dao.stages().filter { it.entryId == converted.id }.sortedBy { it.position } }
        assertEquals(listOf(8 to 60.0), convertedStages.map { it.reps to it.weightKg })
        val afterConversion = summary(dao, todayDate)
        assertEquals(2, afterConversion.effectiveSets)
        assertEquals(880.0, afterConversion.volumeKg, 0.001)
        val activeDay = runBlocking { dao.days().single { it.date == today } }
        assertNotNull(activeDay.lastActiveAt)
        assertTrue(requireNotNull(activeDay.lastActiveAt) > requireNotNull(initialDay.lastActiveAt))
        waitForText("workout-action-progress-$actionId", "2/3")

        compose.onNodeWithTag("add-placeholder-$actionId").performScrollTo().performClick()
        waitFor { runBlocking { dao.entries().count { it.isPlaceholder && it.actionId == actionId } == 1 } }
        waitForTag("delete-placeholder-$actionId-1")
        val beforeDeleteDay = runBlocking { dao.days().single { it.date == today } }
        val beforeDeleteSummary = summary(dao, todayDate)
        compose.onNodeWithTag("delete-placeholder-$actionId-1").performScrollTo().performClick()
        waitFor { runBlocking { dao.entries().none { it.isPlaceholder && it.actionId == actionId } } }
        assertEquals(beforeDeleteDay, runBlocking { dao.days().single { it.date == today } })
        assertEquals(beforeDeleteSummary, summary(dao, todayDate))
        assertTrue(runBlocking { dao.entries().any { it.id == converted.id && !it.isPlaceholder } })
        waitForText("workout-action-progress-$actionId", "2/3")
    }

    @Test
    fun placeholderSurvivesRestartAndCompatibleBackupRestoreWithoutBecomingTrainingActivity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val dao = db.dao()
        val todayDate = LocalDate.now()
        val today = todayDate.toString()
        val actionId = "a:placeholder-backup"
        val snapshotId = "s:placeholder-backup"
        runBlocking {
            dao.putAction(ActionEntity(actionId, "占位组划船", categories = "back", bodyweightMode = "EXTERNAL"))
            dao.putDay(DayEntity(today))
            dao.putDayTemplates(listOf(DayTemplateEntity(snapshotId, today, "占位组备份", "#378BFF")))
            dao.putDayActions(listOf(DayActionEntity(today, snapshotId, actionId, 0, 2)))
        }

        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val nav = rememberNavController()
                    NavHost(navController = nav, startDestination = "workout") {
                        composable("workout") { WorkoutScreen(vm, nav, today) }
                    }
                }
            }
        }

        waitForTag("add-placeholder-$actionId")
        compose.onNodeWithTag("add-placeholder-$actionId").performScrollTo().performClick()
        waitFor { runBlocking { dao.entries().count { it.actionId == actionId && it.isPlaceholder } == 1 } }
        val beforeRestart = runBlocking { dao.days().single { it.date == today } }
        val placeholderId = runBlocking { dao.entries().single { it.actionId == actionId }.id }

        compose.activityRule.scenario.recreate()
        compose.waitForIdle()
        val afterRestart = runBlocking { dao.entries().single { it.id == placeholderId } }
        assertTrue(afterRestart.isPlaceholder)
        assertEquals(0, runBlocking { dao.stages().count { it.entryId == placeholderId } })
        assertEquals(beforeRestart, runBlocking { dao.days().single { it.date == today } })

        val gateway = BackupGateway(db)
        val exported = runBlocking { gateway.export() }
        val parsed = gateway.preview(exported)
        assertEquals(1, parsed.entries.size)
        assertTrue(parsed.entries.single().isPlaceholder)
        assertEquals(0, parsed.stages.size)
        runBlocking { gateway.restore(parsed, overwrite = true) }

        val restored = runBlocking { dao.entries().single { it.id == placeholderId } }
        assertTrue(restored.isPlaceholder)
        assertFalse(restored.type.isBlank())
        assertEquals(0, runBlocking { dao.stages().count { it.entryId == placeholderId } })
        val restoredDay = runBlocking { dao.days().single { it.date == today } }
        assertNull(restoredDay.startedAt)
        assertNull(restoredDay.lastActiveAt)
        assertNull(restoredDay.finishedAt)
        assertEquals(com.fitnote.app.domain.TrainingSummaryTotals(), summary(dao, todayDate))
        assertEquals(0, runBlocking {
            dao.entries().count { entry ->
                entry.date == today && !entry.isPlaceholder && dao.stages().any { it.entryId == entry.id }
            }
        })
    }

    private fun summary(dao: com.fitnote.app.data.FitNoteDao, date: LocalDate) =
        runBlocking {
            TrainingSummaryCalculator.calculate(
                entries = dao.entries(),
                stages = dao.stages(),
                actions = dao.actions(),
                days = dao.days(),
                dayTemplates = dao.dayTemplates(),
                period = SummaryPeriod.MONTH,
                year = date.year,
                month = date.monthValue
            ).totals
        }

    private fun waitForTag(tag: String) {
        waitFor(10_000) {
            runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess
        }
    }

    private fun waitForText(tag: String, expected: String) {
        waitFor(8_000) {
            runCatching {
                compose.onNodeWithTag(tag, useUnmergedTree = true).assertTextEquals(expected)
                true
            }.getOrDefault(false)
        }
    }

    private fun waitFor(timeoutMs: Long = 8_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "等待占位组真实界面或数据库状态超时" }
            compose.mainClock.advanceTimeBy(100)
            Thread.sleep(60)
        }
        compose.waitForIdle()
    }
}
