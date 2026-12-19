package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/**
 * Shared state for long-press vertical drag reordering in a non-lazy vertical list (usually a
 * LazyColumn with `Modifier.animateItem()` on the non-dragged items).
 *
 * Unlike a fixed-row-height implementation, it uses each item's measured height, so lists with
 * cards of different heights swap exactly when the dragged card's center crosses its neighbour.
 */
@Stable
class DragReorderState internal constructor(
    private val spacingPx: Float,
    private val fallbackItemHeightPx: Float
) {
    val order = mutableStateListOf<String>()
    private val heights = mutableMapOf<String, Int>()

    var draggingId by mutableStateOf<String?>(null)
        private set
    var dragOffsetY by mutableFloatStateOf(0f)
        private set
    private var draggedHeightPx = 0f

    fun sync(keys: List<String>) {
        if (draggingId != null) return
        val same = order.size == keys.size && order.indices.all { order[it] == keys[it] }
        if (!same) {
            order.clear()
            order.addAll(keys)
        }
    }

    internal fun recordHeight(id: String, height: Int) {
        if (height > 0) heights[id] = height
    }

    internal fun start(id: String) {
        draggingId = id
        dragOffsetY = 0f
        draggedHeightPx = (heights[id] ?: fallbackItemHeightPx.toInt()).toFloat()
    }

    internal fun dragBy(deltaY: Float) {
        val id = draggingId ?: return
        dragOffsetY += deltaY
        var from = order.indexOf(id)
        if (from < 0) return
        while (from < order.lastIndex) {
            val nextId = order[from + 1]
            val nextH = (heights[nextId] ?: fallbackItemHeightPx.toInt()).toFloat()
            val threshold = draggedHeightPx / 2f + spacingPx + nextH / 2f
            if (dragOffsetY > threshold) {
                order.removeAt(from)
                order.add(from + 1, id)
                dragOffsetY -= draggedHeightPx + spacingPx
                from += 1
            } else {
                break
            }
        }
        while (from > 0) {
            val prevId = order[from - 1]
            val prevH = (heights[prevId] ?: fallbackItemHeightPx.toInt()).toFloat()
            val threshold = draggedHeightPx / 2f + spacingPx + prevH / 2f
            if (dragOffsetY < -threshold) {
                order.removeAt(from)
                order.add(from - 1, id)
                dragOffsetY += prevH + spacingPx
                from -= 1
            } else {
                break
            }
        }
    }

    internal fun finish(): List<String> {
        draggingId = null
        dragOffsetY = 0f
        return order.toList()
    }
}

@Composable
fun rememberDragReorderState(
    keys: List<String>,
    spacingPx: Float,
    fallbackItemHeightPx: Float
): DragReorderState {
    val state = remember(spacingPx, fallbackItemHeightPx) {
        DragReorderState(spacingPx, fallbackItemHeightPx).also { it.order.addAll(keys) }
    }
    LaunchedEffect(keys) { state.sync(keys) }
    return state
}

/**
 * Row/card wrapper that supports both:
 *  - swipe left to reveal a destructive action button (and tap the card to close it when open);
 *  - long-press anywhere on the card to lift and drag-reorder it vertically.
 *
 * The drag gesture is attached innermost so it wins over horizontal swipe once the long press
 * fires; horizontal swipes past touch slop cancel the pending long press, so both gestures coexist.
 * Item height is measured automatically and fed to [DragReorderState] for smooth swaps.
 */
@Composable
fun SwipeRevealDraggableCard(
    id: String,
    dragState: DragReorderState,
    revealed: Boolean,
    onRevealChange: (Boolean) -> Unit,
    onDeleteClick: () -> Unit,
    onDragFinished: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = 18.dp,
    actionWidth: Dp = 88.dp,
    actionLabel: String = "删除",
    actionModifier: Modifier = Modifier,
    swipeEnabled: Boolean = true,
    dragEnabled: Boolean = true,
    onClick: (() -> Unit)? = null,
    onSwipeStart: () -> Unit = {},
    onDragStart: () -> Unit = {},
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val actionWidthPx = with(density) { actionWidth.toPx() }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val swipeSpring = remember { spring(dampingRatio = 0.78f, stiffness = 420f, visibilityThreshold = 0.5f) }
    var swiping by remember(id) { mutableStateOf(false) }
    var dragX by remember(id) { mutableFloatStateOf(0f) }
    val restX = remember(id) { Animatable(if (revealed) -actionWidthPx else 0f) }
    LaunchedEffect(revealed, actionWidthPx) {
        restX.animateTo(if (revealed) -actionWidthPx else 0f, swipeSpring)
    }
    val isDragging = dragState.draggingId == id
    val dragScale by animateFloatAsState(
        targetValue = if (isDragging) 1.02f else 1f,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 520f),
        label = "templateDragScale"
    )
    val dragShadowElevation = with(density) { 18.dp.toPx() }
    val offsetX = if (swiping) dragX else restX.value
    val showAction = revealed || swiping || restX.value < -0.5f
    val errorColor = MaterialTheme.colorScheme.error

    Box(
        modifier
            .zIndex(if (isDragging) 1f else 0f)
            .onGloballyPositioned { dragState.recordHeight(id, it.size.height) }
    ) {
        // Destructive action revealed behind the right edge of the card as a red-tinted liquid
        // glass capsule (vibrancy + blur + lens + bright rim) instead of a flat solid block.
        if (showAction) {
            Box(Modifier.matchParentSize(), contentAlignment = Alignment.CenterEnd) {
                val actionShape = RoundedCornerShape(cornerRadius)
                Box(
                    Modifier
                        .fillMaxHeight()
                        .width(actionWidth)
                        .padding(start = 4.dp, top = 1.dp, bottom = 1.dp)
                        .fitLiquidGlassSurface(
                            shape = actionShape,
                            blurRadius = 4.dp,
                            refractionHeight = 16.dp,
                            refractionAmount = 24.dp,
                            depthEffect = true,
                            chromaticAberration = true,
                            surfaceColor = errorColor.copy(alpha = 0.55f),
                            shadowRadius = 12.dp,
                            shadowOffsetY = 3.dp
                        )
                        .then(
                            if (revealed) {
                                Modifier
                                    .clip(actionShape)
                                    .clickable(role = Role.Button, onClick = onDeleteClick)
                                    .semantics { contentDescription = actionLabel }
                                    .then(actionModifier)
                            } else {
                                Modifier.clip(actionShape)
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Text(actionLabel, color = Color.White, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Foreground card: translates horizontally while swiping and vertically while dragging.
        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.clip(RoundedCornerShape(cornerRadius)) else Modifier
                )
                .graphicsLayer {
                    translationX = offsetX
                    translationY = if (isDragging) dragState.dragOffsetY else 0f
                    // 长按拖起时卡片轻微放大并投下阴影，明确“已经拿起来了”。
                    scaleX = dragScale
                    scaleY = dragScale
                    if (dragScale > 1.001f) {
                        shape = RoundedCornerShape(cornerRadius)
                        shadowElevation = dragShadowElevation
                    }
                }
                .then(
                    if (onClick != null) {
                        Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            role = Role.Button
                        ) {
                            if (revealed) onRevealChange(false) else onClick()
                        }
                    } else {
                        Modifier
                    }
                )
                .pointerInput(id, actionWidthPx, revealed, swipeEnabled) {
                    if (!swipeEnabled) return@pointerInput
                    val initial = if (revealed) -actionWidthPx else 0f
                    var raw = initial
                    fun settle() {
                        val open = raw <= -actionWidthPx * 0.42f
                        val target = if (open) -actionWidthPx else 0f
                        scope.launch {
                            restX.snapTo(raw)
                            swiping = false
                            if (open == revealed) {
                                restX.animateTo(target, swipeSpring)
                            } else {
                                onRevealChange(open)
                            }
                        }
                    }
                    detectHorizontalDragGestures(
                        onDragStart = {
                            swiping = true
                            raw = initial
                            dragX = initial
                            onSwipeStart()
                        },
                        onHorizontalDrag = { change, dragAmount ->
                            change.consume()
                            raw = (raw + dragAmount).coerceIn(-actionWidthPx, 0f)
                            dragX = raw
                        },
                        onDragEnd = { settle() },
                        onDragCancel = { settle() }
                    )
                }
                .pointerInput(id, dragEnabled) {
                    if (!dragEnabled) return@pointerInput
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDragStart()
                            dragState.start(id)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            dragState.dragBy(dragAmount.y)
                        },
                        onDragEnd = { onDragFinished(dragState.finish()) },
                        onDragCancel = { onDragFinished(dragState.finish()) }
                    )
                }
        ) {
            content()
        }
    }
}