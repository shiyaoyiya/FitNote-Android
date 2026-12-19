package com.fitnote.app.platform

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.fitnote.app.MainActivity
import com.fitnote.app.R
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.RestTimerEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

object TimerScheduler {
    const val ACTION_START = "com.fitnote.action.TIMER_START"
    const val ACTION_STOP = "com.fitnote.action.TIMER_STOP"
    const val ACTION_AGAIN = "com.fitnote.action.TIMER_AGAIN"
    const val ACTION_RING = "com.fitnote.action.TIMER_RING"
    const val EXTRA_END = "end"
    const val EXTRA_DURATION = "duration"
    const val CHANNEL_RUNNING = "rest_timer_running"
    const val CHANNEL_DONE = "rest_timer_done"
    const val RUNNING_NOTIFICATION_ID = 4102
    const val DONE_NOTIFICATION_ID = 4103

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_RUNNING, "休息计时", NotificationManager.IMPORTANCE_LOW).apply {
            description = "显示正在进行的组间休息"
            setShowBadge(false)
        })
        manager.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "休息结束提醒", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "休息结束时发出提醒"
            enableVibration(true)
        })
    }

    fun start(context: Context, endAt: Long, durationSeconds: Int) {
        createChannels(context)
        context.getSystemService(NotificationManager::class.java).cancel(DONE_NOTIFICATION_ID)
        val intent = Intent(context, RestTimerService::class.java).setAction(ACTION_START)
            .putExtra(EXTRA_END, endAt).putExtra(EXTRA_DURATION, durationSeconds)
        context.startForegroundService(intent)
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, RestTimerService::class.java))
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.cancel(alarmIntent(context, endAt = 0, duration = 0))
        context.getSystemService(NotificationManager::class.java).cancel(RUNNING_NOTIFICATION_ID)
        context.getSystemService(NotificationManager::class.java).cancel(DONE_NOTIFICATION_ID)
    }

    fun alarmIntent(context: Context, endAt: Long, duration: Int): PendingIntent = PendingIntent.getBroadcast(
        context, 4102, Intent(context, RestTimerReceiver::class.java).setAction(ACTION_RING)
            .putExtra(EXTRA_END, endAt).putExtra(EXTRA_DURATION, duration),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class RestTimerService : Service() {
    private var endAt = 0L
    private var duration = 90
    private val handler = Handler(Looper.getMainLooper())
    private val ringRunnable = Runnable {
        if (endAt > 0 && endAt <= System.currentTimeMillis() + 30) {
            sendBroadcast(
                Intent(this, RestTimerReceiver::class.java)
                    .setAction(TimerScheduler.ACTION_RING)
                    .putExtra(TimerScheduler.EXTRA_END, endAt)
                    .putExtra(TimerScheduler.EXTRA_DURATION, duration)
            )
        }
    }
    override fun onBind(intent: Intent?): IBinder? = null
    override fun onDestroy() {
        handler.removeCallbacks(ringRunnable)
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TimerScheduler.ACTION_STOP -> { stopSelf(); return START_NOT_STICKY }
            TimerScheduler.ACTION_AGAIN -> {
                duration = intent.getIntExtra(TimerScheduler.EXTRA_DURATION, 90).coerceIn(15, 600)
                endAt = System.currentTimeMillis() + duration * 1000L
            }
            else -> {
                endAt = intent?.getLongExtra(TimerScheduler.EXTRA_END, 0) ?: 0
                duration = intent?.getIntExtra(TimerScheduler.EXTRA_DURATION, 90) ?: 90
            }
        }
        if (endAt <= System.currentTimeMillis()) { stopSelf(); return START_NOT_STICKY }
        TimerScheduler.createChannels(this)
        val notification = runningNotification()
        try { startForeground(TimerScheduler.RUNNING_NOTIFICATION_ID, notification) } catch (_: Exception) { }
        val alarm = TimerScheduler.alarmIntent(this, endAt, duration)
        val am = getSystemService(AlarmManager::class.java)
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm) }
        catch (_: SecurityException) { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm) }
        handler.removeCallbacks(ringRunnable)
        handler.postDelayed(ringRunnable, (endAt - System.currentTimeMillis()).coerceAtLeast(0L))
        return START_NOT_STICKY
    }

    private fun runningNotification(): Notification {
        val open = PendingIntent.getActivity(this, 1, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val stop = PendingIntent.getBroadcast(this, 2, Intent(this, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, TimerScheduler.CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_timer).setContentTitle("组间休息").setContentText("计时进行中")
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setWhen(endAt).setUsesChronometer(true).setChronometerCountDown(true)
            .addAction(0, "停止", stop).setCategory(NotificationCompat.CATEGORY_STOPWATCH).build()
    }
}

fun playRestFinishedAlert(context: Context) {
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        try {
            RingtoneManager.getRingtone(context.applicationContext, sound)?.play()
        } catch (_: Exception) { }
        try {
            val vibrator = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
                context.getSystemService(VibratorManager::class.java).defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Vibrator::class.java)
            }
            vibrator?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 350, 120, 350), -1))
        } catch (_: Exception) { }
    }

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        when (intent.action) {
            TimerScheduler.ACTION_STOP -> {
                updateTimer(context, running = false, endAt = null)
                TimerScheduler.stop(context)
                return
            }
            TimerScheduler.ACTION_AGAIN -> {
                val seconds = intent.getIntExtra(TimerScheduler.EXTRA_DURATION, 90).coerceIn(15, 600)
                val end = System.currentTimeMillis() + seconds * 1000L
                updateTimer(context, running = true, endAt = end, duration = seconds)
                manager.cancel(TimerScheduler.DONE_NOTIFICATION_ID)
                TimerScheduler.start(context, end, seconds)
                return
            }
        }
        try {
            context.getSystemService(AlarmManager::class.java)
                .cancel(TimerScheduler.alarmIntent(context, endAt = 0, duration = 0))
        } catch (_: Exception) { }
        manager.cancel(TimerScheduler.RUNNING_NOTIFICATION_ID)
        updateTimer(context, running = false, endAt = null)
        val duration = intent.getIntExtra(TimerScheduler.EXTRA_DURATION, 90)
        val stop = PendingIntent.getBroadcast(context, 3, Intent(context, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val again = PendingIntent.getBroadcast(context, 4, Intent(context, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_AGAIN).putExtra(TimerScheduler.EXTRA_DURATION, duration), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val sound = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        val notification = NotificationCompat.Builder(context, TimerScheduler.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_timer).setContentTitle("休息结束").setContentText("可以开始下一组了")
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).setSound(sound).setVibrate(longArrayOf(0, 350, 120, 350))
            .addAction(0, "停止", stop).addAction(0, "再来一组", again).build()
        try { manager.notify(TimerScheduler.DONE_NOTIFICATION_ID, notification) } catch (_: SecurityException) { }
        playRestFinishedAlert(context)
        context.stopService(Intent(context, RestTimerService::class.java))
    }
    private fun updateTimer(context: Context, running: Boolean, endAt: Long?, duration: Int? = null) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).dao()
                val current = dao.timer() ?: RestTimerEntity()
                dao.putTimer(current.copy(running = running, endAt = endAt, durationSeconds = duration ?: current.durationSeconds))
            } finally { pending.finish() }
        }
    }
}
