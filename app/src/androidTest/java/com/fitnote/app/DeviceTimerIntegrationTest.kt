package com.fitnote.app

import android.app.NotificationManager
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.RestTimerEntity
import com.fitnote.app.platform.RestTimerReceiver
import com.fitnote.app.platform.RestTimerService
import com.fitnote.app.platform.TimerScheduler
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import kotlin.math.abs

@RunWith(AndroidJUnit4::class)
class DeviceTimerIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext
    private val manager get() = context.getSystemService(NotificationManager::class.java)

    @Test
    fun foregroundTimerAlarmNotificationAndActionsWorkOnRealDevice() {
        instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS").close()
        instrumentation.uiAutomation.executeShellCommand("cmd appops set ${context.packageName} SCHEDULE_EXACT_ALARM allow").close()
        TimerScheduler.stop(context)
        Thread.sleep(300)
        val dao = AppDatabase.get(context).dao()
        val duration = 4
        val expectedRingAt = System.currentTimeMillis() + duration * 1000L
        runBlocking {
            dao.putTimer(RestTimerEntity(endAt = expectedRingAt, durationSeconds = duration, label = "组间休息", running = true))
        }
        TimerScheduler.start(context, expectedRingAt, duration)

        waitUntil("前台计时通知未出现", 3_000) {
            manager.activeNotifications.any { it.id == TimerScheduler.RUNNING_NOTIFICATION_ID && it.notification.channelId == TimerScheduler.CHANNEL_RUNNING }
        }
        val running = manager.activeNotifications.first { it.id == TimerScheduler.RUNNING_NOTIFICATION_ID }.notification
        assertTrue(running.extras.getCharSequence("android.title").toString().contains("组间休息"))
        assertTrue(running.actions.any { it.title.toString() == "停止" })

        waitUntil("闹钟未把通知切换为休息结束", 7_000) {
            manager.activeNotifications.any { it.id == TimerScheduler.DONE_NOTIFICATION_ID && it.notification.channelId == TimerScheduler.CHANNEL_DONE }
        }
        val observedRingAt = System.currentTimeMillis()
        val done = manager.activeNotifications.first { it.id == TimerScheduler.DONE_NOTIFICATION_ID }.notification
        assertTrue(abs(observedRingAt - expectedRingAt) <= 2_500)
        val t = done.extras.getCharSequence("android.title").toString()
        assertTrue(t.contains("休息结束"))
        assertTrue(done.actions.map { it.title.toString() }.containsAll(listOf("停止", "再来一组")))
        waitUntil("到点后持久计时状态未停止", 2_000) { runBlocking { dao.timer()?.running == false } }

        context.sendBroadcast(
            Intent(context, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_AGAIN)
                .putExtra(TimerScheduler.EXTRA_DURATION, duration)
        )
        waitUntil("通知“再来一组”未重新启动计时", 3_000) {
            manager.activeNotifications.any { it.id == TimerScheduler.RUNNING_NOTIFICATION_ID && it.notification.channelId == TimerScheduler.CHANNEL_RUNNING }
        }
        val again = runBlocking { dao.timer() }
        assertNotNull(again)
        assertTrue(again!!.running)
        assertTrue(again.endAt!! > System.currentTimeMillis())

        context.sendBroadcast(Intent(context, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_STOP))
        waitUntil("通知“停止”未清除提醒", 3_000) {
            manager.activeNotifications.none { it.id == TimerScheduler.RUNNING_NOTIFICATION_ID || it.id == TimerScheduler.DONE_NOTIFICATION_ID } && runBlocking { dao.timer()?.running == false }
        }
        assertFalse(runBlocking { dao.timer()?.running ?: false })
        context.stopService(Intent(context, RestTimerService::class.java))
    }

    @Test
    fun armLongTimerForExternalProcessDeathCheck() {
        instrumentation.uiAutomation.executeShellCommand("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS").close()
        instrumentation.uiAutomation.executeShellCommand("cmd appops set ${context.packageName} SCHEDULE_EXACT_ALARM allow").close()
        TimerScheduler.stop(context)
        Thread.sleep(300)
        val duration = 12
        val endAt = System.currentTimeMillis() + duration * 1000L
        runBlocking {
            AppDatabase.get(context).dao().putTimer(RestTimerEntity(endAt = endAt, durationSeconds = duration, label = "进程回收计时", running = true))
        }
        TimerScheduler.start(context, endAt, duration)
        waitUntil("长计时前台通知未出现", 3_000) {
            manager.activeNotifications.any { it.id == TimerScheduler.RUNNING_NOTIFICATION_ID && it.notification.channelId == TimerScheduler.CHANNEL_RUNNING }
        }
    }

    private fun waitUntil(message: String, timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() >= deadline) error("$message（等待 ${timeoutMs}ms）")
            Thread.sleep(50)
        }
    }
}
