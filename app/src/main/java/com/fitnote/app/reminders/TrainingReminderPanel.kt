package com.fitnote.app.reminders

import android.Manifest
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import com.fitnote.app.ui.components.FitWheelPicker
import com.fitnote.app.ui.components.FitWheelPickerGroup
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.ui.Panel
import java.time.LocalDate

@Composable
fun TrainingReminderScreen(reminderVm: ReminderViewModel, vm: FitNoteViewModel, onBack: () -> Unit) {
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        GlassBackButton(onClick = onBack, modifier = Modifier.testTag("reminder-back"))
        TrainingReminderPanel(reminderVm, vm)
    }
}

@Composable
fun TrainingReminderPanel(reminderVm: ReminderViewModel, vm: FitNoteViewModel) {
    val state by reminderVm.state.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()
    val slots by vm.planSlots.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings = state.settings
    val planSnapshot = ReminderPlanSnapshot(plan, slots, templates, dayTemplates, days)
    val todayStatus = remember(plan, slots, templates, dayTemplates, days) {
        ReminderRules.todayStatus(planSnapshot, LocalDate.now())
    }
    val hours = remember { (0..23).map { it.toString().padStart(2, '0') } }
    val minutes = remember { (0..59).map { it.toString().padStart(2, '0') } }
    LaunchedEffect(Unit) { reminderVm.refreshStatus() }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) reminderVm.refreshStatus()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted -> reminderVm.onPermissionResult(granted) }

    Panel(Modifier.fillMaxWidth().testTag("training-reminder-panel")) {
        Text("每日训练提醒", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "仅在当前分化计划安排训练且模板仍可用时提醒；周计划和循环建议均适用。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("开启每日训练提醒", fontWeight = FontWeight.SemiBold)
                Text(if (settings.enabled) "当前状态：已开启" else "当前状态：已关闭", style = MaterialTheme.typography.bodySmall)
            }
            LiquidGlassToggle(
                checked = settings.enabled,
                onCheckedChange = { enabled ->
                    reminderVm.setEnabled(enabled)
                    if (enabled && !state.notificationPermissionGranted) {
                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                },
                modifier = Modifier.testTag("reminder-toggle")
            )
        }
        Text(
            "计划时间：${ReminderRules.formatTime(settings)}",
            modifier = Modifier.testTag("reminder-time-label"),
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold
        )
        Text(
            "上下拖动滚轮调整提醒时间，停在哪一格就保存哪一格。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        FitWheelPickerGroup(
            Modifier.fillMaxWidth().testTag("reminder-time-picker")
        ) {
            FitWheelPicker(
                items = hours,
                selectedIndex = settings.hour.coerceIn(0, 23),
                onSelectedIndexChange = { hour -> reminderVm.setTime(hour, settings.minute) },
                modifier = Modifier.weight(1f).testTag("reminder-hour"),
                cyclic = true,
                alignment = Alignment.CenterHorizontally
            )
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                Text("时", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            FitWheelPicker(
                items = minutes,
                selectedIndex = settings.minute.coerceIn(0, 59),
                onSelectedIndexChange = { minute -> reminderVm.setTime(settings.hour, minute) },
                modifier = Modifier.weight(1f).testTag("reminder-minute"),
                cyclic = true,
                alignment = Alignment.CenterHorizontally
            )
            Box(Modifier.width(26.dp), contentAlignment = Alignment.Center) {
                Text("分", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Text(
            "通知权限：${if (state.notificationPermissionGranted) "已允许" else "未授予"}",
            modifier = Modifier.testTag("reminder-permission-status"),
            color = if (state.notificationPermissionGranted) {
                MaterialTheme.colorScheme.primary
            } else {
                MaterialTheme.colorScheme.error
            }
        )
        if (!state.notificationPermissionGranted) {
            Text(
                "通知权限被拒绝时不会显示系统提醒，但训练记录与保存不受影响。到系统设置授权后会自动恢复提醒。",
                modifier = Modifier.testTag("reminder-permission-downgrade"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            OutlinedButton(
                onClick = {
                    context.startActivity(
                        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
                    )
                },
                modifier = Modifier.testTag("reminder-open-settings")
            ) { Text("打开通知设置") }
        }
        if (!state.exactAlarmAllowed) {
            Text(
                "精确闹钟权限：未授予；系统将在设定时间附近送达提醒。",
                modifier = Modifier.testTag("reminder-exact-downgrade"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Text(
            todayStatus,
            modifier = Modifier.testTag("reminder-today-status"),
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
