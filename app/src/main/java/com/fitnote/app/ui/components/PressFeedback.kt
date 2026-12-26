package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalViewConfiguration
import kotlinx.coroutines.launch

/**
 * 普通按钮 / 卡片 / 列表行统一按压反馈（#58）：
 * - 按下缩到约 0.96，指尖处出现主色柔光光斑（Plus 混合），松手回弹；
 * - 不消费任何指针事件，点击 / 长按 / 拖动照常；
 * - [pressDelayMs] > 0（滚动容器里的卡片/行）时按下延迟约 90ms 才亮起，期间移动超过触摸阈值
 *   或抬手就取消，滚动一接管立刻收回；
 * - 系统减弱动态（LocalMotionEnabled=false）时直接落终态，不缩放不发光。
 */
@Composable
fun Modifier.fitPressFeedback(
    enabled: Boolean = true,
    pressScale: Float = 0.96f,
    pressDelayMs: Long = 0L,
    glowColor: Color = MaterialTheme.colorScheme.primary,
): Modifier {
    val motionEnabled = LocalMotionEnabled.current
    val latestEnabled by rememberUpdatedState(enabled && motionEnabled)
    val latestGlow by rememberUpdatedState(glowColor)
    return composed {
        val scope = rememberCoroutineScope()
        val progress = remember { Animatable(0f) }
        val touchSlop = LocalViewConfiguration.current.touchSlop
        val state = remember { PressFeedbackState() }
        Modifier
            .graphicsLayer {
                val p = progress.value
                val s = 1f - (1f - pressScale) * p
                scaleX = s
                scaleY = s
            }
            .drawWithContent {
                val p = progress.value
                if (p > 0.01f) {
                    val center = state.position
                    val radius = size.maxDimension * 0.9f
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(
                                latestGlow.copy(alpha = 0.30f * p),
                                latestGlow.copy(alpha = 0.10f * p),
                                Color.Transparent,
                            ),
                            center = center,
                            radius = radius,
                        ),
                        blendMode = BlendMode.Plus,
                    )
                }
                drawContent()
            }
            .pointerInput(latestEnabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    var activated = pressDelayMs <= 0L
                    if (pressDelayMs > 0L) {
                        // 延迟窗口内：抬手或移动超过触摸阈值（滚动接管）就取消；超时仍按住才亮起。
                        val result = withTimeoutOrNull(pressDelayMs) {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                val change = event.changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) return@withTimeoutOrNull false
                                if ((change.position - down.position).getDistance() > touchSlop) {
                                    return@withTimeoutOrNull false
                                }
                            }
                            @Suppress("UNREACHABLE_CODE")
                            false
                        }
                        activated = result == null
                    }
                    if (!activated) return@awaitEachGesture
                    state.position = down.position
                    scope.launch {
                        progress.animateTo(1f, tween(durationMillis = 110))
                    }
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null || !change.pressed) break
                        if ((change.position - down.position).getDistance() > touchSlop * 1.5f) break
                    }
                    scope.launch {
                        progress.animateTo(0f, tween(durationMillis = 180))
                    }
                }
            }
    }
}

private class PressFeedbackState {
    var position: Offset = Offset.Zero
}