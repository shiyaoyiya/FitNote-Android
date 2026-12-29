package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.calculateTargetValue
import androidx.compose.animation.core.spring
import androidx.compose.animation.splineBasedDecay
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitVerticalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.util.addPointerInputChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * FitNote 版滚筒选择器，几何、惯性吸附、刻度触感和三维弧度都照 mochi-compose 的
 * MochiWheelPicker / WheelGeometry 移植：中间一格由胶囊高亮，拖动时逐格震动，松手用临界阻尼弹簧
 * 吸附到最近一格。日期范围、提醒时间和月份选择共用这一套组件。
 */
@Immutable
data class FitWheelPickerColors(
    val content: Color,
    val disabledContent: Color,
    val selection: Color
)

@Composable
fun rememberFitWheelPickerColors(
    content: Color = MaterialTheme.colorScheme.onSurface,
    disabledContent: Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f),
    selection: Color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
): FitWheelPickerColors = remember(content, disabledContent, selection) {
    FitWheelPickerColors(content, disabledContent, selection)
}

private val LocalWheelGrouped = staticCompositionLocalOf { false }

private val FitWheelItemHeight = 36.dp
private const val FitWheelVisibleCount = 5

@Composable
fun FitWheelPicker(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    cyclic: Boolean = false,
    visibleCount: Int = FitWheelVisibleCount,
    itemHeight: Dp = FitWheelItemHeight,
    alignment: Alignment.Horizontal = Alignment.CenterHorizontally,
    disabled: (Int) -> Boolean = { false },
    colors: FitWheelPickerColors = rememberFitWheelPickerColors(),
    textStyle: TextStyle = MaterialTheme.typography.bodyLarge.copy(
        fontSize = 20.sp,
        lineHeight = 25.sp,
        fontWeight = FontWeight.Medium
    )
) {
    val grouped = LocalWheelGrouped.current
    val height = itemHeight * visibleCount
    Box(
        modifier
            .height(height)
            .then(if (grouped) Modifier else Modifier.fitWheelSelection(colors.selection, itemHeight))
    ) {
        WheelColumn(
            items = items,
            selectedIndex = selectedIndex,
            onSelectedIndexChange = onSelectedIndexChange,
            cyclic = cyclic,
            visibleCount = visibleCount,
            itemHeight = itemHeight,
            alignment = alignment,
            disabled = disabled,
            colors = colors,
            textStyle = textStyle,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

/**
 * 多列并排共用中间一条胶囊高亮。各列需要传相同的 itemHeight / visibleCount。
 */
@Composable
fun FitWheelPickerGroup(
    modifier: Modifier = Modifier,
    itemHeight: Dp = FitWheelItemHeight,
    colors: FitWheelPickerColors = rememberFitWheelPickerColors(),
    content: @Composable RowScope.() -> Unit
) {
    Box(modifier.fitWheelSelection(colors.selection, itemHeight)) {
        CompositionLocalProvider(LocalWheelGrouped provides true) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

private fun Modifier.fitWheelSelection(color: Color, itemHeight: Dp): Modifier = drawWithCache {
    val h = itemHeight.toPx()
    val rect = Rect(0f, (size.height - h) / 2f, size.width, (size.height + h) / 2f)
    val r = h / 2f
    val path = Path().apply {
        addRoundRect(RoundRect(rect, CornerRadius(r, r)))
    }
    onDrawBehind { drawPath(path, color) }
}

@Composable
private fun WheelColumn(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    cyclic: Boolean,
    visibleCount: Int,
    itemHeight: Dp,
    alignment: Alignment.Horizontal,
    disabled: (Int) -> Boolean,
    colors: FitWheelPickerColors,
    textStyle: TextStyle,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val itemPx = with(density) { itemHeight.toPx() }
    val count = items.size
    val safeVisibleCount = visibleCount.coerceAtLeast(1)
    val heightPx = itemPx * safeVisibleCount
    val radius = WheelGeometry.radius(heightPx)
    val camDistance = 6f * density.density * 72f
    val initialIndex = if (count > 0) selectedIndex.coerceIn(0, count - 1) else 0
    val offset = remember { Animatable(WheelGeometry.offsetFor(initialIndex, 0f, itemPx, count, cyclic)) }
    var dragging by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val haptics = rememberFitHaptics()
    val onChange by rememberUpdatedState(onSelectedIndexChange)
    val currentSelected by rememberUpdatedState(selectedIndex)
    val lastTick = remember(itemPx, count, cyclic) {
        intArrayOf(
            if (count > 0 && itemPx > 0f) {
                WheelGeometry.hapticIndex(offset.value, itemPx, count, cyclic, Int.MIN_VALUE)
            } else 0
        )
    }

    fun checkHaptic(cur: Float) {
        if (count <= 0 || itemPx <= 0f) return
        val next = WheelGeometry.hapticIndex(cur, itemPx, count, cyclic, lastTick[0])
        if (next != lastTick[0]) {
            lastTick[0] = next
            haptics.tick()
        }
    }

    fun settledIndex(): Int {
        if (count <= 0 || itemPx <= 0f) return 0
        val c = WheelGeometry.centerIndex(offset.value, itemPx)
        return if (cyclic) WheelGeometry.wrap(c, count) else c.coerceIn(0, count - 1)
    }

    suspend fun notifySettled() {
        val i = settledIndex()
        if (i != currentSelected) {
            onChange(i)
            withFrameNanos { }
            if (!dragging && !offset.isRunning && count > 0) {
                val accepted = currentSelected.coerceIn(0, count - 1)
                if (settledIndex() != accepted) {
                    val back = WheelGeometry.offsetFor(accepted, offset.value, itemPx, count, cyclic)
                    offset.animateTo(back, FitWheelSettleSpring) { checkHaptic(value) }
                }
            }
        }
    }

    suspend fun settle(velocity: Float) {
        if (count <= 0 || itemPx <= 0f) return
        val max = WheelGeometry.maxOffset(count, itemPx)
        val cur = offset.value
        val decay = splineBasedDecay<Float>(density)
        val target = decay.calculateTargetValue(cur, velocity)
        val snapped = WheelGeometry.snap(target, itemPx, count, cyclic)
        val effectiveVelocity = if (!cyclic && (snapped <= 0f || snapped >= max)) {
            when {
                cur <= 0f && velocity < 0f -> 0f
                cur >= max && velocity > 0f -> 0f
                snapped <= 0f && velocity < 0f -> velocity.coerceAtLeast(-FitWheelSettleOmega * abs(snapped - cur))
                snapped >= max && velocity > 0f -> velocity.coerceAtMost(FitWheelSettleOmega * abs(snapped - cur))
                else -> velocity
            }
        } else velocity
        offset.animateTo(snapped, FitWheelSettleSpring, initialVelocity = effectiveVelocity) {
            checkHaptic(value)
        }
        notifySettled()
    }

    LaunchedEffect(selectedIndex, count, cyclic, itemPx) {
        if (dragging || count <= 0 || itemPx <= 0f) return@LaunchedEffect
        val clampedSelected = selectedIndex.coerceIn(0, count - 1)
        val target = WheelGeometry.offsetFor(clampedSelected, offset.value, itemPx, count, cyclic)
        if (abs(offset.value - target) < 0.5f && !offset.isRunning) return@LaunchedEffect
        offset.animateTo(target, FitWheelSettleSpring) { checkHaptic(value) }
    }

    val gestureModifier = if (count > 0 && itemPx > 0f) {
        Modifier.pointerInput(count, cyclic, itemPx) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val wasMoving = offset.isRunning
                if (wasMoving) scope.launch(start = CoroutineStart.UNDISPATCHED) { offset.stop() }
                dragging = true
                var settled = false
                var dragChannel: Channel<Float>? = null
                var dragJob: Job? = null
                try {
                    val tracker = VelocityTracker()
                    tracker.addPointerInputChange(down)
                    var raw = offset.value
                    val max = WheelGeometry.maxOffset(count, itemPx)
                    fun apply(dy: Float) {
                        raw -= dy
                        val v = if (cyclic) raw else WheelGeometry.rubberBand(raw, 0f, max, heightPx / 2f)
                        checkHaptic(v)
                        val ch = dragChannel ?: Channel<Float>(Channel.CONFLATED).also { c ->
                            dragChannel = c
                            dragJob = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                                for (next in c) offset.snapTo(next)
                            }
                        }
                        ch.trySend(v)
                    }
                    val start = awaitVerticalTouchSlopOrCancellation(down.id) { ch, over ->
                        ch.consume()
                        apply(over)
                    }
                    if (start == null) {
                        dragging = false
                        settled = true
                        dragChannel?.close()
                        val job = dragJob
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        val tapped = up != null && up.changedToUpIgnoreConsumed() && !up.isConsumed && !wasMoving
                        scope.launch {
                            job?.join()
                            if (tapped) {
                                val d = WheelGeometry.tapDelta(down.position.y - size.height / 2f, radius, itemPx)
                                val c = WheelGeometry.centerIndex(offset.value, itemPx)
                                val target = c + d
                                val ok = cyclic || target in 0 until count
                                if (d != 0 && ok) {
                                    offset.animateTo(target * itemPx, FitWheelSettleSpring) { checkHaptic(value) }
                                    notifySettled()
                                    return@launch
                                }
                            }
                            settle(0f)
                        }
                        return@awaitEachGesture
                    }
                    tracker.addPointerInputChange(start)
                    val released = verticalDrag(start.id) { ch ->
                        tracker.addPointerInputChange(ch)
                        val dy = ch.positionChange().y
                        apply(dy)
                        ch.consume()
                    }
                    if (released) {
                        currentEvent.changes.firstOrNull { it.changedToUpIgnoreConsumed() }?.let { up ->
                            tracker.addPointerInputChange(up)
                            val dy = up.positionChange().y
                            if (dy != 0f) apply(dy)
                        }
                    }
                    dragging = false
                    settled = true
                    dragChannel?.close()
                    val job = dragJob
                    val v = if (released) -tracker.calculateVelocity().y else 0f
                    scope.launch {
                        job?.join()
                        settle(v)
                    }
                } finally {
                    dragging = false
                    dragChannel?.close()
                    if (!settled) {
                        val job = dragJob
                        scope.launch {
                            job?.join()
                            settle(0f)
                        }
                    }
                }
            }
        }
    } else Modifier

    Box(
        modifier
            .height(itemHeight * safeVisibleCount)
            .clipToBounds()
            .semantics { contentDescription = items.getOrNull(selectedIndex) ?: "" }
            .then(gestureModifier)
    ) {
        if (count > 0 && itemPx > 0f) {
            WheelItems(
                items = items,
                count = count,
                cyclic = cyclic,
                safeVisibleCount = safeVisibleCount,
                itemHeight = itemHeight,
                itemPx = itemPx,
                radius = radius,
                camDistance = camDistance,
                alignment = alignment,
                disabled = disabled,
                colors = colors,
                textStyle = textStyle,
                offsetProvider = { offset.value }
            )
        }
    }
}

@Composable
private fun WheelItems(
    items: List<String>,
    count: Int,
    cyclic: Boolean,
    safeVisibleCount: Int,
    itemHeight: Dp,
    itemPx: Float,
    radius: Float,
    camDistance: Float,
    alignment: Alignment.Horizontal,
    disabled: (Int) -> Boolean,
    colors: FitWheelPickerColors,
    textStyle: TextStyle,
    offsetProvider: () -> Float
) {
    val span = remember(safeVisibleCount) { floor(safeVisibleCount * 0.5f * WheelGeometry.HalfPi + 0.5f).toInt() }
    val slotCount = span * 2 + 1
    val center by remember(itemPx) { derivedStateOf { WheelGeometry.centerIndex(offsetProvider(), itemPx) } }
    val boxAlignment = when (alignment) {
        Alignment.Start -> Alignment.CenterStart
        Alignment.End -> Alignment.CenterEnd
        else -> Alignment.Center
    }
    val indices = remember(slotCount) { IntArray(slotCount) }
    var activeCount = 0
    for (idx in center - span..center + span) {
        if (!cyclic && idx !in 0 until count) continue
        indices[activeCount++] = idx
    }
    val snapshotCount = activeCount
    Layout(
        content = {
            for (k in 0 until snapshotCount) {
                val idx = indices[k]
                val item = WheelGeometry.wrap(idx, count)
                key(WheelGeometry.wrap(idx, slotCount)) {
                    Box(
                        Modifier.fillMaxWidth().height(itemHeight).padding(horizontal = 6.dp),
                        contentAlignment = boxAlignment
                    ) {
                        Text(
                            text = items[item],
                            style = textStyle,
                            color = if (disabled(item)) colors.disabledContent else colors.content,
                            maxLines = 1,
                            overflow = TextOverflow.Clip
                        )
                    }
                }
            }
        },
        modifier = Modifier.fillMaxWidth().height(itemHeight * safeVisibleCount)
    ) { measurables, constraints ->
        val itemH = itemHeight.roundToPx().coerceAtLeast(1)
        val childConstraints = Constraints.fixed(constraints.maxWidth, itemH)
        val placeables = measurables.map { it.measure(childConstraints) }
        val totalH = constraints.maxHeight
        val centerY = (totalH - itemH) / 2
        layout(constraints.maxWidth, totalH) {
            val curOffset = offsetProvider()
            val n = minOf(placeables.size, snapshotCount)
            for (k in 0 until n) {
                val delta = indices[k] * itemPx - curOffset
                val theta = if (radius > 0f) delta / radius else WheelGeometry.HalfPi
                if (abs(theta) >= WheelGeometry.HalfPi) continue
                if (abs(delta) < 0.01f) {
                    placeables[k].place(0, centerY)
                } else {
                    placeables[k].placeWithLayer(0, centerY) {
                        applyWheelTransform(delta, radius, camDistance)
                    }
                }
            }
        }
    }
}

private const val FitWheelSettleStiffness = 180f
private val FitWheelSettleOmega = kotlin.math.sqrt(FitWheelSettleStiffness)
private val FitWheelSettleSpring = spring<Float>(
    dampingRatio = 1f,
    stiffness = FitWheelSettleStiffness,
    visibilityThreshold = 0.5f
)

internal object WheelGeometry {
    val HalfPi: Float = (PI / 2.0).toFloat()

    fun centerIndex(offset: Float, itemPx: Float): Int = if (itemPx <= 0f) 0 else (offset / itemPx).roundToInt()
    fun wrap(index: Int, count: Int): Int = if (count <= 0) 0 else ((index % count) + count) % count
    fun maxOffset(count: Int, itemPx: Float): Float = if (itemPx <= 0f) 0f else ((count - 1).coerceAtLeast(0)) * itemPx

    fun snap(target: Float, itemPx: Float, count: Int, cyclic: Boolean): Float {
        if (itemPx <= 0f || count <= 0) return 0f
        val i = (target / itemPx).roundToInt()
        val clamped = if (cyclic) i else i.coerceIn(0, count - 1)
        return clamped * itemPx
    }

    fun offsetFor(index: Int, current: Float, itemPx: Float, count: Int, cyclic: Boolean): Float {
        if (itemPx <= 0f) return 0f
        if (!cyclic || count <= 0) return index * itemPx
        val wrapped = wrap(index, count)
        val c = centerIndex(current, itemPx)
        val base = c - wrap(c, count)
        var best = base + wrapped
        for (k in -1..1) {
            val cand = base + k * count + wrapped
            if (abs(cand - c) < abs(best - c)) best = cand
        }
        return best * itemPx
    }

    fun hapticIndex(offset: Float, itemPx: Float, count: Int, cyclic: Boolean, previous: Int): Int {
        if (count <= 0 || itemPx <= 0f) return 0
        val rawPos = offset / itemPx
        val pos = if (cyclic) rawPos else rawPos.coerceIn(0f, (count - 1).toFloat())
        val nearest = pos.roundToInt()
        if (previous == Int.MIN_VALUE) return nearest
        return if (nearest != previous && abs(pos - previous) >= 0.56f) nearest else previous
    }

    fun rubberBand(raw: Float, min: Float, max: Float, extentPx: Float): Float = when {
        raw < min -> min - band(min - raw, extentPx)
        raw > max -> max + band(raw - max, extentPx)
        else -> raw
    }

    private fun band(over: Float, extent: Float): Float {
        if (extent <= 0f) return 0f
        val c = 0.55f
        return (1f - 1f / (over * c / extent + 1f)) * extent
    }

    fun radius(visibleHeightPx: Float): Float = visibleHeightPx / 2f

    fun tapDelta(yFromCenter: Float, radiusPx: Float, itemPx: Float): Int {
        if (radiusPx <= 0f || itemPx <= 0f) return 0
        val s = (yFromCenter / radiusPx).coerceIn(-0.999f, 0.999f)
        val arc = asin(s) * radiusPx
        return (arc / itemPx).roundToInt()
    }
}

private fun GraphicsLayerScope.applyWheelTransform(deltaPx: Float, radiusPx: Float, camDistance: Float) {
    if (radiusPx <= 0f) {
        alpha = 0f
        return
    }
    val theta = deltaPx / radiusPx
    if (abs(theta) >= WheelGeometry.HalfPi) {
        alpha = 0f
        return
    }
    val c = cos(theta)
    translationY = radiusPx * sin(theta)
    rotationX = -(theta * 180.0 / PI).toFloat()
    val s = 0.9f + 0.1f * c
    scaleX = s
    scaleY = s
    alpha = (0.25f + 0.75f * c * c).coerceIn(0f, 1f)
    cameraDistance = camDistance
}