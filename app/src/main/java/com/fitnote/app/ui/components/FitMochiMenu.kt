package com.fitnote.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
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
 * 业务版「新下拉菜单」：手写复刻 mochi-compose 的 LiquidMenu / DropdownMorph（iOS 27 玻璃菜单）。
 * 与玻璃质感调试页里验收过的 LabMochiMenu 完全同一套布局与动效：
 * 250dp 宽 / 32dp 圆角 / 42dp 行高的玻璃面板；展开时托盘从按钮中心 41% 大小出发一边移动到面板中心
 * 一边整体拉长放大成面板，按钮缩成 25% 水滴跟随沉入；收起时托盘用会过冲的弹簧缩回按钮、按钮被往外弹一下。
 */
private val FitMenuWidth = 250.dp
private val FitMenuCorner = 32.dp
private val FitMenuInset = 10.dp
private val FitMenuRowHeight = 42.dp
private val FitMenuTextStart = 43.dp
private val FitMenuCheckStart = 10.dp
private val FitMenuMargin = 12.dp
private const val FitMorphOpenSeconds = 0.45f
private const val FitMorphCloseSeconds = 0.5f
private const val FitPlatterInControl = 0.41f
private const val FitDropletShare = 0.25f
private const val FitCornersDelay = 0.07f
private const val FitCornersReachPerWidth = 0.48f
private const val FitContentOut = 0.1f
private const val FitGlyphUnderAt = 0.25f
private const val FitGlyphIn = 0.47f
private const val FitBlendRampSeconds = 0.12f
private const val FitMorphBlendDp = 28f
private const val FitRimDepthDp = 8f

private val FitEaseIn = CubicBezierEasing(0.42f, 0f, 1f, 1f)
private val FitEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)
private val FitEaseInOut = CubicBezierEasing(0.42f, 0f, 0.58f, 1f)
private val FitGlyphCurve = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

@Stable
internal class FitMochiMenuState {
    internal class Entry(
        val token: Any,
        val anchorWindow: Rect,
        val anchorCornerPx: Float,
        items: List<GlassMenuItem>,
        triggerLabel: String,
        textStyle: TextStyle,
        onItemClick: (Int) -> Unit,
        menuTestTag: String?
    ) {
        var items by mutableStateOf(items)
        var triggerLabel by mutableStateOf(triggerLabel)
        var textStyle by mutableStateOf(textStyle)
        var onItemClick: (Int) -> Unit = onItemClick
        var menuTestTag: String? = menuTestTag
    }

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
    internal var scrollOffsetPx by mutableFloatStateOf(0f)

    internal fun updateHost(origin: Offset) {
        if (originWindow != origin) originWindow = origin
    }

    internal fun show(
        token: Any,
        anchorWindow: Rect,
        anchorCornerPx: Float,
        triggerLabel: String,
        textStyle: TextStyle,
        items: List<GlassMenuItem>,
        onItemClick: (Int) -> Unit,
        menuTestTag: String?
    ) {
        val seedLinear = if (closing) {
            val value = closeFromP * (1f - (closeT / FitMorphCloseSeconds).coerceIn(0f, 1f))
            fitReopenProgress(closeFromP, value)
        } else 0f
        entry = Entry(token, anchorWindow, anchorCornerPx, items, triggerLabel, textStyle, onItemClick, menuTestTag)
        closing = false
        closeT = 0f
        openT = seedLinear.coerceIn(0f, 1f) * FitMorphOpenSeconds
        visible = true
        hoverIndex = -1
        scrollOffsetPx = 0f
    }

    internal fun updateOpen(
        token: Any,
        triggerLabel: String,
        textStyle: TextStyle,
        items: List<GlassMenuItem>,
        onItemClick: (Int) -> Unit,
        menuTestTag: String?
    ) {
        val e = entry ?: return
        if (e.token !== token) return
        if (e.items != items) e.items = items
        if (e.triggerLabel != triggerLabel) e.triggerLabel = triggerLabel
        if (e.textStyle != textStyle) e.textStyle = textStyle
        e.onItemClick = onItemClick
        e.menuTestTag = menuTestTag
    }

    /** 页面销毁时立刻丢弃菜单，不走收起动画。 */
    internal fun forceRemove(token: Any) {
        val e = entry ?: return
        if (e.token === token) {
            entry = null
            visible = false
            closing = false
            closeT = 0f
            hoverIndex = -1
        }
    }

    internal fun updateFinger(windowPoint: Offset): Int {
        val local = windowPoint - originWindow
        val e = entry ?: return -1
        val rect = cardLocal
        val rowH = rowHeightPx
        val idx = if (rect.width > 0f && rowH > 0f && local.x in rect.left..rect.right && local.y in rect.top..rect.bottom) {
            val raw = ((local.y - rect.top - insetPx + scrollOffsetPx) / rowH).toInt().coerceIn(0, e.items.size - 1)
            if (e.items[raw].clickable) raw else -1
        } else -1
        if (idx != hoverIndex) hoverIndex = idx
        return idx
    }

    internal fun setHover(index: Int) {
        if (hoverIndex != index) hoverIndex = index
    }

    internal fun releaseFinger(windowPoint: Offset?): Int {
        val hit = hoverIndex
        hoverIndex = -1
        val e = entry
        if (e != null && hit in e.items.indices && e.items[hit].clickable) {
            e.onItemClick(hit)
            dismiss()
            return hit
        }
        if (e != null && windowPoint != null) {
            val local = windowPoint - originWindow
            val rect = cardLocal
            val inCard = rect.width > 0f && local.x in rect.left..rect.right && local.y in rect.top..rect.bottom
            val anchor = e.anchorWindow
            val inAnchor = windowPoint.x in (anchor.left - 12f)..(anchor.right + 12f) &&
                windowPoint.y in (anchor.top - 12f)..(anchor.bottom + 12f)
            if (!inCard && !inAnchor) dismiss()
        }
        return -1
    }

    internal fun selectFromTap(index: Int) {
        val e = entry ?: return
        if (index in e.items.indices && e.items[index].clickable) {
            e.onItemClick(index)
        }
        dismiss()
    }

    internal fun dismiss() {
        hoverIndex = -1
        if (entry == null || closing) return
        closeFromP = (openT / FitMorphOpenSeconds).coerceIn(1e-3f, 1f)
        closeT = 0f
        closing = true
        visible = false
    }

    internal fun dismissFromHost() {
        if (visible) dismiss()
    }

    internal fun finishClose(e: Entry) {
        if (entry === e && !visible) {
            entry = null
            closing = false
            closeT = 0f
            scrollOffsetPx = 0f
        }
    }
}

@Composable
internal fun FitMochiMenuTrigger(
    host: FitMochiMenuState,
    token: Any,
    labelText: String,
    items: List<GlassMenuItem>,
    onItemSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    triggerHeight: Dp = 34.dp,
    textStyle: TextStyle? = null,
    menuTestTag: String? = null
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val haptics = rememberFitHaptics()
    var pressed by remember { mutableStateOf(false) }
    val press by animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = 520f),
        label = "fitNewTriggerPress"
    )
    val arrow by animateFloatAsState(
        targetValue = if (host.entry?.token === token) 180f else 0f,
        animationSpec = spring(dampingRatio = 0.8f, stiffness = 438f),
        label = "fitNewTriggerArrow"
    )
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    var cornerPx by remember { mutableFloatStateOf(0f) }
    val resolvedStyle = textStyle ?: TextStyle(
        fontSize = 15.sp,
        lineHeight = 20.sp,
        fontWeight = FontWeight.Medium
    )
    val latestItems by rememberUpdatedState(items)
    val latestSelect by rememberUpdatedState(onItemSelect)
    val latestLabel by rememberUpdatedState(labelText)
    val latestStyle by rememberUpdatedState(resolvedStyle)
    val latestMenuTestTag by rememberUpdatedState(menuTestTag)
    val latestHaptics by rememberUpdatedState(haptics)

    // 展开期间同步最新选项/回调（例如标签异步加载完成）。
    SideEffect {
        if (host.entry?.token === token) {
            host.updateOpen(token, latestLabel, latestStyle, latestItems, { latestSelect(it) }, latestMenuTestTag)
        }
    }
    DisposableEffect(token, host) {
        onDispose { host.forceRemove(token) }
    }

    val openMenu = {
        host.show(
            token = token,
            anchorWindow = anchorWindow,
            anchorCornerPx = cornerPx,
            triggerLabel = latestLabel,
            textStyle = latestStyle,
            items = latestItems,
            onItemClick = { latestSelect(it) },
            menuTestTag = latestMenuTestTag
        )
    }

    Box(
        modifier.onGloballyPositioned {
            anchorWindow = it.boundsInWindow()
            cornerPx = it.size.height / 2f
        }
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(triggerHeight)
                .graphicsLayer {
                    val s = 1f + 0.04f * press
                    scaleX = s
                    scaleY = s
                    // 托盘接管期间只隐藏被展开的那一个按钮（同页多个下拉并排时，其它按钮保持可见）
                    alpha = if (host.entry?.token === token) 0f else 1f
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
                .semantics {
                    onClick(label = "展开菜单") {
                        if (host.entry == null) openMenu()
                        true
                    }
                }
                .pointerInput(host, token) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        pressed = true
                        var dragged = false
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
                            val anchor = anchorWindow
                            host.show(
                                token = token,
                                anchorWindow = anchor,
                                anchorCornerPx = cornerPx,
                                triggerLabel = latestLabel,
                                textStyle = latestStyle,
                                items = latestItems,
                                onItemClick = { latestSelect(it) },
                                menuTestTag = latestMenuTestTag
                            )
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) {
                                    if (dragged) {
                                        val picked = host.releaseFinger(anchor.topLeft + change.position)
                                        if (picked >= 0) latestHaptics.confirm()
                                    } else {
                                        // 轻点只负责展开（保持展开，等第二次点选某一项），避免抬手瞬间误选
                                        // 手指落点盖住的那一行；按住拖动超过 touchSlop 才进入 mochi 的滑选模式。
                                        host.releaseFinger(null)
                                    }
                                    change.consume()
                                    break
                                } else {
                                    val dist = (change.position - down.position).getDistance()
                                    if (!dragged && dist > viewConfiguration.touchSlop) dragged = true
                                    if (dragged) {
                                        // 与 mochi MenuEngine 一致：只有悬停项真正换了一项才震一下，
                                        // 不能每次 pointer move 都 tick（否则按住拖动时手指微动就高频连震）。
                                        val previousHover = host.hoverIndex
                                        val hovered = host.updateFinger(anchor.topLeft + change.position)
                                        if (hovered >= 0 && hovered != previousHover) latestHaptics.tick()
                                    }
                                    change.consume()
                                }
                            }
                        } finally {
                            pressed = false
                        }
                    }
                }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = labelText,
                modifier = Modifier.weight(1f),
                style = resolvedStyle,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "⌄",
                style = resolvedStyle.copy(fontSize = 13.sp),
                color = colors.onSurface.copy(alpha = 0.72f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer {
                    rotationZ = arrow
                    translationY = (-2).dp.toPx()
                }
            )
        }
    }
}

/**
 * 主窗口内承载「新下拉菜单」的浮层宿主。挂载位置与旧版一致（FitNoteRoot 根层），
 * 用根层的 [backdrop] 采样真实页面背景做玻璃托盘。
 */
@Composable
internal fun FitMochiMenuOverlayHost(
    host: FitMochiMenuState,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier
) {
    val entry = host.entry ?: return
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val visible = host.visible
    val motion = LocalMotionEnabled.current
    val visual = LocalVisualEffects.current
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val haptics = rememberFitHaptics()

    LaunchedEffect(entry, visible, motion) {
        if (!motion) {
            if (visible) {
                host.openT = FitMorphOpenSeconds
            } else {
                host.closeT = FitMorphCloseSeconds
                host.finishClose(entry)
            }
            return@LaunchedEffect
        }
        if (visible) {
            var t = host.openT
            var last = withFrameNanos { it }
            while (t < FitMorphOpenSeconds) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) /
                        GlassDialogDebugMotion.timeScale.coerceAtLeast(0.01f)
                    last = now
                    t = (t + dt).coerceAtMost(FitMorphOpenSeconds)
                    host.openT = t
                }
            }
        } else {
            var t = 0f
            host.closeT = 0f
            var last = withFrameNanos { it }
            while (t < FitMorphCloseSeconds) {
                withFrameNanos { now ->
                    val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f) /
                        GlassDialogDebugMotion.timeScale.coerceAtLeast(0.01f)
                    last = now
                    t = (t + dt).coerceAtMost(FitMorphCloseSeconds)
                    host.closeT = t
                }
            }
            host.finishClose(entry)
        }
    }

    BackHandler(enabled = visible) { host.dismissFromHost() }

    val hoverColor = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)
    val cardCornerPx = with(density) { FitMenuCorner.toPx() }
    val densityPx = density.density

    fun currentFrame(): FitMorphFrame = fitMorphFrame(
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
                        detectTapGestures(onTap = { host.dismissFromHost() })
                    }
            )
        }
        SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
            val viewportW = constraints.maxWidth.toFloat()
            val viewportH = constraints.maxHeight.toFloat()
            val marginPx = with(density) { FitMenuMargin.toPx() }
            val insetPx = with(density) { FitMenuInset.toPx() }
            val rowHpx = with(density) { FitMenuRowHeight.toPx() }
            val itemCount = entry.items.size.coerceAtLeast(1)
            val floor = viewportH - marginPx
            val ceil = marginPx
            val cardW = min(
                max(with(density) { FitMenuWidth.toPx() }, entry.anchorWindow.width),
                max(1f, viewportW - marginPx * 2f)
            ).coerceAtLeast(with(density) { 160.dp.toPx() })
            val rawCardH = insetPx * 2f + rowHpx * itemCount
            val maxCardH = max(insetPx * 2f + rowHpx, floor - ceil)
            val cardH = min(rawCardH, maxCardH)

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
            val heroBounds = fitHeroBounds(frame)
            val glassW = heroBounds.width.roundToInt().coerceAtLeast(1)
            val glassH = heroBounds.height.roundToInt().coerceAtLeast(1)

            // 触发按钮本身已经是半透明玻璃胶囊，所以形变主体全程都画玻璃（托盘 ∪ 水滴的融球轮廓）：
            // - 展开 t=0 时水滴就是按钮矩形，玻璃形状/参数与真按钮一致，接缝无跳变；
            // - 收起末段水滴长回按钮矩形，k=settled→0 时玻璃参数也回到按钮口径（模糊 4dp / #343438·62% /
            //   白 18% / 内高光 0.20 / 阴影 8dp），结束时正好就是真按钮。
            val heroShape = object : Shape {
                override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
                    val f = currentFrame()
                    val b = fitHeroBounds(f)
                    val path = fitLiquidPath(f.platter, f.radiusPx, f.droplet, f.blendPx)
                    path.translate(Offset(-b.left, -b.top))
                    return Outline.Generic(path)
                }
            }
            val glassModifier: Modifier = if (useGlass && backdrop != null) {
                Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { heroShape },
                    effects = {
                        val k = currentFrame().settled.coerceIn(0f, 1f)
                        vibrancy()
                        blur(fitLerp(4f, 10f, k).dp.toPx())
                    },
                    highlight = {
                        val k = currentFrame().settled.coerceIn(0f, 1f)
                        if (dark) Highlight.Default.copy(alpha = 0.45f * k)
                        else if (k < 0.35f) fitGlassHighlight() else Highlight.Default
                    },
                    shadow = {
                        val k = currentFrame().settled.coerceIn(0f, 1f)
                        Shadow(
                            radius = fitLerp(8f, 22f, k).dp,
                            offset = DpOffset(0.dp, fitLerp(2f, 8f, k).dp),
                            color = Color.Black.copy(alpha = if (dark) fitLerp(0.32f, 0.45f, k) else fitLerp(0.12f, 0.18f, k))
                        )
                    },
                    innerShadow = {
                        val k = currentFrame().settled.coerceIn(0f, 1f)
                        InnerShadow(
                            radius = 8.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.White.copy(alpha = if (dark) fitLerp(0.20f, 0.08f, k) else fitLerp(0.50f, 0.48f, k))
                        )
                    },
                    onDrawSurface = {
                        val k = currentFrame().settled.coerceIn(0f, 1f)
                        drawRect(
                            if (dark) androidx.compose.ui.graphics.lerp(FitDarkPalette.ButtonSurface, Color(0xFF2A2A2D), k).copy(alpha = 0.62f)
                            else Color.White.copy(alpha = fitLerp(0.18f, 0.58f, k))
                        )
                    }
                )
            } else {
                Modifier.background(
                    if (dark) Color(0xFF2A2A2D).copy(alpha = 0.94f) else Color(0xFFF4F4F6).copy(alpha = 0.94f),
                    heroShape
                )
            }
            val glassPlaceable = subcompose("fit-new-menu-glass", {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(glassModifier)
                )
            }).first().measure(Constraints.fixed(glassW, glassH))

            val contentPlaceable = subcompose("fit-new-menu-content", {
                FitMochiMenuContent(
                    host = host,
                    entry = entry,
                    hoverColor = hoverColor,
                    colors = colors,
                    cardCornerPx = cardCornerPx,
                    anchorCornerPx = entry.anchorCornerPx,
                    haptics = haptics,
                    densityPx = densityPx
                )
            }).first().measure(Constraints.fixed(cardW.roundToInt(), cardH.roundToInt()))

            // 按钮文字克隆：贴着 droplet 矩形平移缩放（透明度 glyphAlpha + 模糊）。
            val anchorW = anchorLocal.width
            val anchorH = anchorLocal.height
            val glyphPlaceable = if (anchorW > 1f && anchorH > 1f) {
                subcompose("fit-new-menu-glyph", {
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
                            .padding(horizontal = 10.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Row(
                            Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = entry.triggerLabel,
                                modifier = Modifier.weight(1f),
                                style = entry.textStyle,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(Modifier.width(2.dp))
                            Text(
                                text = "⌄",
                                style = entry.textStyle.copy(fontSize = 13.sp),
                                color = colors.onSurface.copy(alpha = 0.72f),
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.graphicsLayer { translationY = (-2).dp.toPx() }
                            )
                        }
                    }
                }).first().measure(Constraints.fixed(anchorW.roundToInt().coerceAtLeast(1), anchorH.roundToInt().coerceAtLeast(1)))
            } else null

            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(heroBounds.left.roundToInt(), heroBounds.top.roundToInt())
                glyphPlaceable?.place(anchorLocal.left.roundToInt(), anchorLocal.top.roundToInt())
                contentPlaceable.place(cardRect.left.roundToInt(), cardRect.top.roundToInt())
            }
        }
    }
}

@Composable
private fun FitMochiMenuContent(
    host: FitMochiMenuState,
    entry: FitMochiMenuState.Entry,
    hoverColor: Color,
    colors: androidx.compose.material3.ColorScheme,
    cardCornerPx: Float,
    anchorCornerPx: Float,
    haptics: FitHaptics,
    densityPx: Float
) {
    val items = entry.items
    val menuTag = entry.menuTestTag
    val scrollState = remember(entry.token) { ScrollState(0) }
    SideEffect { host.scrollOffsetPx = scrollState.value.toFloat() }
    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxSize()
            .then(if (menuTag != null) Modifier.testTag(menuTag) else Modifier)
            .graphicsLayer {
                val card = host.cardLocal
                if (card.width > 0f) {
                    val f = fitMorphFrame(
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
                    val blurPx = f.blurDp * densityPx
                    renderEffect = if (blurPx > 0.1f) BlurEffect(blurPx, blurPx, androidx.compose.ui.graphics.TileMode.Clamp) else null
                }
            }
            .verticalScroll(scrollState)
    ) {
        Spacer(Modifier.height(FitMenuInset))
        items.forEachIndexed { index, item ->
            val hovered = host.hoverIndex == index && item.clickable
            val hoverAlpha by animateFloatAsState(
                targetValue = if (hovered) 1f else 0f,
                animationSpec = tween(durationMillis = 90),
                label = "fitNewMenuHover"
            )
            val rowModifier = Modifier
                .fillMaxWidth()
                .height(FitMenuRowHeight)
                .then(if (item.testTag != null) Modifier.testTag(item.testTag!!) else Modifier)
                .let { base ->
                    if (item.clickable) {
                        base.pointerInput(index, host.visible) {
                            if (!host.visible) return@pointerInput
                            awaitEachGesture {
                                val down = awaitFirstDown(requireUnconsumed = false)
                                host.setHover(index)
                                var dragged = false
                                var up = false
                                while (true) {
                                    val e = awaitPointerEvent()
                                    val c = e.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!c.pressed) {
                                        if (!dragged && !c.isConsumed) up = true
                                        break
                                    }
                                    if (c.positionChange().getDistance() > viewConfiguration.touchSlop || c.isConsumed) {
                                        dragged = true
                                    }
                                    // 不消费 move：让外层 verticalScroll 在长列表时能接手滚动
                                }
                                if (up) {
                                    haptics.confirm()
                                    host.selectFromTap(index)
                                } else {
                                    host.setHover(-1)
                                }
                            }
                        }
                    } else base
                }
            Box(rowModifier) {
                if (item.divider && index > 0) {
                    Canvas(Modifier.fillMaxWidth().height(1.dp).align(Alignment.TopCenter)) {
                        drawRect(
                            color = colors.onSurface.copy(alpha = 0.12f),
                            topLeft = Offset(20.dp.toPx(), 0f),
                            size = Size(size.width - 40.dp.toPx(), 1.dp.toPx())
                        )
                    }
                }
                // 按压高亮：22dp 内圆角（面板 32dp - inset 10dp），在按住的行上淡入
                Box(
                    Modifier
                        .matchParentSize()
                        .graphicsLayer { alpha = hoverAlpha }
                        .background(hoverColor, RoundedCornerShape(22.dp))
                )
                val tint = when {
                    item.destructive -> colors.error
                    !item.clickable -> colors.onSurface.copy(alpha = 0.55f)
                    else -> colors.onSurface
                }
                if (item.iconRes != null) {
                    Icon(
                        painter = painterResource(item.iconRes),
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = 14.dp)
                            .size(20.dp)
                    )
                } else if (item.selected) {
                    FitCheckGlyph(
                        color = tint,
                        modifier = Modifier
                            .align(Alignment.CenterStart)
                            .padding(start = FitMenuCheckStart)
                            .size(20.dp)
                    )
                }
                Text(
                    text = item.label,
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .padding(start = FitMenuTextStart, end = 18.dp),
                    color = tint,
                    style = TextStyle(
                        fontSize = 17.sp,
                        lineHeight = 22.sp,
                        fontWeight = FontWeight.Normal
                    ),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Spacer(Modifier.height(FitMenuInset))
    }
}

@Composable
private fun FitCheckGlyph(color: Color, modifier: Modifier = Modifier) {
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

private class FitMorphFrame(
    val platter: Rect,
    val radiusPx: Float,
    val droplet: Rect,
    val blendPx: Float,
    val settled: Float,
    val absorbed: Float,
    val reveal: Float,
    val blurDp: Float,
    val contentScale: Float,
    val glyphAlpha: Float,
    val glyphBlurDp: Float,
    val glassAlpha: Float
)

private fun fitHeroBounds(f: FitMorphFrame): Rect {
    val pad = f.blendPx.coerceAtLeast(0f) * 0.30f + 6f
    return Rect(
        min(f.platter.left, f.droplet.left) - pad,
        min(f.platter.top, f.droplet.top) - pad,
        max(f.platter.right, f.droplet.right) + pad,
        max(f.platter.bottom, f.droplet.bottom) + pad
    )
}

private fun fitSpring(stiffness: Float, ratio: Float, t: Float): Float {
    if (t <= 0f) return 0f
    val w = sqrt(stiffness)
    val zw = ratio * w
    val wd = w * sqrt(1f - ratio * ratio)
    return 1f - exp(-zw * t) * (cos(wd * t) + zw / wd * sin(wd * t))
}

private fun fitOpenSpring(t: Float): Float = fitSpring(400f, 0.754f, t)

private fun fitRiseAndFall(t: Float, peak: Float, sharpness: Float): Float {
    if (t <= 0f) return 0f
    val x = t / peak
    return x.pow(sharpness) * exp(sharpness * (1f - x))
}

private fun fitReopenProgress(closeFrom: Float, value: Float): Float {
    val t = (1f - value / closeFrom.coerceAtLeast(1e-3f)).coerceIn(0f, 1f) * FitMorphCloseSeconds
    val ringing = 1f - FitEaseIn.transform(((t - 0.4f) / 0.1f).coerceIn(0f, 1f))
    val closing = 1f + (fitSpring(165f, 0.8f, t) - 1f) * ringing
    val opened = if (closeFrom >= 1f) 1f else fitOpenSpring(closeFrom * FitMorphOpenSeconds).coerceIn(0f, 1f)
    val settled = (1f - closing).coerceIn(0f, 1f) * opened.coerceIn(0f, 1f)
    var lo = 0f
    var hi = FitMorphOpenSeconds
    repeat(24) {
        val mid = (lo + hi) / 2f
        if (fitOpenSpring(mid).coerceIn(0f, 1f) < settled) lo = mid else hi = mid
    }
    return (hi / FitMorphOpenSeconds).coerceIn(0f, 1f)
}

private fun fitSmooth01(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun fitLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun fitRectAt(center: Offset, w: Float, h: Float): Rect =
    Rect(center.x - w / 2f, center.y - h / 2f, center.x + w / 2f, center.y + h / 2f)

private fun fitBeyondRound(anchor: Rect): Size =
    Size(max(0f, anchor.width - anchor.height), max(0f, anchor.height - anchor.width))

private class FitOpening(val platter: Rect, val radius: Float, val droplet: Rect, val progress: Float)

private fun fitOpening(t: Float, anchor: Rect, card: Rect, cardRadius: Float, density: Float): FitOpening {
    val progress = fitOpenSpring(t)
    val scale = fitLerp(FitPlatterInControl * min(anchor.width, anchor.height) / card.width.coerceAtLeast(1f), 1f, progress)
    val height = fitLerp(card.width, card.height, progress)
    val toCard = card.center.y - anchor.center.y
    val distance = abs(toCard) / density.coerceAtLeast(1e-3f)
    val dip = sign(toCard) * (min(1f, distance / 30f) * 23f + 0.124f * distance) * density *
        fitRiseAndFall(t, 0.098f, 3.3f)
    val beyond = fitBeyondRound(anchor)
    val left = (1f - progress).coerceIn(0f, 1f)
    val platterW = max(0f, card.width * scale + beyond.width * left)
    val platterH = max(0f, height * scale + beyond.height * left)
    val center = Offset(fitLerp(anchor.center.x, card.center.x, progress), fitLerp(anchor.center.y, card.center.y, progress) + dip)
    val platter = fitRectAt(center, platterW, platterH)
    val corners = cardRadius + card.width * FitCornersReachPerWidth * (1f - fitSpring(324f, 0.75f, max(0f, t - FitCornersDelay)))
    val extent = fitLerp(1f, FitDropletShare, progress)
    val blendPx = FitMorphBlendDp * density
    val inset = max(anchor.width, anchor.height) * FitDropletShare / 2f + blendPx + FitRimDepthDp * density
    val sunk = Offset(fitLerp(anchor.center.x, card.center.x, FitDropletShare), fitLerp(anchor.center.y, card.center.y, FitDropletShare))
    val target = if (card.width <= inset * 2f || card.height <= inset * 2f) {
        card.center
    } else {
        Offset(sunk.x.coerceIn(card.left + inset, card.right - inset), sunk.y.coerceIn(card.top + inset, card.bottom - inset))
    }
    val droplet = fitRectAt(
        Offset(fitLerp(anchor.center.x, target.x, progress), fitLerp(anchor.center.y, target.y, progress)),
        anchor.width * extent,
        anchor.height * extent
    )
    return FitOpening(platter, max(0f, min(height / 2f, corners) * scale), droplet, progress)
}

private fun fitMerged(platter: Rect, radius: Float, droplet: Rect, blendPx: Float): Boolean {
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

private fun fitInsideGap(outer: Rect, outerR: Float, inner: Rect): Float {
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

private fun fitContainedBlend(blend: Float, platter: Rect, radius: Float, droplet: Rect): Float {
    if (blend <= 0f) return 0f
    val pill = min(droplet.width, droplet.height) / 2f
    val c = max(fitInsideGap(droplet, pill, platter), fitInsideGap(platter, radius, droplet))
    return min(blend, abs(c))
}

private fun fitLiquidPath(platter: Rect, radiusPx: Float, droplet: Rect, blendPx: Float): Path {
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
    // 720 段极坐标采样，避免 32dp 圆角出现多边形折线。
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

private fun fitMorphFrame(
    closing: Boolean,
    openT: Float,
    closeT: Float,
    closeFromP: Float,
    anchor: Rect,
    anchorRadius: Float,
    card: Rect,
    cardRadius: Float,
    density: Float
): FitMorphFrame {
    val cardW = card.width.coerceAtLeast(1f)
    val cardH = card.height.coerceAtLeast(1f)
    val fallbackDroplet = fitRectAt(anchor.center, anchor.width * FitDropletShare, anchor.height * FitDropletShare)
    val blendPx = FitMorphBlendDp * density
    if (cardW <= 1f || cardH <= 1f || anchor.width <= 0f) {
        return FitMorphFrame(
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
        val t = openT.coerceIn(0f, FitMorphOpenSeconds)
        val o = fitOpening(t, anchor, card, cardRadius, density)
        val settled = o.progress.coerceIn(0f, 1f)
        val under = min(1f, settled / FitGlyphUnderAt)
        val blur = sqrt(
            (4f * (1f - settled)) * (4f * (1f - settled)) +
                (1.9f * fitRiseAndFall(t, 0.069f, 2.1f)) * (1.9f * fitRiseAndFall(t, 0.069f, 2.1f))
        )
        val merged = fitMerged(o.platter, o.radius, o.droplet, blendPx)
        val ramp = FitEaseOut.transform((t / FitBlendRampSeconds).coerceIn(0f, 1f))
        val blend = if (merged) 0f else fitContainedBlend(blendPx * ramp, o.platter, o.radius, o.droplet)
        return FitMorphFrame(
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
            glassAlpha = fitSmooth01(0.12f, 0.55f, settled)
        )
    }
    val startT = if (closeFromP >= 0.999f) null else closeFromP * FitMorphOpenSeconds
    val o = startT?.let { fitOpening(it, anchor, card, cardRadius, density) }
    val from = o?.platter ?: card
    val fromRadius = o?.radius ?: cardRadius
    val fromDroplet = o?.droplet ?: fitRectAt(
        Offset(fitLerp(anchor.center.x, from.center.x, FitDropletShare), fitLerp(anchor.center.y, from.center.y, FitDropletShare)),
        anchor.width * FitDropletShare,
        anchor.height * FitDropletShare
    )
    val t = closeT.coerceIn(0f, FitMorphCloseSeconds)
    val ringing = 1f - FitEaseIn.transform(((t - 0.4f) / 0.1f).coerceIn(0f, 1f))
    val progress = 1f + (fitSpring(165f, 0.8f, t) - 1f) * ringing
    val toCard = from.center.y - anchor.center.y
    val away = sign(toCard)
    val dist = abs(toCard) / density.coerceAtLeast(1e-3f)
    val dip = min(0.21f * dist, 22f) * density * fitRiseAndFall(t, 0.072f, 2.4f)
    val lift = min(0.25f * dist, 19f) * density * fitRiseAndFall(t, 0.176f, 4.9f)
    val scale = fitLerp(1f, FitPlatterInControl * min(anchor.width, anchor.height) / max(from.width, from.height).coerceAtLeast(1f), progress)
    val beyond = fitBeyondRound(anchor)
    val pc = progress.coerceIn(0f, 1f)
    val platterW = max(0f, from.width * scale + beyond.width * pc)
    val platterH = max(0f, fitLerp(from.height, from.width, progress) * scale + beyond.height * pc)
    val platterCenter = Offset(
        fitLerp(from.center.x, anchor.center.x, progress),
        fitLerp(from.center.y, anchor.center.y, progress) + away * dip * ringing
    )
    val platter = fitRectAt(platterCenter, platterW, platterH)
    val radius = max(0f, fitLerp(fromRadius, from.width / 2f, progress) * scale)
    val droplet = fitRectAt(
        Offset(
            fitLerp(fromDroplet.center.x, anchor.center.x, progress),
            fitLerp(fromDroplet.center.y, anchor.center.y, progress) - away * lift * ringing
        ),
        fitLerp(fromDroplet.width, anchor.width, progress),
        fitLerp(fromDroplet.height, anchor.height, progress)
    )
    val absorbed = FitEaseInOut.transform(((t / FitMorphCloseSeconds - 0.6f) / 0.3f).coerceIn(0f, 1f))
    val blend = fitContainedBlend(
        blendPx * min(1f, t / 0.05f) * (1f - absorbed),
        platter,
        radius,
        droplet
    )
    val out = FitEaseOut.transform((t / FitContentOut).coerceIn(0f, 1f))
    val reveal = (o?.progress?.coerceIn(0f, 1f) ?: 1f) * (1f - out)
    val settled = (1f - progress).coerceIn(0f, 1f)
    return FitMorphFrame(
        platter = platter,
        radiusPx = radius,
        droplet = droplet,
        blendPx = blend,
        settled = settled,
        absorbed = absorbed,
        reveal = reveal,
        blurDp = 8f * (1f - reveal),
        contentScale = min(platter.width / cardW, platter.height / cardH).coerceAtLeast(0.01f),
        glyphAlpha = fitLerp(0.2f, 1f, FitGlyphCurve.transform((t / FitGlyphIn).coerceIn(0f, 1f))),
        glyphBlurDp = 0f,
        glassAlpha = fitSmooth01(0.12f, 0.55f, settled) * (1f - absorbed)
    )
}
