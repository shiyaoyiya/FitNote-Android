package com.fitnote.app.reminders

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class ReminderUiState(
    val settings: ReminderSettings,
    val notificationPermissionGranted: Boolean,
    val exactAlarmAllowed: Boolean
)

class ReminderViewModel(app: Application) : AndroidViewModel(app) {
    private val engine = createTrainingReminderEngine(app)
    private val notifier = AndroidReminderNotifier(app)
    private val scheduler = AndroidReminderAlarmScheduler(app)
    private val _state = MutableStateFlow(readState())
    val state: StateFlow<ReminderUiState> = _state.asStateFlow()

    fun setEnabled(enabled: Boolean) {
        engine.setEnabled(enabled)
        refreshStatus()
    }

    fun setTime(hour: Int, minute: Int) {
        engine.setTime(hour, minute)
        refreshStatus()
    }

    fun onPermissionResult(granted: Boolean) {
        if (granted) engine.sync()
        refreshStatus()
    }

    fun refreshStatus() {
        _state.value = readState()
    }

    private fun readState(): ReminderUiState = ReminderUiState(
        settings = engine.settings(),
        notificationPermissionGranted = notifier.canNotify(),
        exactAlarmAllowed = scheduler.canScheduleExact()
    )
}
