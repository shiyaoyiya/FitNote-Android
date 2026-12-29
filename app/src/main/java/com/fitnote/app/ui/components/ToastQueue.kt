package com.fitnote.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** 一条 Toast：#74。普通提示约 2.2s，带撤销约 5s。同 [tag] 的提示会替换掉队列里尚未显示的同类提示。 */
data class FitToast(
    val id: Long,
    val message: String,
    val durationMs: Long,
    val actionLabel: String? = null,
    val onAction: (() -> Unit)? = null,
    val tag: String? = null,
)

internal object ToastTiming {
    const val NORMAL_MS = 2200L
    const val UNDO_MS = 5000L

    /** 按已展示时间计算剩余时长，已暂停时不再扣减。 */
    fun remainingMs(durationMs: Long, elapsedMs: Long, paused: Boolean): Long {
        if (paused) return (durationMs - elapsedMs).coerceAtLeast(0L)
        return (durationMs - elapsedMs).coerceAtLeast(0L)
    }

    fun shouldDismiss(durationMs: Long, elapsedMs: Long, paused: Boolean): Boolean =
        !paused && elapsedMs >= durationMs
}

/** 全局 Toast 队列总线：多条按顺序显示、不重叠；由根部 [FitToastHost] 统一渲染。 */
object FitToastBus {
    private var nextId = 1L
    internal val queue = mutableStateListOf<FitToast>()

    fun show(
        message: String,
        durationMs: Long = ToastTiming.NORMAL_MS,
        actionLabel: String? = null,
        onAction: (() -> Unit)? = null,
        tag: String? = null,
    ) {
        if (message.isBlank()) return
        if (tag != null) queue.removeAll { it.tag == tag }
        queue.add(FitToast(nextId++, message, durationMs, actionLabel, onAction, tag))
    }

    fun showUndo(message: String, tag: String? = null, onUndo: () -> Unit) {
        show(message, ToastTiming.UNDO_MS, actionLabel = "撤销", onAction = onUndo, tag = tag)
    }

    internal fun removeFirst() {
        if (queue.isNotEmpty()) queue.removeAt(0)
    }

    internal fun clear() {
        queue.clear()
    }
}

@Composable
fun FitToastHost(modifier: Modifier = Modifier) {
    val queue = FitToastBus.queue
    val current = queue.firstOrNull()
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        androidx.compose.animation.AnimatedVisibility(
            visible = current != null,
            enter = fadeIn() + slideInVertically { it / 2 },
            exit = fadeOut() + slideOutVertically { it / 2 },
        ) {
            if (current != null) ToastCapsule(current)
        }
    }
}

@Composable
private fun ToastCapsule(toast: FitToast) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val bg = if (dark) Color(0xFFEDEDED) else Color(0xFF1B1B1F)
    val fg = if (dark) Color(0xFF161616) else Color.White
    var paused by remember(toast.id) { mutableStateOf(false) }
    var elapsed by remember(toast.id) { mutableStateOf(0L) }
    LaunchedEffect(toast.id) {
        elapsed = 0L
        while (elapsed < toast.durationMs) {
            delay(50)
            if (!paused) elapsed += 50
        }
        FitToastBus.removeFirst()
    }
    Row(
        Modifier
            .padding(start = 20.dp, end = 20.dp, bottom = 108.dp)
            .clip(RoundedCornerShape(50))
            .background(bg)
            .then(
                Modifier.pointerInput(toast.id) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        paused = true
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.none { it.pressed }) break
                        }
                        paused = false
                    }
                }
            )
            .padding(horizontal = 18.dp, vertical = 12.dp)
            .testTag("fit-toast"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(toast.message, color = fg, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium)
        if (toast.actionLabel != null && toast.onAction != null) {
            Text(
                text = toast.actionLabel,
                color = if (dark) Color(0xFF0066CC) else Color(0xFF7CCBFF),
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Button,
                    ) {
                        paused = true
                        toast.onAction.invoke()
                        FitToastBus.removeFirst()
                    }
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .testTag("fit-toast-action"),
            )
        }
    }
}