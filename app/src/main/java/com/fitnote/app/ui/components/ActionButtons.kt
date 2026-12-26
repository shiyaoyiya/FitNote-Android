package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

import kotlinx.coroutines.launch

/**
 * 加载中按钮（#77）：加载时宽度保持不变（原文字占位），文案切换为转圈且禁止重复点击；
 * 完成/失败恢复原文案与可点击。外观走现有液态玻璃按钮，静态样式不变。
 */
@Composable
fun LoadingGlassButton(
    text: String,
    loading: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    compact: Boolean = false,
    contentColor: Color? = null,
) {
    val colors = MaterialTheme.colorScheme
    Box(modifier, contentAlignment = Alignment.Center) {
        // 原文案继续参与测量，保证加载态宽度不跳动。
        LiquidGlassButton(
            text = text,
            onClick = {},
            modifier = Modifier.alpha(if (loading) 0f else 1f),
            enabled = false,
            tint = tint,
            compact = compact,
            contentColor = contentColor,
        )
        if (loading) {
            LiquidGlassButton(
                text = text,
                onClick = {},
                modifier = Modifier.matchParentSize(),
                enabled = false,
                tint = tint,
                compact = compact,
                contentColor = contentColor,
            )
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(percent = 50))
                    .background(colors.surface.copy(alpha = 0.55f))
                    .semantics { disabled() },
                contentAlignment = Alignment.Center,
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(18.dp),
                    strokeWidth = 2.dp,
                    color = colors.primary,
                )
            }
        }
        if (!loading) {
            // 正常可点击层覆盖（保留原 LiquidGlassButton 外观与点击）。
            Box(
                Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(percent = 50))
                    .clickable(
                        interactionSource = null,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    )
            )
        }
    }
}

/**
 * 长按确认按钮（#76）：按住约 1.2s 沿按钮从左右向中间（或从左向右）填充进度；
 * 中途松手约 250ms 后回退到 0 不触发；按满触发确认并给一次完成震动。
 * 用于清空数据、删除云端备份等不可逆危险操作。
 */
@Composable
fun LongPressConfirmButton(
    text: String,
    onConfirm: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    modifierText: String? = null,
) {
    val colors = MaterialTheme.colorScheme
    val scope = rememberCoroutineScope()
    val fitHaptics = rememberFitHaptics()
    val motion = LocalMotionEnabled.current
    val progress = remember { Animatable(0f) }
    var pressing by remember { mutableStateOf(false) }
    val error = colors.error
    Box(
        modifier
            .clip(RoundedCornerShape(percent = 50))
            .background(error.copy(alpha = 0.16f))
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .then(
                Modifier.pointerInput(enabled) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (!enabled) return@awaitEachGesture
                        pressing = true
                        fitHaptics.tick()
                        var completed = false
                        val fillJob = scope.launch {
                            progress.snapTo(0f)
                            if (motion) {
                                progress.animateTo(1f, tween(1200))
                            } else {
                                // 减弱动态仍保留计时与进度反馈（分步更新，不闪烁）。
                                repeat(20) { step ->
                                    kotlinx.coroutines.delay(60)
                                    progress.snapTo((step + 1) / 20f)
                                }
                            }
                            completed = true
                        }
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) break
                        }
                        pressing = false
                        if (completed && progress.value >= 0.999f) {
                            fitHaptics.confirm()
                            onConfirm()
                            scope.launch { progress.animateTo(0f, tween(160)) }
                        } else {
                            fillJob.cancel()
                            scope.launch {
                                kotlinx.coroutines.delay(250)
                                progress.animateTo(0f, tween(200))
                            }
                        }
                    }
                }
            )
            .semantics {
                role = Role.Button
                contentDescription = "长按确认：$text"
                if (enabled) onClick(label = "长按确认") { false } else disabled()
            },
        contentAlignment = Alignment.Center,
    ) {
        // 进度填充层（从左向右扫过）。
        Canvas(Modifier.matchParentSize()) {
            val p = progress.value.coerceIn(0f, 1f)
            if (p > 0f) {
                drawRect(
                    color = error.copy(alpha = 0.55f),
                    topLeft = Offset.Zero,
                    size = Size(size.width * p, size.height),
                )
            }
        }
        Text(
            text = if (pressing) "继续按住…" else text,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier,
        )
    }
}

