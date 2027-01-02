package com.fitnote.app.ui.components

import android.app.Activity
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.PI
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
import kotlin.coroutines.resume
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine

/**
 * 更多菜单的单条菜单项。
 */
@Immutable
data class GlassMoreMenuItem(
    val label: String,
    val destructive: Boolean = false,
    val divider: Boolean = false,
)

/**
 * 更多菜单样式：220dp 面板 / 20dp 圆角 / 52dp 行高 / 8dp 面板内边距 / 8dp 屏幕边距。
 * 用 [GlassMoreMenuStyles.Default]，需要微调时 `copy(...)`。
 */
@Immutable
data class GlassMoreMenuStyle(
    val panelWidth: Dp = 220.dp,
    val panelCornerRadius: Dp = 20.dp,
    val panelPadding: Dp = 8.dp,
    val itemHeight: Dp = 52.dp,
    val itemCornerRadius: Dp = 14.dp,
    val dividerInset: Dp = 12.dp,
    val screenMargin: Dp = 8.dp,
    val buttonSize: Dp = 48.dp,
)

object GlassMoreMenuStyles {
    val Default = GlassMoreMenuStyle()
}

/**
 * 更多菜单展开状态；也可使用 `expanded` / `onExpandedChange` 受控调用。
 */
@Stable
class GlassMoreMenuState {
    var expanded: Boolean by mutableStateOf(false)
        internal set

    fun open() {
        expanded = true
    }

    fun close() {
        expanded = false
    }

    fun toggle() {
        expanded = !expanded
    }
}

@Composable
fun rememberGlassMoreMenuState(): GlassMoreMenuState = remember { GlassMoreMenuState() }

/**
 * 更多菜单（状态式封装）：圆形玻璃/白底「⋯」按钮 + 点击后按钮缩成水滴、托盘沿连线飞向菜单面板，
 * 融球颈连接并弹簧放大带弹性回弹；点外部或再次点击收起时水滴抬出缩回按钮。
 *
 * 自带 Popup 覆盖层，不需要在页面根布局挂载额外宿主；按钮与菜单样式由 [style] 统一控制。
 */
@Composable
fun GlassMoreMenuButton(
    items: List<GlassMoreMenuItem>,
    onItemClick: (Int) -> Unit,
    iconRes: Int,
    modifier: Modifier = Modifier,
    contentDescription: String = "更多",
    style: GlassMoreMenuStyle = GlassMoreMenuStyles.Default,
    state: GlassMoreMenuState = rememberGlassMoreMenuState(),
) {
    GlassMoreMenuButton(
        expanded = state.expanded,
        onExpandedChange = { state.expanded = it },
        items = items,
        onItemClick = onItemClick,
        iconRes = iconRes,
        modifier = modifier,
        contentDescription = contentDescription,
        style = style,
    )
}

/**
 * 更多菜单（受控式封装）：由外部 `expanded` 状态控制，适合与页面其他菜单互斥。
 */
@Composable
fun GlassMoreMenuButton(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    items: List<GlassMoreMenuItem>,
    onItemClick: (Int) -> Unit,
    iconRes: Int,
    modifier: Modifier = Modifier,
    contentDescription: String = "更多",
    style: GlassMoreMenuStyle = GlassMoreMenuStyles.Default,
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    // 展开后的面板也采用动态融球毛玻璃（vibrancy + 模糊 10dp + 阴影 + 贴边统一边框，无法用
    // backdrop 时回退纯色）；圆形按钮则与页面其他按钮
    // （LiquidGlassIconButton / GlassBackButton / LiquidGlassButton）同款：真实液态玻璃采样 backdrop，
    // vibrancy + 模糊 2dp + 折射 12·24dp，深色垫 #343438·62% 半透明底，再沿圆内壁加 0.26 高光，不再用纯色实底。
    val panelColor = if (dark) colors.surfaceContainerHighest else Color.White
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    val buttonEdgeRecipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.MoreMenu, dark)
    val buttonGlassModifier: Modifier = if (useGlass && backdrop != null) {
        val bd = backdrop
        Modifier.drawBackdrop(
            backdrop = bd,
            shape = { CircleShape },
            effects = {
                vibrancy()
                blur(2.dp.toPx())
                lens(12.dp.toPx(), 24.dp.toPx())
            },
            highlight = { buttonEdgeRecipe.toHighlight() },
            onDrawSurface = {
                if (dark) {
                    drawRect(FitDarkPalette.ButtonSurface.copy(alpha = FitDarkPalette.ButtonSurfaceAlpha))
                }
            }
        )
    } else if (LocalStaticGlassStyle.current && !visual.useOpaqueFallback) {
        Modifier.fitStaticGlassSurface(
            shape = CircleShape,
            dark = dark,
            shadowRadius = 4.dp,
            shadowOffsetY = 1.dp,
            shadowAlpha = if (dark) 0.28f else 0.10f
        )
    } else {
        Modifier.background(if (dark) FitDarkPalette.Tonal else colors.surface, CircleShape)
    }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.93f else 1f,
        animationSpec = glassMoreMenuSpringSpec(0.22f, 0.62f),
        label = "glass-more-menu-press"
    )
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    var active by remember { mutableStateOf(false) }
    val rootView = LocalView.current
    val scope = rememberCoroutineScope()
    var capturing by remember { mutableStateOf(false) }
    var windowSnapshot by remember { mutableStateOf<ImageBitmap?>(null) }
    var windowSnapshotOrigin by remember { mutableStateOf(Offset.Zero) }
    // Popup 是独立窗口，Popup 弹出来后主窗口会被遮挡，这时再 PixelCopy 主窗口只能抓到透明废图；
    // 所以必须在展开前（还没有 Popup 时）先抓快照：点按钮→先隐藏按钮画一帧→抓主窗口→再展开菜单。
    LaunchedEffect(active) {
        if (!active) windowSnapshot = null
    }
    // 0..1：展开时是 t / 0.45s 的线性时钟（内部换算成 Mochi 打开弹簧），收起时是剩余时间比例
    val progress = remember { Animatable(0f) }
    val wallClockMotion = LocalGlassDialogWallClockMotion.current
    LaunchedEffect(expanded, wallClockMotion) {
        withGlassDialogWallClockMotion(wallClockMotion) {
            if (expanded) {
                if (!active) {
                    active = true
                    progress.snapTo(0f)
                }
                val remaining = (1f - progress.value).coerceIn(0f, 1f)
                progress.animateTo(
                    1f,
                    tween(
                        (GlassMoreMenuMorphOpenMs * remaining).roundToInt().coerceAtLeast(16),
                        easing = LinearEasing
                    )
                )
            } else if (active) {
                val remaining = progress.value.coerceIn(0f, 1f)
                progress.animateTo(
                    0f,
                    tween(
                        (GlassMoreMenuMorphCloseMs * remaining).roundToInt().coerceAtLeast(16),
                        easing = LinearEasing
                    )
                )
                active = false
                progress.snapTo(0f)
            }
        }
    }
    Box(modifier) {
        Box(
            Modifier
                .size(style.buttonSize)
                // 用屏幕坐标记录锚点（而不是 boundsInWindow）：Popup 是独立窗口，窗口原点可能被系统
                // 下移一个状态栏高度，只有屏幕坐标才能和 Popup 内部坐标互相换算。
                .onGloballyPositioned {
                    val origin = it.localToScreen(Offset.Zero)
                    val end = it.localToScreen(Offset(it.size.width.toFloat(), it.size.height.toFloat()))
                    anchorWindow = Rect(origin.x, origin.y, end.x, end.y)
                }
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (active || expanded || capturing) 0f else 1f
                }
                // 更多菜单圆形按钮套用调定的 90° 贴边高光（深浅各一套配方，不再叠加旧横向渐变高光），
                // 两侧窄线阴影贴在按钮外侧；按钮本身不加外投影。
                .then(buttonGlassModifier)
                .then(
                    if (buttonEdgeRecipe.sideShadowAlpha > 0.001f) {
                        Modifier.fitGlassSideLineShadow(CircleShape, buttonEdgeRecipe)
                    } else Modifier
                )
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    role = Role.Button,
                    onClick = {
                        if (expanded) {
                            onExpandedChange(false)
                        } else {
                            scope.launch {
                                capturing = true
                                try {
                                    withFrameNanos { }
                                    val loc = IntArray(2)
                                    rootView.getLocationOnScreen(loc)
                                    windowSnapshotOrigin = Offset(loc[0].toFloat(), loc[1].toFloat())
                                    windowSnapshot = captureWindowSnapshot(rootView)
                                } finally {
                                    onExpandedChange(true)
                                    capturing = false
                                }
                            }
                        }
                    }
                )
                .semantics { this.contentDescription = contentDescription },
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = colors.onSurface
            )
        }
        if (active) {
            GlassMoreMenuOverlay(
                expanded = expanded,
                onDismissRequest = { onExpandedChange(false) },
                onItemClick = onItemClick,
                items = items,
                iconRes = iconRes,
                anchorWindow = anchorWindow,
                progress = { progress.value },
                panelColor = panelColor,
                backdrop = if (useGlass) backdrop else null,
                snapshot = windowSnapshot,
                snapshotOrigin = windowSnapshotOrigin,
                style = style,
            )
        }
    }
}

private const val GlassMoreMenuMorphOpenSeconds = 0.45f
private const val GlassMoreMenuMorphCloseSeconds = 0.5f
private const val GlassMoreMenuMorphOpenMs = 450
private const val GlassMoreMenuMorphCloseMs = 500
private const val GlassMoreMenuDividerBlockDp = 8.5f

private fun glassMoreMenuPanelHeight(items: List<GlassMoreMenuItem>, style: GlassMoreMenuStyle): Dp {
    var h = style.panelPadding.value * 2f
    items.forEach { item ->
        h += style.itemHeight.value
        if (item.divider) h += GlassMoreMenuDividerBlockDp
    }
    return h.dp
}

private fun glassMoreMenuSpringSpec(response: Float, damping: Float): FiniteAnimationSpec<Float> {
    val omega = 2f * PI.toFloat() / response
    return spring(dampingRatio = damping, stiffness = omega * omega, visibilityThreshold = 0.0005f)
}

private data class GlassMoreMenuMorphFrame(
    val platter: Rect,
    val platterRadius: Float,
    val dropletCenter: Offset,
    val dropletDiameter: Float,
    val openAmount: Float,
    val contentAlpha: Float,
    val contentBlurDp: Float,
    val contentScale: Float,
    val iconAlpha: Float,
    val iconScale: Float,
    val blendPx: Float,
)

/** 带阻尼弹簧从 0 走到 1（初速 0），t 秒时的位置；和 Mochi 水滴托盘同一组刚度/阻尼比。 */
private fun glassMoreMenuSpring(stiffness: Float, ratio: Float, t: Float): Float {
    if (t <= 0f) return 0f
    val w = sqrt(stiffness)
    val zw = ratio * w
    val wd = w * sqrt(1f - ratio * ratio)
    return 1f - exp(-zw * t) * (cos(wd * t) + zw / wd * sin(wd * t))
}

/** 冲量曲线：t 秒升到 1 再落回，用于下沉/抬起的过冲。 */
private fun glassMoreMenuRiseAndFall(t: Float, peak: Float, sharpness: Float): Float {
    if (t <= 0f) return 0f
    val x = t / peak
    return x.pow(sharpness) * exp(sharpness * (1f - x))
}

private fun glassMoreMenuSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun glassMoreMenuLerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

/**
 * 「更多」按钮 → 菜单面板的水滴托盘几何（px）：
 * - 托盘是一块胶囊，弹簧把中心从按钮甩向面板中心（刚度 400、阻尼比 0.754，有明显回弹），同时从 41% 按钮大小胀成面板；
 * - 托盘先沿 y 先凹一下（冲量），圆角 70ms 后由胶囊收成 20dp 圆角（刚度 324、阻尼比 0.75）；
 * - 按钮本身缩成 25% 大小的水滴，飞向面板里、与托盘用 28dp 融球颈连成一块；
 * - 收起：水滴弹簧（165、0.8）带抖动把托盘缩回按钮，水滴先向上抬出再长回按钮，内容 100ms 内模糊淡出。
 */
private fun glassMoreMenuMorphFrame(
    opened: Boolean,
    clock: Float,
    anchor: Rect,
    panel: Rect,
    panelCornerPx: Float,
    density: Float,
): GlassMoreMenuMorphFrame {
    val u = clock.coerceIn(0f, 1f)
    val p: Float
    val cornerProgress: Float
    var dipY = 0f
    var liftY = 0f
    val contentAlpha: Float
    val contentBlurDp: Float
    val iconAlpha: Float
    var blendPx = 0f
    if (opened) {
        val t = u * GlassMoreMenuMorphOpenSeconds
        p = glassMoreMenuSpring(400f, 0.754f, t)
        cornerProgress = glassMoreMenuSpring(324f, 0.75f, max(0f, t - 0.07f))
        val toCard = panel.center.y - anchor.center.y
        val distDp = abs(toCard) / density.coerceAtLeast(0.001f)
        dipY = sign(toCard) * (min(1f, distDp / 30f) * 23f + 0.124f * distDp) * density *
            glassMoreMenuRiseAndFall(t, 0.098f, 3.3f)
        val settled = p.coerceIn(0f, 1f)
        val under = min(1f, settled / 0.25f)
        contentAlpha = settled
        contentBlurDp = sqrt(
            (4f * (1f - settled)) * (4f * (1f - settled)) +
                (1.9f * glassMoreMenuRiseAndFall(t, 0.069f, 2.1f)) *
                (1.9f * glassMoreMenuRiseAndFall(t, 0.069f, 2.1f))
        ).coerceAtMost(8f)
        iconAlpha = 1f - under
        val ramp = 1f - (1f - (t / 0.12f).coerceIn(0f, 1f)).pow(2)
        blendPx = 28f * density * ramp
    } else {
        val t = (1f - u) * GlassMoreMenuMorphCloseSeconds
        val ringing = 1f - glassMoreMenuSmoothstep(0.4f, 0.5f, t)
        val closure = 1f + (glassMoreMenuSpring(165f, 0.8f, t) - 1f) * ringing
        p = 1f - closure
        val cc = closure.coerceIn(0f, 1f)
        cornerProgress = 1f - 0.852f * cc
        val toCard = panel.center.y - anchor.center.y
        val away = sign(toCard)
        val distDp = abs(toCard) / density.coerceAtLeast(0.001f)
        dipY = away * min(0.21f * distDp, 22f) * density *
            glassMoreMenuRiseAndFall(t, 0.072f, 2.4f) * ringing
        liftY = -away * min(0.25f * distDp, 19f) * density *
            glassMoreMenuRiseAndFall(t, 0.176f, 4.9f) * ringing
        val out = glassMoreMenuSmoothstep(0f, 0.1f, t)
        contentAlpha = 1f - out
        contentBlurDp = 8f * out
        iconAlpha = glassMoreMenuLerp(0.2f, 1f, glassMoreMenuSmoothstep(0f, 0.47f, t))
        val absorbed = glassMoreMenuSmoothstep(0.3f, 0.45f, t)
        blendPx = 28f * density * (t / 0.05f).coerceIn(0f, 1f) * (1f - absorbed)
    }

    val smallScale = 0.41f * min(anchor.width, anchor.height).coerceAtLeast(1f) /
        panel.width.coerceAtLeast(1f)
    val scale = glassMoreMenuLerp(smallScale, 1f, p)
    val height = glassMoreMenuLerp(panel.width, panel.height, p)
    val platterW = max(0f, panel.width * scale)
    val platterH = max(0f, height * scale)
    val center = Offset(
        glassMoreMenuLerp(anchor.center.x, panel.center.x, p),
        glassMoreMenuLerp(anchor.center.y, panel.center.y, p) + dipY
    )
    val platter = Rect(
        center.x - platterW / 2f,
        center.y - platterH / 2f,
        center.x + platterW / 2f,
        center.y + platterH / 2f
    )
    val corners = panelCornerPx + panel.width * 0.48f * (1f - cornerProgress)
    val radius = max(0f, min(height / 2f, corners) * scale)
        .coerceAtMost(min(platterW, platterH) / 2f)

    val extent = glassMoreMenuLerp(1f, 0.25f, p)
    val inset = max(anchor.width, anchor.height) * 0.25f / 2f + blendPx + 8f * density
    val sunk = Offset(
        glassMoreMenuLerp(anchor.center.x, panel.center.x, 0.25f),
        glassMoreMenuLerp(anchor.center.y, panel.center.y, 0.25f)
    )
    val target = if (panel.width <= inset * 2f || panel.height <= inset * 2f) {
        panel.center
    } else {
        Offset(
            sunk.x.coerceIn(panel.left + inset, panel.right - inset),
            sunk.y.coerceIn(panel.top + inset, panel.bottom - inset)
        )
    }
    val dropletCenter = Offset(
        glassMoreMenuLerp(anchor.center.x, target.x, p),
        glassMoreMenuLerp(anchor.center.y, target.y, p) + liftY
    )
    val dropletD = max(0f, min(anchor.width, anchor.height) * extent)
    return GlassMoreMenuMorphFrame(
        platter = platter,
        platterRadius = radius.coerceAtLeast(0f),
        dropletCenter = dropletCenter,
        dropletDiameter = dropletD,
        openAmount = p.coerceIn(0f, 1f),
        contentAlpha = contentAlpha.coerceIn(0f, 1f),
        contentBlurDp = contentBlurDp,
        contentScale = (platterW / panel.width.coerceAtLeast(1f)).coerceIn(0f, 1.2f),
        iconAlpha = iconAlpha.coerceIn(0f, 1f),
        iconScale = extent.coerceIn(0.2f, 1.2f),
        blendPx = blendPx
    )
}

/**
 * 托盘圆角矩形与水滴圆的平滑并集（SDF smin，融球半径取 frame.blendPx）：
 * 用极坐标按角度二分求轮廓，得到 Mochi 融球同款的光滑液滴颈，而不是圆 + 圆角矩形硬并集的双峰。
 */
private fun glassMoreMenuLiquidPath(frame: GlassMoreMenuMorphFrame): Path {
    val platter = frame.platter
    val hw = (platter.width / 2f).coerceAtLeast(0f)
    val hh = (platter.height / 2f).coerceAtLeast(0f)
    val r = frame.platterRadius.coerceIn(0f, min(hw, hh))
    val cx = platter.center.x
    val cy = platter.center.y
    val dx = frame.dropletCenter.x
    val dy = frame.dropletCenter.y
    val dr = (frame.dropletDiameter / 2f).coerceAtLeast(0f)
    val k = frame.blendPx
    fun sd(x: Float, y: Float): Float {
        val qx = abs(x - cx) - (hw - r)
        val qy = abs(y - cy) - (hh - r)
        val ox = max(qx, 0f)
        val oy = max(qy, 0f)
        val box = sqrt(ox * ox + oy * oy) + min(max(qx, qy), 0f) - r
        val ddx = x - dx
        val ddy = y - dy
        val drop = sqrt(ddx * ddx + ddy * ddy) - dr
        if (k <= 0.001f) return min(box, drop)
        val h = (k - abs(box - drop)).coerceAtLeast(0f) / k
        return min(box, drop) - h * h * k * 0.25f
    }

    val maxR = max(max(hw, hh), sqrt((cx - dx) * (cx - dx) + (cy - dy) * (cy - dy)) + dr) + k + 8f
    // 极坐标从面板中心向外打射线，圆角弧在中心看过去张角极小：必须高密度采样（720 段 ≈ 0.5°/段），
    // 96 段时 20dp 圆角上只有两三个采样点，折线连起来就像切角多边形。
    val steps = 720
    val path = Path()
    for (i in 0 until steps) {
        val a = (PI.toFloat() * 2f) * i / steps
        val ca = cos(a)
        val sa = sin(a)
        var lo = 0f
        var hi = maxR
        repeat(16) {
            val mid = (lo + hi) / 2f
            if (sd(cx + ca * mid, cy + sa * mid) <= 0f) lo = mid else hi = mid
        }
        val x = cx + ca * lo
        val y = cy + sa * lo
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

@Composable
private fun GlassMoreMenuOverlay(
    expanded: Boolean,
    onDismissRequest: () -> Unit,
    onItemClick: (Int) -> Unit,
    items: List<GlassMoreMenuItem>,
    iconRes: Int,
    anchorWindow: Rect,
    progress: () -> Float,
    panelColor: Color,
    backdrop: Backdrop?,
    snapshot: ImageBitmap?,
    snapshotOrigin: Offset,
    style: GlassMoreMenuStyle,
) {
    val density = LocalDensity.current
    val densityPx = density.density
    val colors = MaterialTheme.colorScheme
    val panelWidth = style.panelWidth
    val panelHeight = remember(items, style) { glassMoreMenuPanelHeight(items, style) }
    var popupScreenOrigin by remember { mutableStateOf<Offset?>(null) }
    val popupPositionProvider = remember {
        object : PopupPositionProvider {
            override fun calculatePosition(
                anchorBounds: IntRect,
                windowSize: IntSize,
                layoutDirection: LayoutDirection,
                popupContentSize: IntSize,
            ): IntOffset = IntOffset.Zero
        }
    }
    Popup(
        popupPositionProvider = popupPositionProvider,
        onDismissRequest = { if (expanded) onDismissRequest() },
        properties = PopupProperties(focusable = true)
    ) {
        BoxWithConstraints(
            Modifier
                .fillMaxSize()
                .onGloballyPositioned {
                    // Popup 是独立窗口，而且窗口可能被系统放在状态栏下方；这里用 Popup 自己布局节点的
                    // localToScreen 拿它真实的屏幕原点。不要用 LocalView.current：Popup 内容沿用父组合的
                    // LocalView（主窗口），getLocationOnScreen 只会返回主窗口原点 (0,0)，导致整个覆盖层
                    // （面板、水滴、收起后的落点）整体下移一个状态栏高度。
                    val origin = it.localToScreen(Offset.Zero)
                    if (origin != popupScreenOrigin) popupScreenOrigin = origin
                }
        ) {
            val viewportW = constraints.maxWidth.toFloat()
            val viewportH = constraints.maxHeight.toFloat()
            val panelWpx = with(density) { panelWidth.toPx() }
            val panelHpx = with(density) { panelHeight.toPx() }
            val margin = with(density) { style.screenMargin.toPx() }
            val origin = popupScreenOrigin
            val ready = anchorWindow.width > 0f && origin != null
            val anchorLocal = if (ready) Rect(
                anchorWindow.left - origin.x,
                anchorWindow.top - origin.y,
                anchorWindow.right - origin.x,
                anchorWindow.bottom - origin.y
            ) else Rect.Zero
            val panelLeft = if (ready) {
                (anchorLocal.right - panelWpx).coerceIn(
                    margin,
                    (viewportW - panelWpx - margin).coerceAtLeast(margin)
                )
            } else 0f
            val panelTop = if (ready) {
                anchorLocal.top.coerceIn(
                    margin,
                    (viewportH - panelHpx - margin).coerceAtLeast(margin)
                )
            } else 0f
            val panelRect = Rect(panelLeft, panelTop, panelLeft + panelWpx, panelTop + panelHpx)
            val panelCornerPx = with(density) { style.panelCornerRadius.toPx() }

            // 点菜单以外任意位置收起（与旧 Popup 行为一致）
            Box(
                Modifier
                    .matchParentSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        if (expanded && progress() > 0.25f) onDismissRequest()
                    }
            )
            val isDark = colors.surface.luminance() < 0.5f
            val glassPad = with(density) { 40.dp.toPx() }
            val heroBounds = if (ready) Rect(
                min(anchorLocal.left, panelRect.left) - glassPad,
                min(anchorLocal.top, panelRect.top) - glassPad,
                max(anchorLocal.right, panelRect.right) + glassPad,
                max(anchorLocal.bottom, panelRect.bottom) + glassPad
            ) else Rect.Zero
            val snap = snapshot
            if (backdrop != null && snap != null && ready) {
                // 展开后的面板与「新下拉菜单」同款毛玻璃：Popup 内直接画主窗口快照（RenderEffect 模糊 +
                // 提饱和 + 深/浅玻璃底色 + 模糊阴影 + 统一贴边高光边框）。
                // 注意不能用 kyant drawBackdrop 的 shape 来跑融球形变：它的 ShapeProvider/RenderNode
                // 会缓存第一次算出的轮廓，真机上动画停在中间态变成一颗椭圆玻璃，而不是面板圆角矩形。
                // 这里用 graphicsLayer 的 clip+shape 每帧读 progress() 重建轮廓（graphicsLayer 的 lambda
                // 是逐帧观察状态重执行的），形变与玻璃裁剪严格同步。
                Box(
                    Modifier
                        .offset { IntOffset(heroBounds.left.roundToInt(), heroBounds.top.roundToInt()) }
                        .width(with(density) { heroBounds.width.toDp() })
                        .height(with(density) { heroBounds.height.toDp() })
                ) {
                    // 1) 投影：沿当前融球轮廓铺黑，再用模糊层柔化
                    Canvas(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                val blurPx = FitGlassPanelShadow.RADIUS_DP.dp.toPx()
                                compositingStrategy = CompositingStrategy.Offscreen
                                renderEffect = BlurEffect(blurPx, blurPx, TileMode.Clamp)
                            }
                    ) {
                        val frame = glassMoreMenuMorphFrame(
                            expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                        )
                        val path = glassMoreMenuLiquidPath(frame).apply {
                            translate(Offset(-heroBounds.left, -heroBounds.top + FitGlassPanelShadow.OFFSET_Y_DP.dp.toPx()))
                        }
                        drawPath(
                            path,
                            Color.Black.copy(alpha = if (isDark) FitGlassPanelShadow.ALPHA_DARK else FitGlassPanelShadow.ALPHA_LIGHT)
                        )
                    }
                    // 2) 毛玻璃本体：按当前融球轮廓裁切，内部是主窗口快照（模糊 10dp + 提饱和）+ 玻璃底色
                    Box(
                        Modifier
                            .matchParentSize()
                            .graphicsLayer {
                                val frame = glassMoreMenuMorphFrame(
                                    expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                                )
                                val path = glassMoreMenuLiquidPath(frame).apply {
                                    translate(Offset(-heroBounds.left, -heroBounds.top))
                                }
                                clip = true
                                shape = object : Shape {
                                    override fun createOutline(
                                        size: Size,
                                        layoutDirection: LayoutDirection,
                                        density: Density
                                    ): Outline = Outline.Generic(path)
                                }
                            }
                    ) {
                        Canvas(Modifier.matchParentSize()) {
                            // 快照像素 (0,0) 对齐屏幕左上角；要让 heroBounds 左上角处的屏幕像素落在
                            // 当前画布的 (0,0)，topLeft 必须是负的屏幕坐标（之前符号写反，整张快照被
                            // 画到了裁剪区外面，等于没画，只剩 88% 底色透出清晰文字）。
                            val imageTopLeft = Offset(
                                snapshotOrigin.x - (origin.x + heroBounds.left),
                                snapshotOrigin.y - (origin.y + heroBounds.top)
                            )
                            val saturation = ColorMatrix().apply { setToSaturation(1.45f) }
                            // 快照在抓取时已做 CPU 预模糊（Popup 窗口里的 graphicsLayer BlurEffect 在真机上不生效），
                            // 这里按屏幕坐标直接画出来即可。
                            drawImage(
                                image = snap,
                                topLeft = imageTopLeft,
                                colorFilter = ColorFilter.colorMatrix(saturation)
                            )
                        }
                        Canvas(Modifier.matchParentSize()) {
                            // 更多菜单面板没有全屏黑遮罩：原来的观感是「背景先压黑 45% 再叠 80% 膜」，
                            // 等效透底约 11%，这里直接用更厚的玻璃底补回同等厚实度（浅色同理）。
                            drawRect(
                                if (isDark) Color(0xFF26262A).copy(alpha = 0.88f)
                                else Color.White.copy(alpha = 0.68f)
                            )
                        }
                    }
                    // 3) 统一贴边边框：上/下高光 + 左右阴影，跟随当前融合轮廓逐帧重画
                    Canvas(Modifier.matchParentSize()) {
                        val frame = glassMoreMenuMorphFrame(
                            expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                        )
                        val path = glassMoreMenuLiquidPath(frame).apply {
                            translate(Offset(-heroBounds.left, -heroBounds.top))
                        }
                        val edgeRecipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.MoreMenu, isDark)
                        drawFitGlassRecipeEdgePath(
                            path = path,
                            bounds = path.getBounds(),
                            recipe = edgeRecipe,
                            cornerRadiusPx = panelCornerPx,
                            eraseColor = null
                        )
                    }
                }
            } else if (ready) {
                // 没有 backdrop（静态磨砂/纯色兜底）时仍画纯色面板 + 统一贴边边框。
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val frame = glassMoreMenuMorphFrame(
                        expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                    )
                    val path = glassMoreMenuLiquidPath(frame)
                    drawPath(path, panelColor)
                    val dropR = frame.dropletDiameter / 2f
                    val bounds = Rect(
                        min(frame.platter.left, frame.dropletCenter.x - dropR),
                        min(frame.platter.top, frame.dropletCenter.y - dropR),
                        max(frame.platter.right, frame.dropletCenter.x + dropR),
                        max(frame.platter.bottom, frame.dropletCenter.y + dropR)
                    )
                    drawFitGlassRecipeEdgePath(
                        path = path,
                        bounds = bounds,
                        recipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.MoreMenu, isDark),
                        cornerRadiusPx = panelCornerPx,
                        eraseColor = panelColor
                    )
                }
            }
            if (ready) {
                // 飞行中的图标：按钮隐去后由水滴带着走、跟着水滴缩小再淡出
                Box(
                    Modifier
                        .offset {
                            val frame = glassMoreMenuMorphFrame(
                                expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                            )
                            val half = with(density) { 12.dp.toPx() }
                            IntOffset(
                                (frame.dropletCenter.x - half).roundToInt(),
                                (frame.dropletCenter.y - half).roundToInt()
                            )
                        }
                        .size(24.dp)
                        .graphicsLayer {
                            val frame = glassMoreMenuMorphFrame(
                                expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                            )
                            alpha = frame.iconAlpha
                            scaleX = frame.iconScale
                            scaleY = frame.iconScale
                            transformOrigin = TransformOrigin.Center
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = colors.onSurface
                    )
                }
                // 面板内容挂在托盘中心、按托盘宽度整体缩放，带 4dp 入模糊与 70ms 的一下鼓包
                Box(
                    Modifier
                        .offset { IntOffset(panelRect.left.roundToInt(), panelRect.top.roundToInt()) }
                        .width(panelWidth)
                        .height(panelHeight)
                        .graphicsLayer {
                            val frame = glassMoreMenuMorphFrame(
                                expanded, progress(), anchorLocal, panelRect, panelCornerPx, densityPx
                            )
                            val s = frame.contentScale.coerceAtLeast(0.01f)
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin.Center
                            translationX = frame.platter.center.x - panelRect.center.x
                            translationY = frame.platter.center.y - panelRect.center.y
                            alpha = frame.contentAlpha
                            val preCorner = frame.platterRadius / s
                            val pct = (preCorner / min(panelWpx, panelHpx) * 100f).roundToInt().coerceIn(0, 50)
                            shape = RoundedCornerShape(percent = pct)
                            clip = true
                            val blurPx = frame.contentBlurDp * densityPx
                            renderEffect = if (blurPx > 0.1f) BlurEffect(blurPx, blurPx, TileMode.Clamp) else null
                        }
                ) {
                    Box(
                        Modifier
                            .matchParentSize()
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null
                            ) {}
                    )
                    Column(Modifier.fillMaxWidth().padding(style.panelPadding)) {
                        items.forEachIndexed { index, item ->
                            if (item.divider) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = style.dividerInset, vertical = 4.dp)
                                ) {
                                    Box(
                                        Modifier
                                            .fillMaxWidth()
                                            .height(0.5.dp)
                                            .background(colors.onSurface.copy(alpha = 0.08f))
                                    )
                                }
                            }
                            GlassMoreMenuItemRow(
                                label = item.label,
                                destructive = item.destructive,
                                enabled = expanded,
                                height = style.itemHeight,
                                cornerRadius = style.itemCornerRadius,
                                onClick = { if (expanded) onItemClick(index) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun GlassMoreMenuItemRow(
    label: String,
    destructive: Boolean,
    enabled: Boolean = true,
    height: Dp,
    cornerRadius: Dp,
    onClick: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressAlpha by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.08f else 0f,
        animationSpec = tween(120),
        label = "glass-more-menu-item"
    )
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = height)
            .clip(RoundedCornerShape(cornerRadius))
            .background(colors.onSurface.copy(alpha = pressAlpha))
            .clickable(
                enabled = enabled,
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            color = if (destructive) colors.error else colors.onSurface,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/** Popup 内使用的主窗口快照 backdrop：按快照在窗口里的像素位置对齐绘制。 */
private class MoreMenuSnapshotBackdrop(
    private val snapshot: ImageBitmap,
    private val offset: Offset
) : Backdrop {
    override val isCoordinatesDependent: Boolean = false
    override fun DrawScope.drawBackdrop(
        density: Density,
        coordinates: LayoutCoordinates?,
        layerBlock: (GraphicsLayerScope.() -> Unit)?
    ) {
        drawImage(snapshot, topLeft = offset)
    }
}

private suspend fun captureWindowSnapshot(view: View): ImageBitmap? {
    if (view.width <= 0 || view.height <= 0) return null
    val window = view.findActivityWindow() ?: return null
    val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
    return suspendCancellableCoroutine { cont ->
        PixelCopy.request(
            window,
            android.graphics.Rect(0, 0, view.width, view.height),
            bitmap,
            { result ->
                if (cont.isActive) {
                    val image = if (result == PixelCopy.SUCCESS) preBlurMoreMenuSnapshot(bitmap) else null
                    cont.resume(image?.asImageBitmap())
                }
            },
            Handler(Looper.getMainLooper())
        )
    }
}

/**
 * Popup 独立窗口里 graphicsLayer 的 BlurEffect 在真机上来不及/不生效（背景文字仍清晰透出），
 * 这里直接在抓到的整窗快照上做两次降采样再放大回原尺寸，得到稳定的毛玻璃模糊背景。
 * 1080x2400 → 两次 6 倍缩小 ≈ 36 倍模糊，和 10dp 高斯模糊观感接近。
 */
private fun preBlurMoreMenuSnapshot(source: Bitmap): Bitmap? {
    var cur: Bitmap = source
    val factors = intArrayOf(6, 6)
    for (factor in factors) {
        val w = (cur.width / factor).coerceAtLeast(1)
        val h = (cur.height / factor).coerceAtLeast(1)
        val next = Bitmap.createScaledBitmap(cur, w, h, true)
        if (next !== cur && cur !== source) cur.recycle()
        cur = next
    }
    val out = Bitmap.createScaledBitmap(cur, source.width, source.height, true)
    if (cur !== source) cur.recycle()
    if (out !== source) source.recycle()
    return out
}

private fun View.findActivityWindow(): Window? {
    var ctx = context
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx.window
        ctx = ctx.baseContext
    }
    return null
}
