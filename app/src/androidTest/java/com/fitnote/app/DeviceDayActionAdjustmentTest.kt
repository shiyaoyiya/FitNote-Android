package com.fitnote.app

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayActionChangeResult
import com.fitnote.app.data.DayActionService
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.ui.WorkoutScreen
import com.fitnote.app.ui.DayDetailScreen
import com.fitnote.app.ui.components.GlassSheetHost
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.rememberGlassSheetHostState
import com.fitnote.app.ui.theme.FitNoteTheme
import java.time.LocalDate
import kotlin.math.absoluteValue
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceDayActionAdjustmentTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun cardsDragReorderWithoutMoveButtonsSearchFiltersAndRemoveOnlyThisDay() {
        val fixture = seed("buttons")
        val searchOnlyId = "a:squat-${System.nanoTime().absoluteValue}"
        runBlocking {
            fixture.db.dao().putAction(ActionEntity(searchOnlyId, "深蹲 筛选样本"))
        }
        showWorkout(fixture)

        compose.onNodeWithTag("adjust-day-actions").performClick()
        waitForTag("day-action-editor")
        assertEquals(listOf(fixture.bench, fixture.row), activeIds(fixture))
        assertFalse(runCatching { compose.onNodeWithTag("day-action-up-${fixture.bench}").fetchSemanticsNode() }.isSuccess)
        assertFalse(runCatching { compose.onNodeWithTag("day-action-down-${fixture.bench}").fetchSemanticsNode() }.isSuccess)

        // Long-press the card itself (not only the drag handle) to move it down one slot.
        compose.onNodeWithTag("day-action-row-${fixture.bench}").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(Offset(0f, 200f))
            up()
        }
        waitFor { activeIds(fixture) == listOf(fixture.row, fixture.bench) }

        compose.onNodeWithTag("day-action-search").performScrollTo().performTextReplacement("飞鸟")
        waitFor {
            runCatching { compose.onNodeWithTag("day-action-add-${fixture.fly}").fetchSemanticsNode() }.isSuccess &&
                runCatching { compose.onNodeWithTag("day-action-add-$searchOnlyId").fetchSemanticsNode() }.isFailure
        }

        compose.onNodeWithTag("day-action-add-${fixture.fly}").performScrollTo().performClick()
        waitFor { activeIds(fixture) == listOf(fixture.row, fixture.bench, fixture.fly) }

        compose.onNodeWithTag("day-action-remove-${fixture.row}").performScrollTo().performClick()
        waitFor { activeIds(fixture) == listOf(fixture.bench, fixture.fly) }
        assertFalse(actionIncluded(fixture, fixture.row))

        val entriesBefore = runBlocking { fixture.db.dao().entries() }
        val stagesBefore = runBlocking { fixture.db.dao().stages() }
        val templateActionsBefore = runBlocking { fixture.db.dao().templateActions() }
        val otherDayBefore = runBlocking {
            fixture.db.dao().dayActions().filter { it.date == fixture.otherDate }
        }

        compose.onNodeWithTag("day-action-remove-${fixture.bench}").performScrollTo().performClick()
        waitForTag("day-action-remove-dialog")
        compose.onNodeWithTag("cancel-remove-day-action").performClick()
        settle()
        assertTrue(actionIncluded(fixture, fixture.bench))
        assertEquals(entriesBefore, runBlocking { fixture.db.dao().entries() })
        assertEquals(stagesBefore, runBlocking { fixture.db.dao().stages() })

        compose.onNodeWithTag("day-action-remove-${fixture.bench}").performScrollTo().performClick()
        waitForTag("confirm-remove-day-action")
        compose.onNodeWithTag("confirm-remove-day-action").performClick()
        waitFor { !actionIncluded(fixture, fixture.bench) }

        assertEquals(entriesBefore, runBlocking { fixture.db.dao().entries() })
        assertEquals(stagesBefore, runBlocking { fixture.db.dao().stages() })
        assertEquals(templateActionsBefore, runBlocking { fixture.db.dao().templateActions() })
        assertEquals(otherDayBefore, runBlocking {
            fixture.db.dao().dayActions().filter { it.date == fixture.otherDate }
        })
        compose.onNodeWithTag("day-action-close").performClick()
        waitFor { runCatching { compose.onNodeWithTag("weight-${fixture.bench}").fetchSemanticsNode() }.isFailure }
    }

    @Test
    fun longPressDragReordersActionsAndPersistsTheSameOrderAsButtons() {
        val fixture = seed("drag")
        runBlocking {
            fixture.db.dao().putDayActions(
                listOf(
                    DayActionEntity(fixture.date, fixture.snapshot, fixture.fly, 2, 0)
                )
            )
        }
        showWorkout(fixture)
        compose.onNodeWithTag("adjust-day-actions").performClick()
        waitForTag("day-action-editor")
        assertEquals(listOf(fixture.bench, fixture.row, fixture.fly), activeIds(fixture))

        compose.onNodeWithTag("day-action-drag-${fixture.fly}").performTouchInput {
            down(center)
            advanceEventTime(800)
            moveBy(Offset(0f, -400f))
            up()
        }

        waitFor { activeIds(fixture).first() == fixture.fly }
        assertEquals(listOf(0, 1, 2), runBlocking {
            fixture.db.dao().dayActions()
                .filter { it.date == fixture.date && it.included }
                .sortedBy { it.position }
                .map { it.position }
        })
    }

    @Test
    fun dayDetailShowsOnlyIncludedActionsAsPlanAndKeepsRemovedRecordsAsHistory() {
        val fixture = seed("detail")
        runBlocking {
            val service = DayActionService(fixture.db)
            assertEquals(DayActionChangeResult.Applied, service.remove(fixture.date, fixture.row))
            assertEquals(
                DayActionChangeResult.Applied,
                service.remove(fixture.date, fixture.bench, confirmed = true)
            )
        }

        showDayDetail(fixture)

        assertFalse(runCatching {
            compose.onNodeWithTag("day-plan-${fixture.row}").fetchSemanticsNode()
        }.isSuccess)
        assertFalse(runCatching {
            compose.onNodeWithTag("day-plan-${fixture.bench}").fetchSemanticsNode()
        }.isSuccess)
        waitForTag("day-removed-history-${fixture.bench}")
        assertFalse(runCatching {
            compose.onNodeWithTag("day-removed-history-${fixture.row}").fetchSemanticsNode()
        }.isSuccess)
    }

    private fun seed(label: String): Fixture {
        val suffix = "${label}-${System.nanoTime().absoluteValue}"
        val date = LocalDate.of(2200, 1, 1)
            .plusDays((System.nanoTime().absoluteValue % 1_000_000L))
            .toString()
        val otherDate = LocalDate.parse(date).plusDays(1).toString()
        val db = AppDatabase.get(InstrumentationRegistry.getInstrumentation().targetContext)
        val fixture = Fixture(
            db = db,
            date = date,
            otherDate = otherDate,
            snapshot = "snapshot-$suffix",
            otherSnapshot = "snapshot-other-$suffix",
            bench = "a:bench-$suffix",
            row = "a:row-$suffix",
            fly = "a:fly-$suffix",
            template = "template-$suffix"
        )
        runBlocking {
            db.dao().putActions(
                listOf(
                    ActionEntity(fixture.bench, "卧推 $suffix", categories = "chest"),
                    ActionEntity(fixture.row, "划船 $suffix", categories = "back"),
                    ActionEntity(fixture.fly, "飞鸟 $suffix", categories = "chest")
                )
            )
            db.dao().putTemplate(TemplateEntity(fixture.template, "验收模板 $suffix", "#112233"))
            db.dao().putTemplateActions(
                listOf(
                    TemplateActionEntity(fixture.template, fixture.bench, 0, 3),
                    TemplateActionEntity(fixture.template, fixture.row, 1, 4)
                )
            )
            db.dao().putDays(listOf(DayEntity(date), DayEntity(otherDate)))
            db.dao().putDayTemplates(
                listOf(
                    DayTemplateEntity(fixture.snapshot, date, "当天训练", "#112233"),
                    DayTemplateEntity(fixture.otherSnapshot, otherDate, "其他训练", "#112233")
                )
            )
            db.dao().putDayActions(
                listOf(
                    DayActionEntity(date, fixture.snapshot, fixture.bench, 0, 3),
                    DayActionEntity(date, fixture.snapshot, fixture.row, 1, 4),
                    DayActionEntity(otherDate, fixture.otherSnapshot, fixture.bench, 0, 3),
                    DayActionEntity(otherDate, fixture.otherSnapshot, fixture.row, 1, 4)
                )
            )
            db.dao().putEntry(
                EntryEntity(
                    id = "entry-${fixture.bench}",
                    date = date,
                    templateId = fixture.snapshot,
                    actionId = fixture.bench,
                    position = 0,
                    type = "NORMAL",
                    createdAt = 10,
                    updatedAt = 20
                )
            )
            db.dao().putStage(
                StageEntity("stage-${fixture.bench}", "entry-${fixture.bench}", 0, 8, 50.0)
            )
        }
        return fixture
    }

    private fun showWorkout(fixture: Fixture) {
        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    val sheetHost = rememberGlassSheetHostState()
                    CompositionLocalProvider(LocalGlassSheetHost provides sheetHost) {
                        Box(Modifier.fillMaxSize()) {
                            val nav = rememberNavController()
                            NavHost(nav, startDestination = "workout") {
                                composable("workout") { WorkoutScreen(vm, nav, fixture.date) }
                            }
                            GlassSheetHost(sheetHost)
                        }
                    }
                }
            }
        }
        waitForTag("adjust-day-actions")
    }

    private fun showDayDetail(fixture: Fixture) {
        lateinit var vm: FitNoteViewModel
        compose.activityRule.scenario.onActivity { activity ->
            vm = ViewModelProvider(activity)[FitNoteViewModel::class.java]
            activity.setContent {
                FitNoteTheme(darkTheme = false) {
                    DayDetailScreen(vm, rememberNavController(), fixture.date)
                }
            }
        }
        waitForTag("day-detail")
    }

    private fun activeIds(fixture: Fixture): List<String> = runBlocking {
        fixture.db.dao().dayActions()
            .filter { it.date == fixture.date && it.included }
            .sortedBy { it.position }
            .map { it.actionId }
    }

    private fun actionIncluded(fixture: Fixture, actionId: String): Boolean = runBlocking {
        fixture.db.dao().dayActions()
            .single { it.date == fixture.date && it.actionId == actionId }
            .included
    }

    private fun waitForTag(tag: String) {
        waitFor { runCatching { compose.onNodeWithTag(tag).fetchSemanticsNode() }.isSuccess }
    }

    private fun settle() {
        compose.mainClock.advanceTimeBy(300)
        Thread.sleep(100)
        compose.mainClock.advanceTimeBy(300)
    }

    private fun waitFor(timeoutMs: Long = 6_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待当天动作调整更新超时")
            Thread.sleep(70)
            compose.mainClock.advanceTimeBy(100)
        }
    }

    private data class Fixture(
        val db: AppDatabase,
        val date: String,
        val otherDate: String,
        val snapshot: String,
        val otherSnapshot: String,
        val bench: String,
        val row: String,
        val fly: String,
        val template: String
    )
}
