package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.launch

data class LiquidTab(val target: String, val label: String)

private val BarShape = RoundedCornerShape(percent = 50)
private val PillShape = RoundedCornerShape(percent = 50)

// Brighter, tighter rim light than Highlight.Default to lean toward the iOS 26 lens look.
private fun glassHighlight() = Highlight(
    width = 0.75.dp,
    blurRadius = 0.375.dp,
    alpha = 1f,
    style = HighlightStyle.Default(
        color = Color.White.copy(alpha = 0.55f),
        angle = 45f,
        falloff = 1.2f
    )
)

private fun pillHighlight(progress: Float): Highlight = Highlight(
    width = (0.5f + 0.5f * progress).dp,
    blurRadius = (0.25f + 0.25f * progress).dp,
    alpha = progress.coerceIn(0f, 1f),
    style = HighlightStyle.Default(
        color = Color.White.copy(alpha = 0.75f),
        angle = 45f,
        falloff = 1.15f
    )
)

/**
 * Liquid bottom tab bar modelled on the Kyant0/AndroidLiquidGlass catalog `LiquidBottomTabs`:
 * - outer capsule: vibrancy -> blur(8dp) -> lens(24dp, 24dp), Default highlight, shadow, inner shadow
 * - press whole-bar "expanding" spring: scale to (width + 16dp) / width inside layerBlock so the
 *   sampled backdrop is not scaled
 * - active pill: its own clear-glass lens (10dp, 14dp) with chromatic aberration, sliding between
 *   tabs with a damped spring, stretching with distance while dragging
 * - drag horizontally across the bar to scrub the pill and release to snap to the nearest tab
 */
@Composable
fun LiquidBottomBar(
    backdrop: Backdrop,
    tabs: List<LiquidTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    pillEnabled: Boolean = true,
    useBackdrop: Boolean = true,
    fallbackTint: Color = MaterialTheme.colorScheme.surface,
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val pillPos = remember { Animatable(selectedIndex.toFloat()) }
    val movingSignal = remember { mutableStateOf(false) }
    val skipNextSelectionAnim = remember { mutableStateOf(false) }
    // 0f = settled flat highlight, 1f = liquid tall pill while moving.
    val liquidMorph by animateFloatAsState(
        targetValue = if (movingSignal.value) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 360f),
        label = "pillLiquidMorph"
    )
    var tabWidthPx by remember { mutableFloatStateOf(0f) }
    // Gesture handlers are long-lived pointerInput closures; always read the latest selection/callback.
    val latestSelectedIndex by rememberUpdatedState(selectedIndex)
    val latestOnSelect by rememberUpdatedState(onSelect)
    val settleSpec = remember { spring(dampingRatio = 0.72f, stiffness = 300f, visibilityThreshold = 0.001f) }

    // Tap / navigation selection: distance-scaled tween instead of a spring, so long hops don't
    // peak faster and the liquid morph stays on screen long enough to read.
    LaunchedEffect(selectedIndex) {
        if (skipNextSelectionAnim.value) {
            skipNextSelectionAnim.value = false
            return@LaunchedEffect
        }
        val target = selectedIndex.toFloat()
        val distance = abs(target - pillPos.value)
        if (distance > 0.001f) {
            movingSignal.value = true
            try {
                val durationMs = (420 + 140 * distance).toInt().coerceAtMost(900)
                pillPos.animateTo(
                    target,
                    tween(
                        durationMillis = durationMs,
                        easing = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
                    )
                )
            } finally {
                movingSignal.value = false
            }
        }
    }

    val selectedBlue = if (dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val barSurface = if (dark) Color(0xFF121212).copy(alpha = 0.4f) else Color(0xFFFAFAFA).copy(alpha = 0.4f)
    val shadowColor = Color.Black.copy(alpha = if (dark) 0.38f else 0.12f)
    val innerLight = Color.White.copy(alpha = if (dark) 0.16f else 0.5f)

    val glassModifier = if (useBackdrop) {
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { BarShape },
            effects = {
                vibrancy()
                blur(6.dp.toPx())
                lens(
                    refractionHeight = 24.dp.toPx(),
                    refractionAmount = 26.dp.toPx(),
                    depthEffect = true,
                    chromaticAberration = true
                )
            },
            highlight = { glassHighlight() },
            shadow = { Shadow(radius = 24.dp, offset = DpOffset(0.dp, 6.dp), color = shadowColor) },
            innerShadow = { InnerShadow(radius = 10.dp, offset = DpOffset(0.dp, 1.dp), color = innerLight) },
            onDrawSurface = { drawRect(barSurface) }
        )
    } else {
        Modifier.background(fallbackTint, BarShape)
    }

    Box(
        modifier
            .semantics { stateDescription = if (useBackdrop) "液态玻璃已启用" else "实体表面降级" }
    ) {
        // Outer capsule drawn as its own sibling: drawBackdrop clips child content to the capsule
        // shape, so putting the labels/pill inside it used to slice off the taller moving pill.
        Box(Modifier.fillMaxSize().then(glassModifier))
        BoxWithConstraints(Modifier.fillMaxSize().padding(4.dp)) {
            val tabWidth = maxWidth / tabs.size
            val tabWidthPxValue = with(density) { tabWidth.toPx() }
            if (tabWidthPx != tabWidthPxValue) tabWidthPx = tabWidthPxValue
            // Records an accent-tinted copy of the tab labels so the sliding pill can refract them.
            val labelsBackdrop = rememberLayerBackdrop()

            Row(
                Modifier
                    .fillMaxSize()
                    // Horizontal scrub: drag the pill across the bar; release snaps to the nearest tab.
                    // The drag maths runs synchronously inside the restricted pointer coroutine; the
                    // Animatable is only touched on `scope`, and every snap reads the shared
                    // `dragTarget` at execution time so an older queued snap can never overwrite a newer one.
                    .pointerInput(tabs.size, tabWidthPxValue) {
                        if (tabWidthPxValue <= 0f) return@pointerInput
                        val slop = viewConfiguration.touchSlop
                        val lastIndex = (tabs.size - 1).toFloat()
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            var dragging = false
                            var completed = false
                            var totalDx = 0f
                            var totalDy = 0f
                            var startPill = 0f
                            var dragTarget = 0f
                            try {
                                while (true) {
                                    val event = awaitPointerEvent()
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    if (!change.pressed) {
                                        completed = true
                                        break
                                    }
                                    val delta = change.positionChange()
                                    if (!dragging) {
                                        if (change.isConsumed) break
                                        totalDx += delta.x
                                        totalDy += delta.y
                                        if (abs(totalDx) > slop && abs(totalDx) > abs(totalDy)) {
                                            dragging = true
                                            movingSignal.value = true
                                            change.consume()
                                            startPill = pillPos.value
                                            scope.launch { pillPos.stop() }
                                            dragTarget = (startPill + totalDx / tabWidthPxValue).coerceIn(0f, lastIndex)
                                            scope.launch { pillPos.snapTo(dragTarget) }
                                        }
                                    } else {
                                        change.consume()
                                        totalDx += delta.x
                                        dragTarget = (startPill + totalDx / tabWidthPxValue).coerceIn(0f, lastIndex)
                                        scope.launch { pillPos.snapTo(dragTarget) }
                                    }
                                }
                            } finally {
                                if (dragging) {
                                    if (completed) {
                                        val target = dragTarget.roundToInt().coerceIn(0, tabs.size - 1)
                                        val alreadySelected = latestSelectedIndex
                                        dragTarget = target.toFloat()
                                        val selectionChanged = target != alreadySelected
                                        if (selectionChanged) skipNextSelectionAnim.value = true
                                        scope.launch {
                                            try {
                                                pillPos.animateTo(dragTarget, settleSpec)
                                            } finally {
                                                movingSignal.value = false
                                            }
                                        }
                                        if (selectionChanged) latestOnSelect(target)
                                    } else {
                                        scope.launch {
                                            try {
                                                pillPos.animateTo(latestSelectedIndex.toFloat(), settleSpec)
                                            } finally {
                                                movingSignal.value = false
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    },
                verticalAlignment = Alignment.CenterVertically
            ) {
                tabs.forEachIndexed { index, tab ->
                    val selected = index == selectedIndex
                    val interaction = remember { MutableInteractionSource() }
                    val pressed by interaction.collectIsPressedAsState()
                    val labelScale by animateFloatAsState(
                        targetValue = if (pressed) 0.86f else 1f,
                        animationSpec = spring(dampingRatio = 0.5f, stiffness = 550f),
                        label = "tabPressScale"
                    )
                    val pillText = when {
                        !selected -> null
                        pillEnabled -> "气泡填充已启用"
                        else -> "气泡填充已关闭"
                    }
                    Box(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .then(
                                if (pillText != null) {
                                    Modifier.semantics { stateDescription = pillText }
                                } else Modifier
                            )
                            .clickable(
                                interactionSource = interaction,
                                indication = null
                            ) {
                                if (index != selectedIndex) onSelect(index)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = tab.label,
                            color = if (selected) selectedBlue else MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 13.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            modifier = Modifier.graphicsLayer {
                                scaleX = labelScale
                                scaleY = labelScale
                            }
                        )
                    }
                }
            }

            if (pillEnabled && useBackdrop) {
                // Hidden accent-tinted label copy sampled by the pill; alpha(0) keeps it off-screen.
                Row(
                    Modifier
                        .fillMaxSize()
                        .clearAndSetSemantics {}
                        .alpha(0f)
                        .layerBackdrop(labelsBackdrop),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    tabs.forEachIndexed { index, tab ->
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.Center) {
                            Text(
                                text = tab.label,
                                color = selectedBlue,
                                fontSize = 13.sp,
                                fontWeight = if (index == selectedIndex) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    }
                }

                val stretch = 1f + (abs(pillPos.value - pillPos.value.roundToInt()).coerceAtMost(0.5f) * 0.36f)
                val morph = liquidMorph.coerceIn(0f, 1f)
                // Settled: quiet flat highlight. Moving: taller lens reaching the outer capsule height,
                // with stronger refraction and spectral fringes for the iOS 26 liquid feel.
                val restSurface = if (dark) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.05f)
                val moveSurface = if (dark) Color.Black.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.06f)
                val surfaceColor = androidx.compose.ui.graphics.lerp(restSurface, moveSurface, morph)
                val growToOuterHeight: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit = {
                    scaleX = stretch
                    // Matches the outer capsule height while moving, then overshoots 5px above and below it.
                    scaleY = if (size.height > 0f) 1f + ((8.dp.toPx() + 10f) / size.height) * morph else 1f
                }
                Box(
                    Modifier
                        .offset { IntOffset((tabWidthPx * pillPos.value).roundToInt(), 0) }
                        .width(tabWidth)
                        .fillMaxHeight()
                ) {
                    // Base clear-glass pill over the page backdrop.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBackdrop(
                                backdrop = backdrop,
                                shape = { PillShape },
                                effects = {
                                    vibrancy()
                                    blur(4.dp.toPx())
                                    lens(
                                        refractionHeight = 14.dp.toPx() * morph,
                                        refractionAmount = 40.dp.toPx() * morph,
                                        depthEffect = true,
                                        chromaticAberration = true
                                    )
                                },
                                highlight = { pillHighlight(morph) },
                                shadow = {
                                    Shadow(
                                        radius = (4f + 6f * morph).dp,
                                        offset = DpOffset(0.dp, (0.5f + 1.5f * morph).dp),
                                        color = Color.Black.copy(alpha = if (dark) 0.30f else 0.10f),
                                        alpha = morph
                                    )
                                },
                                innerShadow = { InnerShadow(radius = 6.dp, offset = DpOffset(0.dp, 1.dp), color = innerLight, alpha = morph) },
                                layerBlock = growToOuterHeight,
                                onDrawSurface = { drawRect(surfaceColor) }
                            )
                    )
                    // Same lens without blur so a label under the glass bends sharply with spectral fringes.
                    Box(
                        Modifier
                            .fillMaxSize()
                            .drawBackdrop(
                                backdrop = labelsBackdrop,
                                shape = { PillShape },
                                effects = {
                                    lens(
                                        refractionHeight = 14.dp.toPx() * morph,
                                        refractionAmount = 40.dp.toPx() * morph,
                                        depthEffect = true,
                                        chromaticAberration = true
                                    )
                                },
                                highlight = null,
                                shadow = null,
                                innerShadow = null,
                                layerBlock = growToOuterHeight
                            )
                    )
                }
            }
        }
    }
}
