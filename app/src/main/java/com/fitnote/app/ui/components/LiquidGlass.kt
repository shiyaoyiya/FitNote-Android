package com.fitnote.app.ui.components

import android.os.Build
import android.view.RoundedCorner
import android.view.View
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.LocalOverscrollFactory
import androidx.compose.foundation.OverscrollEffect
import androidx.compose.foundation.OverscrollFactory
import androidx.compose.foundation.withoutEventHandling
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.statusBars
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
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.derivedStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RadialGradientShader
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.platform.testTag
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
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.abs
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.util.lerp as utilLerp
import com.kyant.backdrop.backdrops.rememberBackdrop
import com.kyant.shapes.Capsule
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tanh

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
    exportedBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    highlight: (() -> Highlight?)? = null
): Modifier {
    if (backdrop == null) return this
    return drawBackdrop(
        backdrop = backdrop,
        shape = shape,
        effects = effects,
        highlight = highlight ?: { Highlight.Default },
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
 * LiquidButton（Kyant0 Backdrop Catalog 原版）：
 * - 玻璃效果：vibrancy + blur 2dp + lens(12dp, 24dp)，胶囊形；标准档高 48dp、左右 16dp、15sp；
 * - 按压动效：InteractiveHighlight + layerBlock（按压缩放 1 + 4dp/高，随手指位移 tanh 跟手偏移与拖拽拉伸）；
 * - 两种皮肤：tint == null → Transparent（无底色）；tint != null → Surface（浅色白 30% / 深色 #121212 42%），
 *   文字使用传入的 tint 色（主题主色 / 错误红）并加粗；compact 档保留原 FitNote 的紧凑尺寸（13sp、左右 12dp、上下 6dp）。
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
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val insideDialog = LocalFitGlassInsideDialog.current
    val buttonEdgeRecipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.Button, dark)
    // 深色弹窗内按钮：保留模糊玻璃（drawBackdrop 模糊+折射），只把灰底调薄一点、取消键也垫一层半透明灰，
    // 让按钮透出弹窗玻璃里的底图而不是整颗发蓝或完全透明。
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val isSurface = tint != null
    val dialogGlassAlpha = 0.42f
    val surfaceColor = when {
        dark && insideDialog -> FitDarkPalette.ButtonSurface.copy(alpha = dialogGlassAlpha)
        dark -> FitDarkPalette.ButtonSurface.copy(FitDarkPalette.ButtonSurfaceAlpha)
        else -> Color.White.copy(alpha = 0.3f)
    }
    val fallback = tint ?: if (dark) FitDarkPalette.Tonal else MaterialTheme.colorScheme.surface
    val textColor = contentColor ?: when {
        dark && insideDialog -> tint ?: MaterialTheme.colorScheme.onSurface
        !useGlass && tint != null -> Color.White
        tint != null -> tint
        else -> MaterialTheme.colorScheme.onSurface
    }
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }

    val glass = if (useGlass) {
        val bd = backdrop!!
        Modifier.drawBackdrop(
            backdrop = bd,
            shape = { Capsule() },
            effects = {
                vibrancy()
                blur(2.dp.toPx())
                lens(12.dp.toPx(), 24.dp.toPx())
            },
            highlight = { if (insideDialog) null else buttonEdgeRecipe.toHighlight() },
            layerBlock = if (enabled) {
                {
                    val width = size.width
                    val height = size.height

                    // mochi 按钮手感：按下放大到 1.08（宽按钮每边最多长 6dp），朝手指方向吸附最多 4dp 并略微拉长。
                    val progress = interactiveHighlight.pressProgress
                    val targetScale = minOf(1.08f, 1f + 2f * 6.dp.toPx() / width.coerceAtLeast(1f))
                    val scale = utilLerp(1f, targetScale, progress)
                    val finger = interactiveHighlight.finger
                    val followPx = 4.dp.toPx()
                    val shiftX = followPx * tanh((finger.x - width / 2f) / (width / 2f).coerceAtLeast(1f)) * progress
                    val shiftY = followPx * tanh((finger.y - height / 2f) / (height / 2f).coerceAtLeast(1f)) * progress
                    translationX = shiftX
                    translationY = shiftY
                    scaleX = scale * (1f + abs(shiftX) / width.coerceAtLeast(1f) * 0.6f)
                    scaleY = scale * (1f + abs(shiftY) / height.coerceAtLeast(1f) * 0.6f)
                }
            } else {
                null
            },
            onDrawSurface = {
                if (isSurface || (dark && insideDialog)) {
                    drawRect(surfaceColor)
                }
            }
        )
    } else if (LocalStaticGlassStyle.current && !visual.useOpaqueFallback) {
        Modifier.fitStaticGlassSurface(
            shape = Capsule(),
            dark = dark,
            tint = tint,
            shadowRadius = 4.dp,
            shadowOffsetY = 1.dp,
            shadowAlpha = if (dark) 0.28f else 0.10f
        )
    } else {
        Modifier.background(fallback, Capsule())
    }

    Row(
        modifier
            .alpha(if (enabled) 1f else 0.45f)
            .then(glass)
            .then(
                // 按键：深浅统一走调定的 90° 贴边高光（两侧窄线阴影贴外沿）；弹窗里的按钮不加高光；按钮本身无大投影
                when {
                    !insideDialog && buttonEdgeRecipe.sideShadowAlpha > 0.001f ->
                        Modifier.fitGlassSideLineShadow(Capsule(), buttonEdgeRecipe)
                    else -> Modifier
                }
            )
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .then(
                if (enabled) {
                    Modifier
                        .then(interactiveHighlight.modifier)
                        .then(interactiveHighlight.gestureModifier)
                } else {
                    Modifier
                }
            )
            .then(
                if (compact) {
                    Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                } else {
                    Modifier.height(48.dp).padding(horizontal = 16.dp)
                }
            ),
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = text,
            color = textColor,
            fontWeight = if (isSurface) FontWeight.Bold else FontWeight.SemiBold,
            fontSize = if (compact) 13.sp else 15.sp,
            maxLines = 1,
            softWrap = false
        )
    }
}

/**
 * 圆形玻璃图标按钮 — 与 [LiquidGlassButton] 同一套 Catalog 皮肤规则：
 * tint == null → Transparent 玻璃；tint != null → Surface 玻璃（白 30% / 深色 #121212 42%）+ tint 色图标。
 * 保留原 FitNote 的圆形 FAB 形态、尺寸与按压动效（InteractiveHighlight）。
 */
@Composable
fun LiquidGlassIconButton(
    iconRes: Int,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onCircleBoundsChanged: ((androidx.compose.ui.geometry.Rect) -> Unit)? = null,
    enabled: Boolean = true,
    tint: Color? = null,
    contentColor: Color? = null,
    size: Dp = 52.dp,
    // 长按/悬停提示（MochiTooltip）。默认沿用无障碍描述，传 null 可关闭。
    tooltip: String? = contentDescription
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val insideDialog = LocalFitGlassInsideDialog.current
    val iconEdgeRecipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.Button, dark)
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val isSurface = tint != null
    val dialogGlassAlpha = 0.42f
    val surfaceColor = when {
        dark && insideDialog -> FitDarkPalette.ButtonSurface.copy(alpha = dialogGlassAlpha)
        dark -> FitDarkPalette.ButtonSurface.copy(FitDarkPalette.ButtonSurfaceAlpha)
        else -> Color.White.copy(alpha = 0.3f)
    }
    val fallback = tint ?: if (dark) FitDarkPalette.Tonal else MaterialTheme.colorScheme.surface
    val iconColor = contentColor ?: when {
        dark && insideDialog -> tint ?: MaterialTheme.colorScheme.onSurface
        !useGlass && tint != null -> Color.White
        tint != null -> tint
        else -> MaterialTheme.colorScheme.onSurface
    }
    val animationScope = rememberCoroutineScope()
    val interactiveHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope)
    }
    // onGloballyPositioned 只在布局变化时回调；页面转场/按压用的 graphicsLayer 变化不会重新布局，
    // 缓存的窗口 bounds 可能是旧坐标。点按瞬间用 LayoutCoordinates 现取一次，保证弹窗液滴起点与按钮重合。
    val circleCoordsRef = remember { arrayOfNulls<LayoutCoordinates>(1) }

    val glass = if (useGlass) {
        val bd = backdrop!!
        Modifier.drawBackdrop(
            backdrop = bd,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(2.dp.toPx())
                lens(12.dp.toPx(), 24.dp.toPx())
            },
            highlight = { if (insideDialog) null else iconEdgeRecipe.toHighlight() },
            layerBlock = if (enabled) {
                {
                    // 与 LiquidGlassButton 同一套 mochi 按压手感：放大 + 朝手指方向吸附并略微拉长。
                    val width = this.size.width
                    val height = this.size.height
                    val progress = interactiveHighlight.pressProgress
                    val targetScale = minOf(1.08f, 1f + 2f * 6.dp.toPx() / width.coerceAtLeast(1f))
                    val scale = utilLerp(1f, targetScale, progress)
                    val finger = interactiveHighlight.finger
                    val followPx = 4.dp.toPx()
                    val shiftX = followPx * tanh((finger.x - width / 2f) / (width / 2f).coerceAtLeast(1f)) * progress
                    val shiftY = followPx * tanh((finger.y - height / 2f) / (height / 2f).coerceAtLeast(1f)) * progress
                    translationX = shiftX
                    translationY = shiftY
                    scaleX = scale * (1f + abs(shiftX) / width.coerceAtLeast(1f) * 0.6f)
                    scaleY = scale * (1f + abs(shiftY) / height.coerceAtLeast(1f) * 0.6f)
                }
            } else {
                null
            },
            onDrawSurface = {
                if (isSurface || (dark && insideDialog)) {
                    drawRect(surfaceColor)
                }
            }
        )
    } else if (LocalStaticGlassStyle.current && !visual.useOpaqueFallback) {
        Modifier.fitStaticGlassSurface(
            shape = CircleShape,
            dark = dark,
            tint = tint,
            shadowRadius = 4.dp,
            shadowOffsetY = 1.dp,
            shadowAlpha = if (dark) 0.28f else 0.10f
        )
    } else {
        Modifier.background(fallback, CircleShape)
    }

    // 把调用方的布局修饰符（align/padding/weight 等）挂在提示容器这一层，否则会被 BasicTooltipBox 吞掉，
    // 带 align(BottomEnd) 的悬浮按钮会掉到父布局左上角。
    FitTooltip(text = tooltip.orEmpty(), enabled = tooltip != null, modifier = modifier) {
        Box(
            Modifier
                .size(size)
                .then(
                    if (onCircleBoundsChanged != null) {
                        Modifier.onGloballyPositioned { coords ->
                            circleCoordsRef[0] = coords
                            onCircleBoundsChanged.invoke(coords.boundsInWindow())
                        }
                    } else Modifier
                )
                .alpha(if (enabled) 1f else 0.45f)
                .then(glass)
                .then(
                    // 圆形图标按钮：套用按键配方的 90° 贴边高光（圆角大、高光范围大）与外侧窄线阴影；弹窗内不加高光
                    when {
                        !insideDialog && iconEdgeRecipe.sideShadowAlpha > 0.001f ->
                            Modifier.fitGlassSideLineShadow(CircleShape, iconEdgeRecipe)
                        else -> Modifier
                    }
                )
                .clickable(
                    interactionSource = null,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = {
                        // 点按瞬间现取一次当前窗口坐标，避免用页面转场期间缓存的旧 anchor。
                        onCircleBoundsChanged?.let { notify ->
                            circleCoordsRef[0]?.boundsInWindow()?.let(notify)
                        }
                        onClick()
                    }
                )
                .semantics { this.contentDescription = contentDescription }
                .then(
                    if (enabled) {
                        Modifier
                            .then(interactiveHighlight.modifier)
                            .then(interactiveHighlight.gestureModifier)
                    } else {
                        Modifier
                    }
                ),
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
}

/**
 * 弹窗 / 弹层右上角统一的圆形玻璃「×」关闭按钮。
 * 凡是只起「关闭弹窗」作用的文字按钮（关闭 / 好的 / 知道了 / 完成）都用它代替：
 * 位置固定在标题行最右侧（标题 + 可选徽标在左，× 在右），底部不再保留关闭文字按钮。
 * 与 [LiquidGlassIconButton] 同一套玻璃外观；点击热区 40dp，contentDescription 固定为「关闭」。
 */
@Composable
fun DialogCloseIcon(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    size: Dp = 40.dp
) {
    val hostDismiss = LocalGlassDialogDismiss.current
    LiquidGlassIconButton(
        iconRes = com.fitnote.app.R.drawable.ic_close,
        contentDescription = "关闭",
        onClick = { if (hostDismiss != null) hostDismiss(GlassDismissReason.CLOSE_BUTTON) else onClick() },
        modifier = modifier,
        enabled = enabled,
        size = size
    )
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
    val fitHaptics = rememberFitHaptics()
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val selection by animateFloatAsState(
        targetValue = if (selected) 1f else 0f,
        animationSpec = Motion.spec(Motion.Control, 0.001f),
        label = "filterChipSelection"
    )
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.93f else if (selected) 1.04f else 1f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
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
            // 深色只保留极弱的整体内光，避免整圈发亮；边缘高光交给外层 fitGlassEdgeHighlight
            innerLight = if (dark) 0.06f else 0.5f,
            shadowEnabled = !onGlass,
            // 缩放统一放到 Box 外层的 graphicsLayer（连同高光一起缩放），避免选中 1.04x / 按压时高光留在原位错位
            onSurface = {
                if (selection < 0.999f) {
                    drawRect(restSurface.copy(alpha = restSurface.alpha * (1f - selection)))
                }
                if (selection > 0.001f) {
                    drawRect(accent.copy(alpha = selection), blendMode = BlendMode.Hue)
                    drawRect(accent.copy(alpha = 0.78f * selection))
                }
            },
            // 深色不用整圈高光描边，改由外层 fitGlassEdgeHighlight 画极浅内收高光环
            highlight = { if (dark) null else Highlight.Default }
        )
    } else if (LocalStaticGlassStyle.current && !visual.useOpaqueFallback) {
        Modifier
            .fitStaticGlassSurface(
                shape = GlassShape,
                dark = dark,
                tint = if (selected) accent else null,
                surfaceColor = if (selected) null else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.38f),
                shadowRadius = if (selected) 5.dp else 0.dp,
                shadowOffsetY = 1.dp,
                shadowAlpha = if (dark) 0.28f else 0.10f
            )
    } else {
        Modifier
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
                onClick = {
                    if (enabled) fitHaptics.selection()
                    onClick()
                }
            )
            // 芯片本体、液态玻璃、内收高光共用同一个缩放层，选中放大 / 按压缩小时高光严格贴着芯片内壁同步缩放
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(glass)
            // 深色选择芯片：与底栏/按钮/弹窗一致的极浅内收高光环（选中与未选中都加）
            .then(
                when {
                    dark -> Modifier.fitGlassEdgeHighlight(GlassShape, alpha = 0.26f, circular = true)
                    else -> Modifier
                }
            )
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
 * LiquidToggle — Kyant0 Backdrop Catalog `LiquidToggle` 原样移植：
 * - 轨道 64×28dp 胶囊，颜色随进度在灰色轨道与主题主色之间过渡；
 * - 旋钮 40×24dp：静止时是白色磨砂药丸，按下变成 1.5× 的透明玻璃透镜（blur 8dp→0、lens 5/10 + 色散）；
 * - 动效：DampedDragAnimation（omega 20 值弹簧、omega 31.6 按压弹簧、速度挤压），点击切换 / 按住拖动；
 * - 颜色：强调色 = MaterialTheme.colorScheme.primary，轨道沿用 Catalog 的中性灰。
 * 保留 FitNote 的 enabled 与 Switch 语义（role / toggleableState / onClick），玻璃不可用时回落到 Material Switch。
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
    if (!useGlass || backdrop == null) {
        Switch(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled, modifier = modifier)
        return
    }

    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor =
        if (dark) Color(0xFF787880).copy(0.36f)
        else Color(0xFF787878).copy(0.2f)

    val latestChecked by rememberUpdatedState(checked)
    val latestOnChange by rememberUpdatedState(onCheckedChange)
    val fitHaptics = rememberFitHaptics()

    val density = LocalDensity.current
    val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
    val dragWidth = with(density) { 20.dp.toPx() }
    val animationScope = rememberCoroutineScope()
    var didDrag by remember { mutableStateOf(false) }
    var fraction by remember { mutableFloatStateOf(if (checked) 1f else 0f) }
    val dampedDragAnimation = remember(animationScope) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = if (checked) 1f else 0f,
            valueRange = 0f..1f,
            visibilityThreshold = 0.001f,
            initialScale = 1f,
            pressedScale = 1.5f,
            onDragStarted = {},
            onDragStopped = {
                if (didDrag) {
                    fraction = if (targetValue >= 0.5f) 1f else 0f
                    latestOnChange(fraction == 1f)
                    didDrag = false
                } else {
                    fraction = if (latestChecked) 0f else 1f
                    latestOnChange(fraction == 1f)
                }
            },
            onDrag = { _, dragAmount ->
                if (!didDrag) {
                    didDrag = dragAmount.x != 0f
                }
                val delta = dragAmount.x / dragWidth
                fraction =
                    if (isLtr) (fraction + delta).coerceIn(0f, 1f)
                    else (fraction - delta).coerceIn(0f, 1f)
            }
        )
    }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction }
            .collectLatest { value ->
                dampedDragAnimation.updateValue(value)
            }
    }
    var lastHapticSide by remember { mutableIntStateOf(if (fraction >= 0.5f) 1 else 0) }
    LaunchedEffect(dampedDragAnimation) {
        snapshotFlow { fraction >= 0.5f }.collectLatest { side ->
            val next = if (side) 1 else 0
            if (next != lastHapticSide) {
                lastHapticSide = next
                if (enabled) fitHaptics.selection()
            }
        }
    }
    LaunchedEffect(checked) {
        val target = if (checked) 1f else 0f
        if (target != fraction) {
            fraction = target
            if (enabled) {
                dampedDragAnimation.animateToValue(target)
            } else {
                dampedDragAnimation.updateValue(target)
            }
        }
    }

    val trackBackdrop = rememberLayerBackdrop()

    // 静止态（未按下、无挤压速度、缩放归位）下旋钮是一整块不透明白色胶囊，玻璃折射完全被
    // 它盖住；此时若仍挂 drawBackdrop，每帧都会重新采样背景、重建离屏模糊层——「部位状态」
    // 一屏十来个开关，刚进页面滑动掉帧主要就来自这里。只在按下 / 回弹 / 切换动画期间启用玻璃
    // 绘制，静止态退回普通白色胶囊 + 轻投影，画面一致但滚动时不再有每帧背景采样。
    val glassActive by remember(dampedDragAnimation) {
        derivedStateOf {
            dampedDragAnimation.pressProgress > 0f ||
                dampedDragAnimation.scaleX != 1f ||
                dampedDragAnimation.scaleY != 1f ||
                dampedDragAnimation.velocity != 0f
        }
    }

    Box(
        modifier.alpha(if (enabled) 1f else 0.45f),
        contentAlignment = Alignment.CenterStart
    ) {
        Box(
            Modifier
                // trackBackdrop 只在按下/回弹/切换动画期间被旋钮采样；静止态不挂层，
                // 避免一屏十几个开关每个都常驻一个离屏 RenderNode、滚动时重复录制轨道。
                .then(if (glassActive) Modifier.layerBackdrop(trackBackdrop) else Modifier)
                .clip(Capsule())
                .drawBehind {
                    val value = dampedDragAnimation.value
                    drawRect(lerp(trackColor, accentColor, value))
                }
                .size(64.dp, 28.dp)
        )

        Box(
            Modifier
                .graphicsLayer {
                    val value = dampedDragAnimation.value
                    val padding = 2.dp.toPx()
                    translationX =
                        if (isLtr) utilLerp(padding, padding + dragWidth, value)
                        else utilLerp(-padding, -(padding + dragWidth), value)
                }
                .semantics {
                    role = Role.Switch
                    toggleableState = ToggleableState(checked)
                    if (enabled) {
                        onClick(label = if (checked) "关闭" else "开启") {
                            latestOnChange(!latestChecked)
                            true
                        }
                    } else {
                        disabled()
                    }
                }
                .then(
                    if (enabled) {
                        Modifier.toggleDragGesture(
                            onPress = { dampedDragAnimation.press() },
                            onDrag = { dx ->
                                with(dampedDragAnimation) {
                                    onDrag(IntSize.Zero, Offset(dx, 0f))
                                }
                            },
                            onDragEnd = {
                                with(dampedDragAnimation) { onDragStopped() }
                                dampedDragAnimation.release()
                            },
                            onPressCancel = { dampedDragAnimation.release() }
                        )
                    } else Modifier
                )
                .then(
                    if (glassActive) {
                        Modifier.drawBackdrop(
                            backdrop = rememberCombinedBackdrop(
                                backdrop,
                                rememberBackdrop(trackBackdrop) { drawBackdrop ->
                                    val progress = dampedDragAnimation.pressProgress
                                    val scaleX = utilLerp(2f / 3f, 0.75f, progress)
                                    val scaleY = utilLerp(0f, 0.75f, progress)
                                    scale(scaleX, scaleY) {
                                        drawBackdrop()
                                    }
                                }
                            ),
                            shape = { Capsule() },
                            effects = {
                                val progress = dampedDragAnimation.pressProgress
                                blur(8.dp.toPx() * (1f - progress))
                                lens(
                                    5.dp.toPx() * progress,
                                    10.dp.toPx() * progress,
                                    chromaticAberration = true
                                )
                            },
                            highlight = {
                                val progress = dampedDragAnimation.pressProgress
                                Highlight.Ambient.copy(
                                    width = Highlight.Ambient.width / 1.5f,
                                    blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                                    alpha = progress
                                )
                            },
                            shadow = {
                                Shadow(
                                    radius = 4.dp,
                                    color = Color.Black.copy(alpha = 0.05f)
                                )
                            },
                            innerShadow = {
                                val progress = dampedDragAnimation.pressProgress
                                InnerShadow(
                                    radius = 4.dp * progress,
                                    alpha = progress
                                )
                            },
                            layerBlock = {
                                val animation = dampedDragAnimation
                                scaleX = animation.scaleX
                                scaleY = animation.scaleY
                                // 果冻拉伸（约 0.6 增益）：按移动速度沿方向拉长、垂直方向压扁。
                                val velocity = animation.velocity * 0.6f / 10f
                                scaleX /= 1f - (velocity * 0.75f).coerceIn(-0.24f, 0.24f)
                                scaleY *= 1f - (velocity * 0.25f).coerceIn(-0.24f, 0.24f)
                            },
                            onDrawSurface = {
                                val progress = dampedDragAnimation.pressProgress
                                drawRect(Color.White.copy(alpha = 1f - progress))
                            }
                        )
                    } else {
                        Modifier
                            .shadow(
                                elevation = 2.dp,
                                shape = Capsule(),
                                clip = false,
                                ambientColor = Color.Black.copy(alpha = 0.10f),
                                spotColor = Color.Black.copy(alpha = 0.10f)
                            )
                            .background(Color.White, Capsule())
                    }
                )
                .size(40.dp, 24.dp)
        )
    }
}

/**
 * 开关专用手势：只有横向拖动（超过触摸阈值且横向为主）才驱动开关，
 * 轻点切换；纵向滑动直接让给外层滚动容器，不按、不拖、不切换。
 * 避免列表滚动时手指擦过开关就误触（原 DampedDragAnimation 的 pointerInput 会把纵向滑动
 * 里的一点横向抖动也当成拖拽，并在抬手时提交切换）。
 */
private fun Modifier.toggleDragGesture(
    onPress: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onPressCancel: () -> Unit
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        onPress()
        val slop = viewConfiguration.touchSlop
        var dragging = false
        var totalDx = 0f
        var totalDy = 0f
        var done = false
        while (!done) {
            val event = awaitPointerEvent()
            val change = event.changes.firstOrNull { it.id == down.id }
            if (change == null) {
                if (dragging) onDragEnd() else onPressCancel()
                done = true
                continue
            }
            if (change.changedToUpIgnoreConsumed()) {
                onDragEnd()
                done = true
                continue
            }
            val delta = change.positionChange()
            if (!dragging) {
                totalDx += delta.x
                totalDy += delta.y
                if (abs(totalDy) > slop && abs(totalDy) >= abs(totalDx)) {
                    // 纵向滑动：放弃本次按压，把手势留给外层列表。
                    onPressCancel()
                    done = true
                } else if (abs(totalDx) > slop && abs(totalDx) > abs(totalDy)) {
                    dragging = true
                    onDrag(totalDx)
                    change.consume()
                }
            } else {
                onDrag(delta.x)
                change.consume()
            }
        }
    }
}

/**
 * LiquidSlider — Kyant0 Backdrop Catalog `LiquidSlider` 原样移植（原生效果，连续值、不做吸附）：
 * - 轨道高 6dp：中性灰胶囊 + 主题主色填充；点击轨道直接跳到该处；
 * - 滑块 40×24dp：静止是白色磨砂药丸，按下变成 1.5× 透明玻璃透镜（blur 8dp→0、lens 10/14 + 色散），速度驱动挤压；
 * - 动效：DampedDragAnimation（omega 31.6 值弹簧 / 按压弹簧、速度挤压），按住拖动跟手；
 * - 颜色：强调色 = MaterialTheme.colorScheme.primary，轨道沿用 Catalog 的中性灰。
 * 玻璃不可用时回落到白色不透明滑块；保留 progressBarRangeInfo / setProgress 无障碍语义。
 */
/** 滑杆吸附：有 [stepSize] 时把任意值吸到最近的档位（从区间起点开始数）并夹在范围内。 */
internal fun snapSliderValue(
    raw: Float,
    range: ClosedFloatingPointRange<Float>,
    stepSize: Float
): Float {
    if (stepSize <= 0f) return raw.coerceIn(range.start, range.endInclusive)
    val steps = ((raw - range.start) / stepSize).roundToInt()
    return (range.start + steps * stepSize).coerceIn(range.start, range.endInclusive)
}

/** 滑杆拖过端点时的橡皮筋位移：指数饱和，最大不超过 [maxPx]（默认 10dp）。 */
internal fun sliderEdgeStretchPx(
    rawExcessPx: Float,
    maxPx: Float,
    rubberBand: Float = 0.55f
): Float {
    if (maxPx <= 0f || rawExcessPx == 0f) return 0f
    val sign = if (rawExcessPx > 0f) 1f else -1f
    return sign * maxPx * (1f - kotlin.math.exp(-rubberBand * abs(rawExcessPx) / maxPx))
}

@Composable
fun LiquidGlassSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float>,
    modifier: Modifier = Modifier,
    visibilityThreshold: Float = 0.01f,
    stepSize: Float = 0f
) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val accentColor = MaterialTheme.colorScheme.primary
    val trackColor =
        if (dark) Color(0xFF787880).copy(0.36f)
        else Color(0xFF787878).copy(0.2f)
    val latestValue by rememberUpdatedState(value)
    val latestOnValueChange by rememberUpdatedState(onValueChange)
    val fitHaptics = rememberFitHaptics()
    val density = LocalDensity.current
    val maxEdgeStretchPx = with(density) { 10.dp.toPx() }
    val edgeStretch = remember { Animatable(0f) }
    var rawEdgePx by remember { mutableFloatStateOf(0f) }
    var lastHapticStep by remember { mutableIntStateOf(snapSliderValue(value, valueRange, stepSize).roundToInt()) }

    val trackBackdrop = rememberLayerBackdrop()

    BoxWithConstraints(
        modifier
            .fillMaxWidth()
            .semantics {
                progressBarRangeInfo = ProgressBarRangeInfo(
                    snapSliderValue(value, valueRange, stepSize),
                    valueRange
                )
                setProgress { target ->
                    latestOnValueChange(snapSliderValue(target, valueRange, stepSize))
                    true
                }
            },
        contentAlignment = Alignment.CenterStart
    ) {
        val trackWidth = constraints.maxWidth
        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = snapSliderValue(latestValue, valueRange, stepSize),
                valueRange = valueRange,
                visibilityThreshold = visibilityThreshold,
                initialScale = 1f,
                pressedScale = 1.5f,
                valueSpringLevel = Motion.Control,
                onDragStarted = {},
                onDragStopped = {},
                onDrag = { _, _ -> }
            )
        }
        LaunchedEffect(dampedDragAnimation) {
            snapshotFlow { latestValue }
                .collectLatest { current ->
                    val snapped = snapSliderValue(current, valueRange, stepSize)
                    if (dampedDragAnimation.targetValue != snapped) {
                        dampedDragAnimation.updateValue(snapped)
                    }
                }
        }

        // 整条轨道统一接手势，按手指的绝对 x 映射数值：
        // 指针坐标在静止的容器里，不随滑块移动而漂移，快滑/斜滑都不会出现越跑越快的跳变。
        val sliderPointerModifier = Modifier.pointerInput(animationScope, valueRange, stepSize, isLtr, trackWidth) {
            val span = valueRange.endInclusive - valueRange.start
            fun valueAt(x: Float): Float {
                val fraction = (x / trackWidth.coerceAtLeast(1)).coerceIn(0f, 1f)
                return if (isLtr) valueRange.start + span * fraction
                else valueRange.endInclusive - span * fraction
            }
            fun tickFor(raw: Float) {
                if (stepSize <= 0f) return
                val stepInt = snapSliderValue(raw, valueRange, stepSize).roundToInt()
                if (stepInt != lastHapticStep) {
                    lastHapticStep = stepInt
                    fitHaptics.tick()
                }
            }
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                var raw = valueAt(down.position.x)
                lastHapticStep = snapSliderValue(latestValue, valueRange, stepSize).roundToInt()
                dampedDragAnimation.press()
                dampedDragAnimation.dragTo(raw)
                latestOnValueChange(raw)
                tickFor(raw)
                var pointerId = down.id
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                    if (!change.pressed) {
                        // 快速轻扫时最后一次位置可能只随 UP 事件到达：先按抬手坐标落值再结束，避免停在半路。
                        if (change.position.x != change.previousPosition.x) {
                            raw = valueAt(change.position.x)
                            dampedDragAnimation.dragTo(raw)
                            latestOnValueChange(raw)
                            tickFor(raw)
                        }
                        break
                    }
                    if (change.position.x != change.previousPosition.x) {
                        raw = valueAt(change.position.x)
                        dampedDragAnimation.dragTo(raw)
                        latestOnValueChange(raw)
                        tickFor(raw)
                    }
                    // 拖动滑杆期间消费所有移动，隔离父级列表的上下滚动。
                    change.consume()
                    pointerId = change.id
                }
                val snapped = snapSliderValue(raw, valueRange, stepSize)
                dampedDragAnimation.settleTo(snapped)
                latestOnValueChange(snapped)
                dampedDragAnimation.release()
            }
        }
            Box(
                Modifier
                    .layerBackdrop(trackBackdrop)
                    .then(sliderPointerModifier)
            ) {
                Box(
                    Modifier
                        .clip(Capsule())
                        .background(trackColor)
                        .height(6.dp)
                        .fillMaxWidth()
                )

            Box(
                Modifier
                    .clip(Capsule())
                    .background(accentColor)
                    .height(6.dp)
                    .layout { measurable, constraints ->
                        val placeable = measurable.measure(constraints)
                        val width = (constraints.maxWidth * dampedDragAnimation.progress).roundToInt()
                        layout(width, placeable.height) {
                            placeable.place(0, 0)
                        }
                    }
            )
        }

        val knobModifier = if (useGlass && backdrop != null) {
            Modifier.drawBackdrop(
                backdrop = rememberCombinedBackdrop(
                    backdrop,
                    rememberBackdrop(trackBackdrop) { drawBackdrop ->
                        val progress = dampedDragAnimation.pressProgress
                        val scaleX = utilLerp(2f / 3f, 1f, progress)
                        val scaleY = utilLerp(0f, 1f, progress)
                        scale(scaleX, scaleY) {
                            drawBackdrop()
                        }
                    }
                ),
                shape = { Capsule() },
                effects = {
                    val progress = dampedDragAnimation.pressProgress
                    blur(8.dp.toPx() * (1f - progress))
                    lens(
                        10.dp.toPx() * progress,
                        14.dp.toPx() * progress,
                        chromaticAberration = true
                    )
                },
                highlight = {
                    val progress = dampedDragAnimation.pressProgress
                    Highlight.Ambient.copy(
                        width = Highlight.Ambient.width / 1.5f,
                        blurRadius = Highlight.Ambient.blurRadius / 1.5f,
                        alpha = progress
                    )
                },
                shadow = {
                    Shadow(
                        radius = 4.dp,
                        color = Color.Black.copy(alpha = 0.05f)
                    )
                },
                innerShadow = {
                    val progress = dampedDragAnimation.pressProgress
                    InnerShadow(
                        radius = 4.dp * progress,
                        alpha = progress
                    )
                },
                layerBlock = {
                    val animation = dampedDragAnimation
                    scaleX = animation.scaleX
                    scaleY = animation.scaleY
                    // 果冻拉伸约 0.6：沿拖动速度方向拉长、垂直方向收窄。
                    val velocity = animation.velocity * 0.6f / 4f
                    scaleX /= 1f - (velocity * 0.75f).coerceIn(-0.24f, 0.24f)
                    scaleY *= 1f - (velocity * 0.25f).coerceIn(-0.24f, 0.24f)
                },
                onDrawSurface = {
                    val progress = dampedDragAnimation.pressProgress
                    drawRect(Color.White.copy(alpha = 1f - progress))
                }
            )
        } else {
            Modifier.background(Color.White, Capsule())
        }

        Box(
            Modifier
                .graphicsLayer {
                    translationX =
                        ((-size.width / 2f + trackWidth * dampedDragAnimation.progress)
                            .coerceIn(-size.width / 4f, trackWidth - size.width * 3f / 4f)) * if (isLtr) 1f else -1f
                }
                .then(knobModifier)
                .size(40.dp, 24.dp)
        )
    }
}

/**
 * 底部抽屉高度策略。
 */
enum class SheetHeightMode {
    /** 兼容保留：按半屏 / 全屏两档处理（新抽屉默认即两档半屏起步）。 */
    Content,
    /** 打开即弹到最高档，可向下拖到半屏或继续下拉关闭。 */
    Full,
    /** 半屏 / 全屏两档抽屉：默认从半屏开始，可拖到全屏。 */
    Detent,
    /** 固定为内容自然高度：不展开、只允许下拉关闭。 */
    Fixed
}

@Stable
class GlassSheetHostState internal constructor() {
    internal var content: (@Composable () -> Unit)? by mutableStateOf(null)
        private set
    internal var visible: Boolean by mutableStateOf(false)
        private set
    internal var mode: SheetHeightMode by mutableStateOf(SheetHeightMode.Detent)
        private set
    /** 每次 show 自增，宿主据此驱动新一次展开动画。 */
    internal var sessionId by mutableIntStateOf(0)
        private set
    internal var dismissCallback: () -> Unit = {}
        private set
    /** 半屏→全屏进度（0..1）：根布局据此把底下的页面缩小下沉。 */
    internal var pageShrink: Float by mutableFloatStateOf(0f)

    fun show(
        onDismissRequest: () -> Unit,
        mode: SheetHeightMode = SheetHeightMode.Detent,
        content: @Composable () -> Unit
    ) {
        dismissCallback = onDismissRequest
        this.content = content
        this.mode = mode
        sessionId++
        visible = true
    }

    fun hide() {
        // 只翻转可见性：dismissCallback 等到退场动画播完的 clear() 里再清，
        // 避免收起动画第一帧就因组合状态变化整棵抽屉子树重组；pageShrink 也交给 progress 连续回到 0。
        visible = false
    }

    /** 立即关闭并丢弃内容、不播退场动画：容器变换从弹窗行起飞、或拖动甩出直接跟手关闭时用。 */
    fun hideImmediately() {
        visible = false
        dismissCallback = {}
        pageShrink = 0f
        content = null
    }

    /** 退场动画播完后由宿主调用，真正丢弃最后一份内容。 */
    internal fun clear() {
        content = null
        dismissCallback = {}
        if (!visible) pageShrink = 0f
    }
}

/**
 * 键盘（IME）当前是否可见。软键盘升起/收起动画期间，浮层会随着 `imePadding()` 每帧重新布局，
 * 若卡片与其内部控件继续用 drawBackdrop 做实时模糊/折射，每一帧都要重跑运行时着色器，
 * 表现出来就是键盘慢慢浮起、掉帧。键盘展开期间把浮层玻璃降级为纯色表面，收起后自动恢复。
 */
@Composable
private fun rememberImeVisible(): Boolean {
    val density = LocalDensity.current
    return WindowInsets.ime.getBottom(density) > 0
}

@Composable
fun rememberGlassSheetHostState(): GlassSheetHostState = remember { GlassSheetHostState() }

val LocalGlassSheetHost = compositionLocalOf<GlassSheetHostState?> { null }

/**
 * 读取设备物理屏幕顶部 R 角，用于底部抽屉圆角自适应。
 * Android 12+ 通过 rootWindowInsets.getRoundedCorner 获取；无法读取时回退 36dp，并夹在 24–52dp。
 */
@Composable
fun rememberDeviceCornerRadiusDp(): Dp {
    val view = LocalView.current
    val density = LocalDensity.current
    var radiusPx by remember { mutableIntStateOf(0) }
    DisposableEffect(view) {
        fun update() {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val insets = view.rootWindowInsets
                val topLeft = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_LEFT)?.radius ?: 0
                val topRight = insets?.getRoundedCorner(RoundedCorner.POSITION_TOP_RIGHT)?.radius ?: 0
                val r = if (topLeft > 0) topLeft else topRight
                if (r != radiusPx) radiusPx = r
            }
        }
        update()
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
        view.addOnLayoutChangeListener(listener)
        onDispose { view.removeOnLayoutChangeListener(listener) }
    }
    if (radiusPx <= 0) return 36.dp
    return with(density) { radiusPx.toDp() }.coerceIn(24.dp, 52.dp)
}

/**
 * 底部抽屉宿主。
 * - Detent / Full：Mochi 底部面板同款两档连续模型（半屏悬浮 8dp 卡片，上拖连续展开到全屏；半屏→全屏段底页
 *   才缩放并露黑底；整面跟手、列表边界交接、松手按速度投影吸附或关闭）。默认半屏起步，仅 Full 全屏起步。
 * - Fixed：文本备份等固定高度小弹层，高度贴合内容、禁止展开，只允许下拉关闭。
 * 两种模式都保持：不透明 surface 表面、顶部自适应屏幕 R 角、导航栏/键盘避让、返回键关闭。
 */
@Composable
fun GlassSheetHost(state: GlassSheetHostState, modifier: Modifier = Modifier) {
    if (state.mode == SheetHeightMode.Fixed) {
        FixedGlassSheetHost(state, modifier)
    } else {
        MochiGlassSheetHost(state, modifier)
    }
}

@Stable
private class GlassSheetDrive(private val host: GlassSheetHostState) {
    var screenHeightPx: Float = 0f
    var largeTopPx: Float = 0f
    var rubberBandPx: Float = 0f
    var minPullPx: Float = 0f
    var cancelUpPx: Float = 0f
    var downFlingPx: Float = 0f
    var takeoverFlingPx: Float = 0f
    var initialized: Boolean = false
    val topPx = mutableFloatStateOf(0f)
    var gestureMoved: Boolean = false
    var gestureSettled: Boolean = false
    // 当前动画/拖拽的实时速度（px/s，向下为正），用于被打断时继承动量，以及松手关窗时交接速度。
    var currentVelocity: Float = 0f
    private var pendingCloseVelocity: Float = Float.NaN
    private var gestureStartTop: Float = 0f
    private var dragRawTop: Float = 0f
    private var animJob: Job? = null

    val mediumTopPx: Float get() = screenHeightPx * 0.5f

    /** 0..1：从屏幕底升到半屏的进度。 */
    val presence: Float
        get() {
            if (screenHeightPx <= 0f) return 0f
            val top = topPx.floatValue
            if (!top.isFinite() || top >= screenHeightPx) return 0f
            val low = mediumTopPx
            return ((screenHeightPx - top) / (screenHeightPx - low).coerceAtLeast(1f)).coerceIn(0f, 1f)
        }

    /** 0..1：只在半屏→全屏这一段推进，背景缩放与黑底由它驱动。 */
    val largeness: Float
        get() {
            if (screenHeightPx <= 0f) return 0f
            val top = topPx.floatValue
            if (!top.isFinite()) return 0f
            val large = largeTopPx
            val medium = mediumTopPx
            if (medium <= large + 1f) return if (top <= large + 0.5f) 1f else 0f
            if (top >= medium) return 0f
            if (top <= large) return 1f
            val t = ((top - large) / (medium - large)).coerceIn(0f, 1f)
            return 1f - t * t * (3f - 2f * t)
        }

    fun setTop(value: Float) {
        topPx.floatValue = value.coerceIn(0f, screenHeightPx.coerceAtLeast(1f))
        host.pageShrink = largeness.coerceIn(0f, 1f)
    }

    fun syncPageShrink() {
        host.pageShrink = largeness.coerceIn(0f, 1f)
    }

    fun cancelAnim() {
        animJob?.cancel()
        animJob = null
    }

    fun jumpTo(target: Float) {
        cancelAnim()
        currentVelocity = 0f
        setTop(target)
    }

    fun consumeCloseVelocity(): Float {
        val release = pendingCloseVelocity
        pendingCloseVelocity = Float.NaN
        val v = if (release.isFinite()) release else currentVelocity
        return if (release.isFinite()) v.coerceAtLeast(0f) else {
            // 没有显式甩动时若在接近半屏处带着向上速度（例如点击遮罩/返回），先把回弹速度归零，
            // 避免关闭动画先向上窜一下再落下（Mochi 同款保护）。
            val nearMedium = abs(topPx.floatValue - mediumTopPx) <= 2f + 12f
            if (v < 0f && nearMedium && topPx.floatValue >= mediumTopPx - 2f) 0f else v.coerceAtLeast(0f)
        }
    }

    fun animateTop(
        scope: CoroutineScope,
        target: Float,
        spec: AnimationSpec<Float>,
        initialVelocity: Float = 0f,
        onFinished: (() -> Unit)? = null
    ) {
        cancelAnim()
        val start = topPx.floatValue
        val safeTarget = target.coerceIn(0f, screenHeightPx.coerceAtLeast(1f))
        val startVelocity = if (initialVelocity.isFinite()) initialVelocity else 0f
        currentVelocity = startVelocity
        var job: Job? = null
        job = scope.launch {
            var completed = false
            try {
                animate(start, safeTarget, startVelocity, spec) { value, velocity ->
                    setTop(value)
                    currentVelocity = if (velocity.isFinite()) velocity else 0f
                }
                completed = true
            } finally {
                if (animJob === job) {
                    setTop(safeTarget)
                    if (completed) {
                        currentVelocity = 0f
                        onFinished?.invoke()
                    }
                }
            }
        }
        animJob = job
    }

    fun beginGesture() {
        gestureMoved = false
        gestureSettled = false
        gestureStartTop = topPx.floatValue
        dragRawTop = topPx.floatValue
    }

    fun markDrag() {
        if (!gestureMoved) {
            gestureMoved = true
            currentVelocity = 0f
            cancelAnim()
        }
    }

    fun beginDrag() {
        markDrag()
        gestureStartTop = topPx.floatValue
        dragRawTop = topPx.floatValue
    }

    /** 按住把手直接拖：越过最高档后用 Mochi 同款橡皮筋阻尼。 */
    fun dragBy(deltaY: Float) {
        markDrag()
        dragRawTop = (dragRawTop + deltaY).coerceAtMost(screenHeightPx)
        val raw = dragRawTop
        val shown = if (raw < largeTopPx) {
            largeTopPx - rubberBandValue(largeTopPx - raw, screenHeightPx, rubberBandPx)
        } else {
            raw
        }
        setTop(shown)
    }

    /** 列表边界交接：返回实际消耗的 top 位移。 */
    fun scrollBy(deltaY: Float): Float {
        if (!gestureMoved) dragRawTop = topPx.floatValue
        markDrag()
        val old = dragRawTop
        val next = (old + deltaY).coerceIn(largeTopPx, screenHeightPx)
        dragRawTop = next
        setTop(next)
        return next - old
    }

    fun onGestureEnd(
        scope: CoroutineScope,
        velocityY: Float,
        onDetentChanged: () -> Unit = {},
        onDismiss: () -> Unit = {}
    ) {
        if (!gestureMoved || gestureSettled) return
        gestureSettled = true
        val shown = topPx.floatValue
        val height = screenHeightPx
        if (height <= 0f) return
        if (shown >= height - 0.5f) {
            onDismiss()
            return
        }
        val detentTops = listOf(largeTopPx, mediumTopPx)
        val fromTop = detentTops.minBy { abs(it - gestureStartTop) }
        val projected = shown + velocityY * 0.22f
        var targetTop = detentTops.minBy { abs(it - projected) }
        val lowerTop = detentTops.filter { it > fromTop + 1f }.minOrNull()
        val pullDown = shown - fromTop
        if (pullDown >= minPullPx && velocityY >= -cancelUpPx && lowerTop != null) {
            val stepSpan = (lowerTop - fromTop).coerceAtLeast(1f)
            if (targetTop <= fromTop + 0.5f &&
                (projected >= fromTop + stepSpan * 0.28f || velocityY >= downFlingPx)
            ) {
                targetTop = lowerTop
            }
        }
        val dismiss = abs(height - projected) < abs(targetTop - projected)
        if (dismiss) {
            pendingCloseVelocity = velocityY.coerceAtLeast(0f)
            onDismiss()
            return
        }
        if (abs(targetTop - fromTop) > 0.5f) onDetentChanged()
        if (abs(targetTop - shown) > 0.5f) {
            val spec = Motion.spec(
                if (targetTop == mediumTopPx) Motion.Page else Motion.Present,
                0.001f
            )
            animateTop(scope, targetTop, spec, initialVelocity = velocityY)
        } else {
            setTop(targetTop)
            currentVelocity = 0f
        }
    }
}

private fun rubberBandValue(overshoot: Float, dimension: Float, max: Float): Float {
    if (max <= 0f || dimension <= 0f || overshoot <= 0f) return 0f
    val f = (1f - 1f / (overshoot * 0.55f / dimension + 1f)) * dimension
    return f / (1f + f / max)
}

private object NoOpOverscrollEffect : OverscrollEffect {
    override val isInProgress: Boolean = false
    override fun applyToScroll(
        delta: Offset,
        source: NestedScrollSource,
        performScroll: (Offset) -> Offset
    ): Offset = performScroll(delta)
    override suspend fun applyToFling(
        velocity: Velocity,
        performFling: suspend (Velocity) -> Velocity
    ) {
        performFling(velocity)
    }
}

@Composable
private fun MochiGlassSheetHost(state: GlassSheetHostState, modifier: Modifier = Modifier) {
    val content = state.content ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val mode = state.mode
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val deviceCornerDp = rememberDeviceCornerRadiusDp()
    val scope = rememberCoroutineScope()
    val haptics = rememberFitHaptics()
    val drive = remember(state) { GlassSheetDrive(state) }
    val dismiss: () -> Unit = {
        if (state.visible) {
            val callback = state.dismissCallback
            state.hide()
            callback()
        }
    }
    BackHandler(enabled = true) { dismiss() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val screenHeightPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val statusTopPx = with(density) {
            val inset = WindowInsets.statusBars.getTop(this)
            (if (inset > 0) inset else 24.dp.roundToPx()).toFloat()
        }
        drive.screenHeightPx = screenHeightPx
        drive.largeTopPx = statusTopPx + with(density) { 12.dp.toPx() }
        drive.rubberBandPx = with(density) { 48.dp.toPx() }
        drive.minPullPx = with(density) { 24.dp.toPx() }
        drive.cancelUpPx = with(density) { 120.dp.toPx() }
        drive.downFlingPx = with(density) { 280.dp.toPx() }
        drive.takeoverFlingPx = with(density) { 1400.dp.toPx() }
        if (!drive.initialized) {
            drive.initialized = true
            drive.topPx.floatValue = screenHeightPx
            drive.syncPageShrink()
        }

        // 打开：从屏幕底连续升到目标档（默认半屏，Full 直接全屏）；关闭：落回屏幕底后清空内容。
        LaunchedEffect(state, state.sessionId, visible, motion, screenHeightPx) {
            if (!motion) {
                if (visible) {
                    drive.jumpTo(if (mode == SheetHeightMode.Full) drive.largeTopPx else drive.mediumTopPx)
                } else {
                    drive.jumpTo(screenHeightPx)
                    state.clear()
                }
            } else if (visible) {
                val freshOpen = drive.topPx.floatValue >= screenHeightPx - 0.5f
                if (freshOpen) {
                    // 等首帧内容真正完成一次布局后再起表，避免第一帧滞后造成进度跳跃。
                    val firstFrame = withFrameNanos { it }
                    var frameTime = firstFrame
                    while (frameTime == firstFrame) frameTime = withFrameNanos { it }
                }
                val target = if (mode == SheetHeightMode.Full) drive.largeTopPx else drive.mediumTopPx
                val spec = Motion.spec(
                    if (mode == SheetHeightMode.Full) Motion.Present else Motion.Page,
                    0.001f
                )
                // 中途反向/重新打开时继承当前动画速度，避免从静止重新起表显得生硬。
                drive.animateTop(
                    scope,
                    target,
                    spec,
                    initialVelocity = if (freshOpen) 0f else drive.currentVelocity
                )
            } else {
                drive.animateTop(
                    scope,
                    screenHeightPx,
                    Motion.spec(Motion.Settle),
                    initialVelocity = drive.consumeCloseVelocity()
                ) {
                    state.clear()
                }
            }
        }

        // 遮罩：Mochi 同款透明度随 presence / largeness 连续变化。
        val scrimBase = if (dark) 0.5f else 0.3f
        Box(
            Modifier
                .fillMaxSize()
                .drawBehind {
                    val a = (0.7f * drive.presence + 0.3f * drive.largeness).coerceIn(0f, 1f)
                    if (a > 0f) drawRect(Color.Black, alpha = scrimBase * a)
                }
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = dismiss
                )
                .testTag("sheet-scrim")
        )

        val velocityTracker = remember { VelocityTracker() }
        val sheetCoords = remember { arrayOfNulls<LayoutCoordinates>(1) }
        val nested = remember(drive, scope) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y >= 0f) return Offset.Zero
                    // 往上先拉高面板，到最高档后再把剩余上滑交给内部列表。
                    if (drive.topPx.floatValue <= drive.largeTopPx + 0.5f) return Offset.Zero
                    val used = drive.scrollBy(available.y)
                    return Offset(0f, used)
                }

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source != NestedScrollSource.UserInput) return Offset.Zero
                    if (available.y <= 0f) return Offset.Zero
                    // 列表回到顶后继续下拉，拖的是整个面板。
                    if (drive.topPx.floatValue >= drive.screenHeightPx - 0.5f) return Offset.Zero
                    val used = drive.scrollBy(available.y)
                    return Offset(0f, used)
                }

                override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                    // 列表已经滚到顶、又带着很大的向下惯性甩动时，接管回来收一档（Mochi 同款阈值与初速）。
                    val threshold = drive.takeoverFlingPx
                    if (!drive.gestureMoved &&
                        state.visible &&
                        threshold > 0f &&
                        available.y >= threshold &&
                        drive.topPx.floatValue <= drive.largeTopPx + 2f
                    ) {
                        haptics.tick()
                        drive.animateTop(
                            scope,
                            drive.mediumTopPx,
                            Motion.spec(Motion.Page, 0.001f),
                            initialVelocity = (available.y - threshold * 0.5f).coerceAtLeast(0f)
                        )
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        Layout(
            modifier = Modifier.fillMaxSize(),
            content = {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val l = drive.largeness.coerceIn(0f, 1f)
                            // 圆角跟随设备屏幕 R 角：半屏取 75%，展开到全屏后收齐到设备 R 角。
                            val halfR = deviceCornerDp * 0.75f
                            val topR = halfR + (deviceCornerDp - halfR) * l
                            val bottomR = halfR * (1f - l)
                            shape = RoundedCornerShape(
                                topStart = topR,
                                topEnd = topR,
                                bottomEnd = bottomR,
                                bottomStart = bottomR
                            )
                            clip = true
                        }
                        .background(colors.surface)
                        .onGloballyPositioned { sheetCoords[0] = it }
                        .nestedScroll(nested)
                        .pointerInput(drive, state) {
                            // 旁观整张面板的手势速度；真正的高度变化由嵌套滚动或把手拖拽驱动，抬手只落位一次。
                            // 速度必须用窗口坐标追踪：面板会跟着手指移动，用面板局部坐标会把原地松手算成 0 速度。
                            awaitEachGesture {
                                val down = awaitFirstDown(
                                    requireUnconsumed = false,
                                    pass = PointerEventPass.Initial
                                )
                                @OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
                                fun track(change: androidx.compose.ui.input.pointer.PointerInputChange) {
                                    val origin = sheetCoords[0]?.takeIf { it.isAttached }?.positionInWindow()
                                        ?: Offset.Zero
                                    change.historical.forEach {
                                        velocityTracker.addPosition(it.uptimeMillis, origin + it.position)
                                    }
                                    velocityTracker.addPosition(change.uptimeMillis, origin + change.position)
                                }
                                velocityTracker.resetTracking()
                                drive.beginGesture()
                                track(down)
                                var pressed = true
                                while (pressed) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id }
                                        ?: event.changes.firstOrNull()
                                    if (change != null) track(change)
                                    pressed = event.changes.any { it.pressed }
                                }
                                val velocityY = velocityTracker.calculateVelocity().y
                                drive.onGestureEnd(
                                    scope,
                                    velocityY,
                                    onDetentChanged = { haptics.tick() },
                                    onDismiss = dismiss
                                )
                            }
                        }
                        .pointerInput(drive) {
                            // 内容区没有可滚动子节点（例如短表单空白处）时，整面也要能按住上下拖。
                            detectVerticalDragGestures(
                                onDragStart = { drive.beginDrag() },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    drive.dragBy(dragAmount)
                                },
                                onDragEnd = {},
                                onDragCancel = {}
                            )
                        }
                        .semantics { dialog() }
                        .testTag("sheet-panel")
                ) {
                    Column(
                        Modifier
                            .fillMaxSize()
                            .navigationBarsPadding()
                            .imePadding()
                    ) {
                        // 把手区域始终显示，并且整块可按住拖动。
                        Box(
                            Modifier
                                .fillMaxWidth()
                                .height(26.dp)
                                .pointerInput(drive) {
                                    detectVerticalDragGestures(
                                        onDragStart = { drive.beginDrag() },
                                        onVerticalDrag = { change, dragAmount ->
                                            change.consume()
                                            drive.dragBy(dragAmount)
                                        },
                                        onDragEnd = {},
                                        onDragCancel = {}
                                    )
                                },
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                Modifier
                                    .width(38.dp)
                                    .height(4.dp)
                                    .clip(RoundedCornerShape(50))
                                    .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f))
                                    .testTag("sheet-drag-handle")
                            )
                        }
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            val platformOverscrollFactory = LocalOverscrollFactory.current
                            val sheetOverscrollFactory = remember(platformOverscrollFactory) {
                                object : OverscrollFactory {
                                    override fun createOverscrollEffect(): OverscrollEffect =
                                        platformOverscrollFactory?.createOverscrollEffect()?.withoutEventHandling()
                                            ?: NoOpOverscrollEffect

                                    override fun equals(other: Any?): Boolean = other === this
                                    override fun hashCode(): Int = System.identityHashCode(this)
                                }
                            }
                            CompositionLocalProvider(
                                LocalGlassBackdrop provides null,
                                LocalSurfaceBackdrop provides null,
                                LocalGlassOnGlass provides false,
                                LocalStaticGlassStyle provides true,
                                LocalFitGlassInsideDialog provides true,
                                LocalOverscrollFactory provides sheetOverscrollFactory
                            ) {
                                content()
                            }
                        }
                    }
                }
            }
        ) { measurables, constraints ->
            val w = constraints.maxWidth
            val h = constraints.maxHeight
            val top = drive.topPx.floatValue.roundToInt().coerceIn(0, h)
            val l = drive.largeness.coerceIn(0f, 1f)
            val insetPx = with(density) { 8.dp.toPx() }
            val gap = (insetPx * (1f - l)).roundToInt().coerceIn(0, (w / 2).coerceAtLeast(0))
            val panelW = (w - 2 * gap).coerceAtLeast(0)
            val panelH = (h - gap - top).coerceAtLeast(0)
            if (panelW <= 0 || panelH <= 0) {
                layout(w, h) {}
            } else {
                val placeable = measurables.first().measure(Constraints.fixed(panelW, panelH))
                layout(w, h) {
                    placeable.place(gap, top)
                }
            }
        }
    }
}

/**
 * 固定高度底部抽屉（文本备份等）：内容自然高度、不展开，只支持下拉关闭。
 * 与两档抽屉一样保持不透明 surface 表面、自适应屏幕 R 角、导航栏/键盘避让与返回键关闭。
 */
@Composable
private fun FixedGlassSheetHost(state: GlassSheetHostState, modifier: Modifier = Modifier) {
    val content = state.content ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val mode = state.mode
    // 进场：0→1 不回弹弹簧（等首帧提交后再起表）；退场：回到 0 的临界阻尼弹簧（不受系统动画缩放影响）。
    // 退场期间保留最后一份 content，动画结束才清空宿主状态；关闭动效时直接落到终态。
    val progress = remember { Animatable(0f) }
    LaunchedEffect(visible, motion) {
        if (!motion) {
            progress.snapTo(if (visible) 1f else 0f)
            if (!visible) state.clear()
        } else if (visible) {
            // 等首帧（内容首次组合/布局真正过去）后再给弹簧起表。在帧回调内调用 withFrameNanos 会立刻
            // 拿回当前帧时间戳（等于没等），所以这里要等到时间戳前进到下一帧；否则弹簧按真实时间推进，
            // 首帧卡完、真正画出来时进度已经跳过一大截（实测直接窜到 90%），看起来就是「闪一下窜上来、
            // 最后一点慢慢蠕动」。
            val firstFrame = withFrameNanos { it }
            var frameTime = firstFrame
            while (frameTime == firstFrame) {
                frameTime = withFrameNanos { it }
            }
            progress.animateTo(1f, Motion.springSnappy())
        } else {
            // 退场用临界阻尼弹簧（Settle）而不是 tween：弹簧不受系统「动画时长缩放」影响，
            // 不会被本机 0.5× 把 120ms 的 tweenFast 砍成 60ms 几乎看不见。
            progress.animateTo(0f, Motion.spec(Motion.Settle))
            // 关闭动画最后一帧画完再销毁抽屉内容：拆卸整棵内容树不再和收尾帧挤在同一帧。
            withFrameNanos { }
            state.clear()
        }
    }
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val sheetSurfaceColor = MaterialTheme.colorScheme.surface
    val sheetCornerDp = rememberDeviceCornerRadiusDp()
    val shape: Shape = RoundedCornerShape(
        topStart = sheetCornerDp,
        topEnd = sheetCornerDp,
        bottomStart = 0.dp,
        bottomEnd = 0.dp
    )
    val dismiss: () -> Unit = {
        // 退场动画期间 visible 已为 false：重复点遮罩 / 返回键不再二次触发回调。
        if (state.visible) {
            val callback = state.dismissCallback
            state.hide()
            callback()
        }
    }
    // 拖动甩出关闭保持“直接消失不做回弹”：不播退场动画（否则会先跳回满高再滑下）。
    val dismissImmediately: () -> Unit = {
        if (state.visible) {
            val callback = state.dismissCallback
            state.hideImmediately()
            callback()
        }
    }
    BackHandler(enabled = true) { dismiss() }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val screenHeightPx = constraints.maxHeight.toFloat()
        val density = LocalDensity.current
        val maxSheetPx = screenHeightPx * 0.94f
        val halfHeightPx = screenHeightPx * 0.56f
        val maxSheetDp = with(density) { maxSheetPx.toDp() }
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = if (dark) 0.45f else 0.28f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "关闭",
                    onClick = dismiss
                )
        )
        // 底部抽屉拖拽：拖拽位移叠加在进出场位移上，松手吸回或超过阈值关闭。
        // 性能：拖拽热路径全部改用普通 float 状态 + 只在布局/绘制阶段读取，
        // 不再每帧写 Animatable 触发宿主重组 + 内容整体重新测量。
        val scope = rememberCoroutineScope()
        val sheetHaptics = rememberFitHaptics()
        val liveDragOffset = remember { mutableFloatStateOf(0f) }
        // 自然内容高度（无界测量得到）；Detent 档内容足够高（> 屏幕 56%）才启用半屏 / 最高两档。
        var naturalHeightPx by remember { mutableStateOf(0f) }
        val liveDetent = remember { mutableFloatStateOf(0f) } // 0 = 半屏，1 = 最高档；只在布局/绘制阶段读
        // 当前抽屉实际显示高度（普通 float 容器，不参与组合观察）：拖拽关闭阈值用。
        val sheetHeightRef = remember { floatArrayOf(0f) }
        // 高度跨过半屏时给 Content 档显示拖拽把手（只在布尔翻转时写，避免高度动画期间每帧重组）。
        var handleAboveHalf by remember { mutableStateOf(false) }
        // Full：永远按两档机制处理，且打开即在最高档；Detent：内容高于半屏才启用两档；其余按内容高度。
        val tallSheet = mode == SheetHeightMode.Full ||
            (mode == SheetHeightMode.Detent && screenHeightPx > 0f && naturalHeightPx > halfHeightPx)
        val contentCapPx = when (mode) {
            SheetHeightMode.Full -> maxSheetPx
            else -> if (naturalHeightPx > 0f) naturalHeightPx else maxSheetPx
        }
        val halfHeightCapPx = minOf(halfHeightPx, contentCapPx)
        val fullHeightPx = minOf(maxSheetPx, contentCapPx)
        val detentRange = (fullHeightPx - halfHeightCapPx).coerceAtLeast(1f)
        val initialDetent = if (mode == SheetHeightMode.Full) 1f else 0f
        fun syncPageShrink() {
            state.pageShrink = if (tallSheet) {
                (liveDetent.floatValue.coerceIn(0f, 1f) * progress.value.coerceIn(0f, 1f))
            } else 0f
        }
        LaunchedEffect(tallSheet, visible) {
            snapshotFlow { progress.value }.collect { syncPageShrink() }
        }
        val detentAnimJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
        val dragAnimJob = remember { arrayOfNulls<kotlinx.coroutines.Job>(1) }
        val settleDetent: (Float) -> Unit = { target ->
            detentAnimJob[0]?.cancel()
            val start = liveDetent.floatValue
            var job: kotlinx.coroutines.Job? = null
            job = scope.launch {
                var completed = false
                try {
                    animate(start, target, animationSpec = Motion.spec(Motion.Control)) { v, _ ->
                        liveDetent.floatValue = v
                        syncPageShrink()
                    }
                    completed = true
                } finally {
                    if (detentAnimJob[0] === job) {
                        liveDetent.floatValue = target
                        syncPageShrink()
                    }
                }
            }
            detentAnimJob[0] = job
            Unit
        }
        val settleDragOffset: (Float, Boolean) -> Unit = { target, dismissIfClosed ->
            dragAnimJob[0]?.cancel()
            var job: kotlinx.coroutines.Job? = null
            job = scope.launch {
                try {
                    animate(liveDragOffset.floatValue, target, animationSpec = Motion.spec(Motion.Settle, 0.001f)) { v, _ ->
                        liveDragOffset.floatValue = v
                    }
                } finally {
                    liveDragOffset.floatValue = target
                }
                if (dismissIfClosed) dismiss()
            }
            dragAnimJob[0] = job
            Unit
        }
        LaunchedEffect(state, visible, mode) {
            if (visible) {
                detentAnimJob[0]?.cancel()
                dragAnimJob[0]?.cancel()
                liveDetent.floatValue = initialDetent
                liveDragOffset.floatValue = 0f
                syncPageShrink()
            }
        }
        val dragVelocity = remember { VelocityTracker() }
        var dragStartDetent by remember { mutableStateOf(0f) }
        var dragRaw by remember { mutableFloatStateOf(0f) }
        // 内容区滚到手感边界时把竖直拖动交给抽屉抬升/收回到另一档（和 mochi 底部面板同一套嵌套滚动思路）：
        // 还没到最高档前向上滑先拉高面板，到顶后再滚内部列表；列表已经滚到顶还继续下滑时再把面板收回半屏。
        var nestedMoving by remember { mutableStateOf(false) }
        var nestedRaw by remember { mutableFloatStateOf(0f) }
        // 一旦触发了拖动短震（向上拉），松手不管距离够不够都直接展开到最高档。
        var nestedExpandArmed by remember { mutableStateOf(false) }
        var dragExpandArmed by remember { mutableStateOf(false) }
        // 松手后的自动落位进行中：此时列表残余 fling 仍会回调 onPreScroll，若不屏蔽会被当成一次新的
        // “向上拖抽屉”而改写 nestedRaw、重新挂起，导致抽屉停在半途永远不到顶。
        var nestedSettling by remember { mutableStateOf(false) }
        val nestedSettleJob: Array<kotlinx.coroutines.Job?> = remember { arrayOfNulls(1) }
        var pointerPressed by remember { mutableStateOf(false) }
        // 嵌套滚动没有 onDragEnd 回调：慢速松手/不产生 fling 时系统不会调 onPreFling，
        // 所以在 Initial 阶段旁观全局抬手，统一由 settleNested 收尾，保证触发短震后一定弹到最高档。
        val settleNestedHolder = remember { arrayOfNulls<((Float?) -> Unit)>(1) }
        val closeSlopPx = with(density) { 160.dp.toPx() }
        val sheetNested = remember(tallSheet, detentRange, closeSlopPx) {
            fun cancelNestedSettling() {
                nestedSettleJob[0]?.cancel()
                nestedSettleJob[0] = null
                nestedSettling = false
            }
            fun settle(velocityY: Float?) {
                if (!nestedMoving) return
                nestedMoving = false
                val expandArmed = nestedExpandArmed
                nestedExpandArmed = false
                if (!tallSheet || liveDetent.floatValue <= 0.001f) {
                    // 半屏/内容高度/固定高度抽屉：已经到最低档，继续下滑就整体跟手往下移。
                    val offsetNow = liveDragOffset.floatValue
                    if (offsetNow <= 0f) return
                    val threshold = if (tallSheet) halfHeightCapPx * 0.24f else sheetHeightRef[0] * 0.22f
                    if (offsetNow > threshold || offsetNow > closeSlopPx || (velocityY != null && velocityY > 1100f)) {
                        dismissImmediately()
                    } else {
                        settleDragOffset(0f, false)
                    }
                    return
                }
                val current = nestedRaw.coerceIn(0f, 1f)
                if (current >= 0.999f) return
                val movingUp = current >= dragStartDetent
                val strongFling = velocityY != null && kotlin.math.abs(velocityY) > 350f
                val target = when {
                    expandArmed -> 1f
                    current <= 0.001f -> 0f
                    strongFling && movingUp -> 1f
                    strongFling && !movingUp -> 0f
                    current > 0.45f -> 1f
                    else -> 0f
                }
                nestedRaw = target
                // 自动落位期间屏蔽残余 fling 的嵌套滚动回调，避免被误当成新的拖拽再次改写进度。
                cancelNestedSettling()
                nestedSettling = true
                var job: kotlinx.coroutines.Job? = null
                detentAnimJob[0]?.cancel()
                val start = liveDetent.floatValue
                job = scope.launch {
                    var completed = false
                    try {
                        animate(start, target, animationSpec = Motion.spec(Motion.Control)) { v, _ ->
                            liveDetent.floatValue = v
                            syncPageShrink()
                        }
                        completed = true
                    } finally {
                        if (completed) {
                            liveDetent.floatValue = target
                            syncPageShrink()
                        }
                        if (nestedSettleJob[0] === job) {
                            nestedSettleJob[0] = null
                            nestedSettling = false
                        }
                    }
                }
                nestedSettleJob[0] = job
                detentAnimJob[0] = job
            }
            settleNestedHolder[0] = ::settle
            fun move(dy: Float, expanding: Boolean): Float {
                if (nestedSettling) {
                    // 只有手指还按着（用户中途接住继续拖）才打断自动落位；松手后的残余 fling 一律忽略。
                    if (!pointerPressed) return 0f
                    cancelNestedSettling()
                }
                if (!nestedMoving) {
                    nestedMoving = true
                    // 拖动触发瞬间给一次短震，不再等松手才震。
                    sheetHaptics.tick()
                    nestedRaw = liveDetent.floatValue
                    dragStartDetent = liveDetent.floatValue
                    nestedExpandArmed = expanding
                }
                if (!tallSheet) {
                    // 内容高度/固定高度抽屉：已经完整展示内容，只允许向下拖关闭。
                    if (dy <= 0f) return 0f
                    liveDragOffset.floatValue = (liveDragOffset.floatValue + dy).coerceAtLeast(0f)
                    return dy
                }
                if (liveDetent.floatValue <= 0.001f && dy > 0f) {
                    // 两档抽屉停在半屏时继续下滑：不再收档位，改为累积关闭位移。
                    liveDragOffset.floatValue = (liveDragOffset.floatValue + dy).coerceAtLeast(0f)
                    return dy
                }
                nestedRaw = (nestedRaw - dy / detentRange).coerceIn(0f, 1f)
                detentAnimJob[0]?.cancel()
                liveDetent.floatValue = nestedRaw
                syncPageShrink()
                return dy
            }
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.Relocate) return Offset.Zero
                    if (nestedSettling) {
                        // 自动落位到最高档期间，残余 fling 的向上滚动直接放给列表；只有新手势按下才接回拖拽。
                        if (!pointerPressed) return Offset.Zero
                        cancelNestedSettling()
                    }
                    if (!tallSheet) return Offset.Zero
                    val dy = available.y
                    // 往上滑（dy < 0）：面板还没到最高档，先把自己拉到最高档；到顶后放手给列表滚。
                    if (dy < 0f) {
                        val topDetent = if (nestedMoving) nestedRaw else liveDetent.floatValue
                        if (topDetent < 0.999f) {
                            return Offset(0f, move(dy, expanding = true))
                        }
                        nestedMoving = false
                        nestedExpandArmed = false
                    }
                    return Offset.Zero
                }
                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                    if (source == NestedScrollSource.Relocate) return Offset.Zero
                    if (nestedSettling) {
                        if (!pointerPressed) return Offset.Zero
                        cancelNestedSettling()
                    }
                    // 列表滚到顶后还继续往下拖（available.y > 0）：开始收面板或整体跟手下移。
                    if (available.y > 0f) {
                        val moved = move(available.y, expanding = false)
                        if (moved > 0f) return Offset(0f, moved)
                    }
                    return Offset.Zero
                }
                override suspend fun onPreFling(available: Velocity): Velocity {
                    settle(available.y)
                    return Velocity.Zero
                }
            }
        }
        // 两档（Detent/Full）、固定高度（Fixed）抽屉始终显示下拉把手；内容高度（Content）抽屉高过半屏才显示。
        val showHandle = mode != SheetHeightMode.Content || handleAboveHalf
        // 外层包裹块拿来做整块上滑 / 下滑：按显示高度平移，整个面板（含内边距与系统栏留白）
        // 一起移出屏幕底边，不会留下半截露在底边。
        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .then(
                    if (tallSheet) {
                        // 高度只在布局阶段读 liveDetent：拖动时只重排外层（子内容约束固定为满高，不重测、不重组）。
                        Modifier.layout { measurable, constraints ->
                            val full = fullHeightPx.roundToInt().coerceAtMost(constraints.maxHeight).coerceAtLeast(1)
                            val shown = (halfHeightCapPx + (fullHeightPx - halfHeightCapPx) * liveDetent.floatValue.coerceIn(0f, 1f))
                                .roundToInt().coerceIn(1, full)
                            val placeable = measurable.measure(Constraints.fixed(constraints.maxWidth, full))
                            layout(constraints.maxWidth, shown) {
                                placeable.placeRelative(0, 0)
                            }
                        }.clipToBounds()
                    } else {
                        Modifier
                    }
                )
                .onSizeChanged {
                    sheetHeightRef[0] = it.height.toFloat()
                    if (mode == SheetHeightMode.Content) {
                        val above = it.height.toFloat() > halfHeightPx
                        if (above != handleAboveHalf) handleAboveHalf = above
                    } else if (mode == SheetHeightMode.Detent && !tallSheet) {
                        // 首帧量到内容自然高度后翻到两档模式；翻过去后不再覆盖（此时量到的是半屏裁切高度）。
                        if (it.height.toFloat() != naturalHeightPx) naturalHeightPx = it.height.toFloat()
                    }
                }
                .then(
                    // 所有档位都接嵌套滚动：内容列表滚到边界后继续下滑，可以按住抽屉内部整体下移/收回，
                    // 不再只有把手区域能拖（内容自带 verticalScroll 时会抢走外层 pointerInput 的拖拽）。
                    Modifier
                        .nestedScroll(sheetNested)
                        .pointerInput(tallSheet, sheetNested) {
                            awaitEachGesture {
                                awaitFirstDown(requireUnconsumed = false, pass = androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                pointerPressed = true
                                var pressed = true
                                while (pressed) {
                                    pressed = awaitPointerEvent(androidx.compose.ui.input.pointer.PointerEventPass.Initial)
                                        .changes.any { it.pressed }
                                }
                                pointerPressed = false
                                settleNestedHolder[0]?.invoke(null)
                            }
                        }
                )
                .then(
                    // 所有档位都保留向下拖动关闭（固定高度档只跟手向下、不改变高度，向上拖会被吞掉）。
                    Modifier.pointerInput(state, tallSheet, screenHeightPx, naturalHeightPx) {
                            detectVerticalDragGestures(
                                onDragStart = { offset ->
                                    nestedMoving = false
                                    dragExpandArmed = false
                                    sheetHaptics.tick()
                                    detentAnimJob[0]?.cancel()
                                    dragAnimJob[0]?.cancel()
                                    dragStartDetent = liveDetent.floatValue
                                    dragRaw = liveDetent.floatValue
                                    dragVelocity.resetTracking()
                                    dragVelocity.addPosition(android.os.SystemClock.uptimeMillis(), offset)
                                },
                                onVerticalDrag = { change, dragAmount ->
                                    change.consume()
                                    dragVelocity.addPosition(android.os.SystemClock.uptimeMillis(), change.position)
                                    if (tallSheet) {
                                        if (dragAmount < 0f) dragExpandArmed = true
                                        if (dragRaw <= 0.001f && dragAmount > 0f) {
                                            // 半屏继续往下拖 → 累积关闭位移
                                            liveDragOffset.floatValue = (liveDragOffset.floatValue + dragAmount).coerceAtLeast(0f)
                                        } else if (dragRaw >= 0.999f && dragAmount < 0f) {
                                            // 已到最高档继续上拖 → 吸收，不再放大
                                        } else {
                                            dragRaw = (dragRaw - dragAmount / detentRange).coerceIn(0f, 1f)
                                            liveDetent.floatValue = dragRaw
                                            syncPageShrink()
                                        }
                                    } else {
                                        // 内容高度抽屉：已经完整展示内容，只允许向下拖关闭。
                                        liveDragOffset.floatValue = (liveDragOffset.floatValue + dragAmount).coerceAtLeast(0f)
                                    }
                                },
                                onDragEnd = {
                                    val vy = dragVelocity.calculateVelocity().y
                                    val offsetNow = liveDragOffset.floatValue
                                    if (tallSheet) {
                                        val threshold = halfHeightCapPx * 0.24f
                                        if (offsetNow > 0f) {
                                            // 半屏向下拖：超过阈值 / 快速下滑关闭，否则弹回半屏。
                                            if (offsetNow > threshold || offsetNow > 160.dp.toPx() || vy > 1100f) {
                                                // 立即关闭（保持原来“直接 dismiss 不做回弹”的手感）
                                                dismissImmediately()
                                            } else {
                                                settleDragOffset(0f, false)
                                            }
                                        } else if (dragRaw > 0.0001f || dragExpandArmed) {
                                            // 一旦向上拖动触发过短震，不管距离够不够都自动展开到最高档；向下拖才按阈值收回。
                                            val target = when {
                                                dragExpandArmed -> 1f
                                                vy < -500f -> 1f
                                                vy > 650f -> 0f
                                                dragRaw > 0.45f -> 1f
                                                else -> 0f
                                            }
                                            settleDetent(target)
                                        }
                                    } else {
                                        val threshold = sheetHeightRef[0] * 0.22f
                                        if (offsetNow > 0f) {
                                            if (offsetNow > threshold || offsetNow > 160.dp.toPx() || vy > 1100f) {
                                                dismissImmediately()
                                            } else {
                                                settleDragOffset(0f, false)
                                            }
                                        }
                                    }
                                },
                                onDragCancel = {
                                    settleDragOffset(0f, false)
                                    if (tallSheet) {
                                        val target = if (dragExpandArmed || dragRaw > 0.45f) 1f else 0f
                                        settleDetent(target)
                                    }
                                }
                            )
                    }
                )
                .graphicsLayer {
                    translationY = (1f - progress.value.coerceIn(0f, 1f)) * size.height + liveDragOffset.floatValue
                }
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .then(
                        if (tallSheet) Modifier.fillMaxHeight()
                        // 内容高度抽屉：上限最高档；高度变化（如选部位新增子项）平滑过渡。
                        else Modifier.heightIn(max = maxSheetDp)
                    )
                    .semantics { dialog() }
                    // 全程不透明表面：与原来拉满后的观感一致，任何高度/拖动过程都不再透出底页。
                    .shadow(
                        elevation = 24.dp,
                        shape = shape,
                        clip = false,
                        ambientColor = Color.Black.copy(alpha = if (dark) 0.40f else 0.16f),
                        spotColor = Color.Black.copy(alpha = if (dark) 0.40f else 0.16f)
                    )
                    .background(sheetSurfaceColor, shape)
                    // 放在背景/阴影内侧：动画的是内容高度，背景和阴影随动画后的高度一起绘制，不被裁掉。
                    .then(if (mode == SheetHeightMode.Content) Modifier.animateContentSize() else Modifier)
                    .then(
                        if (dark) Modifier.fitGlassEdgeHighlight(shape, alpha = 0.30f) else Modifier
                    )
            ) {
                CompositionLocalProvider(
                    LocalGlassBackdrop provides null,
                    LocalSurfaceBackdrop provides null,
                    LocalGlassOnGlass provides false,
                    LocalStaticGlassStyle provides true,
                    LocalFitGlassInsideDialog provides true
                ) {
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .navigationBarsPadding()
                            .imePadding()
                            .then(if (tallSheet) Modifier.fillMaxHeight() else Modifier)
                    ) {
                        if (showHandle) {
                            Box(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier
                                        .width(38.dp)
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f))
                                        .testTag("sheet-drag-handle")
                                )
                            }
                        }
                        content()
                    }
                }
            }
        }
    }
}

/**
 * Host for centered liquid-glass dialogs, rendered above the recorded page layer (sibling of the
 * page, like [GlassSheetHost]) so the glass genuinely samples and refracts the page behind it.
 * Dialogs are declared declaratively with [GlassDialog] from any screen.
 */
/** 玻璃弹窗关闭原因（#67）：右上角 × / 点遮罩 / 系统返回。 */
enum class GlassDismissReason { CLOSE_BUTTON, OUTSIDE, SYSTEM_BACK }

val LocalGlassDialogDismiss = compositionLocalOf<((GlassDismissReason) -> Unit)?> { null }
/** true 表示弹窗正作为容器变换的冻结来源场景绘制（不可交互、不注册实时来源层）。 */
val LocalGlassDialogStatic = compositionLocalOf { false }

@Stable
class GlassDialogHostState internal constructor() {
    internal class Entry(
        val token: Any,
        val onDismissRequest: () -> Unit,
        val onDismissReason: ((GlassDismissReason) -> Unit)?,
        val maxWidth: Dp?,
        val maxHeightReduction: Dp,
        val instant: Boolean,
        val content: @Composable () -> Unit
    )

    internal var entry: Entry? by mutableStateOf(null)
        private set
    internal var visible: Boolean by mutableStateOf(false)
        private set

    fun show(
        token: Any,
        onDismissRequest: () -> Unit,
        maxWidth: Dp? = null,
        maxHeightReduction: Dp = 0.dp,
        onDismissReason: ((GlassDismissReason) -> Unit)? = null,
        instant: Boolean = false,
        content: @Composable () -> Unit
    ) {
        entry = Entry(token, onDismissRequest, onDismissReason, maxWidth, maxHeightReduction, instant, content)
        visible = true
    }

    fun hide(token: Any? = null) {
        val current = entry ?: return
        if (token == null || current.token === token) visible = false
    }

    /** 把当前弹窗标记为 instant（常驻来源场景切换宿主时直接落终态，不再播一次进场动画）。 */
    fun markInstant(token: Any? = null) {
        val current = entry ?: return
        if (token == null || current.token === token) {
            if (!current.instant) {
                entry = Entry(
                    current.token, current.onDismissRequest, current.onDismissReason,
                    current.maxWidth, current.maxHeightReduction, true, current.content
                )
            }
        }
    }

    /** 不播退场动画，立即丢弃当前弹窗（容器变换页从弹窗行展开时用，避免弹窗残影盖在展开中的页面上）。 */
    fun hideInstant(token: Any? = null) {
        val current = entry ?: return
        if (token == null || current.token === token) {
            visible = false
            entry = null
        }
    }

    /** 退场动画播完后由宿主调用，真正丢弃最后一份内容。 */
    internal fun clear(token: Any?) {
        val current = entry ?: return
        if (!visible && (token == null || current.token === token)) entry = null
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
    onDismissReason: ((GlassDismissReason) -> Unit)? = null,
    instant: Boolean = false,
    instantDismiss: Boolean = false,
    content: @Composable () -> Unit
) {
    val host = LocalGlassDialogHost.current ?: return
    val token = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestReason by rememberUpdatedState(onDismissReason)
    val latestContent by rememberUpdatedState(content)
    val latestInstantDismiss by rememberUpdatedState(instantDismiss)
    androidx.compose.runtime.DisposableEffect(visible, host) {
        if (visible) {
            host.show(token, { latestDismiss() }, maxWidth, maxHeightReduction, { reason -> latestReason?.invoke(reason) }, instant) { latestContent() }
        }
        onDispose {
            if (latestInstantDismiss) host.hideInstant(token) else host.hide(token)
        }
    }
}

@Composable
fun GlassDialogHost(
    state: GlassDialogHostState,
    modifier: Modifier = Modifier,
    /** false：作为冻结来源场景垫在容器变换页下面（不处理返回、不响应遮罩/卡片输入、内容按静态场景绘制）。 */
    interactive: Boolean = true,
    /** true：首次绘制直接落到完全展开态（冻结场景切换宿主时不重播进场动画）。 */
    skipIntro: Boolean = false
) {
    val entry = state.entry ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    // 进场：遮罩淡入 + 卡片淡入并轻微上浮（只做位移与透明度，不缩放，阴影随卡片整体移动不抖动）；
    // 退场：fast tween 淡出并回落 12dp。退场期间保留最后一份 entry，动画结束才清空；关闭动效或 instant 重开时直接落到终态。
    val progress = remember(entry.token) { Animatable(if (entry.instant || skipIntro) 1f else 0f) }
    val debugTimeScale = GlassDialogDebugMotion.timeScale
    LaunchedEffect(visible, motion, entry.token, skipIntro, debugTimeScale) {
        if (visible && (entry.instant || skipIntro)) {
            progress.snapTo(1f)
        } else if (!motion) {
            progress.snapTo(if (visible) 1f else 0f)
            if (!visible) state.clear(entry.token)
        } else if (visible) {
            withGlassDialogWallClockMotion(enabled = debugTimeScale != 1f, timeScale = debugTimeScale) {
                progress.animateTo(1f, Motion.spec(Motion.Bounce, 0.001f))
            }
        } else {
            withGlassDialogWallClockMotion(enabled = debugTimeScale != 1f, timeScale = debugTimeScale) {
                progress.animateTo(0f, Motion.tweenFast())
            }
            state.clear(entry.token)
        }
    }
    val cardRisePx = with(LocalDensity.current) { 12.dp.toPx() }
    val backdrop = LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val cardBackdrop = rememberLayerBackdrop()
    val shape: Shape = RoundedCornerShape(30.dp)
    val imeVisible = rememberImeVisible()
    val imeDegraded = backdrop != null && !visual.useOpaqueFallback && imeVisible
    val useGlass = backdrop != null && !visual.useOpaqueFallback && !imeVisible
    val dismiss = {
        val callback = state.entry?.onDismissRequest ?: {}
        state.hide()
        callback()
    }
    val dismissWithReason: (GlassDismissReason) -> Unit = { reason ->
        val current = state.entry
        if (current != null) {
            current.onDismissReason?.invoke(reason)
            state.hide()
            current.onDismissRequest()
        }
    }
    if (interactive) {
        BackHandler(enabled = true) { dismissWithReason(GlassDismissReason.SYSTEM_BACK) }
    }

    Box(modifier.fillMaxSize().semantics { if (interactive) dialog() }) {
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value.coerceIn(0f, 1f) }
                .background(Color.Black.copy(alpha = if (dark) 0.45f else 0.28f))
                .then(
                    if (interactive) Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClickLabel = "关闭",
                        onClick = { dismissWithReason(GlassDismissReason.OUTSIDE) }
                    ) else Modifier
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
                    .then(if (interactive) Modifier.pointerInput(Unit) { detectTapGestures(onTap = {}) } else Modifier)
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        alpha = p
                        translationY = (1f - p) * cardRisePx
                        // 展开 1.12 → 1（带轻微弹性），退场 1 → 0.94 并淡出；减弱动态时由 progress 直接落终态。
                        val scale = if (visible) utilLerp(1.12f, 1f, p) else utilLerp(1f, 0.94f, p)
                        scaleX = scale
                        scaleY = scale
                    }
                    .then(
                        when {
                            useGlass && backdrop != null -> {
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
                                    highlight = { if (dark) null else Highlight.Default },
                                    shadow = { Shadow(radius = 24.dp, offset = DpOffset(0.dp, 6.dp), color = Color.Black.copy(alpha = if (dark) 0.42f else 0.18f)) },
                                    innerShadow = { InnerShadow(radius = 10.dp, offset = DpOffset(0.dp, 1.dp), color = Color.White.copy(alpha = if (dark) 0.06f else 0.5f)) },
                                    exportedBackdrop = cardBackdrop,
                                    onDrawSurface = { drawRect(if (dark) FitDarkPalette.DialogTint.copy(alpha = FitDarkPalette.DialogTintAlpha) else Color.White.copy(alpha = 0.52f)) }
                                )
                            }
                            // 键盘展开期间暂停实时采样，改用静态磨砂玻璃（渐变底 + 亮边 + 阴影）保留玻璃观感。
                            imeDegraded -> Modifier.fitStaticGlassSurface(
                                shape = shape,
                                dark = dark,
                                shadowRadius = 24.dp,
                                shadowOffsetY = 6.dp,
                                shadowAlpha = if (dark) 0.42f else 0.18f
                            )
                            else -> Modifier.background(MaterialTheme.colorScheme.surface, shape)
                        }
                    )
                    .then(
                        when {
                            dark -> Modifier.fitGlassEdgeHighlight(shape, alpha = 0.30f)
                            else -> Modifier
                        }
                    )
            ) {
                CompositionLocalProvider(
                    LocalGlassBackdrop provides (if (useGlass) cardBackdrop else null),
                    LocalSurfaceBackdrop provides (if (useGlass) cardBackdrop else null),
                    LocalGlassOnGlass provides useGlass,
                    LocalStaticGlassStyle provides imeDegraded,
                    LocalGlassDialogStatic provides !interactive,
                    LocalFitGlassInsideDialog provides true,
                    LocalGlassDialogDismiss provides { reason ->
                        // 点右上角 × 视为 CLOSE_BUTTON；同样走统一关闭流程。
                        dismissWithReason(reason)
                    }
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


















