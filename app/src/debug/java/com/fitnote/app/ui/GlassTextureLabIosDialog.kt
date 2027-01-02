package com.fitnote.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.fitnote.app.ui.components.GlassDialogDebugMotion
import com.fitnote.app.ui.components.LocalFitGlassInsideDialog
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassDialogWallClockMotion
import com.fitnote.app.ui.components.LocalGlassOnGlass
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.OutsideTapScrim
import com.fitnote.app.ui.components.fitGlassEdgeHighlight
import com.fitnote.app.ui.components.withGlassDialogWallClockMotion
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
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 玻璃质感调试页专用：「新弹窗玻璃」——仿 iOS 26/27 液态玻璃观感调整过的弹窗（与现用 V4 弹窗同一套液滴/形变动效，
 * 只改「玻璃外观」这一层，不改业务 GlassV4* 任何代码）：
 *
 * 1. 黑色遮罩：保留现用 V4 同款黑幕（浅色 0.28 / 深色 0.45，随开启进度渐入）；
 * 2. 玻璃膜厚对齐原版弹窗（浅色白膜 0.55 / 深色 #26262A 0.80），不再过度通透；
 * 3. 模糊：vibrancy + blur 4dp → 10dp（真机不再叠 kyant lens()，避免整条 RenderEffect 失效变透明），
 *    边缘高光 Highlight + 顶部内收高光（sheen）+ 内阴影，深色保留内收边高光；
 * 4. 阴影更明显：18dp / 0.16（深 0.40）→ 28dp 偏移 10dp / 0.26（深 0.58），把弹窗从背景里托起来。
 */
internal object LabIosDialogLook {
    const val blurDp = 10f
    const val lensHeightDp = 14f
    const val lensAmountDp = 26f
    const val tintLight = 0.55f
    const val tintDark = 0.80f
    const val shadowLight = 0.26f
    const val shadowDark = 0.58f
    const val shadowRadiusDp = 28f
    const val shadowOffsetYDp = 10f
    const val sheenLight = 0.16f
    const val sheenDark = 0.06f
}

@Stable
class LabIosDialogHostState {
    internal class Entry(val token: Any) {
        var anchorWindow by mutableStateOf(Rect.Zero)
        var centerAnchor by mutableStateOf(false)
        var maxWidth by mutableStateOf(320.dp)
        var verticalMargin by mutableStateOf(16.dp)
        var contentPadding by mutableStateOf(20.dp)
        var panelCornerRadius by mutableStateOf(28.dp)
        var onDismissRequest by mutableStateOf<() -> Unit>({})
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
    }

    internal var entry by mutableStateOf<Entry?>(null)
        private set
    internal var visible by mutableStateOf(false)
        private set

    fun show(
        token: Any,
        anchorWindow: Rect,
        maxWidth: Dp = 320.dp,
        onDismissRequest: () -> Unit,
        verticalMargin: Dp = 16.dp,
        contentPadding: Dp = 20.dp,
        panelCornerRadius: Dp = 28.dp,
        content: @Composable () -> Unit
    ) {
        val e = entry?.takeIf { it.token === token } ?: Entry(token)
        e.anchorWindow = anchorWindow
        e.centerAnchor = anchorWindow.width <= 0f || anchorWindow.height <= 0f
        e.maxWidth = maxWidth
        e.verticalMargin = verticalMargin
        e.contentPadding = contentPadding
        e.panelCornerRadius = panelCornerRadius
        e.onDismissRequest = onDismissRequest
        e.content = content
        if (entry !== e) entry = e
        visible = true
    }

    fun hide(token: Any? = null) {
        val cur = entry ?: return
        if (token == null || cur.token === token) visible = false
    }

    internal fun clear(token: Any?) {
        val cur = entry ?: return
        if (!visible && (token == null || cur.token === token)) entry = null
    }

    internal fun dismissFromHost() {
        val e = entry ?: return
        hide(e.token)
        e.onDismissRequest()
    }
}

@Composable
fun rememberLabIosDialogHostState(): LabIosDialogHostState = remember { LabIosDialogHostState() }

val LocalLabIosDialog = androidx.compose.runtime.compositionLocalOf<LabIosDialogHostState?> { null }

/** 声明式入口：在 [LabIosDialogHost] 存在时走 iOS 风格玻璃弹窗；sourceBounds 为空时从屏幕中心展开。 */
@Composable
fun LabIosDialog(
    visible: Boolean,
    sourceBounds: Rect?,
    onDismissRequest: () -> Unit,
    maxWidth: Dp = 320.dp,
    contentPadding: Dp = 20.dp,
    panelCornerRadius: Dp = 28.dp,
    content: @Composable () -> Unit
) {
    val host = LocalLabIosDialog.current
    if (host == null) return
    val token = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestContent by rememberUpdatedState(content)
    if (visible) {
        SideEffect {
            host.show(
                token = token,
                anchorWindow = sourceBounds ?: Rect.Zero,
                maxWidth = maxWidth,
                onDismissRequest = { latestDismiss() },
                contentPadding = contentPadding,
                panelCornerRadius = panelCornerRadius
            ) { latestContent() }
        }
    }
    LaunchedEffect(visible, host) {
        if (!visible) host.hide(token)
    }
    DisposableEffect(token, host) {
        onDispose { host.hide(token) }
    }
}

@Composable
fun LabIosDialogHost(
    state: LabIosDialogHostState,
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    interactive: Boolean = true
) {
    val entry = state.entry ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    val openSpec = remember { spring(dampingRatio = 0.76f, stiffness = 185f, visibilityThreshold = 0.0005f) }
    val closeSpec = remember { spring(dampingRatio = 0.80f, stiffness = 165f, visibilityThreshold = 0.0005f) }
    val progress = remember(entry.token) {
        Animatable(if (!interactive) 1f else 0f)
    }
    val wallClockMotion = LocalGlassDialogWallClockMotion.current
    val debugTimeScale = GlassDialogDebugMotion.timeScale
    LaunchedEffect(visible, motion, wallClockMotion, debugTimeScale, entry.token, interactive) {
        when {
            !interactive -> progress.snapTo(1f)
            !motion -> {
                progress.snapTo(if (visible) 1f else 0f)
                if (!visible) state.clear(entry.token)
            }
            visible -> {
                if (progress.value < 1f) {
                    withGlassDialogWallClockMotion(wallClockMotion, debugTimeScale) {
                        progress.animateTo(1f, openSpec)
                    }
                }
            }
            else -> {
                withGlassDialogWallClockMotion(wallClockMotion, debugTimeScale) {
                    progress.animateTo(0f, closeSpec)
                }
                state.clear(entry.token)
            }
        }
    }

    if (interactive) {
        BackHandler(enabled = visible) { state.dismissFromHost() }
    }

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    var hostSize by remember { mutableStateOf(IntSize.Zero) }
    val holeSlop = with(density) { 2.dp.toPx() }
    val anchorHoleLocal = if (entry.centerAnchor) {
        Rect(hostSize.width / 2f, hostSize.height / 2f, hostSize.width / 2f, hostSize.height / 2f)
    } else {
        Rect(
            entry.anchorWindow.left - hostOrigin.x - holeSlop,
            entry.anchorWindow.top - hostOrigin.y - holeSlop,
            entry.anchorWindow.right - hostOrigin.x + holeSlop,
            entry.anchorWindow.bottom - hostOrigin.y + holeSlop
        )
    }

    val scrimTarget = if (dark) 0.45f else 0.28f
    Box(
        modifier
            .fillMaxSize()
            .semantics { dialog() }
            .onGloballyPositioned {
                hostOrigin = it.positionInWindow()
                hostSize = it.size
            }
    ) {
        // 保留现用 V4 弹窗同款黑色遮罩（浅色 0.28 / 深色 0.45），和更通透的玻璃一起看观感。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimTarget * labIosSmoothstep(0.30f, 0.86f, progress.value)
                }
                .background(Color.Black)
        )
        if (visible && interactive) {
            OutsideTapScrim(
                anchorLocal = anchorHoleLocal,
                onClick = { state.dismissFromHost() }
            )
        }
        LabIosMorphDialogLayer(
            entry = entry,
            hostOrigin = hostOrigin,
            progress = { progress.value },
            dark = dark,
            backdrop = backdrop
        )
        if (interactive && !visible) {
            OutsideTapScrim(anchorLocal = anchorHoleLocal, onClick = {})
        }
    }
}

@Composable
private fun LabIosMorphDialogLayer(
    entry: LabIosDialogHostState.Entry,
    hostOrigin: Offset,
    progress: () -> Float,
    dark: Boolean,
    backdrop: Backdrop
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val visual = LocalVisualEffects.current
    val useGlass = !visual.useOpaqueFallback
    val rootView = LocalView.current.rootView
    val morphOffsetRef = remember(entry.token) { FloatArray(2) }
    val cornerPx = with(density) { entry.panelCornerRadius.toPx() }
    val seedSizePx = with(density) { 36.dp.toPx() }
    val marginPx = with(density) { 16.dp.toPx() }
    val verticalMarginPx = with(density) { entry.verticalMargin.toPx() }

    val glassEffects = with(density) {
        LabIosGlassEffect(
            blurPx = LabIosDialogLook.blurDp.dp.toPx(),
            lensHeightPx = LabIosDialogLook.lensHeightDp.dp.toPx(),
            lensAmountPx = LabIosDialogLook.lensAmountDp.dp.toPx()
        )
    }

    // 内容 lambda 只创建一次（稳定实例）：动画期间不因每一帧测量而重组弹窗内容。
    // 位移/缩放/透明度在 graphicsLayer 里读 progress 与 morphOffsetRef，只在绘制层更新。
    val contentBlock: @Composable () -> Unit = remember(entry, useGlass, backdrop, dark) {
        {
            CompositionLocalProvider(
                LocalSurfaceBackdrop provides (if (useGlass) backdrop else null),
                LocalGlassBackdrop provides (if (useGlass) backdrop else null),
                LocalGlassOnGlass provides useGlass,
                LocalFitGlassInsideDialog provides true
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                        .graphicsLayer {
                            val p = progress()
                            alpha = labIosSmoothstep(0.62f, 0.90f, p)
                            val s = lerp(0.78f, 1f, labIosSmoothstep(0.52f, 0.98f, p))
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin.Center
                            translationX = morphOffsetRef[0]
                            translationY = morphOffsetRef[1]
                        }
                        // 边框高光改画在玻璃层（随过冲后的实际玻璃矩形逐帧重测），不再挂在内容层，
                        // 避免弹窗弹簧往外过冲回弹时边框停在最大面板尺寸、和弹窗本体分家。
                        .then(
                            if (entry.contentPadding > 0.dp) Modifier.padding(entry.contentPadding) else Modifier
                        )
                ) {
                    Column(Modifier.fillMaxWidth()) {
                        entry.content?.invoke()
                    }
                }
            }
        }
    }

    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val viewportW = constraints.maxWidth.toFloat()
        val viewportH = constraints.maxHeight.toFloat()
        val panelW = min(entry.maxWidth.toPx(), viewportW - marginPx * 2f).coerceAtLeast(120.dp.toPx())
        val maxH = (viewportH - verticalMarginPx * 2f).coerceAtLeast(120.dp.toPx())

        // 本宿主挂在 ContainerTransformRoute 的内容区（带状态栏/导航栏 inset），而原版 V4 弹窗宿主挂在
        // FitNoteRoot 根层满窗口 Box：两者居中基准不同会让同一个弹窗一高一低。这里改用根窗口中心作为面板中心
        // （换算到宿主局部坐标），和 V4 的 viewportCenter 完全一致。
        val rootW = rootView.width
        val rootH = rootView.height
        val targetCenterX = if (rootW > 0 && rootH > 0) rootW / 2f - hostOrigin.x else viewportW / 2f
        val targetCenterY = if (rootW > 0 && rootH > 0) rootH / 2f - hostOrigin.y else viewportH / 2f
        val halfW = panelW / 2f
        val maxCenterX = (viewportW - marginPx - halfW).coerceAtLeast(marginPx + halfW)
        val centerX = targetCenterX.coerceIn(
            (marginPx + halfW).coerceAtMost(maxCenterX),
            maxCenterX
        )

        val contentPlaceable = subcompose("lab-ios-dialog-content", contentBlock).first().measure(
            Constraints(
                minWidth = panelW.toInt().coerceAtLeast(1),
                maxWidth = panelW.toInt().coerceAtLeast(1),
                minHeight = 0,
                maxHeight = maxH.toInt().coerceAtLeast(1)
            )
        )
        val panelH = contentPlaceable.height.toFloat()
        val halfH = panelH / 2f
        val maxCenterY = (viewportH - verticalMarginPx - halfH).coerceAtLeast(verticalMarginPx + halfH)
        val centerY = targetCenterY.coerceIn(
            (verticalMarginPx + halfH).coerceAtMost(maxCenterY),
            maxCenterY
        )
        val pos = Offset(centerX - halfW, centerY - halfH)
        val panelRect = Rect(pos.x, pos.y, pos.x + panelW, pos.y + panelH)
        val viewportCenter = Offset(centerX, centerY)
        val anchorLocal = if (entry.centerAnchor) {
            Rect(viewportCenter.x, viewportCenter.y, viewportCenter.x, viewportCenter.y)
        } else {
            Rect(
                entry.anchorWindow.left - hostOrigin.x,
                entry.anchorWindow.top - hostOrigin.y,
                entry.anchorWindow.right - hostOrigin.x,
                entry.anchorWindow.bottom - hostOrigin.y
            )
        }
        val pRaw = progress().coerceAtLeast(0f).coerceAtMost(1.25f)
        val seedRect = if (entry.centerAnchor) {
            Rect(
                viewportCenter.x - seedSizePx / 2f,
                viewportCenter.y - seedSizePx / 2f,
                viewportCenter.x + seedSizePx / 2f,
                viewportCenter.y + seedSizePx / 2f
            )
        } else {
            labIosSeed(anchorLocal, panelRect, seedSizePx)
        }
        val frame = labIosMorphRect(
            anchor = anchorLocal,
            seed = seedRect,
            panel = panelRect,
            panelCornerPx = cornerPx,
            progress = pRaw,
            cornerProgress = labIosCornerProgress(pRaw),
            density = density.density
        )
        val frameRect = Rect(frame.left, frame.top, frame.left + frame.width, frame.top + frame.height)
        morphOffsetRef[0] = frameRect.center.x - panelRect.center.x
        morphOffsetRef[1] = frameRect.center.y - panelRect.center.y

        val glassW = frame.width.roundToInt().coerceAtLeast(1)
        val glassH = frame.height.roundToInt().coerceAtLeast(1)
        val radiusDp = with(density) { frame.radiusPx.toDp() }
        val shape = RoundedCornerShape(radiusDp)

        val glassModifier: Modifier = when {
            useGlass && backdrop != null -> Modifier.drawBackdrop(
                backdrop = backdrop,
                shape = { shape },
                effects = {
                    vibrancy()
                    blur(glassEffects.blurPx)
                    // 注意：不要再叠 kyant 的 lens()。该 SDF 折射 runtime shader 在真机（Android 17）
                    // 上会让整条 RenderEffect 链失效/输出透明，导致玻璃面板只剩 80% 透明底色、
                    // 背后的文字完全不被模糊。这里与 Mochi 原版下拉一致，只做 vibrancy + 强模糊。
                },
                highlight = { Highlight.Default.copy(alpha = if (dark) 0.45f else 1f) },
                shadow = {
                    Shadow(
                        radius = LabIosDialogLook.shadowRadiusDp.dp,
                        offset = DpOffset(0.dp, LabIosDialogLook.shadowOffsetYDp.dp),
                        color = Color.Black.copy(
                            alpha = if (dark) LabIosDialogLook.shadowDark else LabIosDialogLook.shadowLight
                        )
                    )
                },
                innerShadow = {
                    InnerShadow(
                        radius = 10.dp,
                        offset = DpOffset(0.dp, 1.dp),
                        color = Color.White.copy(alpha = if (dark) 0.10f else 0.50f)
                    )
                },
                onDrawSurface = {
                    if (dark) {
                        drawRect(Color(0xFF26262A).copy(alpha = LabIosDialogLook.tintDark))
                    } else {
                        drawRect(Color.White.copy(alpha = LabIosDialogLook.tintLight))
                    }
                },
                onDrawFront = {
                    // 顶部内收高光（sheen）：把「玻璃很薄、有弧度」的感觉托出来
                    val sheen = if (dark) LabIosDialogLook.sheenDark else LabIosDialogLook.sheenLight
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = sheen), Color.Transparent),
                            startY = 0f,
                            endY = size.height * 0.55f
                        ),
                        cornerRadius = CornerRadius(frame.radiusPx, frame.radiusPx)
                    )
                }
            )
            useGlass -> Modifier.background(colors.surface.copy(alpha = 0.7f), shape)
            else -> Modifier.background(colors.surface, shape)
        }

        val glassPlaceable = subcompose("lab-ios-dialog-glass", {
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = labIosSmoothstep(0.02f, 0.14f, progress()) }
                    .then(glassModifier)
                    // 统一边框（上下高光、左右渐隐）画在玻璃节点上：节点尺寸 = 当帧过冲后的玻璃 frame，
                    // 弹簧往外弹时边框跟着放大，不再滞留在最终面板尺寸。
                    .then(
                        if (dark) {
                            Modifier.fitGlassEdgeHighlight(shape, alpha = 0.34f)
                        } else Modifier
                    )
            )
        }).first().measure(Constraints.fixed(glassW, glassH))

        layout(constraints.maxWidth, constraints.maxHeight) {
            glassPlaceable.place(frame.left.roundToInt(), frame.top.roundToInt())
            contentPlaceable.place(pos.x.roundToInt(), pos.y.roundToInt())
        }
    }
}

private class LabIosGlassEffect(
    val blurPx: Float,
    val lensHeightPx: Float,
    val lensAmountPx: Float
)

/** 圆角进度：前中段保持圆泡，后段才收成面板圆角（与 V4 弹窗同一节奏）。 */
private fun labIosCornerProgress(p: Float): Float = labIosSmoothstep(0.42f, 0.98f, p)

private fun labIosSeed(anchor: Rect, panel: Rect, seedSizePx: Float): Rect {
    val s = min(seedSizePx, min(anchor.width, anchor.height)).coerceAtLeast(1f)
    val half = s * 0.5f
    val dx = panel.center.x - anchor.center.x
    val dy = panel.center.y - anchor.center.y
    val dist = sqrt(dx * dx + dy * dy).coerceAtLeast(1f)
    val ux = dx / dist
    val uy = dy / dist
    val halfW = anchor.width / 2f
    val halfH = anchor.height / 2f
    val tx = if (abs(ux) > 0.0001f) halfW / abs(ux) else Float.MAX_VALUE
    val ty = if (abs(uy) > 0.0001f) halfH / abs(uy) else Float.MAX_VALUE
    val edgeDist = min(tx, ty)
    val reach = (edgeDist - half).coerceAtLeast(0f)
    val cx = anchor.center.x + ux * reach
    val cy = anchor.center.y + uy * reach
    return Rect(cx - half, cy - half, cx + half, cy + half)
}

private class LabIosMorphRect(
    val left: Float,
    val top: Float,
    val width: Float,
    val height: Float,
    val radiusPx: Float
)

private fun labIosMorphRect(
    anchor: Rect,
    seed: Rect,
    panel: Rect,
    panelCornerPx: Float,
    progress: Float,
    cornerProgress: Float,
    density: Float
): LabIosMorphRect {
    val raw = progress.coerceAtLeast(0f)
    val settleT = raw.coerceIn(0f, 1f)
    val detachEnd = 0.32f
    val detach = labIosSmoothstep(0f, detachEnd, settleT)
    val exRaw = if (raw <= detachEnd) 0f else ((raw - detachEnd) / (1f - detachEnd)).coerceAtLeast(0f)
    val ex = if (exRaw <= 1f) 1f - (1f - exRaw) * (1f - exRaw) else exRaw
    val moveT = ex.coerceIn(0f, 1f)
    val cardW = panel.width.coerceAtLeast(1f)
    val cardH = panel.height.coerceAtLeast(1f)
    val seedMin = min(seed.width, seed.height).coerceAtLeast(1f)
    val dxDir = panel.center.x - seed.center.x
    val dyDir = panel.center.y - seed.center.y
    val dist = sqrt(dxDir * dxDir + dyDir * dyDir).coerceAtLeast(1f)
    val detachTravel = min(42f * density, dist * 0.36f)
    val detachedCx = seed.center.x + dxDir / dist * detachTravel * detach
    val detachedCy = seed.center.y + dyDir / dist * detachTravel * detach
    val bubbleW = lerp(seedMin * 0.42f, seedMin * 0.96f, detach)
    val bubbleH = bubbleW * lerp(1f, 1.08f, detach)
    val width = lerp(bubbleW, cardW, ex).coerceAtLeast(1f)
    val height = lerp(bubbleH, cardH, ex).coerceAtLeast(1f)
    val cx = lerp(detachedCx, panel.center.x, moveT)
    val travelDir = if (panel.center.y >= seed.center.y) 1f else -1f
    val dip = travelDir * min(6f * density, abs(panel.center.y - seed.center.y) * 0.08f) *
        sin(PI.toFloat() * moveT)
    val cy = lerp(detachedCy, panel.center.y, moveT) + dip
    val corners = panelCornerPx + cardW * 0.48f * (1f - cornerProgress.coerceIn(0f, 1f))
    val finalRadius = min(cardH / 2f, corners)
    val bubbleRadius = min(bubbleW, bubbleH) / 2f
    val radius = lerp(bubbleRadius, finalRadius, cornerProgress.coerceIn(0f, 1f))
        .coerceIn(0f, min(width, height) / 2f)
    return LabIosMorphRect(cx - width / 2f, cy - height / 2f, width, height, radius)
}

private fun labIosSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}
