package com.fitnote.app.platform

import android.app.*
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import com.fitnote.app.MainActivity
import com.fitnote.app.R
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.RestTimerEntity
import com.fitnote.app.domain.TimerSound
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import kotlin.math.abs

object TimerScheduler {
    const val ACTION_START = "com.fitnote.action.TIMER_START"
    const val ACTION_STOP = "com.fitnote.action.TIMER_STOP"
    const val ACTION_AGAIN = "com.fitnote.action.TIMER_AGAIN"
    const val ACTION_RING = "com.fitnote.action.TIMER_RING"
    const val EXTRA_END = "end"
    const val EXTRA_DURATION = "duration"
    const val EXTRA_LABEL = "label"
    // Android 16/17 上 IMPORTANCE_LOW 的静默通知只会进通知栏的“静默”分区，状态栏不再显示图标；
    // 渠道等级创建后不能改，所以升到新的 v2 渠道：IMPORTANCE_DEFAULT + 渠道静音，状态栏图标可见且不响铃。
    const val CHANNEL_RUNNING = "rest_timer_running_v2"
    const val CHANNEL_DONE = "rest_timer_done_v2"
    private const val LEGACY_CHANNEL_RUNNING = "rest_timer_running"
    private const val LEGACY_CHANNEL_DONE = "rest_timer_done"
    const val RUNNING_NOTIFICATION_ID = 4102
    const val DONE_NOTIFICATION_ID = 4103
    const val DEFAULT_LABEL = "组间休息"

    fun createChannels(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_RUNNING) }
        manager.createNotificationChannel(NotificationChannel(CHANNEL_RUNNING, "休息计时", NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = "在状态栏显示正在进行的组间休息（倒计时静音）"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        })
        // 旧渠道自带系统通知铃声（走通知音量，戴耳机听歌时很小）；渠道声音创建后不能修改，
        // 改用新渠道并关闭渠道声音/震动，统一由应用内媒体提示音 + 显式震动负责。
        runCatching { manager.deleteNotificationChannel(LEGACY_CHANNEL_DONE) }
        manager.createNotificationChannel(NotificationChannel(CHANNEL_DONE, "休息结束提醒", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "休息结束时发出提醒（提示音由应用内按媒体音量播放）"
            setSound(null, null)
            enableVibration(false)
            setShowBadge(true)
        })
    }

    /**
     * 状态栏倒计时通知是否可见：应用通知总开关（Android 13+ 的 POST_NOTIFICATIONS）关闭
     * 或“休息计时”渠道被用户关掉时，前台服务仍在跑，但系统不会把通知放进状态栏。
     */
    fun notificationsVisible(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.areNotificationsEnabled()) return false
        val channel = manager.getNotificationChannel(CHANNEL_RUNNING) ?: return true
        return channel.importance != NotificationManager.IMPORTANCE_NONE
    }

    /** 点击状态栏计时通知：进入这次休息所属训练日的训练页并自动展开倒计时弹窗（与悬浮窗点按同一套逻辑）。 */
    fun openTrainingPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val date = RestTimerMeta.workoutDate(context) ?: LocalDate.now().toString()
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(RestOverlayContract.EXTRA_OPEN_REST_COUNTDOWN, true)
            putExtra(RestOverlayContract.EXTRA_REST_WORKOUT_DATE, date)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun start(
        context: Context,
        endAt: Long,
        durationSeconds: Int,
        label: String = DEFAULT_LABEL,
        workoutDate: String? = null
    ) {
        createChannels(context)
        // 只有显式传入日期（新一次开始休息）才刷新；±10s 调整 / 再来一组 / 通知栏操作都沿用原来的训练日期。
        if (workoutDate != null) RestTimerMeta.saveWorkoutDate(context, workoutDate)
        context.getSystemService(NotificationManager::class.java).cancel(DONE_NOTIFICATION_ID)
        RingGuard.resetForNewTimer(endAt)
        val intent = Intent(context, RestTimerService::class.java).setAction(ACTION_START)
            .putExtra(EXTRA_END, endAt)
            .putExtra(EXTRA_DURATION, durationSeconds)
            .putExtra(EXTRA_LABEL, label)
        context.startForegroundService(intent)
    }

    fun stop(context: Context) {
        context.stopService(Intent(context, RestTimerService::class.java))
        val manager = context.getSystemService(AlarmManager::class.java)
        manager.cancel(alarmIntent(context, endAt = 0, duration = 0))
        context.getSystemService(NotificationManager::class.java).cancel(RUNNING_NOTIFICATION_ID)
        context.getSystemService(NotificationManager::class.java).cancel(DONE_NOTIFICATION_ID)
        FloatingTimerOverlay.hide()
    }

    fun alarmIntent(context: Context, endAt: Long, duration: Int, label: String = ""): PendingIntent = PendingIntent.getBroadcast(
        context, 4102, Intent(context, RestTimerReceiver::class.java).setAction(ACTION_RING)
            .putExtra(EXTRA_END, endAt).putExtra(EXTRA_DURATION, duration).putExtra(EXTRA_LABEL, label),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

/**
 * De-duplicates the two ring sources (AlarmManager exact alarm and the foreground-service
 * Handler fallback) so the finished alert — sound, vibration, notification — fires exactly once
 * per timer end.
 */
internal object RingGuard {
    @Volatile
    private var claimedEndAt: Long = -1L

    fun resetForNewTimer(endAt: Long) {
        synchronized(this) {
            if (endAt != claimedEndAt) claimedEndAt = -1L
        }
    }

    /** Returns true only for the first ring claim for this endAt. */
    fun tryClaim(endAt: Long): Boolean = synchronized(this) {
        if (endAt <= 0L) return false
        if (claimedEndAt > 0L && abs(claimedEndAt - endAt) <= 1_500L) return false
        claimedEndAt = endAt
        true
    }
}

class RestTimerService : Service() {
    private var endAt = 0L
    private var duration = 90
    private var label = TimerScheduler.DEFAULT_LABEL
    private lateinit var prefs: RestOverlayPrefs
    private var wakeLock: PowerManager.WakeLock? = null
    private var scope: CoroutineScope? = null
    private var foregroundJob: Job? = null

    private val handler = Handler(Looper.getMainLooper())
    // 到点后不立刻停服务：多留几秒让提示音/震动播完，避免进程提前降级为后台导致震动被系统忽略。
    private val autoStopRunnable = Runnable { stopSelf() }
    private val ringRunnable = Runnable {
        if (endAt > 0 && endAt <= System.currentTimeMillis() + 60) {
            sendBroadcast(
                Intent(this, RestTimerReceiver::class.java)
                    .setAction(TimerScheduler.ACTION_RING)
                    .putExtra(TimerScheduler.EXTRA_END, endAt)
                    .putExtra(TimerScheduler.EXTRA_DURATION, duration)
                    .putExtra(TimerScheduler.EXTRA_LABEL, label)
            )
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = RestOverlayPrefs(this)
        val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        scope = serviceScope
        foregroundJob = serviceScope.launch {
            AppForegroundTracker.isForeground.collect { syncOverlay() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(ringRunnable)
        handler.removeCallbacks(autoStopRunnable)
        foregroundJob?.cancel()
        scope?.cancel()
        scope = null
        releaseWakeLock()
        // 到点结束后由接收器先把悬浮窗切到“休息结束”并保留 8 秒；这里只收起仍在计时的悬浮窗。
        FloatingTimerOverlay.hideRunning()
        super.onDestroy()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TimerScheduler.ACTION_STOP -> {
                FloatingTimerOverlay.hide()
                stopSelf()
                return START_NOT_STICKY
            }
            TimerScheduler.ACTION_AGAIN -> {
                duration = intent.getIntExtra(TimerScheduler.EXTRA_DURATION, 90).coerceIn(15, 600)
                label = intent.getStringExtra(TimerScheduler.EXTRA_LABEL)?.takeIf { it.isNotBlank() }
                    ?: TimerScheduler.DEFAULT_LABEL
                endAt = System.currentTimeMillis() + duration * 1000L
                RingGuard.resetForNewTimer(endAt)
            }
            else -> {
                endAt = intent?.getLongExtra(TimerScheduler.EXTRA_END, 0) ?: 0
                duration = intent?.getIntExtra(TimerScheduler.EXTRA_DURATION, 90) ?: 90
                label = intent?.getStringExtra(TimerScheduler.EXTRA_LABEL)?.takeIf { it.isNotBlank() }
                    ?: TimerScheduler.DEFAULT_LABEL
            }
        }
        val now = System.currentTimeMillis()
        if (endAt <= now) {
            stopSelf()
            return START_NOT_STICKY
        }
        TimerScheduler.createChannels(this)
        val notification = runningNotification()
        try {
            startForeground(TimerScheduler.RUNNING_NOTIFICATION_ID, notification)
        } catch (_: Exception) {
        }

        // 1) 计时期间持有 PARTIAL_WAKE_LOCK：息屏后 CPU 不休眠，服务内 Handler 兜底能准点触发，
        //    不精确闹钟降级时也不会被息屏拖延。
        acquireWakeLock(endAt - now + 5_000L)

        // 2) 精确闹钟为主：Android 14+ 上 SCHEDULE_EXACT_ALARM 默认不授予，优先使用安装即授予的
        //    USE_EXACT_ALARM；仍不可用时再退化为非精确闹钟（此时由 wake lock + Handler 兜底）。
        val alarm = TimerScheduler.alarmIntent(this, endAt, duration, label)
        val am = getSystemService(AlarmManager::class.java)
        try {
            if (am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, endAt, alarm)
        }

        // 3) 服务内 Handler 作为第二路触发源（与闹钟在 RingGuard 内去重）。
        handler.removeCallbacks(ringRunnable)
        handler.postDelayed(ringRunnable, (endAt - now).coerceAtLeast(0L))
        // 4) 到点后再保留 ALERT_HOLD_MS 的前台服务时间，等提示音/震动播完再退出。
        handler.removeCallbacks(autoStopRunnable)
        handler.postDelayed(autoStopRunnable, (endAt - now).coerceAtLeast(0L) + ALERT_HOLD_MS)
        syncOverlay()
        return START_NOT_STICKY
    }

    private fun acquireWakeLock(timeoutMillis: Long) {
        releaseWakeLock()
        val pm = getSystemService(PowerManager::class.java)
        val lock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FitNote:RestTimer")
        lock.setReferenceCounted(false)
        runCatching { lock.acquire(timeoutMillis.coerceAtLeast(1_000L)) }
        wakeLock = lock
    }

    private fun releaseWakeLock() {
        wakeLock?.let { lock ->
            runCatching { if (lock.isHeld) lock.release() }
        }
        wakeLock = null
    }

    private fun syncOverlay() {
        val running = endAt > System.currentTimeMillis()
        val foreground = AppForegroundTracker.isForegroundNow()
        val allowed = prefs.enabled && Settings.canDrawOverlays(this)
        when {
            foreground -> FloatingTimerOverlay.hide()
            running && allowed -> FloatingTimerOverlay.showRunning(this, endAt, duration, label, prefs.style)
            running -> FloatingTimerOverlay.hideRunning()
            else -> Unit // 已经到点：保留“休息结束”悬浮窗直到其 8 秒自动收起。
        }
    }

    private fun runningNotification(): Notification {
        val open = TimerScheduler.openTrainingPendingIntent(this, 1)
        val stop = PendingIntent.getBroadcast(this, 2, Intent(this, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val detail = if (label.isNotBlank() && label != TimerScheduler.DEFAULT_LABEL) "下一组：$label" else "计时进行中"
        return NotificationCompat.Builder(this, TimerScheduler.CHANNEL_RUNNING)
            .setSmallIcon(R.drawable.ic_timer).setContentTitle("组间休息").setContentText(detail)
            .setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true)
            .setWhen(endAt).setUsesChronometer(true).setChronometerCountDown(true)
            .addAction(0, "停止", stop).setCategory(NotificationCompat.CATEGORY_STOPWATCH).build()
    }

    companion object {
        /** 到点后前台服务继续保留的时长：覆盖提示音（最长 1.7s）与震动的播放窗口。 */
        private const val ALERT_HOLD_MS = 4_000L
    }
}

/** 播放休息结束提醒：按媒体音量叠加提示音（不暂停音乐）+ 震动；选择“仅震动”时只震动。 */
fun playRestFinishedAlert(context: Context, sound: TimerSound = TimerSound.CHIME) {
    runCatching { RestAlertSoundPlayer.play(context.applicationContext, sound) }
    try {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            context.getSystemService(VibratorManager::class.java).defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Vibrator::class.java)
        }
        // 锁屏/后台时进程不在前台，系统会丢弃 usage 为 UNKNOWN 的震动
        // （logcat: VibratorManagerService: Ignoring incoming vibration as process ... is background）。
        // 系统只对 alarm / ringtone / notification 放行后台震动，这里按闹钟用途声明，息屏也震得出来。
        val attrs = VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM)
        val effect = VibrationEffect.createWaveform(longArrayOf(0, 350, 120, 350), -1)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            vibrator?.vibrate(effect, attrs)
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(effect, android.media.AudioAttributes.Builder().setUsage(android.media.AudioAttributes.USAGE_ALARM).build())
        }
    } catch (_: Exception) {
    }
}

class RestTimerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val manager = context.getSystemService(NotificationManager::class.java)
        when (intent.action) {
            TimerScheduler.ACTION_STOP -> {
                RestAlertSoundPlayer.stop()
                updateTimer(context, running = false, endAt = null)
                TimerScheduler.stop(context)
                return
            }
            TimerScheduler.ACTION_AGAIN -> {
                RestAlertSoundPlayer.stop()
                val seconds = intent.getIntExtra(TimerScheduler.EXTRA_DURATION, 90).coerceIn(15, 600)
                val label = intent.getStringExtra(TimerScheduler.EXTRA_LABEL)?.takeIf { it.isNotBlank() }
                    ?: TimerScheduler.DEFAULT_LABEL
                val end = System.currentTimeMillis() + seconds * 1000L
                updateTimer(context, running = true, endAt = end, duration = seconds)
                manager.cancel(TimerScheduler.DONE_NOTIFICATION_ID)
                TimerScheduler.start(context, end, seconds, label)
                return
            }
            TimerScheduler.ACTION_RING -> ringOnce(context, intent)
        }
    }

    private fun ringOnce(context: Context, intent: Intent) {
        val endAt = intent.getLongExtra(TimerScheduler.EXTRA_END, 0L)
        // 闹钟与 Handler 兜底可能几乎同时到达：只允许第一个触发响铃/震动/通知。
        if (!RingGuard.tryClaim(endAt)) return
        val manager = context.getSystemService(NotificationManager::class.java)
        try {
            context.getSystemService(AlarmManager::class.java)
                .cancel(TimerScheduler.alarmIntent(context, endAt = 0, duration = 0))
        } catch (_: Exception) {
        }
        manager.cancel(TimerScheduler.RUNNING_NOTIFICATION_ID)
        val duration = intent.getIntExtra(TimerScheduler.EXTRA_DURATION, 90)
        val label = intent.getStringExtra(TimerScheduler.EXTRA_LABEL)?.takeIf { it.isNotBlank() }
        val stop = PendingIntent.getBroadcast(context, 3, Intent(context, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_STOP), PendingIntent.FLAG_IMMUTABLE)
        val againIntent = Intent(context, RestTimerReceiver::class.java).setAction(TimerScheduler.ACTION_AGAIN)
            .putExtra(TimerScheduler.EXTRA_DURATION, duration)
        if (label != null) againIntent.putExtra(TimerScheduler.EXTRA_LABEL, label)
        val again = PendingIntent.getBroadcast(context, 4, againIntent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val doneText = if (label != null && label != TimerScheduler.DEFAULT_LABEL) "下一组：$label" else "可以开始下一组了"
        val open = TimerScheduler.openTrainingPendingIntent(context, 5)
        // 提示音已改由应用内按媒体音量播放（渠道本身无声），这里不再设置通知铃声，避免双响。
        val notification = NotificationCompat.Builder(context, TimerScheduler.CHANNEL_DONE)
            .setSmallIcon(R.drawable.ic_timer).setContentTitle("休息结束").setContentText(doneText)
            .setContentIntent(open)
            .setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true)
            .addAction(0, "停止", stop).addAction(0, "再来一组", again).build()
        try {
            manager.notify(TimerScheduler.DONE_NOTIFICATION_ID, notification)
        } catch (_: SecurityException) {
        }
        // 从数据库偏好读取用户选择的提示音（旧备份/未设置时回退默认清脆三连）。
        // 注意：BroadcastReceiver.goAsync() 每次 onReceive 只能领取一次，这里统一领取一次并串行完成
        // “落库停止状态 → 读偏好 → 主线程播放/震动”，避免二次 goAsync() 拿到 null 导致崩溃。
        val alertPending = runCatching { goAsync() }.getOrNull()
        CoroutineScope(Dispatchers.IO).launch {
            val sound = try {
                val dao = AppDatabase.get(context).dao()
                runCatching {
                    val current = dao.timer() ?: RestTimerEntity()
                    dao.putTimer(current.copy(running = false, endAt = null))
                }
                runCatching { TimerSound.fromKey(dao.preferences()?.timerSound) }.getOrDefault(TimerSound.CHIME)
            } catch (_: Exception) {
                TimerSound.CHIME
            }
            withContext(Dispatchers.Main) {
                try {
                    playRestFinishedAlert(context, sound)
                } finally {
                    alertPending?.finish()
                }
            }
        }
        // 悬浮窗原地切到“休息结束”，停留 8 秒后自动收起。
        FloatingTimerOverlay.markFinished(context)
        // 这里不再立刻 stopService：服务会在 endAt + ALERT_HOLD_MS 自行退出（见 RestTimerService.autoStopRunnable），
        // 保证响铃/震动期间进程仍处于前台服务状态。
    }

    private fun updateTimer(
        context: Context,
        running: Boolean,
        endAt: Long?,
        duration: Int? = null,
        label: String? = null
    ) {
        val pending = runCatching { goAsync() }.getOrNull()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = AppDatabase.get(context).dao()
                val current = dao.timer() ?: RestTimerEntity()
                dao.putTimer(
                    current.copy(
                        running = running,
                        endAt = endAt,
                        durationSeconds = duration ?: current.durationSeconds,
                        label = label ?: current.label
                    )
                )
            } finally {
                pending?.finish()
            }
        }
    }
}