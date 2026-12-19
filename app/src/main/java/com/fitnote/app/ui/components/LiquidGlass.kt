package com.fitnote.app.ui.components

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs
import kotlin.math.roundToInt

private val GlassShape = CircleShape

private fun Modifier.glassSurface(
    backdrop: Backdrop?,
    shape: () -> androidx.compose.ui.graphics.Shape,
    effects: com.kyant.backdrop.BackdropEffectScope.() -> Unit,
    shadowAlpha: Float,
    innerLight: Float,
    onSurface: androidx.compose.ui.graphics.drawscope.DrawScope.() -> Unit,
    layer: (androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit)? = null,
    shadowEnabled: Boolean = true,
    exportedBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null
): Modifier {
    if (backdrop == null) return this
    return drawBackdrop(
        backdrop = backdrop,
        shape = shape,
        effects = effects,
        highlight = { Highlight.Default },
        shadow = if (shadowEnabled) {
            { Shadow(radius = 12.dp, offset = DpOffset(0.dp, 3.dp), color = Color.Black.copy(alpha = shadowAlpha)) }
        } else null,
        innerShadow = { InnerShadow(radius = 6.dp, offset = DpOffset(0.dp, 1.dp), color = Color.White.copy(alpha = innerLight)) },
        layerBlock = layer,
        exportedBackdrop = exportedBackdrop,
        onDrawSurface = onSurface
    )
}

/**
 * LiquidButton (Kyant0 Catalog): capsule glass button with a press-squash spring and optional
 * tinted surface (Hue blend + tint overlay, from the Glass Bottom Bar tutorial).
 */
@Composable
fun LiquidGlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    compact: Boolean = false,
    contentColor: Color? = null
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val onGlass = LocalGlassOnGlass.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.94f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 550f, visibilityThreshold = 0.001f),
        label = "liquidButtonPress"
    )
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val surface = if (dark) Color(0xFF121212).copy(alpha = 0.42f) else Color(0xFFFAFAFA).copy(alpha = 0.5f)
    val fallback = tint ?: MaterialTheme.colorScheme.surface
    val textColor = contentColor ?: if (tint != null) Color.White else MaterialTheme.colorScheme.onSurface
    val horizontal = if (compact) 12.dp else 20.dp
    val vertical = if (compact) 6.dp else 10.dp

    val glass = if (useGlass) {
        Modifier.glassSurface(
            backdrop = backdrop,
            shape = { GlassShape },
            effects = {
                vibrancy()
                blur(4.dp.toPx())
                lens(refractionHeight = 16.dp.toPx(), refractionAmount = 32.dp.toPx())
            },
            shadowAlpha = if (dark) 0.32f else 0.12f,
            innerLight = if (dark) 0.16f else 0.5f,
            shadowEnabled = !onGlass,
            layer = {
                scaleX = pressScale
                scaleY = pressScale
            },
            onSurface = {
                if (tint != null) {
                    drawRect(tint, blendMode = BlendMode.Hue)
                    drawRect(tint.copy(alpha = 0.75f))
                } else {
                    drawRect(surface)
                }
            }
        )
    } else {
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .background(fallback, GlassShape)
    }

    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .then(glass)
            .padding(horizontal = horizontal, vertical = vertical),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = text,
            color = textColor,
            fontWeight = FontWeight.SemiBold,
            fontSize = if (compact) 13.sp else 14.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * Circular liquid-glass icon button (FAB / floating toolbar action). Same press-squash spring and
 * tinted surface recipe as [LiquidGlassButton], with an SVG/vector [iconRes] centered inside.
 */
@Composable
fun LiquidGlassIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    contentColor: Color? = null,
    size: Dp = 52.dp
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val onGlass = LocalGlassOnGlass.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.90f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 550f, visibilityThreshold = 0.001f),
        label = "liquidIconButtonPress"
    )
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    // 悬浮圆按钮使用更清的玻璃底：让滚动到下方的卡片明显透出来，只靠折射与高光描边显形。
    val surface = if (dark) Color(0xFF121212).copy(alpha = 0.14f) else Color(0xFFFAFAFA).copy(alpha = 0.12f)
    val fallback = tint ?: MaterialTheme.colorScheme.surface
    val iconColor = contentColor ?: if (tint != null) Color.White else MaterialTheme.colorScheme.onSurface

    val glass = if (useGlass) {
        Modifier.glassSurface(
            backdrop = backdrop,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(4.dp.toPx())
                lens(refractionHeight = 16.dp.toPx(), refractionAmount = 32.dp.toPx())
            },
            shadowAlpha = if (dark) 0.34f else 0.14f,
            innerLight = if (dark) 0.16f else 0.5f,
            shadowEnabled = !onGlass,
            layer = {
                scaleX = pressScale
                scaleY = pressScale
            },
            onSurface = {
                if (tint != null) {
                    drawRect(tint, blendMode = BlendMode.Hue)
                    drawRect(tint.copy(alpha = 0.42f))
                } else {
                    drawRect(surface)
                }
            }
        )
    } else {
        Modifier
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .background(fallback, CircleShape)
    }

    Box(
        modifier
            .size(size)
            .alpha(if (enabled) 1f else 0.45f)
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .semantics { this.contentDescription = contentDescription }
            .then(glass),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = iconColor,
            modifier = Modifier.size(size * 0.44f)
        )
    }
}

/**
 * LiquidFilterChip: capsule glass chip for filter / multi-select rows (for example the body-part
 * selector). The selected state is an unmistakable accent-tinted lens — vivid accent surface,
 * white bold label and a slight spring pop — while unselected chips stay a quiet clear-glass
 * capsule with a muted label. Falls back to opaque colors when there is no backdrop or under
 * system reduce-transparency. Selection is exposed through `selectable` semantics.
 */
@Composable
fun LiquidGlassFilterChip(
    selected: Boolean,
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    role: Role = Role.Tab
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val onGlass = LocalGlassOnGlass.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accent = tint ?: if (dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val selection by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.62f, stiffness = 420f, visibilityThreshold = 0.001f),
        label = "filterChipSelection"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else if (selected) 1.04f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 550f, visibilityThreshold = 0.001f),
        label = "filterChipScale"
    )
    val restSurface = if (dark) Color(0xFF121212).copy(alpha = 0.42f) else Color(0xFFFAFAFA).copy(alpha = 0.52f)
    val idleLabel = MaterialTheme.colorScheme.onSurfaceVariant
    val labelColor = lerp(idleLabel, Color.White, selection)
    val glass = if (useGlass) {
        Modifier.glassSurface(
            backdrop = backdrop,
            shape = { GlassShape },
            effects = {
                vibrancy()
                blur(4.dp.toPx())
                lens(
                    refractionHeight = (12.dp + 4.dp * selection).toPx(),
                    refractionAmount = (20.dp + 14.dp * selection).toPx()
                )
            },
            shadowAlpha = if (dark) 0.32f else 0.12f,
            innerLight = if (dark) 0.18f else 0.5f,
            shadowEnabled = !onGlass,
            layer = {
                scaleX = scale
                scaleY = scale
            },
            onSurface = {
                if (selection < 0.999f) {
                    drawRect(restSurface.copy(alpha = restSurface.alpha * (1f - selection)))
                }
                if (selection > 0.001f) {
                    drawRect(accent.copy(alpha = selection), blendMode = BlendMode.Hue)
                    drawRect(accent.copy(alpha = 0.78f * selection))
                }
            }
        )
    } else {
        Modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(
                if (selected) accent else MaterialTheme.colorScheme.surfaceVariant,
                GlassShape
            )
    }

    Box(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .selectable(
                selected = selected,
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = role,
                onClick = onClick
            )
            .then(glass)
            .padding(horizontal = 14.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (useGlass) labelColor else if (selected) Color.White else idleLabel,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            fontSize = 13.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * LiquidToggle: glass capsule track with an exported backdrop; the clear-glass thumb refracts
 * both the page backdrop and the tinted track (glass-on-glass via exportedBackdrop, per the
 * Glass Bottom Sheet tutorial) and slides with a damped spring.
 */
@Composable
fun LiquidGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    if (!useGlass) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, modifier = modifier)
        return
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val tint = if (dark) Color(0xFF0091FF) else Color(0xFF0088FF)
    val trackBackdrop = rememberLayerBackdrop()
    val trackWidth = 54.dp
    val trackHeight = 32.dp
    val inset = 3.dp
    val thumbWidth = 26.dp
    val thumbRestOffset = if (checked) trackWidth - inset - thumbWidth else inset
    val thumbOffset by animateDpAsState(
        targetValue = thumbRestOffset,
        animationSpec = spring(dampingRatio = 0.55f, stiffness = 420f, visibilityThreshold = 0.01.dp),
        label = "liquidToggleThumb"
    )
    val interaction = remember { MutableInteractionSource() }

    Box(
        modifier
            .size(trackWidth, trackHeight)
            .alpha(if (enabled) 1f else 0.45f)
            .toggleable(
                value = checked,
                enabled = enabled,
                role = Role.Switch,
                interactionSource = interaction,
                indication = null,
                onValueChange = onCheckedChange
            )
            .glassSurface(
                backdrop = backdrop,
                shape = { GlassShape },
                effects = {
                    vibrancy()
                    blur(6.dp.toPx())
                    lens(refractionHeight = 16.dp.toPx(), refractionAmount = 32.dp.toPx())
                },
                shadowAlpha = if (dark) 0.32f else 0.12f,
                innerLight = if (dark) 0.18f else 0.5f,
                exportedBackdrop = trackBackdrop,
                onSurface = {
                    if (checked) {
                        drawRect(tint, blendMode = BlendMode.Hue)
                        drawRect(tint.copy(alpha = 0.78f))
                    } else {
                        drawRect(if (dark) Color(0xFF121212).copy(alpha = 0.42f) else Color(0xFFFAFAFA).copy(alpha = 0.5f))
                    }
                }
            )
    ) {
        Box(
            Modifier
                .offset(x = thumbOffset, y = inset)
                .size(thumbWidth, trackHeight - inset * 2)
                .then(
                    if (backdrop != null) {
                        Modifier.glassSurface(
                            backdrop = trackBackdrop,
                            shape = { GlassShape },
                            effects = {
                                vibrancy()
                                blur(2.dp.toPx())
                                lens(
                                    refractionHeight = 10.dp.toPx(),
                                    refractionAmount = 12.dp.toPx(),
                                    depthEffect = true,
                                    chromaticAberration = true
                                )
                            },
                            shadowAlpha = 0.16f,
                            innerLight = if (dark) 0.22f else 0.7f,
                            shadowEnabled = false,
                            onSurface = { drawRect(Color.White.copy(alpha = if (dark) 0.72f else 0.82f)) }
                        )
                    } else Modifier
                )
        )
    }
}

/**
 * GlassSlider (Glass Slider tutorial): the thumb combines the page backdrop with a recorded track
 * backdrop so both the background and the blue track are refracted with chromatic aberration.
 */
@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onValueChangeFinished: (() -> Unit)? = null
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val primary = MaterialTheme.colorScheme.primary
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val density = LocalDensity.current
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val latestOnFinished by rememberUpdatedState(onValueChangeFinished)
    val span = (valueRange.endInclusive - valueRange.start).coerceAtLeast(0.0001f)
    val thumbWidth = 56.dp
    val thumbHeight = 32.dp
    val trackHeight = 6.dp

    BoxWithConstraints(
        modifier
            .height(44.dp)
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(valueRange.start, valueRange.endInclusive), valueRange)
                if (enabled) {
                    setProgress { target ->
                        latestOnValueChange(target.coerceIn(valueRange.start, valueRange.endInclusive))
                        latestOnFinished?.invoke()
                        true
                    }
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val widthPx = constraints.maxWidth.toFloat()
        val thumbPx = with(density) { thumbWidth.toPx() }
        val travelPx = (widthPx - thumbPx).coerceAtLeast(1f)
        val fraction = ((value - valueRange.start) / span).coerceIn(0f, 1f)
        val trackBackdrop = rememberLayerBackdrop()
        val gestureModifier = Modifier
            .fillMaxSize()
            .pointerInput(enabled, widthPx, thumbPx, valueRange.start, span) {
                if (!enabled) return@pointerInput
                fun valueAt(x: Float): Float {
                    val f = ((x - thumbPx / 2f) / travelPx).coerceIn(0f, 1f)
                    return valueRange.start + f * span
                }
                val slop = viewConfiguration.touchSlop
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val downX = down.position.x
                    var dragging = false
                    var released = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            released = true
                            break
                        }
                        if (!dragging && abs(change.position.x - downX) > slop) dragging = true
                        if (dragging) {
                            change.consume()
                            latestOnValueChange(valueAt(change.position.x))
                        }
                    }
                    if (released && !dragging) latestOnValueChange(valueAt(downX))
                    latestOnFinished?.invoke()
                }
            }

        // Track (recorded as its own backdrop for the thumb to sample).
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .fillMaxWidth()
                .height(trackHeight)
                .then(
                    if (useGlass) {
                        Modifier
                            .layerBackdrop(trackBackdrop)
                            .background(primary, CircleShape)
                    } else {
                        Modifier.background(primary.copy(alpha = 0.4f), CircleShape)
                    }
                )
        )

        // Thumb
        val thumbModifier = Modifier
            .offset { IntOffset((fraction * travelPx).roundToInt(), 0) }
            .size(thumbWidth, thumbHeight)
        if (useGlass && backdrop != null) {
            val combined = rememberCombinedBackdrop(backdrop, trackBackdrop)
            Box(
                thumbModifier.drawBackdrop(
                    backdrop = combined,
                    shape = { CircleShape },
                    effects = {
                        lens(
                            refractionHeight = 12.dp.toPx(),
                            refractionAmount = 16.dp.toPx(),
                            chromaticAberration = true
                        )
                    },
                    highlight = { Highlight.Default },
                    shadow = { Shadow(radius = 10.dp, offset = DpOffset(0.dp, 2.dp), color = Color.Black.copy(alpha = if (dark) 0.30f else 0.12f)) }
                )
            )
        } else {
            Box(
                thumbModifier
                    .padding(6.dp)
                    .background(if (dark) Color.White.copy(alpha = 0.9f) else primary, CircleShape)
            )
        }

        // Invisible gesture layer on top of the drawing.
        Box(gestureModifier)
    }
}

@Stable
class GlassSheetHostState internal constructor() {
    internal var content: (@Composable () -> Unit)? by mutableStateOf(null)
        private set
    internal var dismissCallback: () -> Unit = {}
        private set

    fun show(onDismissRequest: () -> Unit, content: @Composable () -> Unit) {
        dismissCallback = onDismissRequest
        this.content = content
    }

    fun hide() {
        content = null
        dismissCallback = {}
    }
}

@Composable
fun rememberGlassSheetHostState(): GlassSheetHostState = remember { GlassSheetHostState() }

val LocalGlassSheetHost = compositionLocalOf<GlassSheetHostState?> { null }

/**
 * GlassBottomSheet from the official tutorial, hosted above the recorded page layer so the glass
 * truly samples the page. Uses `exportedBackdrop` so nested glass controls refract the sheet itself
 * without creating a RenderNode loop.
 */
@Composable
fun GlassSheetHost(state: GlassSheetHostState, modifier: Modifier = Modifier) {
    val content = state.content ?: return
    val backdrop = LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetBackdrop = rememberLayerBackdrop()
    val shape = RoundedCornerShape(44.dp)
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val dismiss = {
        val callback = state.dismissCallback
        state.hide()
        callback()
    }
    BackHandler(enabled = true) { dismiss() }

    Box(modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (dark) 0.45f else 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = dismiss
                )
        )
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .semantics { dialog() }
                .then(
                    if (useGlass && backdrop != null) {
                        Modifier.drawBackdrop(
                            backdrop = backdrop,
                            shape = { shape },
                            effects = {
                                vibrancy()
                                blur(4.dp.toPx())
                                lens(
                                    refractionHeight = 24.dp.toPx(),
                                    refractionAmount = 48.dp.toPx(),
                                    depthEffect = true
                                )
                            },
                            highlight = { Highlight.Default },
                            shadow = { Shadow(radius = 24.dp, offset = DpOffset(0.dp, 6.dp), color = Color.Black.copy(alpha = if (dark) 0.40f else 0.16f)) },
                            innerShadow = { InnerShadow(radius = 10.dp, offset = DpOffset(0.dp, 1.dp), color = Color.White.copy(alpha = if (dark) 0.16f else 0.5f)) },
                            exportedBackdrop = sheetBackdrop,
                            onDrawSurface = { drawRect(if (dark) Color(0xFF161616).copy(alpha = 0.56f) else Color.White.copy(alpha = 0.5f)) }
                        )
                    } else {
                        Modifier.background(MaterialTheme.colorScheme.surface, shape)
                    }
                )
        ) {
            CompositionLocalProvider(
                LocalGlassBackdrop provides (if (useGlass) sheetBackdrop else null),
                LocalSurfaceBackdrop provides (if (useGlass) sheetBackdrop else null),
                LocalGlassOnGlass provides useGlass
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        // Swallow drags on the sheet itself so a sheet whose content does not
                        // scroll can't drag the page behind it or dismiss itself by accident.
                        // Scrollable sheet content (e.g. category manager) consumes drags first.
                        .pointerInput(Unit) { detectDragGestures { change, _ -> change.consume() } }
                ) { content() }
            }
        }
    }
}

/**
 * Host for centered liquid-glass dialogs, rendered above the recorded page layer (sibling of the
 * page, like [GlassSheetHost]) so the glass genuinely samples and refracts the page behind it.
 * Dialogs are declared declaratively with [GlassDialog] from any screen.
 */
@Stable
class GlassDialogHostState internal constructor() {
    internal class Entry(
        val token: Any,
        val onDismissRequest: () -> Unit,
        val maxWidth: Dp?,
        val maxHeightReduction: Dp,
        val content: @Composable () -> Unit
    )

    internal var entry: Entry? by mutableStateOf(null)
        private set

    fun show(
        token: Any,
        onDismissRequest: () -> Unit,
        maxWidth: Dp? = null,
        maxHeightReduction: Dp = 0.dp,
        content: @Composable () -> Unit
    ) {
        entry = Entry(token, onDismissRequest, maxWidth, maxHeightReduction, content)
    }

    fun hide(token: Any? = null) {
        val current = entry ?: return
        if (token == null || current.token === token) entry = null
    }
}

@Composable
fun rememberGlassDialogHostState(): GlassDialogHostState = remember { GlassDialogHostState() }

val LocalGlassDialogHost = compositionLocalOf<GlassDialogHostState?> { null }

/**
 * Declares a liquid-glass dialog hosted by [GlassDialogHost]. While [visible] is true the latest
 * [content] lambda and [onDismissRequest] are kept live inside the host, so caller state changes
 * (inputs, settings, errors) recompose the dialog immediately.
 */
@Composable
fun GlassDialog(
    visible: Boolean,
    onDismissRequest: () -> Unit,
    maxWidth: Dp? = null,
    maxHeightReduction: Dp = 0.dp,
    content: @Composable () -> Unit
) {
    val host = LocalGlassDialogHost.current ?: return
    val token = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestContent by rememberUpdatedState(content)
    androidx.compose.runtime.DisposableEffect(visible, host) {
        if (visible) {
            host.show(token, { latestDismiss() }, maxWidth, maxHeightReduction) { latestContent() }
        }
        onDispose { host.hide(token) }
    }
}

@Composable
fun GlassDialogHost(state: GlassDialogHostState, modifier: Modifier = Modifier) {
    val entry = state.entry ?: return
    val backdrop = LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBackdrop = rememberLayerBackdrop()
    val shape = RoundedCornerShape(30.dp)
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val dismiss = {
        val callback = state.entry?.onDismissRequest ?: {}
        state.hide()
        callback()
    }
    BackHandler(enabled = true) { dismiss() }

    Box(modifier.fillMaxSize().semantics { dialog() }) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (dark) 0.45f else 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = dismiss
                )
        )
        BoxWithConstraints(
            Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            val maxCardHeight = maxHeight
            Box(
                Modifier
                    .then(
                        if (entry.maxWidth != null) Modifier.width(entry.maxWidth)
                        else Modifier.fillMaxWidth().widthIn(max = 560.dp)
                    )
                    .heightIn(max = maxOf(maxCardHeight - entry.maxHeightReduction, 120.dp))
                    .imePadding()
                    // Consume taps inside the card so non-clickable gaps (labels, padding, text
                    // field chrome) never fall through to the dismiss scrim behind the dialog.
                    .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                    .then(
                        if (useGlass && backdrop != null) {
                            Modifier.drawBackdrop(
                                backdrop = backdrop,
                                shape = { shape },
                                effects = {
                                    vibrancy()
                                    blur(5.dp.toPx())
                                    lens(
                                        refractionHeight = 24.dp.toPx(),
                                        refractionAmount = 44.dp.toPx(),
                                        depthEffect = true
                                    )
                                },
                                highlight = { Highlight.Default },
                                shadow = { Shadow(radius = 24.dp, offset = DpOffset(0.dp, 6.dp), color = Color.Black.copy(alpha = if (dark) 0.42f else 0.18f)) },
                                innerShadow = { InnerShadow(radius = 10.dp, offset = DpOffset(0.dp, 1.dp), color = Color.White.copy(alpha = if (dark) 0.16f else 0.5f)) },
                                exportedBackdrop = cardBackdrop,
                                onDrawSurface = { drawRect(if (dark) Color(0xFF161616).copy(alpha = 0.58f) else Color.White.copy(alpha = 0.52f)) }
                            )
                        } else {
                            Modifier.background(MaterialTheme.colorScheme.surface, shape)
                        }
                    )
            ) {
                CompositionLocalProvider(
                    LocalGlassBackdrop provides (if (useGlass) cardBackdrop else null),
                    LocalSurfaceBackdrop provides (if (useGlass) cardBackdrop else null),
                    LocalGlassOnGlass provides useGlass
                ) {
                    Column(Modifier.fillMaxWidth()) { entry.content() }
                }
            }
        }
    }
}

/**
 * Alpha-masked progressive blur (official tutorial shader). By default it fades toward the bottom
 * edge (content behind the floating tab bar reads clearest at the top); with [fromTop] it is
 * mirrored so the top edge is tinted/blurred and fades to crystal clear toward the bottom, which is
 * used behind transparent top headers so a list can scroll underneath them.
 * Requires API 33+ runtime shaders.
 */
@Composable
fun ProgressiveBlurFade(
    backdrop: Backdrop,
    tint: Color,
    modifier: Modifier = Modifier,
    tintIntensity: Float = 0.8f,
    fromTop: Boolean = false
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val visual = LocalVisualEffects.current
    if (visual.useOpaqueFallback) return
    val shader = if (fromTop) {
        """
uniform shader content;

uniform float2 size;
layout(color) uniform half4 tint;
uniform float tintIntensity;

half4 main(float2 coord) {
 float mask = 1.0 - smoothstep(0.0, size.y * 0.9, coord.y);
 return mix(content.eval(coord) * mask, tint * mask, tintIntensity);
}"""
    } else {
        """
uniform shader content;

uniform float2 size;
layout(color) uniform half4 tint;
uniform float tintIntensity;

half4 main(float2 coord) {
 float mask = smoothstep(0.0, size.y * 0.9, coord.y);
 return mix(content.eval(coord) * mask, tint * mask, tintIntensity);
}"""
    }
    Box(
        modifier.drawPlainBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                blur(4.dp.toPx())
                runtimeShaderEffect(
                    key = if (fromTop) "FitNoteProgressiveBlurTop" else "FitNoteProgressiveBlurBottom",
                    shaderString = shader,
                    uniformShaderName = "content"
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setColorUniform("tint", tint)
                    setFloatUniform("tintIntensity", tintIntensity)
                }
            }
        )
    )
}

/**
 * Layered top progressive blur for floating top chrome. Three stacked blur passes with different
 * radii and fade bands build a real gradient: heavy frosted blur at the top edge, medium blur in
 * the middle (search field), and a light blur that fades to crystal clear at the bottom (chips row),
 * so a list scrolling underneath stays readable through the glass like the bottom tab bar.
 * Requires API 33+ runtime shaders.
 */
@Composable
fun ProgressiveTopBlur(
    backdrop: Backdrop,
    tint: Color,
    modifier: Modifier = Modifier,
    tintIntensity: Float = 0.7f
) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    val visual = LocalVisualEffects.current
    if (visual.useOpaqueFallback) return
    val shader = """
uniform shader content;

uniform float2 size;
layout(color) uniform half4 tint;
uniform float tintIntensity;
uniform float fadeStart;
uniform float fadeEnd;

half4 main(float2 coord) {
 float t = clamp(coord.y / max(size.y, 1.0), 0.0, 1.0);
 float mask = 1.0 - smoothstep(fadeStart, fadeEnd, t);
 return mix(content.eval(coord) * mask, tint * mask, tintIntensity);
}"""
    fun Modifier.blurLayer(key: String, radiusDp: Float, fadeStart: Float, fadeEnd: Float, tintAlpha: Float) =
        drawPlainBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                blur(radiusDp.dp.toPx())
                runtimeShaderEffect(
                    key = key,
                    shaderString = shader,
                    uniformShaderName = "content"
                ) {
                    setFloatUniform("size", size.width, size.height)
                    setColorUniform("tint", tint)
                    setFloatUniform("tintIntensity", tintAlpha)
                    setFloatUniform("fadeStart", fadeStart)
                    setFloatUniform("fadeEnd", fadeEnd)
                }
            }
        )
    Box(modifier) {
        // Wide soft pass: light blur that fades out toward the chips row.
        Box(
            Modifier.fillMaxSize().blurLayer(
                key = "FitNoteTopBlurSoft", radiusDp = 6f,
                fadeStart = 0.10f, fadeEnd = 1f, tintAlpha = tintIntensity * 0.60f
            )
        )
        // Middle pass: medium blur covering the title row and search field, fading before the chips.
        Box(
            Modifier.fillMaxSize().blurLayer(
                key = "FitNoteTopBlurMedium", radiusDp = 14f,
                fadeStart = 0.12f, fadeEnd = 0.86f, tintAlpha = tintIntensity * 0.45f
            )
        )
        // Top pass: heavy frosted blur across the header and page title.
        Box(
            Modifier.fillMaxSize().blurLayer(
                key = "FitNoteTopBlurHeavy", radiusDp = 26f,
                fadeStart = 0.04f, fadeEnd = 0.55f, tintAlpha = tintIntensity * 0.35f
            )
        )
    }
}