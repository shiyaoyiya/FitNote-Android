package com.fitnote.app.ui.components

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
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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

    Box(modifier, contentAlignment = Alignment.Center) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            StepperSideButton(
                glyph = "−",
                side = -1,
                enabled = value - step >= range.first,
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
    onStep: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnStep by rememberUpdatedState(onStep)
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
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.matchParentSize().clip(CircleShape).drawBehind { drawCircle(bg) })
        Text(glyph, color = fg, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    }
}
