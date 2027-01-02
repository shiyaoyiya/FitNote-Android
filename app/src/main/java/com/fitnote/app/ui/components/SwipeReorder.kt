package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared state for long-press vertical drag reordering in a non-lazy vertical list.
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
                // 换位后被拖卡片的新槽位向下移动了「下一张卡的高度 + 间距」，
                // 偏移量要减去同样的距离，视觉位置才能继续贴在手指上（此前误减了自身高度，
                // 高低卡片混排时会一次跳出 (下一张高度 - 自身高度) 的距离）。
                dragOffsetY -= nextH + spacingPx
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
 * Non-lazy reorderable column whose cards support both:
 *  - swipe left to reveal a destructive action button (and tap the card to close it when open);
 *  - long-press anywhere on the card to lift and drag-reorder it vertically.
 *
 * Items are absolutely positioned from measured heights and kept in `key(id)` groups, so a drag
 * gesture is never torn down mid-flight when the order changes (the old Column-based version lost
 * its pointer handler after the first swap and snapped back). The lifted card shares the exact
 * treatment of the stats "部位压力状态" rows: same corner radius, ~1.8% scale, soft shadow and a
 * solid rounded backdrop — never a rectangular block. Cards glide elastically into their new slots,
 * and dragging near the top/bottom edge of [viewportCoordinates] auto-scrolls [scrollState].
 */
@Composable
fun SwipeDragReorderColumn(
    keys: List<String>,
    onDragFinished: (List<String>) -> Unit,
    onDeleteClick: (String) -> Unit,
    modifier: Modifier = Modifier,
    state: DragReorderState? = null,
    spacing: Dp = 10.dp,
    cornerRadius: Dp = 18.dp,
    actionWidth: Dp = 88.dp,
    actionLabel: String = "删除",
    // 设为 false 时彻底关闭左滑露出删除按钮（连手势都不挂），只保留长按拖动排序。
    swipeEnabled: Boolean = true,
    fallbackItemHeight: Dp = 72.dp,
    scrollState: ScrollState? = null,
    viewportCoordinates: LayoutCoordinates? = null,
    itemModifier: (String) -> Modifier = { Modifier },
    onItemPlaced: ((String, androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    actionModifier: (String) -> Modifier = { Modifier },
    onClick: ((String) -> Unit)? = null,
    onDragStart: (String) -> Unit = {},
    renderLimit: Int = Int.MAX_VALUE,
    content: @Composable (String) -> Unit
) {
    val density = LocalDensity.current
    val spacingPx = with(density) { spacing.toPx() }
    val fallbackPx = with(density) { fallbackItemHeight.roundToPx() }
    // 调用方可传入自己的 state，以便异步落库被拒绝时用 sync(keys) 把顺序回滚到事实列表。
    val dragState = state ?: rememberDragReorderState(keys, spacingPx, fallbackPx.toFloat())
    var revealedId by remember { mutableStateOf<String?>(null) }
    val rowHeights: SnapshotStateMap<String, Int> = remember { mutableStateMapOf() }
    val cardShape = RoundedCornerShape(cornerRadius)
    val liftSurface = MaterialTheme.colorScheme.surface
    var pointerRootY by remember { mutableFloatStateOf(Float.NaN) }

    val order = dragState.order.toList()
    val tops = HashMap<String, Int>(order.size)
    var acc = 0f
    order.forEach { id ->
        tops[id] = acc.roundToInt()
        acc += (rowHeights[id] ?: fallbackPx).toFloat() + spacingPx
    }
    val totalHeightPx = if (order.isEmpty()) 0f else (acc - spacingPx).coerceAtLeast(0f)
    val totalHeight = with(density) { totalHeightPx.toDp() }

    // Edge auto-scroll while a card is held near the top/bottom of the scroll viewport.
    val draggingId = dragState.draggingId
    LaunchedEffect(draggingId, scrollState, viewportCoordinates) {
        val scroller = scrollState ?: return@LaunchedEffect
        val viewport = viewportCoordinates ?: return@LaunchedEffect
        if (draggingId == null) return@LaunchedEffect
        val zonePx = with(density) { 96.dp.toPx() }
        val maxStepPx = with(density) { 14.dp.toPx() }
        while (true) {
            withFrameNanos { }
            val y = pointerRootY
            if (y.isNaN() || !viewport.isAttached) continue
            val bounds = viewport.boundsInRoot()
            if (bounds.height <= 0f) continue
            val topDepth = ((bounds.top + zonePx) - y) / zonePx
            val bottomDepth = (y - (bounds.bottom - zonePx)) / zonePx
            val step = when {
                topDepth > 0f && scroller.value > 0 -> -maxStepPx * topDepth.coerceIn(0f, 1f)
                bottomDepth > 0f -> maxStepPx * bottomDepth.coerceIn(0f, 1f)
                else -> 0f
            }
            if (step != 0f) {
                val consumed = scroller.scrollBy(step)
                if (consumed != 0f) dragState.dragBy(consumed)
            }
        }
    }

    Box(modifier.fillMaxWidth().height(totalHeight)) {
        order.forEachIndexed { index, id ->
            // 后台预组合时可先只组合前几张卡片，后续分帧补齐，避免待机一帧集中组合所有卡片。
            if (index >= renderLimit) return@forEachIndexed
            key(id) {
                val isDragging = dragState.draggingId == id
                val top = tops[id] ?: 0
                val slotY = remember { Animatable(top.toFloat()) }
                // 松手后第一帧的落点：记录手指最后停留的视觉位置（拖起时 top 会随换位变化，
                // 所以必须每帧刷新），松手当帧直接用它作起点，避免先用旧槽位画一帧造成跳闪。
                val lastDragY = remember { floatArrayOf(Float.NaN) }
                if (isDragging) {
                    lastDragY[0] = top + dragState.dragOffsetY
                }
                val slotValue = slotY.value
                val settlingFrom = if (!isDragging) lastDragY[0] else Float.NaN
                LaunchedEffect(isDragging, top) {
                    if (isDragging) return@LaunchedEffect
                    val from = lastDragY[0]
                    if (!from.isNaN()) {
                        if (abs(slotY.value - from) > 0.5f) slotY.snapTo(from)
                        lastDragY[0] = Float.NaN
                    }
                    slotY.animateTo(
                        top.toFloat(),
                        Motion.spec(Motion.Control, 0.5f)
                    )
                }
                val displayTop = when {
                    isDragging -> top + dragState.dragOffsetY
                    !settlingFrom.isNaN() -> settlingFrom
                    else -> slotValue
                }
                val lifted by animateFloatAsState(
                    targetValue = if (isDragging) 1f else 0f,
                    animationSpec = Motion.spec(Motion.Control, 0.001f),
                    label = "reorderLift"
                )
                val liftScale = 1f + 0.018f * lifted
                // 静止时 scale 恒为 1，不挂 graphicsLayer：避免每个模板卡片常驻一个 RenderNode 离屏层。
                val needsScaleLayer by remember { derivedStateOf { isDragging || lifted != 0f } }
                Box(
                    Modifier
                        .then(itemModifier(id))
                        .zIndex(if (isDragging) 1f else 0f)
                        .offset { IntOffset(0, displayTop.roundToInt()) }
                        .fillMaxWidth()
                        .then(
                            if (needsScaleLayer) {
                                Modifier.graphicsLayer {
                                    // 只做缩放：shape / shadowElevation 放在下面独立的底板层上。
                                    // 卡片内容自带阴影层，若外层再设 shadow+shape 会形成嵌套动态阴影层，
                                    // 松手动画时会闪黑并露出矩形底板。
                                    scaleX = liftScale
                                    scaleY = liftScale
                                }
                            } else Modifier
                        )
                        .onGloballyPositioned { coords ->
                            val h = coords.size.height
                            if (h > 0) {
                                if (rowHeights[id] != h) rowHeights[id] = h
                                dragState.recordHeight(id, h)
                                // 放在 offset 之后测量：得到的是卡片在屏幕上的真实落点，
                                // 而不是外层容器顶部（之前模板详情/预测性返回总是从列表最顶展开）。
                                onItemPlaced?.invoke(id, coords.boundsInRoot())
                            }
                        }
                ) {
                    // 抬起底板：独立的圆角投影 + 实心圆角表面，垫在卡片下方，与统计页“部位压力状态”
                    // 抬起观感一致，但不包裹卡片内容，因此不会干扰卡片自身的绘制层。
                    Box(
                        Modifier
                            .matchParentSize()
                            .shadow(
                                elevation = 18.dp * lifted,
                                shape = cardShape,
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.22f),
                                spotColor = Color.Black.copy(alpha = 0.22f)
                            )
                            .background(liftSurface.copy(alpha = 0.96f * lifted), cardShape)
                    )
                    ReorderItem(
                        id = id,
                        dragState = dragState,
                        revealed = swipeEnabled && revealedId == id,
                        swipeEnabled = swipeEnabled,
                        onRevealChange = { open ->
                            if (swipeEnabled) {
                                revealedId = if (open) id else if (revealedId == id) null else revealedId
                            }
                        },
                        onSwipeStart = {
                            if (swipeEnabled && revealedId != null && revealedId != id) revealedId = null
                        },
                        onDragStart = {
                            revealedId = null
                            onDragStart(id)
                        },
                        onDeleteClick = {
                            revealedId = null
                            onDeleteClick(id)
                        },
                        onDragFinished = onDragFinished,
                        onPointerRootY = { pointerRootY = it },
                        onClick = onClick?.let { cb -> { cb(id) } },
                        actionWidth = actionWidth,
                        cornerRadius = cornerRadius,
                        actionLabel = actionLabel,
                        actionModifier = actionModifier(id)
                    ) {
                        content(id)
                    }
                }
            }
        }
    }
}

/**
 * Single row inside [SwipeDragReorderColumn]: horizontal swipe-to-reveal plus the long-press drag
 * gesture. Vertical translation, scale, shadow and z-order are applied by the slot wrapper above.
 */
@Composable
private fun ReorderItem(
    id: String,
    dragState: DragReorderState,
    revealed: Boolean,
    swipeEnabled: Boolean,
    onRevealChange: (Boolean) -> Unit,
    onSwipeStart: () -> Unit,
    onDragStart: () -> Unit,
    onDeleteClick: () -> Unit,
    onDragFinished: (List<String>) -> Unit,
    onPointerRootY: (Float) -> Unit,
    actionWidth: Dp,
    cornerRadius: Dp,
    actionLabel: String,
    actionModifier: Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val actionWidthPx = with(density) { actionWidth.toPx() }
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val swipeSpring = remember { Motion.spec(Motion.Control, 0.5f) }
    var swiping by remember(id) { mutableStateOf(false) }
    var dragX by remember(id) { mutableFloatStateOf(0f) }
    val restX = remember(id) { Animatable(if (swipeEnabled && revealed) -actionWidthPx else 0f) }
    LaunchedEffect(revealed, actionWidthPx, swipeEnabled) {
        restX.animateTo(if (swipeEnabled && revealed) -actionWidthPx else 0f, swipeSpring)
    }
    val offsetX = if (!swipeEnabled) 0f else if (swiping) dragX else restX.value
    val showAction = swipeEnabled && (revealed || swiping || restX.value < -0.5f)
    val errorColor = MaterialTheme.colorScheme.error
    val coordsHolder = remember(id) { arrayOfNulls<LayoutCoordinates>(1) }

    Box(Modifier.fillMaxWidth()) {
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

        // Foreground card: translates horizontally while swiping; vertical lift is the slot's job.
        Box(
            Modifier
                .fillMaxWidth()
                .then(
                    if (onClick != null) Modifier.clip(RoundedCornerShape(cornerRadius)) else Modifier
                )
                .graphicsLayer {
                    translationX = offsetX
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
                .then(
                    if (swipeEnabled) {
                        Modifier.pointerInput(id, actionWidthPx, revealed) {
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
                    } else {
                        Modifier
                    }
                )
                .onGloballyPositioned { coordsHolder[0] = it }
                .pointerInput(id) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDragStart()
                            dragState.start(id)
                        },
                        onDrag = { change, dragAmount ->
                            change.consume()
                            val coords = coordsHolder[0]
                            if (coords != null && coords.isAttached) {
                                onPointerRootY(coords.localToRoot(change.position).y)
                            }
                            dragState.dragBy(dragAmount.y)
                        },
                        onDragEnd = {
                            onPointerRootY(Float.NaN)
                            onDragFinished(dragState.finish())
                        },
                        onDragCancel = {
                            onPointerRootY(Float.NaN)
                            onDragFinished(dragState.finish())
                        }
                    )
                }
        ) {
            content()
        }
    }
}