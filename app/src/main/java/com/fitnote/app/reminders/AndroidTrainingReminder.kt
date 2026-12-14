package com.fitnote.app.reminders

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import com.fitnote.app.MainActivity
import com.fitnote.app.R
import com.fitnote.app.data.AppDatabase
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object TrainingReminderContract {
    const val ACTION_TRIGGER = "com.fitnote.action.TRAINING_REMINDER_TRIGGER"
    const val CHANNEL_ID = "daily_training_reminder"
    const val NOTIFICATION_ID = 4200
    const val ALARM_REQUEST_CODE = 4200
    const val CONTENT_REQUEST_CODE = 4201
    const val WORKOUT_DATE_EXTRA = "com.fitnote.extra.REMINDER_WORKOUT_DATE"
    const val ACTION_OPEN_TRAINING = "com.fitnote.action.OPEN_REMINDER_TRAINING"
}

class SharedPreferencesReminderSettingsRepository(context: Context) : ReminderSettingsRepository {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun read(): ReminderSettings = ReminderRules.normalized(
        ReminderSettings(
            enabled = prefs.getBoolean(KEY_ENABLED, false),
            hour = prefs.getInt(KEY_HOUR, ReminderRules.DEFAULT_HOUR),
            minute = prefs.getInt(KEY_MINUTE, ReminderRules.DEFAULT_MINUTE)
        )
    )

    override fun save(settings: ReminderSettings) {
        val normalized = ReminderRules.normalized(settings)
        prefs.edit {
            putBoolean(KEY_ENABLED, normalized.enabled)
            putInt(KEY_HOUR, normalized.hour)
            putInt(KEY_MINUTE, normalized.minute)
        }
    }

    private companion object {
        const val PREFS_NAME = "fitnote_training_reminder"
        const val KEY_ENABLED = "enabled"
        const val KEY_HOUR = "hour"
        const val KEY_MINUTE = "minute"
    }
}

class AndroidReminderAlarmScheduler(private val context: Context) : ReminderAlarmScheduler {
    private val alarmManager = context.applicationContext.getSystemService(AlarmManager::class.java)

    override fun scheduleNext(settings: ReminderSettings, now: ZonedDateTime): ZonedDateTime {
        val zone = ZoneId.systemDefault()
        val next = ReminderRules.nextTriggerAt(now, settings.hour, settings.minute, zone)
        val pendingIntent = alarmIntent()
        val triggerAt = next.toInstant().toEpochMilli()
        try {
            if (alarmManager.canScheduleExactAlarms()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pendingIntent)
        }
        return next
    }

    override fun cancel() {
        alarmManager.cancel(alarmIntent())
    }

    override fun canScheduleExact(): Boolean = alarmManager.canScheduleExactAlarms()

    private fun alarmIntent(): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext,
        TrainingReminderContract.ALARM_REQUEST_CODE,
        Intent(context.applicationContext, TrainingReminderReceiver::class.java)
            .setAction(TrainingReminderContract.ACTION_TRIGGER),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )
}

class AndroidReminderNotifier(private val context: Context) : ReminderNotifier {
    private val appContext = context.applicationContext
    private val manager = appContext.getSystemService(NotificationManager::class.java)

    init {
        createChannel()
    }

    override fun canNotify(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    override fun show(decision: ReminderDecision): Boolean {
        if (!canNotify()) return false
        createChannel()
        val openIntent = Intent(appContext, MainActivity::class.java).apply {
            action = TrainingReminderContract.ACTION_OPEN_TRAINING
            putExtra(TrainingReminderContract.WORKOUT_DATE_EXTRA, decision.date)
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            appContext,
            TrainingReminderContract.CONTENT_REQUEST_CODE,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(appContext, TrainingReminderContract.CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_reminder)
            .setContentTitle(decision.title)
            .setContentText(decision.body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(decision.body))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        return try {
            manager.notify(TrainingReminderContract.NOTIFICATION_ID, notification)
            true
        } catch (_: SecurityException) {
            false
        }
    }

    fun createChannel() {
        manager.createNotificationChannel(
            NotificationChannel(
                TrainingReminderContract.CHANNEL_ID,
                "每日训练提醒",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "在分化计划安排训练的日子提醒用户开始训练"
            }
        )
    }
}

fun createTrainingReminderEngine(context: Context): TrainingReminderEngine {
    val app = context.applicationContext
    return TrainingReminderEngine(
        settingsRepository = SharedPreferencesReminderSettingsRepository(app),
        planReader = RoomReminderPlanReader(AppDatabase.get(app)),
        scheduler = AndroidReminderAlarmScheduler(app),
        notifier = AndroidReminderNotifier(app)
    )
}

class TrainingReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != TrainingReminderContract.ACTION_TRIGGER) return
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                createTrainingReminderEngine(context).onTrigger()
            } finally {
                pending.finish()
            }
        }
    }
}

class TrainingReminderMaintenanceReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action !in MAINTENANCE_ACTIONS) return
        createTrainingReminderEngine(context).sync()
    }

    private companion object {
        val MAINTENANCE_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED
        )
    }
}
