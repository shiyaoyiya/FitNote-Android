package com.fitnote.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.provider.Settings
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.platform.TimerScheduler
import com.fitnote.app.reminders.TrainingReminderContract
import com.fitnote.app.ui.FitNoteRoot
import com.fitnote.app.ui.theme.FitNoteTheme
import java.time.LocalDate

class MainActivity : ComponentActivity() {
    private val pendingWorkoutDate = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        pendingWorkoutDate.value = reminderWorkoutDate(intent)
        TimerScheduler.createChannels(this)
        setContent {
            val vm: FitNoteViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (settings.themeMode) { "light" -> false; "dark" -> true; else -> systemDark }
            val systemVisualState = rememberSystemVisualState()
            FitNoteTheme(darkTheme = dark) {
                FitNoteRoot(
                    vm,
                    dark,
                    systemVisualState.reduceMotion,
                    systemVisualState.reduceTransparency,
                    systemVisualState.highContrast,
                    pendingWorkoutDate.value,
                    onWorkoutNavigated = {
                        pendingWorkoutDate.value = null
                        intent?.removeExtra(TrainingReminderContract.WORKOUT_DATE_EXTRA)
                    }
                )
            }
        }
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingWorkoutDate.value = reminderWorkoutDate(intent)
    }

    private fun reminderWorkoutDate(intent: Intent?): String? {
        if (intent?.action != TrainingReminderContract.ACTION_OPEN_TRAINING) return null
        val raw = intent.getStringExtra(TrainingReminderContract.WORKOUT_DATE_EXTRA) ?: return null
        return runCatching { LocalDate.parse(raw).toString() }.getOrNull()
    }
}

@androidx.compose.runtime.Composable
private fun rememberSystemVisualState(): SystemVisualState {
    val context = LocalContext.current
    val resolver = context.contentResolver
    val power = remember(context) {
        context.getSystemService(PowerManager::class.java)
    }
    var reduceMotion by remember {
        mutableStateOf(
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        )
    }
    var systemRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduceMotion =
                    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                systemRevision++
            }
        }
        context.registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            },
            Context.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            resolver.unregisterContentObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }

    // Reading the revision makes configuration and power-save broadcasts recompute the signals.
    val revision = systemRevision
    val highContrast = revision >= 0 && runCatching {
        Settings.Secure.getInt(resolver, "high_text_contrast_enabled", 0) == 1
    }.getOrDefault(false)
    val reduceTransparency = highContrast || power?.isPowerSaveMode == true
    return SystemVisualState(
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        highContrast = highContrast
    )
}
