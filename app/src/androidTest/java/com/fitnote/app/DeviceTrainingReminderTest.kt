package com.fitnote.app

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.lifecycle.Lifecycle
import androidx.room.withTransaction
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.reminders.ReminderSettings
import com.fitnote.app.reminders.SharedPreferencesReminderSettingsRepository
import com.fitnote.app.reminders.TrainingReminderContract
import com.fitnote.app.reminders.ReminderTriggerResult
import com.fitnote.app.reminders.createTrainingReminderEngine
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingReminderTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    private lateinit var db: AppDatabase
    private val dao get() = db.dao()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.now()
    private val template = TemplateEntity("reminder-push", "推日", "#3366AA", position = 0)
    private val repository get() = SharedPreferencesReminderSettingsRepository(context)

    @Before
    fun setUp() {
        setNotificationPermission(true)
        db = AppDatabase.get(context)
        runBlocking {
            db.withTransaction {
                dao.clearPlanSlots()
                dao.clearPlans()
                dao.clearTemplateActions()
                dao.clearTemplates()
                dao.clearDayActions()
                dao.clearDayTemplates()
                dao.clearDays()
                dao.clearEntries()
                dao.clearStages()
                dao.putTemplates(listOf(template))
                dao.putPlan(PlanEntity(enabled = true, mode = "weekly"))
                val todayIndex = today.dayOfWeek.value - 1
                dao.putPlanSlots(
                    (0..6).map { index ->
                        if (index == todayIndex) {
                            PlanSlotEntity(
                                mode = "weekly",
                                dayIndex = index,
                                templateId = template.id,
                                templateName = template.name
                            )
                        } else {
                            PlanSlotEntity(mode = "weekly", dayIndex = index, enabled = false)
                        }
                    }
                )
            }
        }
        repository.save(ReminderSettings(enabled = false, hour = 20, minute = 0))
        createTrainingReminderEngine(context).sync()
        settle()
        waitFor { runBlocking { dao.templates().any { it.id == template.id } } }
    }

    @After
    fun tearDown() {
        setNotificationPermission(true)
        repository.save(ReminderSettings(enabled = false, hour = 20, minute = 0))
        createTrainingReminderEngine(context).sync()
    }

    @Test
    fun panelPersistsToggleAndTimeAcrossRestartAndShowsTodayPlan() = with(compose) {
        openReminders()
        onNodeWithTag("reminder-toggle").performScrollTo().performClick()
        waitFor { repository.read().enabled }
        onNodeWithTag("reminder-hour").performScrollTo().performTextReplacement("07")
        onNodeWithTag("reminder-minute").performScrollTo().performTextReplacement("30")
        onNodeWithTag("reminder-save-time").performScrollTo().performClick()
        waitFor { repository.read().let { it.hour == 7 && it.minute == 30 } }
        settle()
        onNodeWithTag("reminder-time-label").performScrollTo().assertTextEquals("计划时间：07:30")
        onNodeWithTag("reminder-today-status").performScrollTo()
            .assertTextEquals("今日计划：推日（会提醒）")
        onNodeWithTag("reminder-permission-status").performScrollTo()
            .assertTextEquals("通知权限：已允许")

        onNodeWithTag("reminder-hour").performScrollTo().performTextReplacement("24")
        onNodeWithTag("reminder-save-time").performScrollTo().performClick()
        settle()
        onNodeWithTag("reminder-time-error").assertExists()
        assertEquals(7, repository.read().hour)

        activityRule.scenario.recreate()
        settle()
        openReminders()
        onNodeWithTag("reminder-time-label").performScrollTo().assertTextEquals("计划时间：07:30")
        onNodeWithTag("reminder-toggle").performScrollTo().assertIsOn()
        onNodeWithTag("reminder-toggle").performClick()
        waitFor { !repository.read().enabled }
        assertFalse(repository.read().enabled)
    }

    @Test
    fun revokedPermissionShowsDegradeWithoutBlockingSettingsOrTraining() = with(compose) {
        openReminders()
        onNodeWithTag("reminder-toggle").performScrollTo().performClick()
        waitFor { repository.read().enabled }
        settle()

        setNotificationPermission(false)
        activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        settle()
        onNodeWithTag("reminder-permission-status").performScrollTo()
            .assertTextEquals("通知权限：未授予")
        onNodeWithTag("reminder-permission-downgrade").performScrollTo().assertExists()
        onNodeWithTag("reminder-toggle").performScrollTo().assertIsOn()

        onNodeWithTag("reminder-minute").performScrollTo().performTextReplacement("45")
        onNodeWithTag("reminder-save-time").performScrollTo().performClick()
        waitFor { repository.read().minute == 45 }
        assertTrue(repository.read().enabled)

        onNode(hasText("训练") and hasClickAction()).performClick()
        settle()
        onNodeWithText("推日").performClick()
        waitFor {
            runBlocking {
                dao.dayTemplates().any { it.date == today.toString() && it.name == template.name }
            }
        }
        onNodeWithText("选择今天要用的模板").assertDoesNotExist()
        onNodeWithText(template.name).assertExists()
    }

    @Test
    fun notificationNavigationIntentOpensTodaysWorkout() = with(compose) {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = TrainingReminderContract.ACTION_OPEN_TRAINING
            putExtra(TrainingReminderContract.WORKOUT_DATE_EXTRA, today.toString())
        }
        activityRule.scenario.onActivity { it.onNewIntent(intent) }
        settle(700)
        onNodeWithText("安排训练").assertExists()
        onNodeWithText("选择今天要用的模板").assertExists()
    }

    @Test
    fun realEnginePostsNotificationOnlyWhileTemplateIsActive() = with(compose) {
        repository.save(ReminderSettings(enabled = true, hour = 20, minute = 0))
        val engine = createTrainingReminderEngine(context)
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.cancel(TrainingReminderContract.NOTIFICATION_ID)

        val notified = runBlocking { engine.onTrigger(ZonedDateTime.now()) }
        assertTrue(notified is ReminderTriggerResult.Notified)
        waitFor {
            manager.activeNotifications.any { it.id == TrainingReminderContract.NOTIFICATION_ID }
        }
        val active = manager.activeNotifications.firstOrNull {
            it.id == TrainingReminderContract.NOTIFICATION_ID
        }
        assertNotNull(active)
        assertEquals("今日训练：推日", active!!.notification.extras.getString(Notification.EXTRA_TITLE))
        assertNotNull(active.notification.contentIntent)
        manager.cancel(TrainingReminderContract.NOTIFICATION_ID)

        runBlocking { dao.putTemplate(template.copy(deletedAt = 123L)) }
        val skipped = runBlocking { engine.onTrigger(ZonedDateTime.now()) }
        assertTrue(skipped is ReminderTriggerResult.NotTrainingDay)
        assertTrue(
            manager.activeNotifications.none {
                it.id == TrainingReminderContract.NOTIFICATION_ID
            }
        )
    }

    private fun openReminders() {
        compose.onNode(hasText("提醒") and hasClickAction()).performClick()
        settle()
        compose.onNodeWithTag("reminder-toggle").performScrollTo()
    }

    private fun setNotificationPermission(granted: Boolean) {
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val current = context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
        if (granted) {
            if (current != android.content.pm.PackageManager.PERMISSION_GRANTED) {
                automation.grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
            }
        } else {
            if (current == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                automation.revokeRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    private fun settle(millis: Long = 400) {
        compose.mainClock.advanceTimeBy(millis)
        Thread.sleep(120)
        compose.mainClock.advanceTimeBy(millis)
    }

    private fun waitFor(timeoutMs: Long = 6_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("等待训练提醒状态更新超时")
            Thread.sleep(70)
            compose.mainClock.advanceTimeBy(100)
        }
    }
}
