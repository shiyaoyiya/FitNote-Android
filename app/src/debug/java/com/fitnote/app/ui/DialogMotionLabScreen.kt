package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.FitSegmentedControl
import com.fitnote.app.ui.components.GlassAlert
import com.fitnote.app.ui.components.GlassAlertV4
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin

/**
 * 仅调试包可进的弹窗动效对照页：
 * 1. 旧版 vs 改版：左＝现在用的 [GlassDialog] / [GlassAlert]，右＝改走独立 V4 引擎的
 *    [GlassDialogV4] / [GlassAlertV4]（有触发按钮用按钮锚点；无触发按钮时起点/终点在屏幕中心）。
 * 2. 现有 V4 vs 独立 V4：左＝沿用 V1 内核的 [GlassV4Dialog]，右＝不依赖 V1 的独立 V4。
 * 页面提供浅/深主题切换与慢放倍率（0.25× / 0.5× / 1×）。
 */
@Composable
fun DialogMotionLabScreen(dark: Boolean, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val themeSwitcher = LocalThemeModeSwitcher.current
    var mode by rememberSaveable { mutableStateOf(0) }
    // 0 = 0.25×，1 = 0.5×，2 = 1×（播放速度；越慢动画时长倍率越大）
    var speedIndex by rememberSaveable { mutableStateOf(2) }
    val playbackSpeed = when (speedIndex) {
        0 -> 0.25f
        1 -> 0.5f
        else -> 1f
    }
    SideEffect { GlassDialogDebugMotion.timeScale = 1f / playbackSpeed }
    DisposableEffect(Unit) {
        onDispose { GlassDialogDebugMotion.timeScale = 1f }
    }
    var themeTapOrigin by remember { mutableStateOf(Offset.Zero) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassBackButton(onClick = onBack, modifier = Modifier.testTag("dialog-motion-lab-back"))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "弹窗动效测试",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    when (mode) {
                        0 -> "左：现用旧版　右：V4 改版（独立 V4）"
                        else -> "左：GlassV4Dialog　右：GlassDialogV4（均走独立 V4 引擎）"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }

        FitSegmentedControl(
            selectedIndex = mode,
            onSelect = { mode = it },
            items = listOf("旧版 vs 改版", "V4 vs 独立 V4"),
            modifier = Modifier.fillMaxWidth().testTag("dialog-motion-lab-mode")
        )

        LabControlRow("慢放倍率") {
            FitSegmentedControl(
                selectedIndex = speedIndex,
                onSelect = { speedIndex = it },
                items = listOf("0.25×", "0.5×", "1×"),
                modifier = Modifier.weight(1f).testTag("dialog-motion-lab-speed")
            )
        }

        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "当前主题：${if (dark) "深色" else "浅色"}",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            LiquidGlassButton(
                text = if (dark) "切到浅色" else "切到深色",
                onClick = {
                    themeSwitcher?.requestThemeMode(if (dark) "light" else "dark", themeTapOrigin)
                },
                compact = true,
                modifier = Modifier
                    .onTapOrigin { themeTapOrigin = it }
                    .testTag("dialog-motion-lab-theme")
            )
        }

        when (mode) {
            0 -> OldVsNewSection()
            else -> CurrentVsStandaloneV4Section()
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun LabControlRow(label: String, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        content()
    }
}

/**
 * 模式一：旧版（现用 GlassDialog / GlassAlert）vs 改版（独立 V4）。
 */
@Composable
private fun OldVsNewSection() {
    var oldDialogOpen by remember { mutableStateOf(false) }
    var oldAlertOpen by remember { mutableStateOf(false) }

    var v4DialogAnchor by remember { mutableStateOf(Rect.Zero) }
    var v4AlertAnchor by remember { mutableStateOf(Rect.Zero) }
    var v4DialogOpen by remember { mutableStateOf(false) }
    var v4DialogBounds by remember { mutableStateOf(Rect.Zero) }
    var v4AlertOpen by remember { mutableStateOf(false) }
    var v4AlertBounds by remember { mutableStateOf(Rect.Zero) }
    var v4CenterDialogOpen by remember { mutableStateOf(false) }
    var v4CenterAlertOpen by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabColumnHeader("原版（现用）", "旧版 GlassDialog 基础动效")
            LabCaseCard(
                title = "GlassDialog",
                desc = "淡入 + 1.12→1 缩放 + 上浮",
                buttonText = "打开",
                testTag = "lab-old-dialog-open"
            ) { oldDialogOpen = true }
            LabCaseCard(
                title = "GlassAlert",
                desc = "警示确认框（旧版动效）",
                buttonText = "打开",
                testTag = "lab-old-alert-open"
            ) { oldAlertOpen = true }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabColumnHeader("改版（V4）", "独立 V4：有按钮用锚点，无按钮用屏幕中心")
            LabCaseCard(
                title = "GlassDialogV4",
                desc = "带触发按钮 · 从按钮吐出/飞回",
                buttonText = "打开 V4",
                testTag = "lab-v4-dialog-open",
                onBounds = { v4DialogBounds = it }
            ) {
                v4DialogAnchor = v4DialogBounds
                v4DialogOpen = true
            }
            LabCaseCard(
                title = "GlassAlertV4",
                desc = "带触发按钮 · 从按钮吐出/飞回",
                buttonText = "打开 V4",
                testTag = "lab-v4-alert-open",
                onBounds = { v4AlertBounds = it }
            ) {
                v4AlertAnchor = v4AlertBounds
                v4AlertOpen = true
            }
            LabCaseCard(
                title = "GlassDialogV4",
                desc = "无触发按钮 · 点击即从屏幕中心弹出，关闭时收回屏幕中心",
                buttonText = "自动弹出",
                testTag = "lab-v4-dialog-center-open"
            ) { v4CenterDialogOpen = true }
            LabCaseCard(
                title = "GlassAlertV4",
                desc = "无触发按钮 · 点击即从屏幕中心弹出，关闭时收回屏幕中心",
                buttonText = "自动弹出",
                testTag = "lab-v4-alert-center-open"
            ) { v4CenterAlertOpen = true }
        }
    }

    // 左侧：现在用的旧版弹窗
    GlassDialog(visible = oldDialogOpen, onDismissRequest = { oldDialogOpen = false }) {
        LabDialogBody(
            title = "GlassDialog · 原版",
            message = "当前业务在用的基础 GlassDialog：遮罩淡入 + 卡片淡入上浮，没有液滴形变。",
            onDismiss = { oldDialogOpen = false }
        )
    }
    if (oldAlertOpen) {
        GlassAlert(
            onDismissRequest = { oldAlertOpen = false },
            title = { LabAlertTitle() },
            text = { labAlertText("原版 GlassAlert：与 GlassDialog 同一套旧版缩放淡入动效。") },
            confirmButton = {
                LiquidGlassButton(
                    text = "删除",
                    onClick = { oldAlertOpen = false },
                    tint = MaterialTheme.colorScheme.error,
                    compact = true
                )
            },
            dismissButton = {
                LiquidGlassButton(
                    text = "取消",
                    onClick = { oldAlertOpen = false },
                    compact = true
                )
            }
        )
    }

    // 右侧：改版 V4（有触发按钮）
    GlassDialogV4(
        visible = v4DialogOpen,
        sourceBounds = v4DialogAnchor,
        onDismissRequest = { v4DialogOpen = false }
    ) {
        LabDialogBody(
            title = "GlassDialogV4",
            message = "改版 GlassDialog：独立 V4 动效，液滴从触发按钮边缘吐出并飞回按钮。",
            onDismiss = { v4DialogOpen = false }
        )
    }
    if (v4AlertOpen) {
        GlassAlertV4(
            sourceBounds = v4AlertAnchor,
            onDismissRequest = { v4AlertOpen = false },
            title = { LabAlertTitle() },
            text = { labAlertText("改版 GlassAlert：独立 V4 动效，液滴从触发按钮边缘吐出并飞回按钮。") },
            confirmButton = {
                LiquidGlassButton(
                    text = "删除",
                    onClick = { v4AlertOpen = false },
                    tint = MaterialTheme.colorScheme.error,
                    compact = true
                )
            },
            dismissButton = {
                LiquidGlassButton(
                    text = "取消",
                    onClick = { v4AlertOpen = false },
                    compact = true
                )
            }
        )
    }

    // 右侧：改版 V4（无触发按钮 → 屏幕中心为起点/终点）
    GlassDialogV4(
        visible = v4CenterDialogOpen,
        sourceBounds = null,
        onDismissRequest = { v4CenterDialogOpen = false }
    ) {
        LabDialogBody(
            title = "GlassDialogV4 · 中心点",
            message = "无触发按钮：液滴从屏幕中心长出并展开，关闭时缩回屏幕中心。",
            onDismiss = { v4CenterDialogOpen = false }
        )
    }
    if (v4CenterAlertOpen) {
        GlassAlertV4(
            sourceBounds = null,
            onDismissRequest = { v4CenterAlertOpen = false },
            title = { LabAlertTitle() },
            text = { labAlertText("无触发按钮的 GlassAlertV4：起点与回收点都在屏幕中心。") },
            confirmButton = {
                LiquidGlassButton(
                    text = "删除",
                    onClick = { v4CenterAlertOpen = false },
                    tint = MaterialTheme.colorScheme.error,
                    compact = true
                )
            },
            dismissButton = {
                LiquidGlassButton(
                    text = "取消",
                    onClick = { v4CenterAlertOpen = false },
                    compact = true
                )
            }
        )
    }
}

/**
 * 模式二：现有 V4（仍以 V1 为内核）vs 独立 V4（把 V1 实现搬进 V4 内部、不依赖 V1）。
 */
@Composable
private fun CurrentVsStandaloneV4Section() {
    var currentAnchor by remember { mutableStateOf(Rect.Zero) }
    var currentAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var currentAnchoredOpen by remember { mutableStateOf(false) }
    var currentCenterOpen by remember { mutableStateOf(false) }

    var standaloneAnchor by remember { mutableStateOf(Rect.Zero) }
    var standaloneAnchorBounds by remember { mutableStateOf(Rect.Zero) }
    var standaloneAnchoredOpen by remember { mutableStateOf(false) }
    var standaloneCenterOpen by remember { mutableStateOf(false) }

    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabColumnHeader("GlassV4Dialog", "业务 V4（已切独立 V4 引擎）")
            LabCaseCard(
                title = "GlassV4Dialog",
                desc = "带触发按钮 · 按钮锚点",
                buttonText = "打开",
                testTag = "lab-current-v4-anchored-open",
                onBounds = { currentAnchorBounds = it }
            ) {
                currentAnchor = currentAnchorBounds
                currentAnchoredOpen = true
            }
            LabCaseCard(
                title = "GlassV4Dialog",
                desc = "无触发按钮 · 中心锚点",
                buttonText = "打开",
                testTag = "lab-current-v4-center-open"
            ) { currentCenterOpen = true }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            LabColumnHeader("GlassDialogV4", "旧版弹窗改版（独立 V4 引擎）")
            LabCaseCard(
                title = "GlassDialogV4",
                desc = "带触发按钮 · 按钮锚点",
                buttonText = "打开",
                testTag = "lab-standalone-v4-anchored-open",
                onBounds = { standaloneAnchorBounds = it }
            ) {
                standaloneAnchor = standaloneAnchorBounds
                standaloneAnchoredOpen = true
            }
            LabCaseCard(
                title = "GlassDialogV4",
                desc = "无触发按钮 · 中心锚点",
                buttonText = "打开",
                testTag = "lab-standalone-v4-center-open"
            ) { standaloneCenterOpen = true }
        }
    }

    GlassV4Dialog(
        visible = currentAnchoredOpen,
        sourceBounds = currentAnchor,
        onDismissRequest = { currentAnchoredOpen = false },
        style = GlassV4DialogStyles.Large
    ) {
        LabDialogBody(
            title = "GlassV4Dialog · 按钮锚点",
            message = "GlassV4Dialog：已切到独立 GlassV4StandaloneDialog 引擎，不再依赖 V1 内核。",
            onDismiss = { currentAnchoredOpen = false }
        )
    }
    GlassV4Dialog(
        visible = currentCenterOpen,
        sourceBounds = Rect.Zero,
        onDismissRequest = { currentCenterOpen = false },
        style = GlassV4DialogStyles.Large
    ) {
        LabDialogBody(
            title = "GlassV4Dialog · 中心锚点",
            message = "GlassV4Dialog 传 Rect.Zero：中心点吐出与回收。",
            onDismiss = { currentCenterOpen = false }
        )
    }

    GlassDialogV4(
        visible = standaloneAnchoredOpen,
        sourceBounds = standaloneAnchor,
        onDismissRequest = { standaloneAnchoredOpen = false }
    ) {
        LabDialogBody(
            title = "GlassDialogV4 · 按钮锚点",
            message = "GlassDialogV4（GlassV4StandaloneDialog）：与业务 V4 共用同一套独立引擎。",
            onDismiss = { standaloneAnchoredOpen = false }
        )
    }
    GlassDialogV4(
        visible = standaloneCenterOpen,
        sourceBounds = null,
        onDismissRequest = { standaloneCenterOpen = false }
    ) {
        LabDialogBody(
            title = "GlassDialogV4 · 中心锚点",
            message = "GlassDialogV4 传 null/Rect.Zero：起点与终点都在屏幕中心。",
            onDismiss = { standaloneCenterOpen = false }
        )
    }
}

@Composable
private fun LabColumnHeader(title: String, subtitle: String) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(colors.primary.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
}

@Composable
private fun LabCaseCard(
    title: String,
    desc: String,
    buttonText: String,
    testTag: String,
    onBounds: (Rect) -> Unit = {},
    onTrigger: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(colors.onSurface.copy(alpha = 0.06f))
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            title,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold
        )
        Text(
            desc,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Spacer(Modifier.height(2.dp))
        LiquidGlassButton(
            text = buttonText,
            onClick = onTrigger,
            compact = true,
            tint = colors.primary,
            modifier = Modifier
                .fillMaxWidth()
                .onGloballyPositioned { onBounds(it.boundsInWindow()) }
                .testTag(testTag)
        )
    }
}

@Composable
private fun LabAlertTitle() {
    Text(
        "删除这条记录？",
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.Bold
    )
}

@Composable
private fun labAlertText(message: String) {
    Text(
        message,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun LabDialogBody(
    title: String,
    message: String,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            DialogCloseIcon(onClick = onDismiss, size = 34.dp)
        }
        Text(
            message,
            style = MaterialTheme.typography.bodyMedium,
            color = colors.onSurfaceVariant
        )
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            LiquidGlassButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                compact = true
            )
            LiquidGlassButton(
                text = "确定",
                onClick = onDismiss,
                modifier = Modifier.weight(1f),
                tint = colors.primary,
                compact = true
            )
        }
    }
}
