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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.FitDarkPalette
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.fitGlassHighlight
import com.fitnote.app.ui.components.fitLiquidGlassSurface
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
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 玻璃质感调试页专用：「新下拉菜单」——按 mochi-compose 玻璃菜单（LiquidMenu + morphOpen/morphClose）的
 * 编排手写复刻的 iOS 27 风格玻璃下拉菜单（真 mochi 组件在对照另一侧直接引入 mochi-compose 渲染）。
 *
 * 布局来自 mochi LiquidMenu：面板宽 250dp、圆角 32dp、上下 10dp 内边距、行高 42dp、文字起点 43dp、
 * 左侧 20dp 对勾；选中项不加高亮；按住项 22dp 内圆角高亮（面板 32dp − inset 10dp）。
 *
 * 动效来自 mochi DropdownMorph（liquid / 包裹 Cover）：
 * - 展开（0.45s）：openSpring = spring(400, 0.754)。托盘从按钮中心 41% 大小起步、按弹簧进度一边
 *   往面板中心移动一边整体拉长放大成面板，圆角 70ms 后由胶囊（stiffness 324 / 0.75）收成 32dp；
 *   按钮（实底胶囊）缩成 25% 的水滴，跟着同一根弹簧往面板里沉，融进去后只剩玻璃托盘；
 *   内容 0→0.75 淡入，带 4dp 入场模糊 + 70ms 时 1.9dp 的一下鼓包；面板在包裹模式下就铺在按钮原位上方，
 *   展开后刚好盖住按钮。
 * - 收起（0.5s）：内容 100ms 内模糊淡出；托盘用 dropletSpring = spring(165, 0.8)（会过冲）缩回按钮，
 *   水滴先被往外/上抬一下再长回按钮（「回放时按钮被往外弹一下」），最后 100ms 收住正好落回按钮。
 */
private val LabMenuWidth = 250.dp
private val LabMenuCorner = 32.dp
private val LabMenuInset = 10.dp
private val LabMenuRowHeight = 42.dp
private val LabMenuTextStart = 43.dp
private val LabMenuCheckStart = 10.dp
private val LabMenuMargin = 12.dp
private const val LabMorphOpenSeconds = 0.45f
private const val LabMorphCloseSeconds = 0.5f
private const val LabPlatterInControl = 0.41f
private const val LabDropletShare = 0.25f
private const val LabCornersDelay = 0.07f
private const val LabCornersReachPerWidth = 0.48f
private const val LabContentOut = 0.1f
private const val LabGlyphUnderAt = 0.25f
private const val LabGlyphIn = 0.47f
private const val LabBlendRampSeconds = 0.12f
private const val LabMorphBlendDp = 28f
private const val LabRimDepthDp = 8f

private val LabEaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val LabEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val LabEaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val LabGlyphCurve = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

@Stable
class LabMochiMenuHostState {
    internal class Entry(
        val anchorWindow: Rect,
        val anchorCornerPx: Float,
        val items: List<String>,
        val label: String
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
    /** 开始收起时的线性展开进度（0..1；开满时 = 1），与 mochi MenuEngine 的 closeFrom 一致。 */
    internal var closeFromP by mutableFloatStateOf(1f)
        internal set
    internal var hoverIndex by mutableIntStateOf(-1)

    internal var originWindow by mutableStateOf(Offset.Zero)
    internal var anchorLocal by mutableStateOf(Rect.Zero)
    internal var cardLocal by mutableStateOf(Rect.Zero)
    internal var insetPx by mutableFloatStateOf(0f)
    internal var rowHeightPx by mutableFloatStateOf(0f)
    internal var items: List<String> = emptyList()

    internal var triggerOriginWindow: Offset = Offset.Zero

    internal fun updateHost(origin: Offset) {
        if (originWindow != origin) originWindow = origin
    }

    /** 触发胶囊按下：展开菜单（若正在收起，按 mochi morphReopenProgress 换算成线性展开进度接着长）。 */
    internal fun pressOpen(anchorWindow: Rect, anchorCornerPx: Float, items: List<String>, label: String) {
        val seedLinear = if (closing) {
            val value = closeFromP * (1f - (closeT / LabMorphCloseSeconds).coerceIn(0f, 1f))
            labReopenProgress(closeFromP, value)
        } else 0f
        this.items = items
        triggerOriginWindow = anchorWindow.topLeft
        entry = Entry(anchorWindow, anchorCornerPx, items, label)
        closing = false
        closeT = 0f
        openT = (seedLinear.coerceIn(0f, 1f)) * LabMorphOpenSeconds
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
            // 松手仍停在触发胶囊原位（展开后被面板盖住的位置）：保持展开，等用户点选项或点外部。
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
        // mochi MenuEngine：closeFrom 保存开始收起时的线性进度（开满 = 1）。
        closeFromP = (openT / LabMorphOpenSeconds).coerceIn(1e-3f, 1f)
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
 * 「新下拉菜单」的触发胶囊（与现版 GlassMenuDropdown 同款的半透明液态玻璃胶囊 + 文案 + 箭头，
 * 模糊 4dp + 折射 12/20dp + 内收高光，按下即开、按住滑选松手选中）。
 * 菜单展开期间按钮本身隐藏，由 [LabMochiMenuOverlayHost] 的托盘/水滴接管形变。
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
        label = "labNewTriggerPress"
    )
    val arrow by animateFloatAsState(
        targetValue = if (host.visible) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 438f),
        label = "labNewTriggerArrow"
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
                    // 托盘接管期间真按钮隐藏（浮层里画的是同一个位置的克隆）
                    alpha = if (host.entry != null) 0f else 1f
                }
                .fitLiquidGlassSurface(
                    shape = RoundedCornerShape(percent = 50),
                    blurRadius = 4.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 20.dp,
                    depthEffect = true,
                    // 与现版 GlassMenuDropdown 同口径的半透明玻璃底（深色 #343438·62%，浅色白 18%）。
                    surfaceColor = if (dark) FitDarkPalette.ButtonSurface.copy(alpha = FitDarkPalette.ButtonSurfaceAlpha)
                    else Color.White.copy(alpha = 0.18f),
                    innerLight = 0.20f,
                    shadowRadius = 8.dp,
                    shadowOffsetY = 2.dp,
                    // 深色贴边高光：高光带从按钮最外缘起画（inset=0），高光外面不再露出一圈玻璃底色造成分层。
                    edgeHighlightInset = 0.dp
                )
                .clip(RoundedCornerShape(percent = 50))
                .pointerInput(host, items, label) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        try {
                            if (host.entry != null) {
                                // 浮层展开/收起中：点在真按钮位置（已被面板覆盖）不做处理
                                down.consume()
                                while (true) {
                                    val e = awaitPointerEvent()
                                    e.changes.forEach { it.consume() }
                                    if (e.changes.all { !it.pressed }) break
                                }
                                return@awaitEachGesture
                            }
                            host.pressOpen(anchorWindow, cornerPx, items, label)
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    val picked = host.releaseFinger(anchorWindow.topLeft + change.position)
                                    if (picked >= 0) latestHaptics.confirm()
                                    change.consume()
                                    break
                                } else {
                                    // 与 mochi MenuEngine 的 snapshotFlow { hover } 一致：只有悬停项真正换了一项才震一下，
                                    // 不能每次 pointer move 都 tick（否则按住拖动时手指微动就高频连震）。
                                    val previousHover = host.hoverIndex
                                    val hovered = host.updateFinger(anchorWindow.topLeft + change.position)
                                    if (hovered >= 0 && hovered != previousHover) latestHaptics.tick()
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
                maxLines = 1,
                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
            while (t < LabMorphOpenSeconds) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) /
                        GlassDialogDebugMotion.timeScale.coerceAtLeast(0.01f)
                    last = now
                    t = (t + dt).coerceAtMost(LabMorphOpenSeconds)
                    host.openT = t
                }
            }
        } else {
            var t = 0f
            host.closeT = 0f
            var last = withFrameNanos { it }
            while (t < LabMorphCloseSeconds) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) /
                        GlassDialogDebugMotion.timeScale.coerceAtLeast(0.01f)
                    last = now
                    t = (t + dt).coerceAtMost(LabMorphCloseSeconds)
                    host.closeT = t
                }
            }
            host.finishClose(entry)
        }
    }

    BackHandler(enabled = visible) { host.dismiss() }

    val hoverColor = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val cardCornerPx = with(density) { LabMenuCorner.toPx() }
    val densityPx = density.density

    fun currentFrame(): LabMorphFrame = labMorphFrame(
        closing = host.closing,
        openT = host.openT,
        closeT = host.closeT,
        closeFromP = host.closeFromP,
        anchor = host.anchorLocal,
        anchorRadius = entry.anchorCornerPx,
        card = host.cardLocal,
        cardRadius = cardCornerPx,
        density = densityPx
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
            val insetPx = with(density) { LabMenuInset.toPx() }
            val rowHpx = with(density) { LabMenuRowHeight.toPx() }
            val cardW = min(
                max(with(density) { LabMenuWidth.toPx() }, entry.anchorWindow.width),
                max(1f, viewportW - marginPx * 2f)
            ).coerceAtLeast(with(density) { 160.dp.toPx() })
            val cardH = insetPx * 2f + rowHpx * entry.items.size

            val origin = host.originWindow
            val anchorLocal = Rect(
                entry.anchorWindow.left - origin.x,
                entry.anchorWindow.top - origin.y,
                entry.anchorWindow.right - origin.x,
                entry.anchorWindow.bottom - origin.y
            )
            // 包裹（Cover）模式：面板左缘对齐按钮左缘（clamp 到屏幕边距），下面放得下就按按钮顶边往下铺，
            // 放不下就向上反过来铺（面板底边 = 按钮底边）——展开后刚好盖住按钮所在的位置。
            val left = anchorLocal.left.coerceIn(marginPx, max(marginPx, viewportW - marginPx - cardW))
            val floor = viewportH - marginPx
            val ceil = marginPx
            val below = floor - anchorLocal.top
            val above = anchorLocal.bottom - ceil
            val upward = below < cardH && above > below
            var top = if (upward) anchorLocal.bottom - cardH else anchorLocal.top
            top = top.coerceIn(ceil, max(ceil, floor - cardH))
            val cardRect = Rect(left, top, left + cardW, top + cardH)
            if (host.anchorLocal != anchorLocal) host.anchorLocal = anchorLocal
            if (host.cardLocal != cardRect) host.cardLocal = cardRect
            if (host.insetPx != insetPx) host.insetPx = insetPx
            if (host.rowHeightPx != rowHpx) host.rowHeightPx = rowHpx

            val frame = currentFrame()
            val heroBounds = labHeroBounds(frame)
            val glassW = heroBounds.width.roundToInt().coerceAtLeast(1)
            val glassH = heroBounds.height.roundToInt().coerceAtLeast(1)

            // 触发按钮本身已经是半透明玻璃胶囊，所以形变主体全程都画玻璃（托盘 ∪ 水滴的融球轮廓）：
            // - 展开 t=0 时水滴就是按钮矩形，玻璃形状/参数与真按钮一致，接缝无跳变；
            // - 收起末段水滴长回按钮矩形，k=settled→0 时玻璃参数也回到按钮口径（模糊 4dp / 折射 12·20dp /
            //   #343438·62% / 白 18% / 内高光 0.20 / 阴影 8dp），结束时正好就是真按钮；
            // 不再叠 mochi 那层按钮色纯色融球（那是给纯色按钮用的），避免深色模式收起时出现几帧不透明黑色。
            val heroShape = object : Shape {
                override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                    val f = currentFrame()
                    val b = labHeroBounds(f)
                    val path = labLiquidPath(f.platter, f.radiusPx, f.droplet, f.blendPx)
                    path.translate(Offset(-b.left, -b.top))
                    return Outline.Generic(path)
                }
            }
            val glassModifier = Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { heroShape },
                effects = {
                    val k = currentFrame().settled.coerceIn(0f, 1f)
                    // kyant 的 lens（折射 SDF）只支持圆角矩形/CornerBasedShape；融球并集是任意轮廓，
                    // 这里只做 vibrancy + 模糊（同样能透出背后的彩色测试墙并模糊），不再加 lens 避免崩溃。
                    vibrancy()
                    blur(labLerp(4f, 10f, k).dp.toPx())
                },
                highlight = {
                    val k = currentFrame().settled.coerceIn(0f, 1f)
                    if (dark) Highlight.Default.copy(alpha = 0.45f * k)
                    else if (k < 0.35f) fitGlassHighlight() else Highlight.Default
                },
                shadow = {
                    val k = currentFrame().settled.coerceIn(0f, 1f)
                    Shadow(
                        radius = labLerp(8f, 22f, k).dp,
                        offset = DpOffset(0.dp, labLerp(2f, 8f, k).dp),
                        color = Color.Black.copy(alpha = if (dark) labLerp(0.32f, 0.45f, k) else labLerp(0.12f, 0.18f, k))
                    )
                },
                innerShadow = {
                    val k = currentFrame().settled.coerceIn(0f, 1f)
                    InnerShadow(
                        radius = 8.dp,
                        offset = DpOffset(0.dp, 1.dp),
                        color = Color.White.copy(alpha = if (dark) labLerp(0.20f, 0.08f, k) else labLerp(0.50f, 0.48f, k))
                    )
                },
                onDrawSurface = {
                    val k = currentFrame().settled.coerceIn(0f, 1f)
                    drawRect(
                        if (dark) lerp(FitDarkPalette.ButtonSurface, Color(0xFF2A2A2D), k).copy(alpha = 0.62f)
                        else Color.White.copy(alpha = labLerp(0.18f, 0.58f, k))
                    )
                }
            )
            val glassPlaceable = subcompose("lab-new-menu-glass", {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(glassModifier)
                )
            }).first().measure(Constraints.fixed(glassW, glassH))

            val contentPlaceable = subcompose("lab-new-menu-content", {
                LabMochiMenuContent(
                    host = host,
                    items = entry.items,
                    hoverColor = hoverColor,
                    colors = colors,
                    cardCornerPx = cardCornerPx,
                    anchorCornerPx = entry.anchorCornerPx,
                    haptics = haptics,
                    densityPx = densityPx
                )
            }).first().measure(Constraints.fixed(cardW.roundToInt(), cardH.roundToInt()))

            // 2) 按钮内容克隆：像 mochi DropdownOverlay 那样贴着 droplet 矩形平移缩放（透明度 glyphAlpha + 模糊），
            //    不画实底胶囊，底色由上面的纯色融球层与玻璃托盘交叉负责。
            val anchorW = anchorLocal.width
            val anchorH = anchorLocal.height
            val glyphPlaceable = if (anchorW > 1f && anchorH > 1f) {
                subcompose("lab-new-menu-glyph", {
                    Box(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                val f = currentFrame()
                                translationX = f.droplet.center.x - anchorLocal.center.x
                                translationY = f.droplet.center.y - anchorLocal.center.y
                                scaleX = f.droplet.width / anchorW
                                scaleY = f.droplet.height / anchorH
                                alpha = f.glyphAlpha.coerceIn(0f, 1f)
                                val blurPx = f.glyphBlurDp * densityPx
                                renderEffect = if (blurPx > 0.1f) BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp) else null
                            }
                            .padding(horizontal = 14.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.label,
                                modifier = Modifier.weight(1f),
                                color = colors.onSurface,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                            )
                            Text(
                                text = "⌄",
                                color = colors.onSurface.copy(alpha = 0.72f),
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.graphicsLayer { translationY = (-2).dp.toPx() }
                            )
                        }
                    }
                }).first().measure(Constraints.fixed(anchorW.roundToInt().coerceAtLeast(1), anchorH.roundToInt().coerceAtLeast(1)))
            } else null

            layout(constraints.maxWidth, constraints.maxHeight) {
                // 绘制顺序：玻璃融球（托盘 ∪ 水滴，全程半透明）→ 菜单内容 → 按钮文字克隆。
                glassPlaceable.place(heroBounds.left.roundToInt(), heroBounds.top.roundToInt())
                glyphPlaceable?.place(anchorLocal.left.roundToInt(), anchorLocal.top.roundToInt())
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
    haptics: com.fitnote.app.ui.components.FitHaptics,
    densityPx: Float
) {
    Column(
        Modifier
            .fillMaxWidth()
            .height(LabMenuInset * 2 + LabMenuRowHeight * items.size)
            .graphicsLayer {
                val card = host.cardLocal
                if (card.width > 0f) {
                    val f = labMorphFrame(
                        closing = host.closing,
                        openT = host.openT,
                        closeT = host.closeT,
                        closeFromP = host.closeFromP,
                        anchor = host.anchorLocal,
                        anchorRadius = anchorCornerPx,
                        card = card,
                        cardRadius = cardCornerPx,
                        density = densityPx
                    )
                    alpha = f.reveal
                    scaleX = f.contentScale
                    scaleY = f.contentScale
                    translationX = f.platter.center.x - card.center.x
                    translationY = f.platter.center.y - card.center.y
                    transformOrigin = TransformOrigin.Center
                    val blurPx = f.blurDp * density
                    renderEffect = if (blurPx > 0.1f) BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp) else null
                }
            }
    ) {
        Spacer(Modifier.height(LabMenuInset))
        items.forEachIndexed { index, label ->
            val hovered = host.hoverIndex == index
            val hoverAlpha by animateFloatAsState(
                targetValue = if (hovered) 1f else 0f,
                animationSpec = tween(durationMillis = 90),
                label = "labNewMenuHover"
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

// ---------- 照 mochi DropdownMorph.kt 的 morphOpen / morphClose（liquid 玻璃菜单）----------

private class LabMorphFrame(
    val platter: Rect,
    val radiusPx: Float,
    val droplet: Rect,
    /** 融球颈半径（px，来自 mochi containedBlend） */
    val blendPx: Float,
    /** 面板展开程度（0 = 按钮态，1 = 面板完全展开） */
    val settled: Float,
    /** 收起末段被按钮吸收的进度（0..1） */
    val absorbed: Float,
    val reveal: Float,
    val blurDp: Float,
    val contentScale: Float,
    val glyphAlpha: Float,
    val glyphBlurDp: Float,
    val glassAlpha: Float
)

/** 玻璃融球（托盘 ∪ 水滴）的绘制包围盒，预留光滑并集向外鼓出的余量。 */
private fun labHeroBounds(f: LabMorphFrame): Rect {
    val pad = f.blendPx.coerceAtLeast(0f) * 0.30f + 6f
    return Rect(
        min(f.platter.left, f.droplet.left) - pad,
        min(f.platter.top, f.droplet.top) - pad,
        max(f.platter.right, f.droplet.right) + pad,
        max(f.platter.bottom, f.droplet.bottom) + pad
    )
}

private fun labSpring(stiffness: Float, ratio: Float, t: Float): Float {
    if (t <= 0f) return 0f
    val w = sqrt(stiffness)
    val zw = ratio * w
    val wd = w * sqrt(1f - ratio * ratio)
    return 1f - exp(-zw * t) * (cos(wd * t) + zw / wd * sin(wd * t))
}

private fun labOpenSpring(t: Float): Float = labSpring(400f, 0.754f, t)

private fun labRiseAndFall(t: Float, peak: Float, sharpness: Float): Float {
    if (t <= 0f) return 0f
    val x = t / peak
    return x.pow(sharpness) * exp(sharpness * (1f - x))
}

/** mochi DropdownMorph.morphReopenProgress：收起途中再次打开时，算出接着生长的线性进度。 */
private fun labReopenProgress(closeFrom: Float, value: Float): Float {
    val t = (1f - value / closeFrom.coerceAtLeast(1e-3f)).coerceIn(0f, 1f) * LabMorphCloseSeconds
    val ringing = 1f - LabEaseIn.transform(((t - 0.4f) / 0.1f).coerceIn(0f, 1f))
    val closing = 1f + (labSpring(165f, 0.8f, t) - 1f) * ringing
    val opened = if (closeFrom >= 1f) 1f else labOpenSpring(closeFrom * LabMorphOpenSeconds).coerceIn(0f, 1f)
    val settled = (1f - closing).coerceIn(0f, 1f) * opened.coerceIn(0f, 1f)
    var lo = 0f
    var hi = LabMorphOpenSeconds
    repeat(24) {
        val mid = (lo + hi) / 2f
        if (labOpenSpring(mid).coerceIn(0f, 1f) < settled) lo = mid else hi = mid
    }
    return (hi / LabMorphOpenSeconds).coerceIn(0f, 1f)
}

private fun labSmooth01(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun labLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun labRectAt(center: Offset, w: Float, h: Float): Rect =
    Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f)

private fun labBeyondRound(anchor: Rect): Size =
    Size(max(0f, anchor.width - anchor.height), max(0f, anchor.height - anchor.width))

private class LabOpening(val platter: Rect, val radius: Float, val droplet: Rect, val progress: Float)

private fun labOpening(t: Float, anchor: Rect, card: Rect, cardRadius: Float, density: Float): LabOpening {
    val progress = labOpenSpring(t)
    val scale = labLerp(LabPlatterInControl * min(anchor.width, anchor.height) / card.width.coerceAtLeast(1f), 1f, progress)
    val height = labLerp(card.width, card.height, progress)
    val toCard = card.center.y - anchor.center.y
    val distance = abs(toCard) / density.coerceAtLeast(1e-3f)
    val dip = sign(toCard) * (min(1f, distance / 30f) * 23f + 0.124f * distance) * density *
        labRiseAndFall(t, 0.098f, 3.3f)
    val beyond = labBeyondRound(anchor)
    val left = (1f - progress).coerceIn(0f, 1f)
    val platterW = max(0f, card.width * scale + beyond.width * left)
    val platterH = max(0f, height * scale + beyond.height * left)
    val center = Offset(labLerp(anchor.center.x, card.center.x, progress), labLerp(anchor.center.y, card.center.y, progress) + dip)
    val platter = labRectAt(center, platterW, platterH)
    val corners = cardRadius + card.width * LabCornersReachPerWidth * (1f - labSpring(324f, 0.75f, max(0f, t - LabCornersDelay)))
    val extent = labLerp(1f, LabDropletShare, progress)
    val blendPx = LabMorphBlendDp * density
    val inset = max(anchor.width, anchor.height) * LabDropletShare / 2f + blendPx + LabRimDepthDp * density
    val sunk = Offset(labLerp(anchor.center.x, card.center.x, LabDropletShare), labLerp(anchor.center.y, card.center.y, LabDropletShare))
    val target = if (card.width <= inset * 2f || card.height <= inset * 2f) {
        card.center
    } else {
        Offset(sunk.x.coerceIn(card.left + inset, card.right - inset), sunk.y.coerceIn(card.top + inset, card.bottom - inset))
    }
    val droplet = labRectAt(
        Offset(labLerp(anchor.center.x, target.x, progress), labLerp(anchor.center.y, target.y, progress)),
        anchor.width * extent,
        anchor.height * extent
    )
    return LabOpening(platter, max(0f, min(height / 2f, corners) * scale), droplet, progress)
}

/** 水滴整个沉进托盘（离托盘边超过融合半径 + 高光深度）就只剩托盘，不再按两块融。 */
private fun labMerged(platter: Rect, radius: Float, droplet: Rect, blendPx: Float): Boolean {
    val r = min(radius, min(platter.width, platter.height) / 2f)
    fun dist(p: Offset): Float {
        val qx = abs(p.x - platter.center.x) - (platter.width / 2f - r)
        val qy = abs(p.y - platter.center.y) - (platter.height / 2f - r)
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - r
    }
    val outermost = maxOf(dist(droplet.topLeft), dist(droplet.topRight), dist(droplet.bottomLeft), dist(droplet.bottomRight))
    return -outermost - blendPx >= 0f
}

/** [inner] 的四个角离 [outer]（圆角 [outerR]）边缘的最近距离：正 = 整个在里面，负 = 伸出去的量 */
private fun labInsideGap(outer: Rect, outerR: Float, inner: Rect): Float {
    val r = min(outerR, min(outer.width, outer.height) / 2f)
    fun dist(p: Offset): Float {
        val qx = abs(p.x - outer.center.x) - (outer.width / 2f - r)
        val qy = abs(p.y - outer.center.y) - (outer.height / 2f - r)
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - r
    }
    return -maxOf(dist(inner.topLeft), dist(inner.topRight), dist(inner.bottomLeft), dist(inner.bottomRight))
}

/** 照 mochi DropdownMorph.containedBlend：光滑并集半径不能大过两块边缘间距，避免把胶囊圆角填成方角。 */
private fun labContainedBlend(blend: Float, platter: Rect, radius: Float, droplet: Rect): Float {
    if (blend <= 0f) return 0f
    val pill = min(droplet.width, droplet.height) / 2f
    val c = max(labInsideGap(droplet, pill, platter), labInsideGap(platter, radius, droplet))
    return min(blend, abs(c))
}

/** 纯色融球轮廓：圆角矩形托盘 + 胶囊水滴的 SDF 光滑并集（k = blendPx）。 */
private fun labLiquidPath(platter: Rect, radiusPx: Float, droplet: Rect, blendPx: Float): Path {
    val path = Path()
    val w = platter.width
    val h = platter.height
    if (w <= 0.5f || h <= 0.5f) return path
    val c = platter.center
    val r = min(radiusPx, min(w, h) / 2f).coerceAtLeast(0f)
    val hw = w / 2f
    val hh = h / 2f
    val dropW = droplet.width
    val dropH = droplet.height
    val dropC = droplet.center
    val dropR = min(dropW, dropH) / 2f
    val dropHW = dropW / 2f
    val dropHH = dropH / 2f
    val k = blendPx.coerceAtLeast(0f)
    fun sdRoundBox(px: Float, py: Float, bx: Float, by: Float, br: Float, cx: Float, cy: Float): Float {
        val qx = abs(px - cx) - (bx - br)
        val qy = abs(py - cy) - (by - br)
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        return sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - br
    }
    fun sd(x: Float, y: Float): Float {
        val a = sdRoundBox(x, y, hw, hh, r, c.x, c.y)
        val b = sdRoundBox(x, y, dropHW, dropHH, dropR, dropC.x, dropC.y)
        if (k <= 0.001f) return min(a, b)
        val hh2 = ((k - abs(a - b)) / k).coerceIn(0f, 1f)
        return min(a, b) - hh2 * hh2 * k * 0.25f
    }
    // 极坐标采样从托盘中心出发，圆角弧在中心看过去张角很小：必须高密度采样（720 段 ≈ 0.5°/段），
    // 否则 32dp 圆角上只剩几段折线，肉眼会看出多边形棱角。
    val steps = 720
    val maxRadius = max(
        sqrt(hw * hw + hh * hh),
        (dropC - c).getDistance() + sqrt(dropHW * dropHW + dropHH * dropHH)
    ) + k + 4f
    for (i in 0 until steps) {
        val angle = (i.toFloat() / steps) * (2f * Math.PI.toFloat())
        val dx = cos(angle)
        val dy = sin(angle)
        var lo = 0f
        var hi = maxRadius
        repeat(18) {
            val mid = (lo + hi) / 2f
            if (sd(c.x + dx * mid, c.y + dy * mid) <= 0f) lo = mid else hi = mid
        }
        val x = c.x + dx * lo
        val y = c.y + dy * lo
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

private fun labMorphFrame(
    closing: Boolean,
    openT: Float,
    closeT: Float,
    closeFromP: Float,
    anchor: Rect,
    anchorRadius: Float,
    card: Rect,
    cardRadius: Float,
    density: Float
): LabMorphFrame {
    val cardW = card.width.coerceAtLeast(1f)
    val cardH = card.height.coerceAtLeast(1f)
    val fallbackDroplet = labRectAt(anchor.center, anchor.width * LabDropletShare, anchor.height * LabDropletShare)
    val blendPx = LabMorphBlendDp * density
    if (cardW <= 1f || cardH <= 1f || anchor.width <= 0f) {
        return LabMorphFrame(
            platter = card,
            radiusPx = cardRadius,
            droplet = fallbackDroplet,
            blendPx = 0f,
            settled = 0f,
            absorbed = 0f,
            reveal = 0f,
            blurDp = 4f,
            contentScale = 1f,
            glyphAlpha = 0f,
            glyphBlurDp = 0f,
            glassAlpha = 0f
        )
    }
    if (!closing) {
        val t = openT.coerceIn(0f, LabMorphOpenSeconds)
        val o = labOpening(t, anchor, card, cardRadius, density)
        val settled = o.progress.coerceIn(0f, 1f)
        val under = min(1f, settled / LabGlyphUnderAt)
        val blur = sqrt(
            (4f * (1f - settled)) * (4f * (1f - settled)) +
                (1.9f * labRiseAndFall(t, 0.069f, 2.1f)) * (1.9f * labRiseAndFall(t, 0.069f, 2.1f))
        )
        val merged = labMerged(o.platter, o.radius, o.droplet, blendPx)
        val ramp = LabEaseOut.transform((t / LabBlendRampSeconds).coerceIn(0f, 1f))
        val blend = if (merged) 0f else labContainedBlend(blendPx * ramp, o.platter, o.radius, o.droplet)
        return LabMorphFrame(
            platter = o.platter,
            radiusPx = o.radius,
            droplet = o.droplet,
            blendPx = blend,
            settled = settled,
            absorbed = 0f,
            reveal = settled,
            blurDp = blur,
            contentScale = o.platter.width / cardW,
            glyphAlpha = 1f - under,
            glyphBlurDp = 4f * under,
            glassAlpha = labSmooth01(0.12f, 0.55f, settled)
        )
    }
    // 收起：mochi morphClose(closeT, startT = if (closeFrom >= 1) null else closeFrom * MorphOpenSeconds)
    val startT = if (closeFromP >= 0.999f) null else closeFromP * LabMorphOpenSeconds
    val o = startT?.let { labOpening(it, anchor, card, cardRadius, density) }
    val from = o?.platter ?: card
    val fromRadius = o?.radius ?: cardRadius
    val fromDroplet = o?.droplet ?: labRectAt(
        Offset(labLerp(anchor.center.x, from.center.x, LabDropletShare), labLerp(anchor.center.y, from.center.y, LabDropletShare)),
        anchor.width * LabDropletShare,
        anchor.height * LabDropletShare
    )
    val t = closeT.coerceIn(0f, LabMorphCloseSeconds)
    // 弹簧到时间还在微微晃，最后 100ms 收住，按钮正好接在水滴落下的地方
    val ringing = 1f - LabEaseIn.transform(((t - 0.4f) / 0.1f).coerceIn(0f, 1f))
    val progress = 1f + (labSpring(165f, 0.8f, t) - 1f) * ringing
    val toCard = from.center.y - anchor.center.y
    val away = sign(toCard)
    val dist = abs(toCard) / density.coerceAtLeast(1e-3f)
    val dip = min(0.21f * dist, 22f) * density * labRiseAndFall(t, 0.072f, 2.4f)
    val lift = min(0.25f * dist, 19f) * density * labRiseAndFall(t, 0.176f, 4.9f)
    val scale = labLerp(1f, LabPlatterInControl * min(anchor.width, anchor.height) / max(from.width, from.height).coerceAtLeast(1f), progress)
    val beyond = labBeyondRound(anchor)
    val pc = progress.coerceIn(0f, 1f)
    val platterW = max(0f, from.width * scale + beyond.width * pc)
    val platterH = max(0f, labLerp(from.height, from.width, progress) * scale + beyond.height * pc)
    val platterCenter = Offset(
        labLerp(from.center.x, anchor.center.x, progress),
        labLerp(from.center.y, anchor.center.y, progress) + away * dip * ringing
    )
    val platter = labRectAt(platterCenter, platterW, platterH)
    val radius = max(0f, labLerp(fromRadius, from.width / 2f, progress) * scale)
    val droplet = labRectAt(
        Offset(
            labLerp(fromDroplet.center.x, anchor.center.x, progress),
            labLerp(fromDroplet.center.y, anchor.center.y, progress) - away * lift * ringing
        ),
        labLerp(fromDroplet.width, anchor.width, progress),
        labLerp(fromDroplet.height, anchor.height, progress)
    )
    val absorbed = LabEaseInOut.transform(((t / LabMorphCloseSeconds - 0.6f) / 0.3f).coerceIn(0f, 1f))
    val blend = labContainedBlend(
        blendPx * min(1f, t / 0.05f) * (1f - absorbed),
        platter,
        radius,
        droplet
    )
    val out = LabEaseOut.transform((t / LabContentOut).coerceIn(0f, 1f))
    val reveal = (o?.progress?.coerceIn(0f, 1f) ?: 1f) * (1f - out)
    val settled = (1f - progress).coerceIn(0f, 1f)
    return LabMorphFrame(
        platter = platter,
        radiusPx = radius,
        droplet = droplet,
        blendPx = blend,
        settled = settled,
        absorbed = absorbed,
        reveal = reveal,
        blurDp = 8f * (1f - reveal),
        contentScale = min(platter.width / cardW, platter.height / cardH).coerceAtLeast(0.01f),
        glyphAlpha = labLerp(0.2f, 1f, LabGlyphCurve.transform((t / LabGlyphIn).coerceIn(0f, 1f))),
        glyphBlurDp = 0f,
        // mochi overlayPanelGlassAlpha（liquid 非 bar 按钮）：smoothstep(0.12, 0.55, settled) * (1 - absorbed)。
        glassAlpha = labSmooth01(0.12f, 0.55f, settled) * (1f - absorbed)
    )
}
