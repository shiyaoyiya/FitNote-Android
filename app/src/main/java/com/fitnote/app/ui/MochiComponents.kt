package com.fitnote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BasicTooltipBox
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.UnplacedAwareModifierNode
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.fitnote.app.R
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.FitCheckbox
import com.fitnote.app.ui.components.FitDarkPalette
import com.fitnote.app.ui.components.GlassMorphDialog
import com.fitnote.app.ui.components.GlassMorphDialogHost
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.LocalFitGlassInsideDialog
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassDialogWallClockMotion
import com.fitnote.app.ui.components.LocalGlassMorphDialog
import com.fitnote.app.ui.components.LocalStaticGlassStyle
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.fitGlassEdgeHighlight
import com.fitnote.app.ui.components.rememberFitHaptics
import com.fitnote.app.ui.components.rememberGlassMorphDialogHostState
import com.fitnote.app.ui.components.withGlassDialogWallClockMotion
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.min
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * FitNote 自研的 Mochi 风格组件（复选框 / 单选 / 提示 / 跑马灯 / 引导 / 分段控件 / 列表行）。
 * 原先位于调试页文件 MochiCompareSelfMade.kt，因被 MochiBridge、FitNoteRoot、CalendarScreens 等正式代码引用，
 * 现单独存放在这里；不依赖 ui.feice.mochi.* 库。
 */
internal fun demoMochiSpring(response: Float, damping: Float): FiniteAnimationSpec<Float> {
    val stiffness = (2f * PI.toFloat() / response) * (2f * PI.toFloat() / response)
    return if (damping >= 1f) {
        spring(dampingRatio = damping, stiffness = stiffness, visibilityThreshold = 0.0005f)
    } else {
        spring(dampingRatio = damping, stiffness = stiffness, visibilityThreshold = 0.0005f)
    }
}

@Composable
private fun demoBodyStyle(): TextStyle = MaterialTheme.typography.bodyLarge

@Composable
private fun demoSubheadStyle(): TextStyle = MaterialTheme.typography.bodyMedium

@Composable
private fun demoFootnoteStyle(): TextStyle = MaterialTheme.typography.bodySmall

// ---------------------------------------------------------------------------
// 1. 复选框（对应 MochiCheckbox）
// ---------------------------------------------------------------------------

@Composable
internal fun DemoMochiCheckbox(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val haptics = rememberFitHaptics()
    val target = if (checked) 1f else 0f
    val progress by animateFloatAsState(
        targetValue = target,
        animationSpec = demoMochiSpring(response = 0.28f, damping = 1f),
        label = "demo-check"
    )
    val currentChecked by rememberUpdatedState(checked)
    val currentOnChange by rememberUpdatedState(onCheckedChange)
    val ringColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
    val checkedColor = MaterialTheme.colorScheme.primary
    val checkColor = MaterialTheme.colorScheme.onPrimary
    val interactive = onCheckedChange != null
    Box(
        modifier
            .size(24.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .then(
                if (!interactive) Modifier else Modifier
                    .semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(checked)
                        if (!enabled) {
                            disabled()
                        } else {
                            onClick {
                                haptics.confirm()
                                currentOnChange?.invoke(!currentChecked)
                                true
                            }
                        }
                    }
                    .then(
                        if (enabled) {
                            Modifier.pointerInput(Unit) {
                                detectTapGestures {
                                    haptics.confirm()
                                    currentOnChange?.invoke(!currentChecked)
                                }
                            }
                        } else Modifier
                    )
            )
            .drawWithCache {
                val r = size.minDimension / 2f
                val ringRadius = r - 0.75.dp.toPx()
                val ringStroke = Stroke(1.5.dp.toPx())
                val checkStroke = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                val fullCheck = Path().apply {
                    moveTo(size.width * 0.28f, size.height * 0.52f)
                    lineTo(size.width * 0.44f, size.height * 0.67f)
                    lineTo(size.width * 0.73f, size.height * 0.36f)
                }
                val measure = PathMeasure().also { it.setPath(fullCheck, false) }
                val segment = Path()
                onDrawBehind {
                    val p = progress.coerceIn(0f, 1f)
                    if (p < 1f) drawCircle(ringColor, ringRadius, style = ringStroke)
                    if (p > 0f) {
                        drawCircle(checkedColor, r * (0.6f + 0.4f * p), alpha = p)
                        if (p >= 1f) {
                            drawPath(fullCheck, checkColor, style = checkStroke)
                        } else {
                            segment.reset()
                            measure.getSegment(0f, measure.length * p, segment, true)
                            drawPath(segment, checkColor, style = checkStroke)
                        }
                    }
                }
            }
    )
}

// ---------------------------------------------------------------------------
// 2. 单选框（对应 MochiRadioButton）
// ---------------------------------------------------------------------------

@Composable
internal fun DemoMochiRadioButton(
    selected: Boolean,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val fraction by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = demoMochiSpring(response = 0.28f, damping = 1f),
        label = "demo-radio"
    )
    val selectedColor = MaterialTheme.colorScheme.primary
    val unselectedColor = MaterialTheme.colorScheme.outline
    val inputModifier = if (onClick == null) {
        Modifier
    } else {
        Modifier
            .sizeIn(minWidth = 44.dp, minHeight = 44.dp)
            .selectable(
                selected = selected,
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick
            )
    }
    Box(modifier.then(inputModifier), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(24.dp).alpha(if (enabled) 1f else 0.4f)) {
            val progress = fraction.coerceIn(0f, 1f)
            val stroke = 2.dp.toPx().coerceAtMost(size.minDimension / 2f)
            val radius = (size.minDimension - stroke) / 2f
            drawCircle(lerp(unselectedColor, selectedColor, progress), radius, style = Stroke(stroke))
            if (progress > 0f) drawCircle(selectedColor, radius * 0.55f * progress)
        }
    }
}

// ---------------------------------------------------------------------------
// 3. 工具提示（对应 MochiTooltip）
// ---------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun DemoMochiTooltip(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit
) {
    val density = LocalDensity.current
    val position = remember(density) {
        with(density) { DemoTooltipPosition(6.dp.roundToPx(), 8.dp.roundToPx()) }
    }
    val state = androidx.compose.foundation.rememberBasicTooltipState(isPersistent = false)
    val active = enabled && text.isNotBlank()
    if (!active && state.isVisible) SideEffect { state.dismiss() }
    BasicTooltipBox(
        positionProvider = position,
        modifier = modifier,
        state = state,
        focusable = false,
        enableUserInput = active,
        tooltip = {
            Text(
                text = text,
                modifier = Modifier
                    .widthIn(max = 280.dp)
                    .background(MaterialTheme.colorScheme.inverseSurface, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                color = MaterialTheme.colorScheme.inverseOnSurface,
                style = demoFootnoteStyle()
            )
        },
        content = content
    )
}

private class DemoTooltipPosition(
    private val gap: Int,
    private val margin: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val x = anchorBounds.center.x - popupContentSize.width / 2
        val above = anchorBounds.top - gap - popupContentSize.height
        val below = anchorBounds.bottom + gap
        val spaceBelow = windowSize.height - below - popupContentSize.height
        val y = if (above >= margin || above >= spaceBelow) above else below
        return IntOffset(
            demoClamp(x, windowSize.width - popupContentSize.width, margin),
            demoClamp(y, windowSize.height - popupContentSize.height, margin)
        )
    }

    private fun demoClamp(value: Int, available: Int, margin: Int): Int {
        if (available <= 0) return 0
        val inset = min(margin, available / 2)
        return value.coerceIn(inset, available - inset)
    }
}

// ---------------------------------------------------------------------------
// 4. 跑马灯（对应 MochiMarqueeText）
// ---------------------------------------------------------------------------

@Composable
internal fun DemoMochiMarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Color.Unspecified,
    style: TextStyle = LocalTextStyle.current,
    iterations: Int = 1,
    velocity: Dp = 30.dp,
    pauseMillis: Int = 1200,
    fadeLength: Dp = 12.dp
) {
    val resolvedColor = if (color == Color.Unspecified) LocalContentColor.current else color
    val line = remember(text) { text.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ') }
    val density = LocalDensity.current
    val speed = with(density) { velocity.toPx() }
    val fadePx = with(density) { fadeLength.toPx() }
    val moving = enabled && iterations > 0
    if (moving) {
        val scroll = remember { ScrollState(0) }
        LaunchedEffect(scroll, iterations, speed, pauseMillis) {
            var returning = false
            var completed = 0
            snapshotFlow { scroll.maxValue }.collectLatest { end ->
                if (end <= 0 || end == Int.MAX_VALUE) {
                    returning = false
                    return@collectLatest
                }
                while (completed < iterations) {
                    if (!returning) {
                        if (scroll.value == 0) delay(pauseMillis.toLong())
                        demoReadScrollTo(scroll, end, speed)
                        returning = true
                        delay(pauseMillis.toLong())
                    }
                    demoReadScrollTo(scroll, 0, speed)
                    returning = false
                    completed++
                }
            }
        }
        Text(
            text = line,
            modifier = modifier
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    val w = size.width
                    if (w <= 0f) return@drawWithContent
                    val hideLeft = scroll.value > 0
                    val hideRight = scroll.value < scroll.maxValue
                    if (!hideLeft && !hideRight) return@drawWithContent
                    val f = (fadePx / w).coerceIn(0f, 0.5f)
                    val brush = when {
                        hideLeft && hideRight -> Brush.horizontalGradient(
                            0f to Color.Transparent,
                            f to Color.Black,
                            1f - f to Color.Black,
                            1f to Color.Transparent
                        )
                        hideLeft -> Brush.horizontalGradient(
                            0f to Color.Transparent,
                            f to Color.Black
                        )
                        else -> Brush.horizontalGradient(
                            1f - f to Color.Black,
                            1f to Color.Transparent
                        )
                    }
                    drawRect(brush = brush, blendMode = BlendMode.DstIn)
                }
                .horizontalScroll(scroll, enabled = false),
            color = resolvedColor,
            style = style,
            maxLines = 1,
            softWrap = false
        )
    } else {
        Text(
            text = line,
            modifier = modifier,
            color = resolvedColor,
            style = style,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private suspend fun demoReadScrollTo(scroll: ScrollState, target: Int, pixelsPerSecond: Float) {
    val distance = abs(target - scroll.value)
    if (distance == 0) return
    val duration = (distance * 1000f / pixelsPerSecond).roundToInt().coerceAtLeast(1)
    scroll.animateScrollTo(target, tween(duration, easing = androidx.compose.animation.core.LinearEasing))
}

// ---------------------------------------------------------------------------
// 5. 首页引导（对应 MochiGuideHost / MochiTipCard / mochiGuideAnchor）
// ---------------------------------------------------------------------------

internal data class DemoMochiGuideStep(val anchorKey: String, val title: String, val message: String? = null)

internal fun Modifier.demoMochiGuideAnchor(key: String): Modifier = this then DemoGuideAnchorElement(key)

private val LocalDemoGuideAnchors = staticCompositionLocalOf<DemoGuideAnchors?> { null }

private class DemoGuideAnchors {
    private data class Entry(val owner: Any, val bounds: Rect)
    private val entries = mutableStateMapOf<String, Entry>()

    fun bounds(key: String): Rect? = entries[key]?.bounds

    fun place(key: String, owner: Any, bounds: Rect) {
        if (bounds.isEmpty) remove(key, owner) else entries[key] = Entry(owner, bounds)
    }

    fun remove(key: String, owner: Any) {
        if (entries[key]?.owner === owner) entries.remove(key)
    }
}

private data class DemoGuideAnchorElement(val key: String) : ModifierNodeElement<DemoGuideAnchorNode>() {
    override fun create(): DemoGuideAnchorNode = DemoGuideAnchorNode(key)

    override fun update(node: DemoGuideAnchorNode) {
        node.update(key)
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "demoMochiGuideAnchor"
        properties["key"] = key
    }
}

private class DemoGuideAnchorNode(private var key: String) :
    Modifier.Node(),
    GlobalPositionAwareModifierNode,
    UnplacedAwareModifierNode,
    CompositionLocalConsumerModifierNode {
    private var anchors: DemoGuideAnchors? = null
    private var coordinates: LayoutCoordinates? = null

    fun update(newKey: String) {
        if (key == newKey) return
        anchors?.remove(key, this)
        key = newKey
        coordinates?.takeIf { it.isAttached }?.let { onGloballyPositioned(it) }
    }

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        val current = currentValueOf(LocalDemoGuideAnchors)
        if (current !== anchors) anchors?.remove(key, this)
        anchors = current
        this.coordinates = coordinates
        current?.place(key, this, coordinates.boundsInWindow())
    }

    override fun onUnplaced() = clear()
    override fun onReset() = clear()
    override fun onDetach() = clear()

    private fun clear() {
        anchors?.remove(key, this)
        anchors = null
        coordinates = null
    }
}

@Composable
internal fun DemoMochiGuideHost(
    step: DemoMochiGuideStep?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    tipWidth: Dp = 300.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val anchors = remember { DemoGuideAnchors() }
    Box(modifier) {
        CompositionLocalProvider(LocalDemoGuideAnchors provides anchors) { content() }
        BackHandler(enabled = step != null, onBack = onDismiss)
        DemoGuideLayer(step, anchors, onDismiss, tipWidth, Modifier.matchParentSize())
    }
}

private data class PlacedDemoGuide(val step: DemoMochiGuideStep, val bounds: Rect)

@Composable
private fun DemoGuideLayer(
    step: DemoMochiGuideStep?,
    anchors: DemoGuideAnchors,
    onDismiss: () -> Unit,
    tipWidth: Dp,
    modifier: Modifier = Modifier
) {
    var viewport by remember { mutableStateOf(Rect.Zero) }
    val target = step?.let { anchors.bounds(it.anchorKey) }
    val bounds = target?.intersect(viewport)?.takeUnless { it.isEmpty }?.translate(-viewport.topLeft)
    val active = if (step != null && bounds != null) PlacedDemoGuide(step, bounds) else null
    var previous by remember { mutableStateOf<PlacedDemoGuide?>(null) }
    val opacity by animateFloatAsState(
        targetValue = if (active != null) 1f else 0f,
        animationSpec = if (active != null) {
            tween(150, easing = FastOutSlowInEasing)
        } else {
            tween(120, easing = FastOutLinearInEasing)
        },
        label = "demo-guide-opacity"
    )
    val currentDismiss by rememberUpdatedState(onDismiss)
    if (active != null) SideEffect { previous = active }
    val shown = active ?: previous?.takeIf { step == null && opacity > 0f }
    val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val scrim = Color.Black.copy(alpha = if (dark) 0.5f else 0.3f)
    Box(
        modifier
            .onGloballyPositioned {
                viewport = Rect(it.positionInWindow(), it.size.toSize())
            }
    ) {
        if (shown == null) return@Box
        val frame = demoGuideFrame(shown.bounds)
        val shape = RoundedCornerShape(12.dp)
        Layout(
            modifier = Modifier
                .matchParentSize()
                .drawWithCache {
                    val hole = frame.inflate(4.dp.toPx())
                    val path = Path().apply {
                        addOutline(shape.createOutline(hole.size, layoutDirection, this@drawWithCache))
                        translate(hole.topLeft)
                    }
                    onDrawBehind {
                        clipPath(path, ClipOp.Difference) { drawRect(scrim, alpha = opacity) }
                    }
                },
            content = {
                if (active != null) {
                    repeat(4) {
                        Spacer(Modifier.pointerInput(Unit) { detectTapGestures { currentDismiss() } })
                    }
                }
                DemoMochiTipCard(
                    title = shown.step.title,
                    message = shown.step.message,
                    onDismiss = { if (active?.step == shown.step) currentDismiss() },
                    modifier = Modifier
                        .graphicsLayer { alpha = opacity }
                        .pointerInput(Unit) { detectTapGestures {} }
                )
            }
        ) { children, constraints ->
            val width = constraints.maxWidth
            val height = constraints.maxHeight
            val margin = 16.dp.toPx()
            val gap = 12.dp.toPx()
            val w = min(tipWidth.toPx(), width - margin * 2f).coerceAtLeast(1f)
            val tip = children.last().measure(Constraints(minWidth = w.roundToInt(), maxWidth = w.roundToInt(), maxHeight = height))
            val cx = (frame.center.x - tip.width / 2f).coerceIn(margin, (width - margin - tip.width).coerceAtLeast(margin))
            val below = frame.bottom + gap
            val above = frame.top - gap - tip.height
            val cy = when {
                below + tip.height <= height - margin -> below
                above >= margin -> above
                else -> below.coerceIn(margin, (height - margin - tip.height).coerceAtLeast(margin))
            }
            val hit = shown.bounds
            val left = hit.left.roundToInt().coerceIn(0, width)
            val right = hit.right.roundToInt().coerceIn(left, width)
            val top = hit.top.roundToInt().coerceIn(0, height)
            val bottom = hit.bottom.roundToInt().coerceIn(top, height)
            val blockers = if (active == null) {
                null
            } else {
                listOf(
                    children[0].measure(Constraints.fixed(width, top)),
                    children[1].measure(Constraints.fixed(width, height - bottom)),
                    children[2].measure(Constraints.fixed(left, bottom - top)),
                    children[3].measure(Constraints.fixed(width - right, bottom - top))
                )
            }
            layout(width, height) {
                if (blockers != null) {
                    blockers[0].place(0, 0)
                    blockers[1].place(0, bottom)
                    blockers[2].place(0, top)
                    blockers[3].place(right, top)
                }
                tip.place(cx.roundToInt(), cy.roundToInt())
            }
        }
    }
}

@Composable
private fun demoGuideFrame(target: Rect): Rect {
    val motion = demoMochiSpring(response = 0.28f, damping = 1f)
    val left by animateFloatAsState(target.left, motion, label = "demoGuideLeft")
    val top by animateFloatAsState(target.top, motion, label = "demoGuideTop")
    val width by animateFloatAsState(target.width, motion, label = "demoGuideWidth")
    val height by animateFloatAsState(target.height, motion, label = "demoGuideHeight")
    return Rect(left, top, left + width.coerceAtLeast(1f), top + height.coerceAtLeast(1f))
}

@Composable
private fun DemoMochiTipCard(
    title: String,
    message: String?,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val container = if (dark) colors.surfaceContainer else colors.surfaceContainerLowest
    val shape = RoundedCornerShape(22.dp)
    Box(modifier.fillMaxWidth().background(container, shape)) {
        Row(
            Modifier.fillMaxWidth().padding(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = demoBodyStyle().copy(fontWeight = FontWeight.SemiBold),
                    color = colors.onSurface
                )
                if (message != null) {
                    Text(
                        message,
                        style = demoSubheadStyle(),
                        color = colors.onSurfaceVariant
                    )
                }
            }
            Box(
                Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .clickable(interactionSource = null, indication = null, onClick = onDismiss),
                contentAlignment = Alignment.Center
            ) {
                Canvas(Modifier.size(11.dp)) {
                    val stroke = 1.6.dp.toPx()
                    val c = colors.onSurfaceVariant
                    drawLine(c, Offset(0f, 0f), Offset(size.width, size.height), stroke, StrokeCap.Round)
                    drawLine(c, Offset(size.width, 0f), Offset(0f, size.height), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 6. 分段选择（对应 MochiSegmentedControl，FitSegmentedControl 的配色）
// ---------------------------------------------------------------------------

private fun demoMochiSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun demoMochiLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private fun demoMochiRubberBand(overshoot: Float, dimension: Float, max: Float): Float {
    if (max <= 0f || dimension <= 0f || overshoot == 0f) return 0f
    val f = (1f - 1f / (abs(overshoot) * 0.55f / dimension + 1f)) * dimension
    val pulled = f / (1f + f / max)
    return if (overshoot < 0f) -pulled else pulled
}

/** 与 Mochi 同一套半隐式欧拉弹簧：给定 response / damping，每帧独立积分。 */
private class DemoSpring1D(var response: Float, var damping: Float) {
    var value = 0f
    var velocity = 0f
    fun step(target: Float, dt: Float): Float {
        val omega = 2f * PI.toFloat() / response
        var x = value
        var v = velocity
        val steps = (dt / (1f / 240f)).toInt().coerceAtLeast(1)
        val h = dt / steps
        repeat(steps) {
            val a = (target - x) * omega * omega - v * (2f * damping * omega)
            v += a * h
            x += v * h
        }
        value = x
        velocity = v
        return x
    }
}

@androidx.compose.runtime.Stable
private class DemoMochiSegmentedState(initial: Float) {
    var pos by mutableFloatStateOf(initial)
        private set
    var tail by mutableFloatStateOf(initial)
        private set
    var vel by mutableFloatStateOf(0f)
        private set
    var shift by mutableStateOf(Offset.Zero)
        private set
    var held by mutableStateOf(false)
    var pressed by mutableIntStateOf(-1)
    var finger = initial
    var drag = Offset.Zero

    private val wakeChannel = Channel<Unit>(Channel.CONFLATED)
    private var settle: Int? = null
    private var settleFrames = 0
    private var lastNanos = 0L
    private val headSpring = DemoSpring1D(0.42f, 0.72f)
    private val tailSpring = DemoSpring1D(0.24f, 0.9f)
    private val shiftXSpring = DemoSpring1D(0.3f, 0.62f)
    private val shiftYSpring = DemoSpring1D(0.3f, 0.62f)

    fun wake() {
        wakeChannel.trySend(Unit)
    }

    fun release(target: Int?) {
        held = false
        drag = Offset.Zero
        settle = target
        settleFrames = 6
        wake()
    }

    private fun target(n: Int, selected: Int): Float {
        if (held) {
            val c = finger.coerceIn(0f, (n - 1).toFloat())
            return c + demoMochiRubberBand(finger - c, 1f, 0.35f)
        }
        val s = settle
        if (s != null) {
            when {
                s == selected -> settle = null
                settleFrames-- <= 0 -> settle = null
                else -> return s.toFloat()
            }
        }
        return selected.toFloat()
    }

    suspend fun run(
        n: Int,
        selected: () -> Int,
        barW: () -> Float,
        barH: () -> Float,
        maxShiftX: Float,
        maxShiftY: Float
    ) {
        headSpring.value = pos
        headSpring.velocity = 0f
        tailSpring.value = tail
        tailSpring.velocity = 0f
        shiftXSpring.value = shift.x
        shiftXSpring.velocity = 0f
        shiftYSpring.value = shift.y
        shiftYSpring.velocity = 0f
        while (true) {
            val s = selected()
            if (settle == s) settle = null
            val t = target(n, s)
            val resting = !held && settle == null &&
                abs(pos - t) < 0.001f && abs(vel) < 0.01f &&
                abs(tail - t) < 0.001f && abs(tailSpring.velocity) < 0.01f &&
                abs(shift.x) < 0.1f && abs(shift.y) < 0.1f &&
                abs(shiftXSpring.velocity) < 1f && abs(shiftYSpring.velocity) < 1f
            if (resting) {
                pos = t
                tail = t
                vel = 0f
                shift = Offset.Zero
                headSpring.value = t
                headSpring.velocity = 0f
                tailSpring.value = t
                tailSpring.velocity = 0f
                shiftXSpring.value = 0f
                shiftXSpring.velocity = 0f
                shiftYSpring.value = 0f
                shiftYSpring.velocity = 0f
                lastNanos = 0L
                wakeChannel.receive()
                continue
            }
            val now = withFrameNanos { it }
            val dtRaw = if (lastNanos == 0L) 1f / 120f else ((now - lastNanos) / 1e9f).coerceIn(0f, 1f / 20f)
            lastNanos = now
            val motionScale = currentCoroutineContext()[MotionDurationScale]?.scaleFactor ?: 1f
            if (motionScale <= 0.001f) {
                pos = t
                tail = t
                vel = 0f
                shift = Offset.Zero
                headSpring.value = t
                headSpring.velocity = 0f
                tailSpring.value = t
                tailSpring.velocity = 0f
                shiftXSpring.value = 0f
                shiftXSpring.velocity = 0f
                shiftYSpring.value = 0f
                shiftYSpring.velocity = 0f
                continue
            }
            val dt = dtRaw / motionScale
            val follow = held
            headSpring.response = if (follow) 0.22f else 0.42f
            headSpring.damping = if (follow) 0.86f else 0.72f
            pos = headSpring.step(t, dt)
            vel = headSpring.velocity
            tailSpring.response = if (follow) 0.16f else 0.24f
            tailSpring.damping = if (follow) 0.86f else 0.9f
            tail = tailSpring.step(pos, dt)
            val w = barW().coerceAtLeast(1f)
            val h = barH().coerceAtLeast(1f)
            val targetShift = if (held) {
                Offset(
                    demoMochiRubberBand(drag.x, w, maxShiftX),
                    demoMochiRubberBand(drag.y, h * 4f, maxShiftY)
                )
            } else Offset.Zero
            shift = Offset(
                shiftXSpring.step(targetShift.x, dt),
                shiftYSpring.step(targetShift.y, dt)
            )
        }
    }
}

@Composable
internal fun DemoMochiSegmentedControl(
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    items: List<String>,
    modifier: Modifier = Modifier
) {
    val n = items.size
    if (n == 0) return
    val haptics = rememberFitHaptics()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.surface.luminance() < 0.5f
    val track = colors.surfaceVariant
    val thumb = if (dark) lerp(track, Color.White, 0.16f) else Color.White
    val current = selectedIndex.coerceIn(0, n - 1)
    val currentSelected by rememberUpdatedState(current)
    val currentOnSelect by rememberUpdatedState(onSelect)
    val state = remember { DemoMochiSegmentedState(current.toFloat()) }
    val lift = remember { Animatable(1f) }
    var widthPx by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }
    val maxShift = with(density) { Offset(4.dp.toPx(), 2.dp.toPx()) }
    val style = demoFootnoteStyle()
    val selectedStyle = remember(style) { style.copy(fontWeight = FontWeight.SemiBold) }
    val transitioning by remember(state) {
        androidx.compose.runtime.derivedStateOf {
            state.held || abs(state.pos - current) > 0.001f || abs(state.vel) > 0.01f || abs(state.tail - state.pos) > 0.001f
        }
    }

    LaunchedEffect(state, current) { state.wake() }
    LaunchedEffect(state, n) {
        state.run(
            n = n,
            selected = { currentSelected },
            barW = { widthPx },
            barH = { heightPx },
            maxShiftX = maxShift.x,
            maxShiftY = maxShift.y
        )
    }

    Box(
        modifier
            .height(36.dp)
            .onGloballyPositioned {
                widthPx = it.size.width.toFloat()
                heightPx = it.size.height.toFloat()
            }
            .drawWithCache {
                onDrawBehind {
                    if (widthPx <= 0f) return@onDrawBehind
                    val w = size.width
                    val h = size.height
                    val pad = 2.dp.toPx()
                    val seg = ((w - pad * 2f) / n).coerceAtLeast(1f)
                    fun slot(x: Float): Rect {
                        val left = pad + x * seg
                        return Rect(left, pad, left + seg, h - pad)
                    }
                    val pos = state.pos
                    val back = demoMochiLerp(pos, state.tail, 0.55f)
                    val head = slot(pos)
                    val tailSlot = slot(back)
                    val span = abs(pos - back)
                    val thin = (1f - 0.16f * demoMochiSmoothstep(0f, 1.2f, span)).coerceIn(0.7f, 1f)
                    val lv = lift.value
                    val sy = 1f + (lv - 1f) * 0.6f
                    val union = Rect(
                        min(head.left, tailSlot.left),
                        head.top,
                        max(head.right, tailSlot.right),
                        head.bottom
                    )
                    val rawW = union.width * lv
                    val rawH = union.height * thin * sy
                    val shift = state.shift
                    val ind = Rect(
                        union.center.x - rawW / 2f + shift.x,
                        union.center.y - rawH / 2f + shift.y,
                        union.center.x + rawW / 2f + shift.x,
                        union.center.y + rawH / 2f + shift.y
                    )
                    val base = Rect(0f, 0f, w, h).translate(shift.x, shift.y)
                    val trackRect = Rect(
                        min(base.left, ind.left - pad),
                        base.top,
                        max(base.right, ind.right + pad),
                        base.bottom
                    )
                    drawRoundRect(
                        track,
                        topLeft = trackRect.topLeft,
                        size = trackRect.size,
                        cornerRadius = CornerRadius(trackRect.height / 2f)
                    )
                    drawRoundRect(
                        thumb,
                        topLeft = ind.topLeft,
                        size = ind.size,
                        cornerRadius = CornerRadius(ind.height / 2f)
                    )
                }
            }
            .pointerInput(n) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (widthPx <= 0f) return@awaitEachGesture
                    val pad = 2.dp.toPx()
                    val seg = ((widthPx - pad * 2f) / n).coerceAtLeast(1f)
                    fun indexAt(x: Float): Float = (x - pad - seg / 2f) / seg
                    val at = indexAt(down.position.x)
                    val startPos = state.pos
                    val onThumb = abs(at - startPos) < 0.5f
                    if (onThumb) down.consume()
                    if (onThumb) {
                        state.finger = startPos
                        state.drag = Offset.Zero
                        state.held = true
                        state.wake()
                        scope.launch { lift.animateTo(1.14f, demoMochiSpring(0.22f, 0.62f)) }
                    } else {
                        state.pressed = at.roundToInt().coerceIn(0, n - 1)
                    }
                    var released = false
                    var draggedThumb = false
                    var cancelledByScroll = false
                    var last = down.position
                    val slop = viewConfiguration.touchSlop
                    try {
                        while (true) {
                            val e = awaitPointerEvent()
                            val ch = e.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) {
                                released = true
                                ch.consume()
                                break
                            }
                            last = ch.position
                            if (onThumb) {
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                if (!draggedThumb && abs(dx) > slop) draggedThumb = true
                                state.finger = startPos + (indexAt(ch.position.x) - at)
                                state.drag = Offset(dx, dy)
                                ch.consume()
                            } else {
                                val dx = ch.position.x - down.position.x
                                val dy = ch.position.y - down.position.y
                                if (ch.isConsumed || (abs(dy) > slop && abs(dy) > abs(dx))) {
                                    cancelledByScroll = true
                                    break
                                }
                            }
                        }
                    } finally {
                        state.pressed = -1
                        if (onThumb) {
                            val target = if (draggedThumb) {
                                state.finger.roundToInt().coerceIn(0, n - 1)
                            } else currentSelected
                            state.release(if (released) target else null)
                            scope.launch { lift.animateTo(1f, demoMochiSpring(0.38f, 0.62f)) }
                            if (released && target != currentSelected) {
                                haptics.tick()
                                currentOnSelect(target)
                            }
                        }
                    }
                    if (!onThumb && released && !cancelledByScroll) {
                        val inside = last.y in -heightPx * 0.5f..heightPx * 1.5f && last.x in 0f..widthPx
                        val target = indexAt(last.x).roundToInt().coerceIn(0, n - 1)
                        if (inside && target != currentSelected) {
                            haptics.tick()
                            currentOnSelect(target)
                        }
                    }
                }
            }
    ) {
        Layout(
            content = {
                items.forEachIndexed { i, label ->
                    Box(
                        Modifier.graphicsLayer {
                            translationX = state.shift.x
                            translationY = state.shift.y
                            alpha = if (state.pressed == i && i != currentSelected) 0.55f else 1f
                        },
                        contentAlignment = Alignment.Center
                    ) {
                        if (!transitioning) {
                            val isSelected = i == currentSelected
                            Text(
                                label,
                                style = if (isSelected) selectedStyle else style,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false,
                                textAlign = TextAlign.Center
                            )
                        } else {
                            Text(
                                label,
                                modifier = Modifier.graphicsLayer {
                                    val cp = state.pos
                                    alpha = 1f - (1f - abs(cp - i)).coerceIn(0f, 1f)
                                },
                                style = style,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                label,
                                modifier = Modifier.graphicsLayer {
                                    val cp = state.pos
                                    alpha = (1f - abs(cp - i)).coerceIn(0f, 1f)
                                },
                                style = selectedStyle,
                                color = colors.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                softWrap = false,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = 36.dp.roundToPx()
            val pad = 2.dp.roundToPx().toFloat()
            val seg = ((w - pad * 2f) / n).coerceAtLeast(1f)
            val innerPad = min(6.dp.roundToPx(), (seg / 4f).toInt()).coerceAtLeast(0)
            val labelMaxW = (seg - innerPad * 2f).toInt().coerceAtLeast(0)
            val placeables = measurables.map {
                it.measure(Constraints(maxWidth = labelMaxW, maxHeight = h))
            }
            layout(w, h) {
                placeables.forEachIndexed { i, p ->
                    val cx = pad + seg * (i + 0.5f)
                    p.place(
                        (cx - p.width / 2f).roundToInt(),
                        ((h - p.height) / 2f).roundToInt()
                    )
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 7. 列表卡片与列表行（对应 MochiListCard + MochiListRow，FitListSection 透明配色）
// ---------------------------------------------------------------------------

@Composable
internal fun DemoMochiListSection(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(modifier.fillMaxWidth()) { content() }
}

@Composable
internal fun DemoMochiListRow(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    value: String? = null,
    leading: (@Composable () -> Unit)? = null,
    chevron: Boolean = false,
    checked: Boolean = false,
    destructive: Boolean = false,
    showTopDivider: Boolean = false,
    roundTop: Boolean = false,
    roundBottom: Boolean = false,
    onClick: (() -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.1f else 0f,
        animationSpec = if (pressed) tween(120) else tween(350),
        label = "demo-row-press"
    )
    val highlightShape = RoundedCornerShape(
        topStart = if (roundTop) 26.dp else 0.dp,
        topEnd = if (roundTop) 26.dp else 0.dp,
        bottomStart = if (roundBottom) 26.dp else 0.dp,
        bottomEnd = if (roundBottom) 26.dp else 0.dp
    )
    val titleColor = if (destructive) colors.error else colors.onSurface
    val rowModifier = modifier
        .fillMaxWidth()
        .heightIn(min = 56.dp)
        .background(colors.onSurface.copy(alpha = pressAlpha), highlightShape)
        .then(
            if (onClick != null) {
                Modifier.clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = onClick
                )
            } else Modifier
        )
        .drawWithContent {
            drawContent()
            if (showTopDivider) {
                val inset = 56.dp.toPx()
                val line = 0.5.dp.toPx()
                if (size.width > inset) {
                    drawRect(
                        color = colors.onSurface.copy(alpha = 0.08f),
                        topLeft = Offset(inset, 0f),
                        size = Size(size.width - inset, line)
                    )
                }
            }
        }
        .padding(horizontal = 16.dp, vertical = 15.dp)
    Row(
        rowModifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (leading != null) {
            Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { leading() }
            Spacer(Modifier.width(16.dp))
        }
        if (subtitle == null) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                color = titleColor,
                style = demoBodyStyle(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        } else {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    title,
                    color = titleColor,
                    style = demoBodyStyle(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    subtitle,
                    color = colors.onSurfaceVariant,
                    style = demoSubheadStyle(),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (value != null) {
            Text(
                value,
                modifier = Modifier.padding(start = 8.dp).widthIn(max = 168.dp),
                color = colors.onSurfaceVariant,
                style = demoBodyStyle(),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (checked) {
            Spacer(Modifier.width(8.dp))
            Canvas(Modifier.size(20.dp)) {
                val w = 2.dp.toPx()
                val p = Path().apply {
                    moveTo(size.width * 0.2f, size.height * 0.52f)
                    lineTo(size.width * 0.42f, size.height * 0.72f)
                    lineTo(size.width * 0.82f, size.height * 0.28f)
                }
                drawPath(
                    p,
                    colors.primary,
                    style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
            }
        }
        if (chevron) {
            Spacer(Modifier.width(8.dp))
            val chevronColor = colors.onSurface.copy(alpha = 0.3f)
            Canvas(Modifier.size(width = 8.dp, height = 14.dp)) {
                val w = 1.65.dp.toPx()
                val p = Path().apply {
                    moveTo(w / 2f, w / 2f)
                    lineTo(size.width - w / 2f, size.height / 2f)
                    lineTo(w / 2f, size.height - w / 2f)
                }
                drawPath(p, chevronColor, style = Stroke(w, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
    }
}
