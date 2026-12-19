package com.fitnote.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.drawable.ColorDrawable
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.data.SettingsStore
import com.fitnote.app.data.ThemeModeCache
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.platform.TimerScheduler
import com.fitnote.app.reminders.TrainingReminderContract
import com.fitnote.app.ui.FitNoteRoot
import com.fitnote.app.ui.theme.FitNoteTheme
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingWorkoutDate = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        // 在 super.onCreate 之前就按已保存主题选定窗口主题：首帧背景、系统启动画面都直接是正确
        // 的底色，不会再出现“先深色/先白屏，再跳到设置里的浅色”。
        val themeCache = ThemeModeCache(this)
        val cachedMode = themeCache.read()?.trim()?.lowercase()
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        // 没有缓存时默认按浅色启动（App 的默认主题），不要用系统深色去猜，
        // 否则设置在浅色的用户冷启动会先看到一帧深色再跳回浅色。
        val launchDark = when (cachedMode) {
            "dark" -> true
            "system" -> systemDark
            else -> false
        }
        setTheme(if (launchDark) R.style.Theme_FitNote_Dark else R.style.Theme_FitNote)
        super.onCreate(savedInstanceState)
        applyWindowBackground(launchDark)
        enableEdgeToEdge()
        pendingWorkoutDate.value = reminderWorkoutDate(intent)
        // 冷启动路径上不做任何阻塞式读取：主题缓存缺失时在后台补齐，首帧先用系统主题。
        if (cachedMode == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    SettingsStore(applicationContext).settings.first().themeMode
                }.getOrNull()?.let(themeCache::write)
            }
        }
        lifecycleScope.launch(Dispatchers.IO) { TimerScheduler.createChannels(this@MainActivity) }
        setContent {
            val vm: FitNoteViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDarkTheme = isSystemInDarkTheme()
            val dark = when (settings.themeMode.trim().lowercase()) {
                "light" -> false
                "dark" -> true
                else -> systemDarkTheme
            }
            val systemVisualState = rememberSystemVisualState()
            // 主题真正确定后同步窗口底色，这样从最近任务返回时也不会闪出旧颜色。
            SideEffect { applyWindowBackground(dark) }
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

    private fun applyWindowBackground(dark: Boolean) {
        val color = if (dark) 0xFF090C12.toInt() else 0xFFF4F7FB.toInt()
        window.setBackgroundDrawable(ColorDrawable(color))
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
    // Liquid glass is the single visual style; only a real readability signal degrades it.
    // Battery saver is intentionally not treated as reduce-transparency: it must not silently
    // strip the glass while the user still sees the normal UI.
    val reduceTransparency = highContrast
    return SystemVisualState(
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        highContrast = highContrast
    )
}
