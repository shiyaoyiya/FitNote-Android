package com.fitnote.app

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.Lifecycle
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.SettingsStore
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TrainingPreferencesEntity
import com.fitnote.app.domain.SessionState
import com.fitnote.app.domain.SetType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class DeviceTrainingSessionParityTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val today = LocalDate.now().toString()
    private val actionId = "a:session-parity"
    private val snapshotId = "s:session-parity"

    @Before
    fun resetFacts() {
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        runBlocking {
            SettingsStore(context).update {
                it.copy(idleMinutes = 15, themeMode = "system", entryOrder = "weightFirst")
            }
            db.withTransaction {
                dao.clearStages(); dao.clearEntries(); dao.clearDayActions(); dao.clearDayTemplates(); dao.clearDays()
                dao.clearTemplateActions(); dao.clearTemplates(); dao.clearActions(); dao.clearPreferences()
                dao.putPreferences(TrainingPreferencesEntity(idleMinutes = 15, autoFill = true))
                dao.putAction(ActionEntity(actionId, "训练会话卧推", categories = "chest", bodyweightMode = "EXTERNAL"))
                dao.putDay(
                    DayEntity(
                        today,
                        color = "#378BFF",
                        startedAt = now - 10 * 60_000L,
                        lastActiveAt = now - 5 * 60_000L
                    )
                )
                dao.putDayTemplates(listOf(DayTemplateEntity(snapshotId, today, "会话样本", "#378BFF")))
                dao.putDayActions(listOf(DayActionEntity(today, snapshotId, actionId, 0, 5)))
                val entries = listOf(
                    EntryEntity("session-set-1", today, snapshotId, actionId, 0, "NORMAL"),
                    EntryEntity("session-set-2", today, snapshotId, actionId, 1, "NORMAL")
                )
                dao.putEntries(entries)
                dao.putStages(
                    entries.mapIndexed { index, entry ->
                        StageEntity("session-stage-$index", entry.id, 0, 8, 50.0 + index * 5)
                    }
                )
            }
        }
        settle()
        compose.onNodeWithText("训练").performClick()
        settle()
        compose.onNodeWithText("今天已有训练安排").performClick()
        waitFor { runCatching { compose.onNodeWithTag("finish-training").fetchSemanticsNode() }.isSuccess }
    }

    @Test
    fun manualFinishPersistsBackupAndAnySetActivityReopensTheSession() {
        compose.onNodeWithTag("finish-training").assertIsEnabled().performClick()
        settle()
        compose.onNodeWithTag("confirm-finish-training").performClick()
        waitFor { runBlocking { dao.days().single { it.date == today }.finishedAt != null } }
        compose.onNodeWithTag("finish-training").assertIsNotEnabled()
        val firstFinish = runBlocking { dao.days().single { it.date == today }.finishedAt!! }
        waitFor(timeoutMs = 8_000) {
            runBlocking { dao.backupRecords().any { it.success && it.sessionKey.endsWith(":manual") } }
        }

        val vm = ViewModelProvider(compose.activity)[FitNoteViewModel::class.java]
        compose.runOnUiThread {
            vm.saveEntry(today, actionId, SetType.NORMAL, listOf(8 to 40.0))
        }
        waitFor { runBlocking { dao.entries().count { it.date == today } == 3 && dao.days().single { it.date == today }.finishedAt == null } }
        var day = runBlocking { dao.days().single { it.date == today } }
        assertEquals(SessionState.ACTIVE, vm.resolve(today, day).state)
        val firstReopen = requireNotNull(day.reopenedAt)

        compose.runOnUiThread { vm.finishTraining(today) }
        waitFor { runBlocking { val end = dao.days().single { it.date == today }.finishedAt; end != null && end > firstFinish } }
        val edited = runBlocking { dao.entries().single { it.id == "session-set-1" } }
        compose.runOnUiThread {
            vm.saveEntry(today, actionId, SetType.NORMAL, listOf(9 to 55.0), editingId = edited.id)
        }
        waitFor {
            runBlocking {
                val current = dao.days().single { it.date == today }
                current.finishedAt == null && (current.reopenedAt ?: 0) > firstReopen
            }
        }
        day = runBlocking { dao.days().single { it.date == today } }
        assertEquals(SessionState.ACTIVE, vm.resolve(today, day).state)
        val secondReopen = requireNotNull(day.reopenedAt)

        compose.runOnUiThread { vm.finishTraining(today) }
        waitFor { runBlocking { dao.days().single { it.date == today }.finishedAt != null } }
        val latestFinish = requireNotNull(runBlocking { dao.days().single { it.date == today }.finishedAt })
        assertTrue(latestFinish > firstFinish)

        compose.runOnUiThread { vm.deleteEntry("session-set-2") }
        waitFor {
            runBlocking {
                val current = dao.days().single { it.date == today }
                current.finishedAt == null && (current.reopenedAt ?: 0) > secondReopen && dao.entries().size == 2
            }
        }
        day = runBlocking { dao.days().single { it.date == today } }
        assertEquals(SessionState.ACTIVE, vm.resolve(today, day).state)

        val lastActive = requireNotNull(day.lastActiveAt)
        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        Thread.sleep(300)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        val afterBackground = runBlocking { dao.days().single { it.date == today } }
        assertNull(afterBackground.finishedAt)
        assertEquals(lastActive, afterBackground.lastActiveAt)
        assertEquals(SessionState.ACTIVE, vm.resolve(today, afterBackground).state)

        compose.onNodeWithTag("workout-action-history-$actionId").performClick()
        settle()
        compose.onNodeWithText("返回").performClick()
        settle()
        val afterHistory = runBlocking { dao.days().single { it.date == today } }
        assertNull(afterHistory.finishedAt)
        assertEquals(lastActive, afterHistory.lastActiveAt)
        assertEquals(SessionState.ACTIVE, vm.resolve(today, afterHistory).state)
    }

    @Test
    fun configuredThresholdPersistsThroughRestartStoreBackupAndReconciliation() {
        compose.onNodeWithText("返回").performClick()
        settle()
        compose.onNodeWithText("我的").performClick()
        settle()
        compose.mainClock.autoAdvance = true
        compose.onNodeWithText("静默结束阈值").performScrollTo()
        compose.onNodeWithTag("idle-minutes-15").assertIsSelected()
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithTag("idle-minutes-30").performSemanticsAction(SemanticsActions.OnClick)
        waitFor { runBlocking { dao.preferences()?.idleMinutes == 30 } }
        assertEquals(
            30,
            runBlocking {
                SettingsStore(InstrumentationRegistry.getInstrumentation().targetContext)
                    .settings.first().idleMinutes
            }
        )

        val now = System.currentTimeMillis()
        runBlocking {
            dao.putDay(
                DayEntity(
                    today,
                    color = "#378BFF",
                    startedAt = now - 40 * 60_000L,
                    lastActiveAt = now - 31 * 60_000L
                )
            )
            ViewModelProvider(compose.activity)[FitNoteViewModel::class.java].reconcileSessions(now)
        }
        var day = runBlocking { dao.days().single { it.date == today } }
        assertEquals(now - 31 * 60_000L, day.finishedAt)

        runBlocking {
            dao.putDay(day.copy(finishedAt = null, lastActiveAt = now - 29 * 60_000L))
            ViewModelProvider(compose.activity)[FitNoteViewModel::class.java].reconcileSessions(now)
        }
        day = runBlocking { dao.days().single { it.date == today } }
        assertNull(day.finishedAt)
        assertEquals(
            SessionState.ACTIVE,
            ViewModelProvider(compose.activity)[FitNoteViewModel::class.java].resolve(today, day).state
        )

        val exported = runBlocking { BackupGateway(db).export() }
        val parsed = BackupGateway(db).preview(exported)
        assertEquals(30, parsed.preferences?.idleMinutes)
        runBlocking { BackupGateway(db).restore(parsed, overwrite = true) }
        assertEquals(30, runBlocking { dao.preferences()?.idleMinutes })
        assertNotNull(runBlocking { dao.days().firstOrNull { it.date == today } })
    }

    private fun settle(millis: Long = 500) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(150)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 6_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待训练会话状态更新超时")
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(100)
        }
        settle()
    }
}
