package com.fitnote.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * 通用步进器（#75）：− / 数值 / ＋，支持步长、范围、长按连续调整（先慢后快）。
 * 按下任一侧按钮时，按钮与中间数值之间出现「融球颈」连接（仅在按压时出现，松开断开）。
 */
@Composable
fun GlassStepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    range: IntRange,
    modifier: Modifier = Modifier,
    step: Int = 1,
    testTagPrefix: String = "stepper",
    minusTag: String = "$testTagPrefix-minus",
    plusTag: String = "$testTagPrefix-plus",
    valueTag: String = "$testTagPrefix-value",
    content: (@Composable (Int) -> Unit)? = null,
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotionEnabled.current
    // -1 = 左侧按下，+1 = 右侧按下，0 = 无
    var pressedSide by remember { mutableStateOf(0) }
    val neckProgress by animateFloatAsState(
        targetValue = if (pressedSide != 0) 1f else 0f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
        label = "stepperNeck",
    )

    Box(modifier, contentAlignment = Alignment.Center) {
        // 融球颈：按压时从按下的按钮向中间数值延伸并加粗。
        if (motion) {
            Canvas(Modifier.matchParentSize()) {
                if (neckProgress > 0.01f) {
                    val p = neckProgress
                    val neckW = size.width * 0.22f * p
                    val neckH = size.height * 0.36f * p
                    val panel = size.width * 0.22f // 中间数值区宽度占比
                    val centerX = if (pressedSide < 0) {
                        (size.width - panel) / 2f - neckW / 2f + 2.dp.toPx()
                    } else {
                        (size.width + panel) / 2f + neckW / 2f - 2.dp.toPx()
                    }
                    drawRoundRect(
                        color = colors.primary.copy(alpha = 0.55f * p),
                        topLeft = Offset(centerX - neckW / 2f, (size.height - neckH) / 2f),
                        size = Size(neckW, neckH),
                        cornerRadius = CornerRadius(neckH / 2f, neckH / 2f),
                    )
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            StepperSideButton(
                glyph = "−",
                side = -1,
                enabled = value - step >= range.first,
                onPressedChange = { down -> pressedSide = if (down) -1 else 0 },
                onStep = {
                    val next = (value - step).coerceAtLeast(range.first)
                    if (next != value) onValueChange(next)
                },
                modifier = Modifier.testTag(minusTag),
            )
            Box(
                Modifier
                    .widthIn(min = 44.dp)
                    .padding(horizontal = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (content != null) {
                    content(value)
                } else {
                    RollingNumberText(
                        value = value.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = colors.onSurface,
                        modifier = Modifier.testTag(valueTag).widthIn(min = 28.dp),
                    )
                }
            }
            StepperSideButton(
                glyph = "＋",
                side = 1,
                enabled = value + step <= range.last,
                onPressedChange = { down -> pressedSide = if (down) 1 else 0 },
                onStep = {
                    val next = (value + step).coerceAtMost(range.last)
                    if (next != value) onValueChange(next)
                },
                modifier = Modifier.testTag(plusTag),
            )
        }
    }
}

@Composable
private fun StepperSideButton(
    glyph: String,
    side: Int,
    enabled: Boolean,
    onPressedChange: (Boolean) -> Unit,
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnStep by rememberUpdatedState(onStep)
    val latestPressed by rememberUpdatedState(onPressedChange)
    val bg = if (enabled) colors.primary.copy(alpha = 0.12f) else colors.surfaceVariant.copy(alpha = 0.35f)
    val fg = if (enabled) colors.primary else colors.onSurfaceVariant.copy(alpha = 0.45f)
    Box(
        modifier
            .size(38.dp)
            .clip(CircleShape)
            .semantics {
                role = Role.Button
                contentDescription = if (side < 0) "减少" else "增加"
                onClick { if (latestEnabled) latestOnStep(); true }
            }
            .pointerInput(side) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!latestEnabled) return@awaitEachGesture
                    latestPressed(true)
                    // 350ms 内抬手 = 单击一步；仍按住则进入长按连续调整（间隔逐渐缩短）。
                    val up = withTimeoutOrNull(350) { waitForUpOrCancellation() }
                    if (up != null) {
                        latestOnStep()
                    } else {
                        var interval = 120L
                        while (true) {
                            latestOnStep()
                            val stillDown = withTimeoutOrNull(interval) {
                                var pressed = true
                                while (pressed) {
                                    val event = awaitPointerEvent()
                                    pressed = event.changes.any { it.id == down.id && it.pressed }
                                }
                                false
                            }
                            if (stillDown != null) break
                            interval = (interval - 12L).coerceAtLeast(40L)
                        }
                    }
                    latestPressed(false)
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().clip(CircleShape).drawBehind { drawCircle(bg) })
        Text(glyph, color = fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
