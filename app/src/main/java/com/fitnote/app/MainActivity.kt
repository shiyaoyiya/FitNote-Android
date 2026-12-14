package com.fitnote.app

import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.platform.TimerScheduler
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
            val resolver = LocalContext.current.contentResolver
            val systemReduceMotion = remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
            FitNoteTheme(darkTheme = dark) {
                FitNoteRoot(vm, dark, systemReduceMotion)
            }
        }
    }
}
