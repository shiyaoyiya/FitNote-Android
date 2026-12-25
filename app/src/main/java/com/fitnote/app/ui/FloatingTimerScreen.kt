package com.fitnote.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.fitnote.app.R
import com.fitnote.app.platform.FloatingTimerView
import com.fitnote.app.platform.OverlayTimerMetrics
import com.fitnote.app.platform.OverlayTimerStyle
import com.fitnote.app.platform.RestOverlayPrefs
import com.fitnote.app.platform.isAppDarkTheme
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

/** 更多弹窗「训练与计划」→ 安卓悬浮窗倒计时设置页（仅高画质液态玻璃样式，三种样式三选一）。 */
@Composable
fun FloatingTimerSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val prefs = remember { RestOverlayPrefs(context) }
    var enabled by remember { mutableStateOf(prefs.enabled) }
    var style by remember { mutableStateOf(prefs.style) }
    var hasPermission by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasPermission = Settings.canDrawOverlays(context)
                enabled = prefs.enabled
                style = prefs.style
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(bottom = LocalBottomContentInset.current)
            .testTag("floating-timer-screen")
    ) {
        ProfileBackHeader("安卓悬浮窗倒计时") { onBack() }
        Column(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Panel(Modifier.fillMaxWidth().testTag("floating-timer-permission-panel")) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(RoundedCornerShape(15.dp))
                            .background(MaterialTheme.colorScheme.primary.copy(alpha = .14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_timer),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "安卓悬浮窗倒计时",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "休息倒计时切到后台后，会在系统悬浮层继续显示时间。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Canvas(Modifier.size(9.dp)) {
                        drawCircle(if (hasPermission) Color(0xFF34C759) else Color(0xFFFFA726))
                    }
                    Text(
                        if (hasPermission) "已开启并已获得悬浮窗权限" else "尚未获得悬浮窗权限",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (hasPermission) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag("floating-timer-permission-status")
                    )
                }
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            if (enabled) "已开启" else "未开启",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "开启后，休息倒计时切到后台时会显示悬浮窗。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    LiquidGlassToggle(checked = enabled, onCheckedChange = { value ->
                        enabled = value
                        prefs.enabled = value
                        if (value && !Settings.canDrawOverlays(context)) {
                            openOverlayPermissionPage(context)
                        }
                    })
                }
                LiquidGlassButton(
                    text = if (hasPermission) "重新打开悬浮窗权限页" else "打开悬浮窗权限页",
                    onClick = { openOverlayPermissionPage(context) },
                    tint = if (hasPermission) null else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().testTag("floating-timer-open-permission")
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "显示样式",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "高画质液态玻璃质感：固定深色烟熏玻璃（通透玻璃底、镜面高光、内圈折射高光与圆环效果，不随 App 浅色模式变白）；三种样式选一种即生效。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            OverlayTimerStyle.entries.forEach { option ->
                StyleOptionCard(
                    option = option,
                    selected = style == option,
                    onSelect = {
                        style = option
                        prefs.style = option
                    }
                )
            }

            Text(
                "悬浮窗只在组间休息计时中、开启开关并已授权，且 FitNote 处于后台时显示；回到应用会自动收起。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(24.dp))
        }
    }
}

private fun openOverlayPermissionPage(context: Context) {
    val intent = Intent(
        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
        Uri.parse("package:${context.packageName}")
    )
    runCatching { context.startActivity(intent) }
}

@Composable
private fun StyleOptionCard(
    option: OverlayTimerStyle,
    selected: Boolean,
    onSelect: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(24.dp)
    val borderColor = if (selected) colors.primary else colors.outlineVariant.copy(alpha = .55f)
    val darkPreview = isAppDarkTheme(LocalContext.current)
    // 模拟“悬浮窗背后的桌面”：用一块彩色渐变当壁纸，才能看出玻璃的通透感与高光。
    val demoBackdrop = if (darkPreview) {
        Brush.linearGradient(listOf(Color(0xFF223354), Color(0xFF4B3A7D), Color(0xFF1D5E5A)))
    } else {
        Brush.linearGradient(listOf(Color(0xFF6FA9FF), Color(0xFFB49BFF), Color(0xFF6FD8CE)))
    }
    Column(
        Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(colors.surface.copy(alpha = .55f))
            .border(if (selected) 1.6.dp else 1.dp, borderColor, shape)
            .clickable(onClick = onSelect)
            .padding(16.dp)
            .testTag("floating-timer-style-${option.key}"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(option.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    option.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            if (selected) {
                Surface(
                    shape = CircleShape,
                    color = colors.primary.copy(alpha = .18f)
                ) {
                    Text(
                        "已选",
                        Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = colors.primary
                    )
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(demoBackdrop)
                .padding(vertical = 16.dp, horizontal = 12.dp),
            contentAlignment = Alignment.Center
        ) {
            OverlayStylePreview(option)
        }
    }
}

/** 预览直接用悬浮窗真实绘制的 FloatingTimerView，保证设置页看到的和锁屏/桌面上的完全一致。 */
@Composable
private fun OverlayStylePreview(option: OverlayTimerStyle) {
    val context = LocalContext.current
    val prefs = remember { RestOverlayPrefs(context) }
    val width = OverlayTimerMetrics.widthDp(option).dp
    val height = OverlayTimerMetrics.heightDp(option).dp
    AndroidView(
        modifier = Modifier
            .size(width, height)
            .testTag("floating-timer-preview-${option.key}"),
        factory = { ctx ->
            FloatingTimerView(ctx, prefs, object : FloatingTimerView.Callbacks {
                override fun onTap() = Unit
                override fun onDragStart() = Unit
                override fun onDragBy(dx: Float, dy: Float) = Unit
                override fun onDragEnd() = Unit
            }).apply {
                // 预览不接收触摸，点击穿透到外层样式卡片的 clickable，整个卡片任意位置都能选中
                interactive = false
                isClickable = false
                isFocusable = false
                configure(option, finished = false, remainingSeconds = 18, totalSeconds = 60, label = "卧推")
            }
        },
        update = { view ->
            view.interactive = false
            view.configure(option, finished = false, remainingSeconds = 18, totalSeconds = 60, label = "卧推")
        }
    )
}