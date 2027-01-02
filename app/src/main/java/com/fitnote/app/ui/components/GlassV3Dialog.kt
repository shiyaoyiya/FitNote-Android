package com.fitnote.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.SubcomposeLayout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.dialog
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.launch

private const val GlassV3MorphOpenMs = 450
private const val GlassV3MorphCloseMs = 500
private const val GlassV3MorphOpenSeconds = 0.45f
private const val GlassV3MorphCloseSeconds = 0.5f

/**
 * V3 弹窗宿主状态：
 * - 记录触发控件锚点、弹窗宽度/圆角/边距与内容；
 * - 按钮本体缩成水滴、沿按钮与屏幕中心的连线带融球颈飞出，再弹簧展开成居中玻璃面板；
 * - 收起沿原路缩回水滴并落回触发控件，触发控件在收起落定时恢复。
 */
@Stable
class GlassV3DialogHostState {
    internal class Entry(val token: Any) {
        var anchorWindow by mutableStateOf(Rect.Zero)
        var maxWidth by mutableStateOf(560.dp)
        var maxHeightReduction by mutableStateOf(0.dp)
        var verticalMargin by mutableStateOf(24.dp)
        var panelCornerRadius by mutableStateOf(30.dp)
        var anchorCornerRadius by mutableStateOf<Dp?>(null)
        var anchorHole by mutableStateOf(true)
        var iconRes by mutableStateOf<Int?>(null)
        var iconTint by mutableStateOf<Color?>(null)
        var onDismissRequest by mutableStateOf<() -> Unit>({})
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
    }

    internal var entry by mutableStateOf<Entry?>(null)
        private set
    internal var visible by mutableStateOf(false)
        private set

    /** 收起动画快回到原位时为 true：让真实触发控件提前恢复显示，与淡出的液滴交接。 */
    var landed by mutableStateOf(false)
        internal set

    /** 弹窗是否仍在显示或播放收起动画；调用方据此保持触发控件隐藏，直到收起回到原位。 */
    val isActive: Boolean
        get() = entry != null

    fun show(
        token: Any,
        anchorWindow: Rect,
        maxWidth: Dp,
        onDismissRequest: () -> Unit,
        maxHeightReduction: Dp = 0.dp,
        verticalMargin: Dp = 24.dp,
        panelCornerRadius: Dp = 30.dp,
        anchorCornerRadius: Dp? = null,
        anchorHole: Boolean = true,
        iconRes: Int? = null,
        iconTint: Color? = null,
        content: @Composable () -> Unit,
    ) {
        val e = entry?.takeIf { it.token === token } ?: Entry(token)
        e.anchorWindow = anchorWindow
        e.maxWidth = maxWidth
        e.maxHeightReduction = maxHeightReduction
        e.verticalMargin = verticalMargin
        e.panelCornerRadius = panelCornerRadius
        e.anchorCornerRadius = anchorCornerRadius
        e.anchorHole = anchorHole
        e.iconRes = iconRes
        e.iconTint = iconTint
        e.onDismissRequest = onDismissRequest
        e.content = content
        if (entry !== e) entry = e
        landed = false
        visible = true
    }

    fun hide(token: Any? = null) {
        val cur = entry ?: return
        if (token == null || cur.token === token) visible = false
    }

    internal fun clear(token: Any?) {
        val cur = entry ?: return
        if (!visible && (token == null || cur.token === token)) {
            entry = null
            landed = false
        }
    }

    internal fun dismissFromHost() {
        val e = entry ?: return
        hide(e.token)
        e.onDismissRequest()
    }
}

@Composable
fun rememberGlassV3DialogHostState(): GlassV3DialogHostState = remember { GlassV3DialogHostState() }

val LocalGlassV3Dialog = compositionLocalOf<GlassV3DialogHostState?> { null }

/**
 * 声明式挂载：在 [GlassV3DialogHost] 存在时走 V3 液态水滴飞行弹窗；缺失时退回普通 [GlassDialog]。
 * 业务弹窗内容由调用方原样传入，宿主不改变原有宽度、内边距和内部滚动排版。
 */
@Composable
fun GlassV3Dialog(
    visible: Boolean,
    sourceBounds: Rect,
    onDismissRequest: () -> Unit,
    style: GlassV3DialogStyle = GlassV3DialogStyles.Standard,
    iconRes: Int? = null,
    iconTint: Color? = null,
    content: @Composable () -> Unit,
) {
    val host = LocalGlassV3Dialog.current
    if (host == null) {
        GlassDialog(
            visible = visible,
            onDismissRequest = onDismissRequest,
            maxWidth = style.maxWidth,
            maxHeightReduction = style.maxHeightReduction
        ) { content() }
        return
    }
    val token = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestContent by rememberUpdatedState(content)
    if (visible) {
        SideEffect {
            host.show(
                token = token,
                anchorWindow = sourceBounds,
                maxWidth = style.maxWidth,
                onDismissRequest = { latestDismiss() },
                maxHeightReduction = style.maxHeightReduction,
                verticalMargin = style.verticalMargin,
                panelCornerRadius = style.panelCornerRadius,
                anchorCornerRadius = style.anchorCornerRadius,
                anchorHole = style.anchorHole,
                iconRes = iconRes,
                iconTint = iconTint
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

/**
 * V3 即用封装：圆形玻璃按钮 + 点击后按钮缩成水滴飞向屏幕中心展开成液态玻璃弹窗。
 * 需要页面根布局挂载 [GlassV3DialogHost]（FitNoteRoot 已统一挂载）。
 */
@Composable
fun GlassV3DialogButton(
    iconRes: Int,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    tint: Color? = null,
    contentColor: Color? = null,
    size: Dp = 52.dp,
    tooltip: String? = contentDescription,
    style: GlassV3DialogStyle = GlassV3DialogStyles.Standard,
    content: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    var anchorWindow by remember { mutableStateOf(Rect.Zero) }
    val host = LocalGlassV3Dialog.current
    val triggerHidden = open || (host?.isActive == true && !host.landed)
    val iconTint = contentColor ?: tint ?: MaterialTheme.colorScheme.onSurface
    val hiddenInteraction = remember { MutableInteractionSource() }

    Box(modifier) {
        if (triggerHidden) {
            Box(
                Modifier
                    .size(size)
                    .clickable(
                        interactionSource = hiddenInteraction,
                        indication = null,
                        enabled = enabled,
                        onClick = { open = !open }
                    )
            )
        } else {
            LiquidGlassIconButton(
                iconRes = iconRes,
                contentDescription = contentDescription,
                onClick = { open = !open },
                onCircleBoundsChanged = { anchorWindow = it },
                enabled = enabled,
                tint = tint,
                contentColor = contentColor,
                size = size,
                tooltip = tooltip
            )
        }
    }

    GlassV3Dialog(
        visible = open,
        sourceBounds = anchorWindow,
        onDismissRequest = { open = false },
        style = style,
        iconRes = iconRes,
        iconTint = iconTint,
        content = { content { open = false } }
    )
}

@Composable
fun GlassV3DialogHost(state: GlassV3DialogHostState, modifier: Modifier = Modifier) {
    val entry = state.entry ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val windowSnapshot = rememberFitDialogWindowSnapshot(visible, entry.token)

    val progress = remember(entry.token) { Animatable(0f) }
    val wallClockMotion = LocalGlassDialogWallClockMotion.current
    LaunchedEffect(visible, motion, wallClockMotion, entry.token) {
        if (!motion) {
            progress.snapTo(if (visible) 1f else 0f)
            state.landed = !visible
            if (!visible) state.clear(entry.token)
        } else if (visible) {
            if (progress.value < 1f) {
                val remaining = (1f - progress.value).coerceIn(0f, 1f)
                withGlassDialogWallClockMotion(wallClockMotion) {
                    progress.animateTo(
                        1f,
                        tween(
                            (GlassV3MorphOpenMs * remaining).roundToInt().coerceAtLeast(16),
                            easing = LinearEasing
                        )
                    )
                }
            }
        } else {
            withGlassDialogWallClockMotion(wallClockMotion) {
                val landingJob = launch {
                    snapshotFlow { progress.value < 0.10f }.collect { near -> state.landed = near }
                }
                val remaining = progress.value.coerceIn(0f, 1f)
                progress.animateTo(
                    0f,
                    tween(
                        (GlassV3MorphCloseMs * remaining).roundToInt().coerceAtLeast(16),
                        easing = LinearEasing
                    )
                )
                landingJob.cancel()
            }
            state.clear(entry.token)
        }
    }

    val contentActive by remember(entry.token, progress) {
        derivedStateOf { state.visible || progress.value > 0.58f }
    }

    if (visible) {
        BackHandler { state.dismissFromHost() }
    }

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    val scrimTarget = if (dark) 0.45f else 0.28f
    Box(
        modifier
            .fillMaxSize()
            .semantics { dialog() }
            .onGloballyPositioned { hostOrigin = it.positionInWindow() }
    ) {
        // 暗幕与 V2 同一条渐进曲线
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimTarget * glassV3Smoothstep(0.04f, 0.60f, progress.value)
                }
                .background(Color.Black)
        )
        if (visible) {
            val holeSlop = with(density) { 2.dp.toPx() }
            val anchorLocal = if (entry.anchorHole) {
                Rect(
                    entry.anchorWindow.left - hostOrigin.x - holeSlop,
                    entry.anchorWindow.top - hostOrigin.y - holeSlop,
                    entry.anchorWindow.right - hostOrigin.x + holeSlop,
                    entry.anchorWindow.bottom - hostOrigin.y + holeSlop
                )
            } else {
                Rect.Zero
            }
            OutsideTapScrim(anchorLocal = anchorLocal) { state.dismissFromHost() }
        }
        V3DialogLayer(
            entry = entry,
            hostOrigin = hostOrigin,
            progress = { progress.value },
            closing = !visible,
            showContent = contentActive,
            blockContentInput = !visible,
            windowSnapshot = windowSnapshot
        )
        // 收起期间在弹窗之上铺透明拦截：原触发控件洞仍可重复点击，其余位置不穿透误触。
        if (!visible) {
            val holeSlop = with(density) { 2.dp.toPx() }
            val anchorLocal = if (entry.anchorHole) {
                Rect(
                    entry.anchorWindow.left - hostOrigin.x - holeSlop,
                    entry.anchorWindow.top - hostOrigin.y - holeSlop,
                    entry.anchorWindow.right - hostOrigin.x + holeSlop,
                    entry.anchorWindow.bottom - hostOrigin.y + holeSlop
                )
            } else {
                Rect.Zero
            }
            OutsideTapScrim(anchorLocal = anchorLocal, onClick = {})
        }
    }
}

@Composable
private fun V3DialogLayer(
    entry: GlassV3DialogHostState.Entry,
    hostOrigin: Offset,
    progress: () -> Float,
    closing: Boolean,
    showContent: Boolean,
    blockContentInput: Boolean,
    windowSnapshot: ImageBitmap?
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val densityPx = density.density
    val visual = LocalVisualEffects.current
    val staticGlass = LocalStaticGlassStyle.current
    val backdrop = LocalGlassBackdrop.current
    val dark = colors.background.luminance() < 0.5f
    val shaderSupported = remember { isRuntimeShaderSupported() }
    val liquid = backdrop != null && !visual.useOpaqueFallback && shaderSupported && !staticGlass
    val useGlass = backdrop != null && !visual.useOpaqueFallback

    val panelCornerPx = with(density) { entry.panelCornerRadius.toPx() }
    val padPx = with(density) { 34.dp.toPx() }
    val edgeRecipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.Dialog, dark)
    val rimWidthPx = edgeRecipe.shaderRimWidthPx(density.density)
    val rimStrength = edgeRecipe.alpha
    val edgeCutoff = edgeRecipe.cutoffCos()
    val sideShadowAlpha = edgeRecipe.sideShadowAlpha
    val sideShadowWidthPx = with(density) { edgeRecipe.sideShadowWidthDp.dp.toPx() }
    val tintColor = if (dark) FitDarkPalette.DialogTint else Color.White
    val tintAlpha = if (dark) FitDarkPalette.DialogTintAlpha else 0.55f
    val liquidShadowAlpha = if (dark) FitNewDialogGlassLook.shadowAlphaDark else FitNewDialogGlassLook.shadowAlphaLight
    val shadowSpreadPx = with(density) { FitNewDialogGlassLook.shadowRadiusDp.dp.toPx() }
    val shadowOffsetYPx = with(density) { FitNewDialogGlassLook.shadowOffsetYDp.dp.toPx() }
    val sheenStrength = if (dark) FitNewDialogGlassLook.sheenDark else FitNewDialogGlassLook.sheenLight
    val marginPx = with(density) { 16.dp.toPx() }
    val minPanelPx = with(density) { 120.dp.toPx() }
    val verticalMarginPx = with(density) { entry.verticalMargin.toPx() }
    val maxHeightReductionPx = with(density) { entry.maxHeightReduction.toPx() }
    val glassBlurPx = with(density) { FitNewDialogGlassLook.blurDp.dp.toPx() }
    val snapGeom = remember(entry.token) { FloatArray(4) }
    val snapshotBackdrop = remember(windowSnapshot, hostOrigin, entry.token) {
        FitDialogSnapshotBackdrop(windowSnapshot, hostOrigin, snapGeom)
    }

    val frameRef = remember(entry.token) { FloatArray(16) }
    val cachedPanelH = remember(entry.token) { floatArrayOf(0f) }
    val glassGeom = remember(entry.token) { FloatArray(9) }
    val readProgress: () -> Float = { progress() }

    val liquidSurface: Modifier = if (liquid && backdrop != null) {
        Modifier.drawPlainBackdrop(
            backdrop = snapshotBackdrop,
            shape = { RectangleShape },
            effects = {
                vibrancy()
                blur(glassBlurPx)
                runtimeShaderEffect(
                    key = "FitNoteGlassV3DialogLiquid",
                    shaderString = GLASS_V3_DIALOG_SHADER,
                    uniformShaderName = "content"
                ) {
                    val p = readProgress()
                    val g = glassGeom
                    setFloatUniform("coordOffset", glassBlurPx, glassBlurPx)
                    setFloatUniform("bCenter", g[0], g[1])
                    setFloatUniform("bHalf", g[2], g[3])
                    setFloatUniform("bRadius", g[4])
                    setFloatUniform("dCenter", g[5], g[6])
                    setFloatUniform("dRadius", g[7])
                    setFloatUniform("unionK", g[8])
                    setColorUniform("tint", tintColor)
                    setFloatUniform("tintAlpha", tintAlpha)
                    setFloatUniform("sheen", sheenStrength)
                    setFloatUniform("rimWidth", rimWidthPx)
                    setFloatUniform("rimStrength", rimStrength)
                    setFloatUniform("edgeCutoff", edgeCutoff)
                    setFloatUniform("sideShadowAlpha", sideShadowAlpha)
                    setFloatUniform("sideShadowWidth", sideShadowWidthPx)
                    // 投影随收/展进度一起减弱、收窄：V3 展开时会缩成 0.41×按钮大小的水滴再飞回按钮，
                    // 不能让小水滴仍顶着按整块面板尺寸算的投影；p=1 时保持原来的满投影。
                    val shadowT = glassV3Smoothstep(0.09f, 0.68f, p.coerceIn(0f, 1f))
                    setFloatUniform("shadowAlpha", liquidShadowAlpha * shadowT)
                    setFloatUniform("shadowOffset", 0f, shadowOffsetYPx * glassV3Lerp(0.35f, 1f, shadowT))
                    setFloatUniform("shadowSpread", shadowSpreadPx * glassV3Lerp(0.22f, 1f, shadowT))
                    setFloatUniform(
                        "vAlpha",
                        if (closing) glassV3Smoothstep(0f, 0.09f, p.coerceIn(0f, 1f)) else 1f
                    )
                }
            }
        )
    } else Modifier

    val imeBottomPx = WindowInsets.ime.getBottom(density).toFloat()

    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val viewportW = constraints.maxWidth.toFloat()
        val viewportH = constraints.maxHeight.toFloat()
        val imeBottom = imeBottomPx
        val panelW = min(entry.maxWidth.toPx(), viewportW - marginPx * 2f).coerceAtLeast(minPanelPx)
        val usableH = (viewportH - imeBottom).coerceAtLeast(minPanelPx)
        val maxH = (usableH - verticalMarginPx * 2f - maxHeightReductionPx).coerceAtLeast(minPanelPx)
        val panelWInt = panelW.roundToInt().coerceAtLeast(1)
        val maxHInt = maxH.roundToInt().coerceAtLeast(1)
        val cachedH = cachedPanelH[0]

        val contentPlaceable = subcompose("v3-dialog-content") {
            if (showContent) {
                CompositionLocalProvider(LocalFitGlassInsideDialog provides true) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .then(
                                if (blockContentInput) {
                                    Modifier.pointerInput(Unit) {
                                        awaitPointerEventScope {
                                            while (true) {
                                                awaitPointerEvent(PointerEventPass.Initial)
                                                    .changes.forEach { it.consume() }
                                            }
                                        }
                                    }
                                } else Modifier
                            )
                            .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                            // 贴边高光由液态着色器按弹窗配方沿面板轮廓绘制（深浅统一 90° 高光 + 两侧窄阴影），
                            // 不再叠加深色旧版横向内收高光。
                            .graphicsLayer {
                                val ignored = progress()
                                val fr = frameRef
                                val s = fr[5].coerceAtLeast(0.01f)
                                scaleX = s
                                scaleY = s
                                transformOrigin = TransformOrigin.Center
                                translationX = fr[0] - fr[6]
                                translationY = fr[1] - fr[7]
                                alpha = fr[3].coerceIn(0f, 1f)
                                val preCorner = fr[2] / s
                                val pct = (preCorner / fr[8].coerceAtLeast(1f) * 100f)
                                    .roundToInt()
                                    .coerceIn(0, 50)
                                shape = RoundedCornerShape(percent = pct)
                                clip = true
                                val blurPx = fr[4] * densityPx
                                renderEffect = if (blurPx > 0.1f) {
                                    BlurEffect(blurPx, blurPx, TileMode.Clamp)
                                } else {
                                    null
                                }
                            }
                    ) {
                        entry.content?.invoke()
                    }
                }
            } else {
                Box(Modifier.fillMaxWidth())
            }
        }.first().measure(
            if (showContent || cachedH <= 0f) {
                Constraints(
                    minWidth = panelWInt,
                    maxWidth = panelWInt,
                    minHeight = 0,
                    maxHeight = maxHInt
                )
            } else {
                Constraints.fixed(panelWInt, cachedH.roundToInt().coerceAtLeast(1))
            }
        )
        val panelH = if (showContent) {
            contentPlaceable.height.toFloat().also { cachedPanelH[0] = it }
        } else cachedH.coerceAtLeast(1f)
        val panelLeft = (viewportW - panelW) / 2f
        val panelTop = (usableH - panelH) / 2f
        val panelRect = Rect(panelLeft, panelTop, panelLeft + panelW, panelTop + panelH)
        val anchorLocal = Rect(
            entry.anchorWindow.left - hostOrigin.x,
            entry.anchorWindow.top - hostOrigin.y,
            entry.anchorWindow.right - hostOrigin.x,
            entry.anchorWindow.bottom - hostOrigin.y
        )
        val frame = glassV3MorphFrame(
            opened = !closing,
            progress = progress(),
            anchor = anchorLocal,
            panel = panelRect,
            panelCornerPx = panelCornerPx,
            density = densityPx
        )
        val fr = frameRef
        fr[0] = frame.platter.center.x
        fr[1] = frame.platter.center.y
        fr[2] = frame.platterRadius
        fr[3] = frame.contentAlpha
        fr[4] = frame.contentBlurDp
        fr[5] = frame.contentScale
        fr[6] = panelRect.center.x
        fr[7] = panelRect.center.y
        fr[8] = min(panelW, panelH)
        fr[9] = frame.iconAlpha
        fr[10] = frame.iconScale

        val iconRes = entry.iconRes
        val iconSizePx = with(density) { 24.dp.toPx() }
        val iconSizeInt = iconSizePx.roundToInt().coerceAtLeast(1)
        val iconPlaceable = if (iconRes != null) {
            subcompose("v3-dialog-flying-icon") {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val ignored = progress()
                            val f = frameRef
                            alpha = f[9].coerceIn(0f, 1f)
                            scaleX = f[10]
                            scaleY = f[10]
                            transformOrigin = TransformOrigin.Center
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = entry.iconTint ?: colors.onSurface
                    )
                }
            }.first().measure(Constraints.fixed(iconSizeInt, iconSizeInt))
        } else null
        val iconX = (frame.dropletCenter.x - iconSizePx / 2f).roundToInt()
        val iconY = (frame.dropletCenter.y - iconSizePx / 2f).roundToInt()

        if (liquid) {
            val dropLeft = frame.dropletCenter.x - frame.dropletDiameter / 2f
            val dropTop = frame.dropletCenter.y - frame.dropletDiameter / 2f
            val dropRight = frame.dropletCenter.x + frame.dropletDiameter / 2f
            val dropBottom = frame.dropletCenter.y + frame.dropletDiameter / 2f
            val unionLeft = min(frame.platter.left, dropLeft)
            val unionTop = min(frame.platter.top, dropTop)
            val unionRight = max(frame.platter.right, dropRight)
            val unionBottom = max(frame.platter.bottom, dropBottom)
            val pad = padPx + frame.blendPx * 0.25f
            val left = unionLeft - pad
            val top = unionTop - pad
            val right = unionRight + pad
            val bottom = unionBottom + pad
            val boxW = (right - left).roundToInt().coerceAtLeast(1)
            val boxH = (bottom - top).roundToInt().coerceAtLeast(1)
            val g = glassGeom
            g[0] = frame.platter.center.x - left
            g[1] = frame.platter.center.y - top
            g[2] = frame.platter.width / 2f
            g[3] = frame.platter.height / 2f
            g[4] = frame.platterRadius
            g[5] = frame.dropletCenter.x - left
            g[6] = frame.dropletCenter.y - top
            g[7] = frame.dropletDiameter / 2f
            g[8] = frame.blendPx
            snapGeom[0] = left
            snapGeom[1] = top
            snapGeom[2] = g[0]
            snapGeom[3] = g[1]

            val glassPlaceable = subcompose("v3-dialog-glass") {
                Box(Modifier.fillMaxSize().then(liquidSurface))
            }.first().measure(Constraints.fixed(boxW, boxH))
            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(left.roundToInt(), top.roundToInt())
                contentPlaceable.place(panelRect.left.roundToInt(), panelRect.top.roundToInt())
                iconPlaceable?.place(iconX, iconY)
            }
        } else {
            val shape = RoundedCornerShape(with(density) { frame.platterRadius.toDp() })
            val fallback: Modifier = when {
                useGlass && backdrop != null -> Modifier.drawBackdrop(
                    backdrop = backdrop,
                    shape = { shape },
                    effects = {
                        vibrancy()
                        blur(glassBlurPx)
                        lens(
                            refractionHeight = 14.dp.toPx(),
                            refractionAmount = 26.dp.toPx(),
                            depthEffect = true
                        )
                    },
                    highlight = { edgeRecipe.toHighlight() },
                    shadow = {
                        Shadow(
                            radius = FitNewDialogGlassLook.shadowRadiusDp.dp,
                            offset = DpOffset(0.dp, FitNewDialogGlassLook.shadowOffsetYDp.dp),
                            color = Color.Black.copy(
                                alpha = if (dark) FitNewDialogGlassLook.shadowAlphaDark else FitNewDialogGlassLook.shadowAlphaLight
                            )
                        )
                    },
                    innerShadow = {
                        InnerShadow(
                            radius = 8.dp,
                            offset = DpOffset(0.dp, 1.dp),
                            color = Color.White.copy(alpha = if (dark) 0.06f else 0.52f)
                        )
                    },
                    onDrawSurface = {
                        drawRect(
                            if (dark) FitDarkPalette.DialogTint.copy(alpha = FitDarkPalette.DialogTintAlpha)
                            else Color.White.copy(alpha = 0.56f)
                        )
                    }
                )
                staticGlass && !visual.useOpaqueFallback -> Modifier.fitStaticGlassSurface(
                    shape = shape,
                    dark = dark,
                    shadowRadius = FitNewDialogGlassLook.shadowRadiusDp.dp,
                    shadowOffsetY = FitNewDialogGlassLook.shadowOffsetYDp.dp,
                    shadowAlpha = if (dark) FitNewDialogGlassLook.shadowAlphaDark else FitNewDialogGlassLook.shadowAlphaLight
                )
                else -> Modifier.background(colors.surface, shape)
            }
            val glassW = frame.platter.width.roundToInt().coerceAtLeast(1)
            val glassH = frame.platter.height.roundToInt().coerceAtLeast(1)
            val glassPlaceable = subcompose("v3-dialog-glass-fallback") {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = glassV3Smoothstep(0.005f, 0.05f, progress()) }
                        .fitGlassSideLineShadow(shape, edgeRecipe)
                        .then(fallback)
                )
            }.first().measure(Constraints.fixed(glassW, glassH))
            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(
                    (frame.platter.center.x - glassW / 2f).roundToInt(),
                    (frame.platter.center.y - glassH / 2f).roundToInt()
                )
                contentPlaceable.place(panelRect.left.roundToInt(), panelRect.top.roundToInt())
                iconPlaceable?.place(iconX, iconY)
            }
        }
    }
}

private class GlassV3MorphFrame(
    val platter: Rect,
    val platterRadius: Float,
    val dropletCenter: Offset,
    val dropletDiameter: Float,
    val contentAlpha: Float,
    val contentBlurDp: Float,
    val contentScale: Float,
    val iconAlpha: Float,
    val iconScale: Float,
    val blendPx: Float,
)

/** 与调试页 V3 完全一致：按钮→水滴→托盘沿按钮与面板中心的连线飞行，弹簧展开/回收。 */
private fun glassV3MorphFrame(
    opened: Boolean,
    progress: Float,
    anchor: Rect,
    panel: Rect,
    panelCornerPx: Float,
    density: Float
): GlassV3MorphFrame {
    val u = progress.coerceIn(0f, 1f)
    val delta = panel.center - anchor.center
    val distPx = sqrt(delta.x * delta.x + delta.y * delta.y)
    val dir = if (distPx > 0.001f) {
        Offset(delta.x / distPx, delta.y / distPx)
    } else {
        Offset(0f, 1f)
    }
    val distDp = distPx / density.coerceAtLeast(0.001f)
    var platterPush = Offset.Zero
    var dropletPush = Offset.Zero
    val p: Float
    val cornerProgress: Float
    val contentAlpha: Float
    val contentBlurDp: Float
    val iconAlpha: Float
    var blendPx = 0f
    if (opened) {
        val t = u * GlassV3MorphOpenSeconds
        p = glassV3MenuSpring(400f, 0.754f, t)
        cornerProgress = glassV3MenuSpring(324f, 0.75f, max(0f, t - 0.07f))
        val push = (min(1f, distDp / 30f) * 23f + 0.124f * distDp) * density *
            glassV3RiseAndFall(t, 0.098f, 3.3f)
        platterPush = dir * push
        val settled = p.coerceIn(0f, 1f)
        val under = min(1f, settled / 0.25f)
        contentAlpha = glassV3Smoothstep(0.58f, 0.90f, settled)
        contentBlurDp = sqrt(
            (4f * (1f - settled)) * (4f * (1f - settled)) +
                (1.9f * glassV3RiseAndFall(t, 0.069f, 2.1f)) *
                (1.9f * glassV3RiseAndFall(t, 0.069f, 2.1f))
        ).coerceAtMost(8f)
        iconAlpha = 1f - under
        val ramp = 1f - (1f - (t / 0.12f).coerceIn(0f, 1f)).pow(2)
        blendPx = 28f * density * ramp
    } else {
        val t = (1f - u) * GlassV3MorphCloseSeconds
        val ringing = 1f - glassV3Smoothstep(0.4f, 0.5f, t)
        val closure = 1f + (glassV3MenuSpring(165f, 0.8f, t) - 1f) * ringing
        p = 1f - closure
        val cc = closure.coerceIn(0f, 1f)
        cornerProgress = 1f - 0.852f * cc
        val dip = min(0.21f * distDp, 22f) * density * glassV3RiseAndFall(t, 0.072f, 2.4f) * ringing
        val lift = min(0.25f * distDp, 19f) * density * glassV3RiseAndFall(t, 0.176f, 4.9f) * ringing
        platterPush = dir * dip
        dropletPush = dir * (-lift)
        val out = glassV3Smoothstep(0f, 0.1f, t)
        contentAlpha = 1f - out
        contentBlurDp = 8f * out
        iconAlpha = glassV3Lerp(0.2f, 1f, glassV3Smoothstep(0f, 0.47f, t))
        val absorbed = glassV3Smoothstep(0.3f, 0.45f, t)
        blendPx = 28f * density * (t / 0.05f).coerceIn(0f, 1f) * (1f - absorbed)
    }

    val smallScale = 0.41f * min(anchor.width, anchor.height).coerceAtLeast(1f) /
        panel.width.coerceAtLeast(1f)
    val scale = glassV3Lerp(smallScale, 1f, p)
    val height = glassV3Lerp(panel.width, panel.height, p)
    val platterW = max(0f, panel.width * scale)
    val platterH = max(0f, height * scale)
    val center = Offset(
        glassV3Lerp(anchor.center.x, panel.center.x, p) + platterPush.x,
        glassV3Lerp(anchor.center.y, panel.center.y, p) + platterPush.y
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

    val extent = glassV3Lerp(1f, 0.25f, p)
    val inset = max(anchor.width, anchor.height) * 0.25f / 2f + blendPx + 8f * density
    val sunk = Offset(
        glassV3Lerp(anchor.center.x, panel.center.x, 0.25f),
        glassV3Lerp(anchor.center.y, panel.center.y, 0.25f)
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
        glassV3Lerp(anchor.center.x, target.x, p) + dropletPush.x,
        glassV3Lerp(anchor.center.y, target.y, p) + dropletPush.y
    )
    val dropletD = max(0f, min(anchor.width, anchor.height) * extent)
    return GlassV3MorphFrame(
        platter = platter,
        platterRadius = radius.coerceAtLeast(0f),
        dropletCenter = dropletCenter,
        dropletDiameter = dropletD,
        contentAlpha = contentAlpha.coerceIn(0f, 1f),
        contentBlurDp = contentBlurDp,
        contentScale = (platterW / panel.width.coerceAtLeast(1f)).coerceIn(0f, 1.2f),
        iconAlpha = iconAlpha.coerceIn(0f, 1f),
        iconScale = extent.coerceIn(0.2f, 1.2f),
        blendPx = blendPx
    )
}

private fun glassV3MenuSpring(stiffness: Float, ratio: Float, t: Float): Float {
    if (t <= 0f) return 0f
    val w = sqrt(stiffness)
    val zw = ratio * w
    val wd = w * sqrt(1f - ratio * ratio)
    return 1f - exp(-zw * t) * (cos(wd * t) + zw / wd * sin(wd * t))
}

private fun glassV3RiseAndFall(t: Float, peak: Float, sharpness: Float): Float {
    if (t <= 0f) return 0f
    val x = t / peak
    return x.pow(sharpness) * exp(sharpness * (1f - x))
}

private fun glassV3Smoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private fun glassV3Lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

private const val GLASS_V3_DIALOG_SHADER = """
uniform shader content;

uniform float2 coordOffset;

uniform float2 bCenter;
uniform float2 bHalf;
uniform float bRadius;
uniform float2 dCenter;
uniform float dRadius;
uniform float unionK;
layout(color) uniform half4 tint;
uniform float tintAlpha;
uniform float sheen;
uniform float rimWidth;
uniform float rimStrength;
uniform float edgeCutoff;
uniform float sideShadowAlpha;
uniform float sideShadowWidth;
uniform float shadowAlpha;
uniform float2 shadowOffset;
uniform float shadowSpread;
uniform float vAlpha;

float sdRoundBox(float2 p, float2 h, float r) {
    float rr = min(r, min(h.x, h.y));
    float2 q = abs(p) - h + rr;
    return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - rr;
}

float sdLiquid(float2 p) {
    float a = sdRoundBox(p - bCenter, bHalf, bRadius);
    float b = length(p - dCenter) - dRadius;
    if (unionK <= 0.001) {
        return min(a, b);
    }
    float h = max(unionK - abs(a - b), 0.0) / unionK;
    return min(a, b) - h * h * unionK * 0.25;
}

half4 main(float2 coord) {
    coord -= coordOffset;
    float d = sdLiquid(coord);
    float mask = 1.0 - smoothstep(-0.75, 0.75, d);
    float rimW = max(rimWidth, 0.001);
    float rim = 1.0 - smoothstep(0.0, rimW, abs(d + rimW * 0.45));
    float e = 1.25;
    float gx = sdLiquid(coord + float2(e, 0.0)) - sdLiquid(coord - float2(e, 0.0));
    float gy = sdLiquid(coord + float2(0.0, e)) - sdLiquid(coord - float2(0.0, e));
    float2 n = float2(gx, gy);
    float nl = length(n);
    if (nl > 0.0001) n = n / nl;
    // 顶灯几何法线衰减（与按键/下拉菜单同一套：顶底边亮，圆角按高光张角渐弱，左右侧边归零）
    float ndl = abs(n.y);
    float litT = clamp((ndl - edgeCutoff) / max(1.0 - edgeCutoff, 0.0001), 0.0, 1.0);
    float lit = litT * litT * (3.0 - 2.0 * litT);
    half4 c = content.eval(coord);
    float3 src = float3(c.r, c.g, c.b);
    float3 tintRgb = float3(tint.r, tint.g, tint.b);
    float3 glass = mix(src, tintRgb, tintAlpha);
    float sheenT = clamp(
        1.0 - (coord.y - (bCenter.y - bHalf.y)) / max(1.1 * bHalf.y, 1.0),
        0.0, 1.0
    );
    glass = glass + float3(1.0, 1.0, 1.0) * (sheen * sheenT);
    glass = glass + float3(1.0, 1.0, 1.0) * (rim * rimStrength * lit);
    float ds = sdLiquid(coord - shadowOffset);
    float shadow = (1.0 - smoothstep(-shadowSpread * 0.25, shadowSpread, ds)) * shadowAlpha * vAlpha;
    float ga = mask * vAlpha;
    // 两侧窄线阴影：沿面板左右外沿贴一条很窄的黑影，向中间按横向衰减消失
    float sideU = (coord.x - (bCenter.x - bHalf.x)) / max(2.0 * bHalf.x, 1.0);
    float fadeU = clamp(min(bHalf.y * 0.30, bHalf.x * 0.44) / max(2.0 * bHalf.x, 1.0), 0.001, 0.5);
    float sideW = clamp((1.0 - smoothstep(0.0, fadeU, sideU)) + smoothstep(1.0 - fadeU, 1.0, sideU), 0.0, 1.0);
    float sideBand = 1.0 - smoothstep(0.0, max(sideShadowWidth, 0.001), d);
    float sideShadow = sideW * sideBand * sideShadowAlpha * vAlpha;
    float sa = clamp(clamp(shadow, 0.0, 1.0) + sideShadow, 0.0, 1.0) * (1.0 - ga);
    float outA = clamp(ga + sa, 0.0, 1.0);
    float3 outRgb = glass * ga;
    return half4(outRgb.r, outRgb.g, outRgb.b, outA);
}
"""
