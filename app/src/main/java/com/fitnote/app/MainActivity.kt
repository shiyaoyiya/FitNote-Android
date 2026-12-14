package com.fitnote.app

import android.os.Bundle
import android.os.Build
import android.provider.Settings
import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.platform.TimerScheduler
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.ui.FitNoteRoot
import com.fitnote.app.ui.theme.FitNoteTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        TimerScheduler.createChannels(this)
        setContent {
            val vm: FitNoteViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDark = isSystemInDarkTheme()
            val dark = when (settings.themeMode) { "light" -> false; "dark" -> true; else -> systemDark }
            val context = LocalContext.current
            val systemVisualState by produceState(initialValue = readSystemVisualState(context), context) {
                while (true) {
                    value = readSystemVisualState(context)
                    kotlinx.coroutines.delay(500)
                }
            }
            FitNoteTheme(darkTheme = dark) {
                FitNoteRoot(vm, dark, systemVisualState)
            }
        }
    }
}

private fun readSystemVisualState(context: Context): SystemVisualState {
    val resolver = context.contentResolver
    fun secureFlag(vararg keys: String): Boolean = keys.any { key ->
        runCatching { Settings.Secure.getInt(resolver, key, 0) == 1 }.getOrDefault(false)
    }
    val reduceMotion = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f ||
        Settings.Global.getFloat(resolver, Settings.Global.TRANSITION_ANIMATION_SCALE, 1f) == 0f
    val highContrast = if (Build.VERSION.SDK_INT >= 36) {
        runCatching {
            context.getSystemService(AccessibilityManager::class.java)?.isHighContrastTextEnabled == true
        }.getOrDefault(false)
    } else {
        false
    }
    return SystemVisualState(
        reduceMotion = reduceMotion,
        reduceTransparency = secureFlag(
            "accessibility_reduce_transparency",
            "reduce_transparency",
            "accessibility_display_reduce_transparency"
        ),
        highContrastText = highContrast
    )
}
