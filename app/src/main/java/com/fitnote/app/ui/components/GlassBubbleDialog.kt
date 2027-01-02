package com.fitnote.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur as composeBlur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.lerp
import com.fitnote.app.R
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
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * 弹窗改版第二版（按钮变弹窗）：
 * 圆形玻璃按钮点一下 → 按钮本体从原位起飞、边平滑移向弹窗落点边展开 → 落定成居中的圆角玻璃弹窗；
 * 飞行期间原按钮位置保持空白；内容在接近落点时由糊变清展开。收起是完全逆过程，回到原位并还原按钮。
 */
@Stable
class GlassBubbleDialogHostState {
    internal class Entry(val token: Any) {
        var anchorWindow by mutableStateOf(Rect.Zero)
        var maxWidth by mutableStateOf(312.dp)
        var maxHeightReduction by mutableStateOf(0.dp)
        var verticalMargin by mutableStateOf(16.dp)
        var panelCornerRadius by mutableStateOf(28.dp)
        var anchorCornerRadius by mutableStateOf<Dp?>(null)
        var anchorHole by mutableStateOf(true)
        var iconTint by mutableStateOf<Color?>(null)
        var content by mutableStateOf<(@Composable () -> Unit)?>(null)
        var title by mutableStateOf("")
        var message by mutableStateOf<String?>(null)
        var iconRes by mutableStateOf<Int?>(R.drawable.ic_delete)
        var cancelLabel by mutableStateOf("取消")
        var confirmLabel by mutableStateOf("删除")
        var confirmDestructive by mutableStateOf(true)
        var onConfirm by mutableStateOf<() -> Unit>({})
        var onDismissRequest by mutableStateOf<() -> Unit>({})
    }

    internal var entry by mutableStateOf<Entry?>(null)
        private set
    internal var visible by mutableStateOf(false)
        private set

    /** 收起动画快回到按钮原位时为 true：让真实按钮提前显示出来，与淡出的气泡交接。 */
    internal var landed by mutableStateOf(false)
        internal set

    /** 弹窗是否仍在显示或播放收起动画；调用方据此保持触发按钮隐藏，直到收起回到原位。 */
    val isActive: Boolean
        get() = entry != null

    fun show(
        token: Any,
        anchorWindow: Rect,
        maxWidth: Dp,
        title: String,
        message: String?,
        iconRes: Int?,
        cancelLabel: String,
        confirmLabel: String,
        confirmDestructive: Boolean,
        onConfirm: () -> Unit,
        onDismissRequest: () -> Unit,
        maxHeightReduction: Dp = 0.dp,
        verticalMargin: Dp = 16.dp,
        panelCornerRadius: Dp = 28.dp,
        anchorCornerRadius: Dp? = null,
        anchorHole: Boolean = true,
        iconTint: Color? = null,
        content: (@Composable () -> Unit)? = null,
    ) {
        val e = entry?.takeIf { it.token === token } ?: Entry(token)
        e.anchorWindow = anchorWindow
        e.maxWidth = maxWidth
        e.maxHeightReduction = maxHeightReduction
        e.verticalMargin = verticalMargin
        e.panelCornerRadius = panelCornerRadius
        e.anchorCornerRadius = anchorCornerRadius
        e.anchorHole = anchorHole
        e.iconTint = iconTint
        e.content = content
        e.title = title
        e.message = message
        e.iconRes = iconRes
        e.cancelLabel = cancelLabel
        e.confirmLabel = confirmLabel
        e.confirmDestructive = confirmDestructive
        e.onConfirm = onConfirm
        e.onDismissRequest = onDismissRequest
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
fun rememberGlassBubbleDialogHostState(): GlassBubbleDialogHostState = remember { GlassBubbleDialogHostState() }

val LocalGlassBubbleDialog = compositionLocalOf<GlassBubbleDialogHostState?> { null }

@Composable
fun GlassBubbleDialog(
    visible: Boolean,
    sourceBounds: Rect,
    onDismissRequest: () -> Unit,
    title: String = "",
    message: String? = null,
    iconRes: Int? = R.drawable.ic_delete,
    cancelLabel: String = "取消",
    confirmLabel: String = "删除",
    confirmDestructive: Boolean = true,
    onConfirm: () -> Unit = {},
    maxWidth: Dp = 312.dp,
    maxHeightReduction: Dp = 0.dp,
    verticalMargin: Dp = 16.dp,
    panelCornerRadius: Dp = 28.dp,
    anchorCornerRadius: Dp? = null,
    anchorHole: Boolean = true,
    iconTint: Color? = null,
    content: (@Composable () -> Unit)? = null,
) {
    val host = LocalGlassBubbleDialog.current
    if (host == null) {
        GlassDialog(
            visible = visible,
            onDismissRequest = onDismissRequest,
            maxWidth = maxWidth,
            maxHeightReduction = maxHeightReduction
        ) {
            if (content != null) {
                content()
            } else {
                BubbleDialogBody(
                    title = title,
                    message = message,
                    iconRes = iconRes,
                    cancelLabel = cancelLabel,
                    confirmLabel = confirmLabel,
                    confirmDestructive = confirmDestructive,
                    reveal = { if (visible) 1f else 0f },
                    onCancel = onDismissRequest,
                    onConfirm = {
                        onConfirm()
                        onDismissRequest()
                    }
                )
            }
        }
        return
    }
    val token = remember { Any() }
    val latestDismiss by rememberUpdatedState(onDismissRequest)
    val latestConfirm by rememberUpdatedState(onConfirm)
    val latestContent by rememberUpdatedState(content)
    if (visible) {
        SideEffect {
            host.show(
                token = token,
                anchorWindow = sourceBounds,
                maxWidth = maxWidth,
                title = title,
                message = message,
                iconRes = iconRes,
                cancelLabel = cancelLabel,
                confirmLabel = confirmLabel,
                confirmDestructive = confirmDestructive,
                onConfirm = { latestConfirm() },
                onDismissRequest = { latestDismiss() },
                maxHeightReduction = maxHeightReduction,
                verticalMargin = verticalMargin,
                panelCornerRadius = panelCornerRadius,
                anchorCornerRadius = anchorCornerRadius,
                anchorHole = anchorHole,
                iconTint = iconTint,
                content = latestContent?.let { l -> { l() } }
            )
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
fun GlassBubbleDialogHost(state: GlassBubbleDialogHostState, modifier: Modifier = Modifier) {
    val entry = state.entry ?: return
    val motion = LocalMotionEnabled.current
    val visible = state.visible
    val density = LocalDensity.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f

    // 单程约 260~340ms，柔和顺滑、几乎不回弹。
    val openSpec = remember {
        spring(dampingRatio = 0.82f, stiffness = 185f, visibilityThreshold = 0.0005f)
    }
    val closeSpec = remember {
        spring(dampingRatio = 0.88f, stiffness = 185f, visibilityThreshold = 0.0005f)
    }
    val progress = remember(entry.token) { Animatable(0f) }
    LaunchedEffect(visible, motion, entry.token) {
        if (!motion) {
            progress.snapTo(if (visible) 1f else 0f)
            if (!visible) state.clear(entry.token)
        } else if (visible) {
            progress.animateTo(1f, openSpec)
        } else {
            val landingJob = launch {
                snapshotFlow { progress.value < 0.10f }.collect { near -> state.landed = near }
            }
            progress.animateTo(0f, closeSpec)
            landingJob.cancel()
            state.clear(entry.token)
        }
    }

    // 收起后半段内容透明度已归零，但弹簧还在回原位；此时卸载可点击内容，避免点到看不见的弹窗按钮。
    // 阈值与内容 alpha 的 0.58 对齐。
    val contentActive by remember(entry.token, progress) {
        derivedStateOf { state.visible || progress.value > 0.58f }
    }

    // 只有真正展开态才拦截返回键：收起动画播放期间（visible=false）返回键要正常给页面用。
    BackHandler(enabled = visible) { state.dismissFromHost() }

    var hostOrigin by remember { mutableStateOf(Offset.Zero) }
    val scrimTarget = if (dark) 0.45f else 0.28f
    Box(
        modifier
            .fillMaxSize()
            .semantics { dialog() }
            .onGloballyPositioned { hostOrigin = it.positionInWindow() }
    ) {
        // 暗幕只负责视觉，不再整屏吞点击：展开时只在按钮四周铺可点区域（按钮原位的点击目标留洞），
        // 收起动画期间完全放行触摸，这样展开中/收起途中都能继续点原位，实现高频重播/打断。
        Box(
            Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = scrimTarget * bubbleSmoothstep(0.04f, 0.60f, progress.value)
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
                // 触发器弹窗也随之消失（例如「我的」菜单里的行跳到子弹窗）时不再留洞，
                // 否则点到原位置会穿透到底下页面误触；整屏点击都算点外部关闭。
                Rect.Zero
            }
            OutsideTapScrim(
                anchorLocal = anchorLocal,
                onClick = { state.dismissFromHost() }
            )
        }
        BubbleDialogLayer(
            entry = entry,
            hostOrigin = hostOrigin,
            progress = { progress.value },
            closing = !visible,
            showContent = contentActive,
            blockContentInput = !visible
        )
        // 收起动画期间在弹窗之上铺一层透明拦截：除了原位触发按钮的洞，其它位置的点击全部吞掉，
        // 既不会点到正在缩回的弹窗内容，也不会穿透到弹窗下面的页面控件；按钮洞仍可立刻再次点开（高频重播）。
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
                // 触发器本身也随之隐藏/不可点（如菜单行弹子弹窗），收起时整屏吞点击，避免穿透误触。
                Rect.Zero
            }
            OutsideTapScrim(
                anchorLocal = anchorLocal,
                onClick = {}
            )
        }
    }
}

@Composable
private fun BubbleDialogLayer(
    entry: GlassBubbleDialogHostState.Entry,
    hostOrigin: Offset,
    progress: () -> Float,
    closing: Boolean = false,
    showContent: Boolean = true,
    blockContentInput: Boolean = false
) {
    val density = LocalDensity.current
    val colors = MaterialTheme.colorScheme
    val visual = LocalVisualEffects.current
    val staticGlass = LocalStaticGlassStyle.current
    val backdrop = LocalGlassBackdrop.current
    val dark = colors.background.luminance() < 0.5f
    val shaderSupported = remember { isRuntimeShaderSupported() }
    val liquid = backdrop != null && !visual.useOpaqueFallback && shaderSupported && !staticGlass
    val useGlass = backdrop != null && !visual.useOpaqueFallback

    val morphRef = remember(entry.token) { FloatArray(8) } // cx, cy, w, h, panelCx, panelW, panelH, panelCy
    val cachedPanelH = remember(entry.token) { floatArrayOf(0f) }
    val liquidGeom = remember(entry.token) { FloatArray(5) } // bCenter xy, bHalf xy, bRadius
    val panelCornerPx = with(density) { entry.panelCornerRadius.toPx() }
    val anchorCornerPx = entry.anchorCornerRadius?.let { with(density) { it.toPx() } }
    val padPx = with(density) { 34.dp.toPx() }
    val edgeRecipe = FitGlassEdgeRecipes.of(FitGlassEdgeKind.Dialog, dark)
    val rimWidthPx = edgeRecipe.shaderRimWidthPx(density.density)
    val rimStrength = edgeRecipe.alpha
    val edgeCutoff = edgeRecipe.cutoffCos()
    val sideShadowAlpha = edgeRecipe.sideShadowAlpha
    val sideShadowWidthPx = with(density) { edgeRecipe.sideShadowWidthDp.dp.toPx() }
    val tintColor = if (dark) FitDarkPalette.DialogTint else Color.White
    val tintAlpha = if (dark) FitDarkPalette.DialogTintAlpha else 0.55f
    val liquidShadowAlpha = if (dark) FitGlassDialogShadow.ALPHA_DARK else FitGlassDialogShadow.ALPHA_LIGHT
    val shadowSpreadPx = with(density) { FitGlassDialogShadow.RADIUS_DP.dp.toPx() }
    val shadowOffsetYPx = with(density) { FitGlassDialogShadow.OFFSET_Y_DP.dp.toPx() }
    val marginPx = with(density) { 16.dp.toPx() }
    val verticalMarginPx = with(density) { entry.verticalMargin.toPx() }
    val maxHeightReductionPx = with(density) { entry.maxHeightReduction.toPx() }
    // kyant drawPlainBackdrop 会按 blur 半径外扩绘制层，AGSL coord 原点带 (blur,blur) 偏移，需传入并在着色器扣掉
    val glassBlurPx = with(density) { 4.dp.toPx() }

    val liquidSurface: Modifier = if (liquid && backdrop != null) {
        Modifier.drawPlainBackdrop(
            backdrop = backdrop,
            shape = { RectangleShape },
            effects = {
                vibrancy()
                blur(glassBlurPx)
                runtimeShaderEffect(
                    key = "FitNoteGlassBubbleDialogLiquid",
                    shaderString = GLASS_BUBBLE_DIALOG_SHADER,
                    uniformShaderName = "content"
                ) {
                    progress()
                    val g = liquidGeom
                    setFloatUniform("coordOffset", glassBlurPx, glassBlurPx)
                    setFloatUniform("bCenter", g[0], g[1])
                    setFloatUniform("bHalf", g[2], g[3])
                    setFloatUniform("bRadius", g[4])
                    setColorUniform("tint", tintColor)
                    setFloatUniform("tintAlpha", tintAlpha)
                    setFloatUniform("rimWidth", rimWidthPx)
                    setFloatUniform("rimStrength", rimStrength)
                    setFloatUniform("edgeCutoff", edgeCutoff)
                    setFloatUniform("sideShadowAlpha", sideShadowAlpha)
                    setFloatUniform("sideShadowWidth", sideShadowWidthPx)
                    setFloatUniform("shadowAlpha", liquidShadowAlpha)
                    setFloatUniform("shadowOffset", 0f, shadowOffsetYPx)
                    setFloatUniform("shadowSpread", shadowSpreadPx)
                    // 收起快落回原位时淡出，和提前显示的真实按钮交叉，避免先亮一下再恢复
                    setFloatUniform("vAlpha", if (closing) bubbleSmoothstep(0.0f, 0.09f, progress().coerceIn(0f, 1f)) else 1f)
                }
            }
        )
    } else Modifier

    SubcomposeLayout(Modifier.fillMaxSize()) { constraints ->
        val viewportW = constraints.maxWidth.toFloat()
        val viewportH = constraints.maxHeight.toFloat()
        val panelW = min(entry.maxWidth.toPx(), viewportW - marginPx * 2f).coerceAtLeast(120.dp.toPx())
        val maxH = (viewportH - verticalMarginPx * 2f - maxHeightReductionPx).coerceAtLeast(120.dp.toPx())

        val rawP = progress().coerceAtLeast(0f)
        val cachedH = cachedPanelH[0]
        val contentPlaceable = subcompose("bubble-dialog-content", {
            if (showContent) {
                CompositionLocalProvider(LocalFitGlassInsideDialog provides true) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .then(
                            if (blockContentInput) {
                                // 收起动画一开始就吞掉所有触摸，避免缩回途中点到正在消失的弹窗按钮/内容。
                                Modifier.pointerInput(Unit) {
                                    awaitPointerEventScope {
                                        while (true) {
                                            awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                                        }
                                    }
                                }
                            } else Modifier
                        )
                        .pointerInput(Unit) { detectTapGestures(onTap = {}) }
                        // 贴边高光由液态着色器按弹窗配方沿面板轮廓绘制（深浅统一 90° 高光 + 两侧窄阴影）
                        .graphicsLayer {
                            val p = progress()
                            val t = p.coerceIn(0f, 1f)
                            val f = morphRef
                            val frameW = f[2].coerceAtLeast(1f)
                            val frameH = f[3].coerceAtLeast(1f)
                            val panelWf = f[5].coerceAtLeast(1f)
                            val panelHf = f[6].coerceAtLeast(1f)
                            alpha = bubbleSmoothstep(0.58f, 0.90f, t)
                            val decompress = bubbleSmoothstep(0.54f, 0.96f, t)
                            val sx = frameW / panelWf
                            val sy = frameH / panelHf * lerp(0.72f, 1f, decompress)
                            scaleX = sx
                            scaleY = sy
                            transformOrigin = TransformOrigin.Center
                            translationX = f[0] - f[4]
                            translationY = f[1] - f[7]
                            clip = true
                            shape = RoundedCornerShape(
                                percent = lerp(50f, 12f, bubbleSmoothstep(0.50f, 0.94f, t)).roundToInt()
                            )
                        }
                ) {
                    if (entry.content != null) {
                        entry.content?.invoke()
                    } else {
                        BubbleDialogBody(
                            title = entry.title,
                            message = entry.message,
                            iconRes = entry.iconRes,
                            cancelLabel = entry.cancelLabel,
                            confirmLabel = entry.confirmLabel,
                            confirmDestructive = entry.confirmDestructive,
                            reveal = { progress() },
                            onCancel = {
                                entry.onDismissRequest.invoke()
                            },
                            onConfirm = {
                                entry.onConfirm.invoke()
                                entry.onDismissRequest.invoke()
                            }
                        )
                    }
                }
                }
            } else {
                // 内容已完全透明但弹簧还在收尾：空占位保留高度，不挂任何可点击/触控节点，
                // 点击会落到原位置的触发按钮上，而不是看不见的弹窗内容。
                Box(Modifier.fillMaxWidth())
            }
        }).first().measure(
            if (showContent || cachedH <= 0f) {
                Constraints(
                    minWidth = panelW.toInt().coerceAtLeast(1),
                    maxWidth = panelW.toInt().coerceAtLeast(1),
                    minHeight = 0,
                    maxHeight = maxH.toInt().coerceAtLeast(1)
                )
            } else {
                Constraints.fixed(panelW.toInt().coerceAtLeast(1), cachedH.roundToInt().coerceAtLeast(1))
            }
        )
        val panelH = if (showContent) {
            contentPlaceable.height.toFloat().also { cachedPanelH[0] = it }
        } else cachedH.coerceAtLeast(1f)
        val pos = Offset((viewportW - panelW) / 2f, (viewportH - panelH) / 2f)
        val panelRect = Rect(pos.x, pos.y, pos.x + panelW, pos.y + panelH)
        val anchorLocal = Rect(
            entry.anchorWindow.left - hostOrigin.x,
            entry.anchorWindow.top - hostOrigin.y,
            entry.anchorWindow.right - hostOrigin.x,
            entry.anchorWindow.bottom - hostOrigin.y
        )
        val frame = glassBubbleMorphFrame(
            anchor = anchorLocal,
            panel = panelRect,
            panelCornerPx = panelCornerPx,
            anchorCornerPx = anchorCornerPx,
            progress = rawP,
            density = density.density
        )
        val frameRect = Rect(
            frame.cx - frame.halfW,
            frame.cy - frame.halfH,
            frame.cx + frame.halfW,
            frame.cy + frame.halfH
        )
        morphRef[0] = frame.cx
        morphRef[1] = frame.cy
        morphRef[2] = frame.halfW * 2f
        morphRef[3] = frame.halfH * 2f
        morphRef[4] = panelRect.center.x
        morphRef[5] = panelW
        morphRef[6] = panelH
        morphRef[7] = panelRect.center.y

        // 飞行期间保留原按钮里的图标，落定前淡出，让「按钮本体变成弹窗」更直观。
        val buttonD = min(anchorLocal.width, anchorLocal.height).coerceAtLeast(1f)
        val iconSizePx = (buttonD * 0.44f).coerceAtLeast(1f)
        val iconRes = entry.iconRes
        val iconPlaceable = if (iconRes != null) {
            subcompose("bubble-dialog-flying-icon", {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            val t = rawP.coerceIn(0f, 1f)
                            alpha = 1f - bubbleSmoothstep(0.16f, 0.46f, t)
                            val s = lerp(1f, 1.35f, bubbleSmoothstep(0.06f, 0.46f, t))
                            scaleX = s
                            scaleY = s
                            transformOrigin = TransformOrigin.Center
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(iconRes),
                        contentDescription = null,
                        tint = entry.iconTint ?: colors.error,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }).first().measure(Constraints.fixed(iconSizePx.roundToInt().coerceAtLeast(1), iconSizePx.roundToInt().coerceAtLeast(1)))
        } else null

        if (liquid) {
            val left = frameRect.left - padPx
            val top = frameRect.top - padPx
            val right = frameRect.right + padPx
            val bottom = frameRect.bottom + padPx
            val boxW = (right - left).roundToInt().coerceAtLeast(1)
            val boxH = (bottom - top).roundToInt().coerceAtLeast(1)
            val g = liquidGeom
            g[0] = frame.cx - left
            g[1] = frame.cy - top
            g[2] = frame.halfW
            g[3] = frame.halfH
            g[4] = frame.radiusPx
            val glassPlaceable = subcompose("bubble-dialog-glass", {
                Box(Modifier.fillMaxSize().then(liquidSurface))
            }).first().measure(Constraints.fixed(boxW, boxH))
            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place(left.roundToInt(), top.roundToInt())
                contentPlaceable.place(pos.x.roundToInt(), pos.y.roundToInt())
                iconPlaceable?.place(
                    (frame.cx - iconSizePx / 2f).roundToInt(),
                    (frame.cy - iconSizePx / 2f).roundToInt()
                )
            }
        } else {
            val shape = RoundedCornerShape(with(density) { frame.radiusPx.toDp() })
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
                            radius = FitGlassDialogShadow.RADIUS_DP.dp,
                            offset = DpOffset(0.dp, FitGlassDialogShadow.OFFSET_Y_DP.dp),
                            color = Color.Black.copy(alpha = if (dark) FitGlassDialogShadow.ALPHA_DARK else FitGlassDialogShadow.ALPHA_LIGHT)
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
                        drawRect(if (dark) FitDarkPalette.DialogTint.copy(alpha = FitDarkPalette.DialogTintAlpha) else Color.White.copy(alpha = 0.56f))
                    }
                )
                staticGlass && !visual.useOpaqueFallback -> Modifier.fitStaticGlassSurface(
                    shape = shape,
                    dark = dark,
                    shadowRadius = FitGlassDialogShadow.RADIUS_DP.dp,
                    shadowOffsetY = FitGlassDialogShadow.OFFSET_Y_DP.dp,
                    shadowAlpha = if (dark) FitGlassDialogShadow.ALPHA_DARK else FitGlassDialogShadow.ALPHA_LIGHT
                )
                else -> Modifier.background(colors.surface, shape)
            }
            val glassW = (frame.halfW * 2f).roundToInt().coerceAtLeast(1)
            val glassH = (frame.halfH * 2f).roundToInt().coerceAtLeast(1)
            val glassPlaceable = subcompose("bubble-dialog-glass", {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = bubbleSmoothstep(0.005f, 0.05f, rawP) }
                        .fitGlassSideLineShadow(shape, edgeRecipe)
                        .then(fallback)
                )
            }).first().measure(Constraints.fixed(glassW, glassH))
            layout(constraints.maxWidth, constraints.maxHeight) {
                glassPlaceable.place((frame.cx - frame.halfW).roundToInt(), (frame.cy - frame.halfH).roundToInt())
                contentPlaceable.place(pos.x.roundToInt(), pos.y.roundToInt())
                iconPlaceable?.place(
                    (frame.cx - iconSizePx / 2f).roundToInt(),
                    (frame.cy - iconSizePx / 2f).roundToInt()
                )
            }
        }
    }
}

@Composable
private fun BubbleDialogBody(
    title: String,
    message: String?,
    iconRes: Int?,
    cancelLabel: String,
    confirmLabel: String,
    confirmDestructive: Boolean,
    reveal: () -> Float,
    onCancel: () -> Unit,
    onConfirm: () -> Unit,
) {
    val colors = MaterialTheme.colorScheme
    val r = reveal().coerceIn(0f, 1f)
    val iconReveal = bubbleSmoothstep(0.60f, 0.80f, r)
    val titleReveal = bubbleSmoothstep(0.64f, 0.86f, r)
    val msgReveal = bubbleSmoothstep(0.68f, 0.90f, r)
    val actionReveal = bubbleSmoothstep(0.74f, 0.96f, r)
    val rowGap = (2f + 8f * bubbleSmoothstep(0.60f, 0.94f, r)).dp
    val iconBlur = lerp(14f, 0f, iconReveal)
    val textBlur = lerp(18f, 0f, titleReveal)
    val msgBlur = lerp(16f, 0f, msgReveal)
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(rowGap)
    ) {
        if (iconRes != null) {
            Box(
                Modifier
                    .size(56.dp)
                    .graphicsLayer {
                        alpha = iconReveal
                        val s = lerp(0.58f, 1f, iconReveal)
                        scaleX = s
                        scaleY = s
                    }
                    .clip(CircleShape)
                    .background(colors.error.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(iconRes),
                    contentDescription = null,
                    tint = colors.error,
                    modifier = Modifier
                        .size(26.dp)
                        .then(if (iconBlur > 0.25f) Modifier.composeBlur(iconBlur.dp) else Modifier)
                )
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = colors.onSurface,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .graphicsLayer { alpha = titleReveal }
                .then(if (textBlur > 0.25f) Modifier.composeBlur(textBlur.dp) else Modifier)
        )
        if (!message.isNullOrBlank()) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .graphicsLayer { alpha = msgReveal }
                    .then(if (msgBlur > 0.25f) Modifier.composeBlur(msgBlur.dp) else Modifier)
            )
        }
        Row(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .graphicsLayer { alpha = actionReveal },
            horizontalArrangement = Arrangement.spacedBy((2f + 8f * actionReveal).dp)
        ) {
            LiquidGlassButton(
                text = cancelLabel,
                onClick = onCancel,
                compact = true,
                modifier = Modifier.weight(1f)
            )
            LiquidGlassButton(
                text = confirmLabel,
                onClick = onConfirm,
                tint = if (confirmDestructive) colors.error else colors.primary,
                compact = true,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

private fun bubbleSmoothstep(edge0: Float, edge1: Float, x: Float): Float {
    val t = ((x - edge0) / (edge1 - edge0)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class BubbleFrame(
    val cx: Float,
    val cy: Float,
    val halfW: Float,
    val halfH: Float,
    val radiusPx: Float,
)

/**
 * 第二版弹窗几何（按钮变弹窗）：
 * - t=0：与真实圆形按钮完全重合（同圆心、同直径、圆角为半径）；
 * - 飞行途中：圆心平滑移向弹窗落点，宽高同步从按钮直径展开到弹窗宽高，圆角从圆形过渡到面板圆角；
 * - raw > 1：弹簧极小过冲后回落收稳。
 */
private fun glassBubbleMorphFrame(
    anchor: Rect,
    panel: Rect,
    panelCornerPx: Float,
    anchorCornerPx: Float?,
    progress: Float,
    density: Float,
): BubbleFrame {
    val raw = progress.coerceIn(0f, 1.12f)
    val t = raw.coerceIn(0f, 1f)
    val over = if (raw > 1f) 1f + (raw - 1f) * 0.16f else 1f

    // 圆形按钮沿用「同圆同尺寸」起点；矩形/胶囊触发器（如菜单行）则从自身矩形与圆角出发，
    // 这样按钮变弹窗 / 菜单行变弹窗都能与触发物严丝合缝，不再强行压成圆形造成错位。
    val startW: Float
    val startH: Float
    val startCorner: Float
    if (anchorCornerPx != null) {
        startW = anchor.width.coerceAtLeast(1f)
        startH = anchor.height.coerceAtLeast(1f)
        startCorner = min(anchorCornerPx, min(startW, startH) / 2f)
    } else {
        val buttonD = min(anchor.width, anchor.height).coerceAtLeast(1f)
        startW = buttonD
        startH = buttonD
        startCorner = buttonD / 2f
    }

    // 起点先保持和触发物完全重合一小会儿再出发；随后整段平滑移动并同步展开，
    // 前半段保持全圆/胶囊液滴轮廓，接近落点才收成圆角矩形，避免一出发就变成圆角方块显错位。
    val move = bubbleSmoothstep(0.06f, 0.94f, t)
    val grow = bubbleSmoothstep(0.08f, 0.98f, t)
    val cx = lerp(anchor.center.x, panel.center.x, move)
    // 飞行途中轻微向上拱起一点，再落回弹窗中心（只拱 2dp，避免刚离手就像跑偏）。
    val arc = sin(PI.toFloat() * move) * 2f * density
    val cy = lerp(anchor.center.y, panel.center.y, move) - arc

    val w = lerp(startW, panel.width * over, grow)
    val h = lerp(startH, panel.height * over, grow)
    val halfW = (w / 2f).coerceAtLeast(1f)
    val halfH = (h / 2f).coerceAtLeast(1f)
    val cornerT = bubbleSmoothstep(0.46f, 0.96f, t)
    val fullRound = min(halfW, halfH)
    val targetCorner = min(panelCornerPx * over, fullRound)
    val radius = lerp(startCorner, targetCorner, cornerT).coerceAtMost(fullRound)
    return BubbleFrame(cx, cy, halfW, halfH, radius)
}

/**
 * 第二版弹窗专用液态玻璃着色器：在通用「挖空按钮 + 圆角面板」融合场基础上，
 * 支持把 B 形状从圆角矩形混合成带波浪/内凹的拉伸液滴轮廓（blobness/wobble/concave/phase）。
 */
internal const val GLASS_BUBBLE_DIALOG_SHADER = """
uniform shader content;

uniform float2 coordOffset;

uniform float2 bCenter;
uniform float2 bHalf;
uniform float bRadius;
layout(color) uniform half4 tint;
uniform float tintAlpha;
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

float sdB(float2 p) {
    return sdRoundBox(p - bCenter, bHalf, bRadius);
}

half4 main(float2 coord) {
    coord -= coordOffset;
    float d = sdB(coord);
    float mask = 1.0 - smoothstep(-0.75, 0.75, d);
    float rimW = max(rimWidth, 0.001);
    float rim = 1.0 - smoothstep(0.0, rimW, abs(d + rimW * 0.45));
    float e = 1.25;
    float gx = sdB(coord + float2(e, 0.0)) - sdB(coord - float2(e, 0.0));
    float gy = sdB(coord + float2(0.0, e)) - sdB(coord - float2(0.0, e));
    float2 n = float2(gx, gy);
    float nl = length(n);
    if (nl > 0.0001) n = n / nl;
    float ndl = abs(n.y);
    float litT = clamp((ndl - edgeCutoff) / max(1.0 - edgeCutoff, 0.0001), 0.0, 1.0);
    float lit = litT * litT * (3.0 - 2.0 * litT);
    half4 c = content.eval(coord);
    float3 src = float3(c.r, c.g, c.b);
    float3 tintRgb = float3(tint.r, tint.g, tint.b);
    float3 glass = mix(src, tintRgb, tintAlpha);
    glass = glass + float3(1.0, 1.0, 1.0) * (rim * rimStrength * lit);
    float ds = sdB(coord - shadowOffset);
    float shadow = (1.0 - smoothstep(-shadowSpread * 0.25, shadowSpread, ds)) * shadowAlpha * vAlpha;
    float ga = mask * vAlpha;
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
