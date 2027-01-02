package com.fitnote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.rememberFitHaptics
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 玻璃质感调试页专用：照本地 mochi-compose「选择列表」里的 iOS 27 玻璃菜单复刻的下拉菜单
 * （浅灰胶囊触发 + 250dp 玻璃面板、按 Mochi 纯色按钮 → 玻璃菜单的 grow 动效），不引入 mochi 依赖。
 *
 * 复刻要点（数值来自 mochi 源码 DropdownMorph.kt / MenuList.kt / LiquidMenu）：
 * - 面板宽 250dp、圆角 32dp、上下 10dp 内边距、行高 42dp、左边距 28dp + 单选缩进 15dp（文字起点 43dp）；
 * - 对勾 20dp 在面板左侧（中心约 20dp），选中项不加高亮；按住项 22dp 内圆角高亮（面板 32dp - inset 10dp）；
 * - 打开 0.45s：openSpring = spring(400, 0.754)，按钮矩形直接长成面板（grow 路径），
 *   0→0.35 面板上盖按钮色纯色并淡出，内容 0.15→0.75 淡入；收起 0.5s：spring(420, 0.9) 缩回按钮。
 */
private val LabMenuWidth = 250.dp
private val LabMenuCorner = 32.dp
private val LabMenuInset = 10.dp
private val LabMenuRowHeight = 42.dp
private val LabMenuTextStart = 43.dp
private val LabMenuCheckStart = 10.dp
private val LabMenuGap = 8.dp
private val LabMenuMargin = 12.dp
private const val LabGrowOpenSeconds = 0.45f
private const val LabGrowCloseSeconds = 0.5f
private const val LabGrowSolidOut = 0.35f

private val LabEaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val LabEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

@Stable
class LabMochiMenuHostState {
    internal class Entry(
        val anchorWindow: Rect,
        val anchorCornerPx: Float,
        val items: List<String>
    )

    var selectedIndex by mutableIntStateOf(0)
        private set
    var visible by mutableStateOf(false)
        private set

    internal var entry by mutableStateOf<Entry?>(null)
        private set
    internal var closing by mutableStateOf(false)
        private set
    internal var openT by mutableFloatStateOf(0f)
        internal set
    internal var closeT by mutableFloatStateOf(0f)
        internal set
    internal var closeFromP by mutableFloatStateOf(1f)
        internal set
    internal var hoverIndex by mutableIntStateOf(-1)

    internal var originWindow by mutableStateOf(Offset.Zero)
    internal var anchorLocal by mutableStateOf(Rect.Zero)
    internal var cardLocal by mutableStateOf(Rect.Zero)
    internal var insetPx by mutableFloatStateOf(0f)
    internal var rowHeightPx by mutableFloatStateOf(0f)
    internal var items: List<String> = emptyList()

    internal var lastP: Float = 0f
    internal var triggerOriginWindow: Offset = Offset.Zero

    internal fun updateHost(origin: Offset) {
        if (originWindow != origin) originWindow = origin
    }

    /** 触发胶囊按下：展开菜单（若正在收起，从当前进度接着长）。 */
    internal fun pressOpen(anchorWindow: Rect, anchorCornerPx: Float, items: List<String>) {
        val seedP = if (closing) lastP.coerceIn(0f, 1f) else 0f
        val seedT = if (seedP > 0.001f) labOpenTimeForP(seedP) else 0f
        this.items = items
        triggerOriginWindow = anchorWindow.topLeft
        entry = Entry(anchorWindow, anchorCornerPx, items)
        closing = false
        closeT = 0f
        openT = seedT
        lastP = seedP
        visible = true
        hoverIndex = -1
    }

    /** 手指按住拖动时更新当前悬停行（返回悬停行下标，-1 表示不在任何行上）。 */
    internal fun updateFinger(windowPoint: Offset): Int {
        val local = windowPoint - originWindow
        val rect = cardLocal
        val rowH = rowHeightPx
        val idx = if (rect.width > 0f && rowH > 0f && local.x in rect.left..rect.right && local.y in rect.top..rect.bottom) {
            ((local.y - rect.top - insetPx) / rowH).toInt().coerceIn(0, items.size - 1)
        } else -1
        if (idx != hoverIndex) hoverIndex = idx
        return idx
    }

    internal fun setHover(index: Int) {
        if (hoverIndex != index) hoverIndex = index
    }

    /** 松手：落在某一行上 → 选中并收起；落在面板外 → 收起；落在面板内空隙或触发胶囊上 → 保持展开。 */
    internal fun releaseFinger(windowPoint: Offset?): Int {
        val hit = hoverIndex
        hoverIndex = -1
        if (hit in items.indices) {
            selectedIndex = hit
            dismiss()
            return hit
        }
        if (windowPoint != null) {
            val local = windowPoint - originWindow
            val rect = cardLocal
            val inCard = rect.width > 0f && local.x in rect.left..rect.right && local.y in rect.top..rect.bottom
            // 松手仍停在触发胶囊上（快速点按）：保持展开，等用户点选项或点外部。
            val anchor = entry?.anchorWindow
            val inAnchor = anchor != null && windowPoint.x in (anchor.left - 12f)..(anchor.right + 12f) &&
                windowPoint.y in (anchor.top - 12f)..(anchor.bottom + 12f)
            if (!inCard && !inAnchor) dismiss()
        }
        return -1
    }

    internal fun selectFromTap(index: Int) {
        if (index in items.indices) selectedIndex = index
        dismiss()
    }

    internal fun dismiss() {
        hoverIndex = -1
        if (entry == null || closing) return
        closeFromP = lastP.coerceIn(0f, 1f).let { if (it <= 0.001f) 1f else it }
        closeT = 0f
        closing = true
        visible = false
    }

    internal fun finishClose(e: Entry) {
        if (entry === e && !visible) {
            entry = null
            closing = false
            closeT = 0f
        }
    }
}

/**
 * Mochi 选择列表风格的触发胶囊（浅灰实底胶囊 + 文案 + 箭头，按下即开、按住滑选松手选中）。
 * 菜单面板由 [LabMochiMenuOverlayHost] 挂在本页根布局上绘制。
 */
@Composable
fun LabMochiDropdown(
    host: LabMochiMenuHostState,
    items: List<String>,
    label: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val haptics = rememberFitHaptics()
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "labMochiTriggerPress"
    )
    val arrow by animateFloatAsState(
        targetValue = if (host.visible) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 438f),
        label = "labMochiTriggerArrow"
    )
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    var cornerPx by remember { mutableFloatStateOf(0f) }

    val latestHaptics by rememberUpdatedState(haptics)
    Box(
        modifier.onGloballyPositioned {
            anchorWindow = it.boundsInWindow()
            cornerPx = it.size.height / 2f
        }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .graphicsLayer {
                    val s = 1f + 0.04f * press
                    scaleX = s
                    scaleY = s
                }
                .background(
                    if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EB),
                    RoundedCornerShape(percent = 50)
                )
                .pointerInput(host, items) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        try {
                            if (host.visible) {
                                host.dismiss()
                                down.consume()
                                while (true) {
                                    val e = awaitPointerEvent()
                                    e.changes.forEach { it.consume() }
                                    if (e.changes.all { !it.pressed }) break
                                }
                                return@awaitEachGesture
                            }
                            host.pressOpen(anchorWindow, cornerPx, items)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val picked = host.releaseFinger(anchorWindow.topLeft + change.position)
                                    if (picked >= 0) latestHaptics.confirm()
                                    change.consume()
                                    break
                                } else {
                                    val hovered = host.updateFinger(anchorWindow.topLeft + change.position)
                                    if (hovered >= 0) latestHaptics.tick()
                                    change.consume()
                                }
                            }
                        } finally {
                            pressed = false
                        }
                    }
                }
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                modifier = Modifier.weight(1f),
                color = colors.onSurface,
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = "⌄",
                color = colors.onSurface.copy(alpha = 0.72f),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer {
                    rotationZ = arrow
                    translationY = (-2).dp.toPx()
                }
            )
        }
    }
}

@Composable
fun LabMochiMenuOverlayHost(
    host: LabMochiMenuHostState,
    backdrop: Backdrop,
    modifier: Modifier = Modifier
) {
    val entry = host.entry ?: return
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val visible = host.visible
    val haptics = rememberFitHaptics()

    LaunchedEffect(entry, visible) {
        if (visible) {
            var t = host.openT
            var last = withFrameNanos { it }
            while (t < LabGrowOpenSeconds) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) * GlassDialogDebugMotion.timeScale
                    last = now
                    t = (t + dt).coerceAtMost(LabGrowOpenSeconds)
                    host.openT = t
                }
            }
        } else {
            var t = 0f
            host.closeT = 0f
            var last = withFrameNanos { it }
            while (t < LabGrowCloseSeconds) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) * GlassDialogDebugMotion.timeScale
                    last = now
                    t = (t + dt).coerceAtMost(LabGrowCloseSeconds)
                    host.closeT = t
                }
            }
            host.finishClose(entry)
        }
    }

    BackHandler(enabled = visible) { host.dismiss() }

    val solidColor = if (dark) Color(0xFF2C2C2E) else Color(0xFFE9E9EB)
    val hoverColor = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val cardCornerPx = with(density) { LabMenuCorner.toPx() }

    fun currentFrame(): LabGrowFrame = labGrowFrame(
        closing = host.closing,
        openT = host.openT,
        closeT = host.closeT,
        closeFromP = host.closeFromP,
        anchor = host.anchorLocal,
        anchorRadius = entry.anchorCornerPx,
        card = host.cardLocal,
        cardRadius = cardCornerPx
    )

    Box(
        modifier
            .fillMaxSize()
            .onGloballyPositioned { host.updateHost(it.positionInWindow()) }
    ) {
        if (visible) {
            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(entry) {
                        detectTapGestures(onTap = { host.dismiss() })
                    }
            )
        }
        SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
            val viewportW = constraints.maxWidth.toFloat()
            val viewportH = constraints.maxHeight.toFloat()
            val marginPx = with(density) { LabMenuMargin.toPx() }
            val gapPx = with(density) { LabMenuGap.toPx() }
            val insetPx = with(density) { LabMenuInset.toPx() }
            val rowHpx = with(density) { LabMenuRowHeight.toPx() }
            val cardW = min(with(density) { LabMenuWidth.toPx() }, viewportW - marginPx * 2f)
                .coerceAtLeast(with(density) { 160.dp.toPx() })
            val cardH = insetPx * 2f + rowHpx * entry.items.size

            val origin = host.originWindow
            val anchorLocal = Rect(
                entry.anchorWindow.left - origin.x,
                entry.anchorWindow.top - origin.y,
                entry.anchorWindow.right - origin.x,
                entry.anchorWindow.bottom - origin.y
            )
            var left = anchorLocal.left.coerceIn(marginPx, max(marginPx, viewportW - marginPx - cardW))
            var top = anchorLocal.bottom + gapPx
            if (top + cardH > viewportH - marginPx) {
                top = (anchorLocal.top - gapPx - cardH).coerceAtLeast(marginPx)
            }
            val cardRect = Rect(left, top, left + cardW, top + cardH)
            if (host.anchorLocal != anchorLocal) host.anchorLocal = anchorLocal
            if (host.cardLocal != cardRect) host.cardLocal = cardRect
            if (host.insetPx != insetPx) host.insetPx = insetPx
            if (host.rowHeightPx != rowHpx) host.rowHeightPx = rowHpx

            val frame = currentFrame()
            host.lastP = frame.p
            val glassW = frame.rect.width.roundToInt().coerceAtLeast(1)
            val glassH = frame.rect.height.roundToInt().coerceAtLeast(1)

            val blurPx = with(density) { 10.dp.toPx() }
            val lensHeightPx = with(density) { 12.dp.toPx() }
            val lensAmountPx = with(density) { 22.dp.toPx() }
            val glassModifier = Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = {
                    val f = currentFrame()
                    RoundedCornerShape(with(density) { f.radiusPx.toDp() })
                },
                effects = {
                    vibrancy()
                    blur(blurPx)
                    lens(refractionHeight = lensHeightPx, refractionAmount = lensAmountPx, depthEffect = true)
                },
                highlight = { Highlight.Default.copy(alpha = if (dark) 0.45f else 1f) },
                shadow = {
                    Shadow(
                        radius = 22.dp,
                        offset = DpOffset(0.dp, 8.dp),
                        color = Color.Black.copy(alpha = if (dark) 0.45f else 0.18f)
                    )
                },
                innerShadow = {
                    InnerShadow(
                        radius = 8.dp,
                        offset = DpOffset(0.dp, 1.dp),
                        color = Color.White.copy(alpha = if (dark) 0.08f else 0.48f)
                    )
                },
                onDrawSurface = {
                    drawRect(
                        if (dark) Color(0xFF2A2A2D).copy(alpha = 0.62f)
                        else Color.White.copy(alpha = 0.58f)
                    )
                },
                onDrawFront = {
                    val f = currentFrame()
                    val a = f.glyph
                    if (a > 0.01f) {
                        drawRoundRect(
                            color = solidColor.copy(alpha = a),
                            cornerRadius = CornerRadius(f.radiusPx, f.radiusPx)
                        )
                    }
                }
            )
            val glassPlaceable = subcompose("lab-mochi-menu-glass", {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = labSmooth01(0.02f, 0.14f, currentFrame().settled) }
                        .then(glassModifier)
                )
            }).first().measure(Constraints.fixed(glassW, glassH))

            val contentPlaceable = subcompose("lab-mochi-menu-content", {
                LabMochiMenuContent(
                    host = host,
                    items = entry.items,
                    hoverColor = hoverColor,
                    colors = colors,
                    cardCornerPx = cardCornerPx,
                    anchorCornerPx = entry.anchorCornerPx,
                    haptics = haptics
                )
            }).first().measure(Constraints.fixed(cardW.roundToInt(), cardH.roundToInt()))

            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(frame.rect.left.roundToInt(), frame.rect.top.roundToInt())
                contentPlaceable.place(cardRect.left.roundToInt(), cardRect.top.roundToInt())
            }
        }
    }
}

@Composable
private fun LabMochiMenuContent(
    host: LabMochiMenuHostState,
    items: List<String>,
    hoverColor: Color,
    colors: ColorScheme,
    cardCornerPx: Float,
    anchorCornerPx: Float,
    haptics: com.fitnote.app.ui.components.FitHaptics
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(LabMenuInset * 2 + LabMenuRowHeight * items.size)
            .graphicsLayer {
                val card = host.cardLocal
                if (card.width > 0f) {
                    val f = labGrowFrame(
                        closing = host.closing,
                        openT = host.openT,
                        closeT = host.closeT,
                        closeFromP = host.closeFromP,
                        anchor = host.anchorLocal,
                        anchorRadius = anchorCornerPx,
                        card = card,
                        cardRadius = cardCornerPx
                    )
                    alpha = f.reveal
                    scaleX = f.contentScale
                    scaleY = f.contentScale
                    translationX = f.rect.center.x - card.center.x
                    translationY = f.rect.center.y - card.center.y
                    transformOrigin = TransformOrigin.Center
                }
            }
    ) {
        Spacer(Modifier.height(LabMenuInset))
        items.forEachIndexed { index, label ->
            val hovered = host.hoverIndex == index
            val hoverAlpha by animateFloatAsState(
                targetValue = if (hovered) 1f else 0f,
                animationSpec = tween(durationMillis = 90),
                label = "labMochiMenuHover"
            )
            val selected = host.selectedIndex == index
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(LabMenuRowHeight)
                    .pointerInput(index, host.visible) {
                        if (!host.visible) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            host.setHover(index)
                            var up = false
                            while (true) {
                                val e = awaitPointerEvent()
                                val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                if (!c.pressed) {
                                    up = true
                                    c.consume()
                                    break
                                }
                                c.consume()
                            }
                            if (up) {
                                haptics.confirm()
                                host.selectFromTap(index)
                            }
                        }
                    }
            ) {
                // 按压高亮：22dp 内圆角（面板 32dp - inset 10dp），在按住的行上淡入
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = hoverAlpha }
                        .background(hoverColor, RoundedCornerShape(22.dp))
                )
                if (selected) {
                    LabCheckGlyph(
                        color = colors.onSurface,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = LabMenuCheckStart)
                            .size(20.dp)
                    )
                }
                Text(
                    text = label,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = LabMenuTextStart, end = 18.dp),
                    color = colors.onSurface,
                    style = TextStyle(
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(LabMenuInset))
    }
}

@Composable
private fun LabCheckGlyph(color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.minDimension
        val path = Path().apply {
            moveTo(w * 0.16f, w * 0.54f)
            lineTo(w * 0.40f, w * 0.78f)
            lineTo(w * 0.84f, w * 0.24f)
        }
        drawPath(
            path = path,
            color = color,
            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

// ---------- 复刻 mochi DropdownMorph.growOpen / growClose ----------

private class LabGrowFrame(
    val rect: Rect,
    val radiusPx: Float,
    val reveal: Float,
    val contentScale: Float,
    val glyph: Float,
    val settled: Float,
    val p: Float
)

private fun labSpring(stiffness: Float, ratio: Float, t: Float): Float {
    if (t <= 0f) return 0f
    val w = sqrt(stiffness)
    val zw = ratio * w
    val wd = w * sqrt(1f - ratio * ratio)
    return 1f - exp(-zw * t) * (cos(wd * t) + zw / wd * sin(wd * t))
}

private fun labOpenSpring(t: Float): Float = labSpring(400f, 0.754f, t)

private fun labOpenTimeForP(p: Float): Float {
    if (p <= 0f) return 0f
    if (p >= 0.999f) return LabGrowOpenSeconds
    var bestT = 0f
    var bestDiff = Float.MAX_VALUE
    val steps = 96
    for (i in 0..steps) {
        val t = LabGrowOpenSeconds * i / steps
        val v = labOpenSpring(t)
        val d = abs(v - p)
        if (d < bestDiff) {
            bestDiff = d
            bestT = t
        }
    }
    return bestT
}

private fun labSmooth01(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun labLerpRect(a: Rect, b: Rect, t: Float): Rect = Rect(
    a.left + (b.left - a.left) * t,
    a.top + (b.top - a.top) * t,
    a.right + (b.right - a.right) * t,
    a.bottom + (b.bottom - a.bottom) * t
)

private fun labGrowFrame(
    closing: Boolean,
    openT: Float,
    closeT: Float,
    closeFromP: Float,
    anchor: Rect,
    anchorRadius: Float,
    card: Rect,
    cardRadius: Float
): LabGrowFrame {
    val cardW = card.width.coerceAtLeast(1f)
    val cardH = card.height.coerceAtLeast(1f)
    if (cardW <= 1f || cardH <= 1f || anchor.width <= 0f) {
        return LabGrowFrame(card, 0f, 0f, 1f, 0f, 0f, 0f)
    }
    if (!closing) {
        val p = if (openT >= LabGrowOpenSeconds) 1f else labOpenSpring(openT.coerceAtLeast(0f))
        val pc = p.coerceIn(0f, 1f)
        val rect = labLerpRect(anchor, card, p)
        val rawRadius = anchorRadius + (cardRadius - anchorRadius) * pc
        val radius = min(rawRadius, min(rect.width, rect.height) / 2f).coerceAtLeast(0f)
        val reveal = labSmooth01(0.15f, 0.75f, pc)
        val glyph = 1f - labSmooth01(0f, LabGrowSolidOut, pc)
        return LabGrowFrame(
            rect = rect,
            radiusPx = radius,
            reveal = reveal,
            contentScale = (rect.width / cardW).coerceIn(0f, 1.2f),
            glyph = glyph,
            settled = pc,
            p = p
        )
    }
    val k = labSpring(420f, 0.9f, closeT.coerceAtLeast(0f))
    val ringing = 1f - LabEaseIn.transform(((closeT - 0.4f) / 0.1f).coerceIn(0f, 1f))
    val p = (closeFromP * (1f - k) * ringing).coerceAtLeast(0f)
    val pc = p.coerceIn(0f, 1f)
    val rect = labLerpRect(anchor, card, p)
    val rawRadius = anchorRadius + (cardRadius - anchorRadius) * pc
    val radius = min(rawRadius, min(rect.width, rect.height) / 2f).coerceAtLeast(0f)
    val out = LabEaseOut.transform((closeT / 0.1f).coerceIn(0f, 1f))
    val reveal = 1f - out
    val glyph = 1f - labSmooth01(0f, LabGrowSolidOut, p)
    return LabGrowFrame(
        rect = rect,
        radiusPx = radius,
        reveal = reveal,
        contentScale = (rect.width / cardW).coerceIn(0f, 1.2f),
        glyph = glyph,
        settled = pc,
        p = p
    )
}
