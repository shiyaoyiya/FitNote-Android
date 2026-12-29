package com.fitnote.app.ui.components

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.paint
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import androidx.compose.ui.util.lerp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow
import com.kyant.shapes.Capsule
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.sign

data class LiquidTab(val target: String, val label: String, val iconRes: Int? = null)

/**
 * 底部导航栏 — 内部实现按 Kyant0 Backdrop Catalog 的 `LiquidBottomTabs` / `LiquidBottomTab` 原样搬运：
 * - 玻璃底板：capsule、vibrancy + blur 8dp + lens(24dp, 24dp)，容器色保持 Catalog 的 #FAFAFA 40% / #121212 40%；
 * - 按压整条缩放 1 + 16dp/宽度、选中药丸按压 78/56 放大、拖动跟手高光、横向拖动切 tab 时整条反向偏移；
 * - 药丸折射出选中 tab 的图标与文字，强调色换成 FitNote 主题主色（MaterialTheme.colorScheme.primary）；
 * - tab 内容为 28dp 图标 + 12sp 文案。玻璃不可用 / 关闭背景采样时回落到不透明胶囊样式。
 *
 * 性能说明：三层玻璃画面放在独立的 [BottomBarGlass] 子组合里，并且它收到的所有参数都是
 * remember 下来的同一实例。切换 tab 时 selectedIndex 变化只会重组外层壳，子组合被跳过，
 * 不会重建 drawBackdrop 的 ModifierNode（backdrop 库里的 ShapeProvider 没有 equals，
 * 每次重建都会让 DrawBackdropElement 判定参数变化、重新创建整条 RenderEffect 链并作废绘制缓存，
 * 这正是之前每次点底栏都掉好几帧的原因）。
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
    dark: Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f,
    /**
     * 可选：外部驱动的药丸位置（小数下标，如 0.4 表示在 0 号与 1 号之间 40%）。
     * 传入非空 State 的页面（FitNoteRoot）在顶部五页轻推期间会把药丸位置与页面滑动进度绑定，
     * 保证药丸与画面同速同步到达；值为 null 时照旧走内部弹簧/拖拽动画。
     */
    pillPositionOverride: State<Float?>? = null,
    /** 可选：覆写玻璃容器底色（不改默认浅色/深色行为；null 走默认）。 */
    containerColorOverride: Color? = null,
    /** 可选：覆写深色选中药丸底色（null 走默认白色 10%）。 */
    pillColorOverride: Color? = null,
    /** 可选：是否画玻璃边缘高光描边（false 时整条无边框；默认 true）。 */
    rimHighlight: Boolean = true
) {
    if (!useBackdrop || tabs.isEmpty()) {
        OpaqueBottomBar(tabs, selectedIndex, onSelect, modifier, fallbackTint, dark)
        return
    }

    val fitHaptics = rememberFitHaptics()
    val isLightTheme = !dark
    val accentColor = MaterialTheme.colorScheme.primary
    val containerColor = containerColorOverride ?: if (isLightTheme) Color(0xFFFAFAFA).copy(0.4f)
        else FitDarkPalette.BarGlass.copy(FitDarkPalette.BarGlassAlpha)
    val contentColor = if (isLightTheme) Color.Black else Color.White

    val tabsCount = tabs.size
    val tabsBackdrop = rememberLayerBackdrop()
    val pillBackdrop = rememberCombinedBackdrop(backdrop, tabsBackdrop)
    val accentFilter = remember(accentColor) { ColorFilter.tint(accentColor) }

    BoxWithConstraints(
        modifier,
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val tabWidth = with(density) {
            (constraints.maxWidth.toFloat() - 8.dp.toPx()) / tabsCount
        }

        val offsetAnimation = remember { Animatable(0f) }
        val panelOffsetState = remember(density) {
            derivedStateOf {
                val fraction = (offsetAnimation.value / constraints.maxWidth).fastCoerceIn(-1f, 1f)
                with(density) {
                    4.dp.toPx() * fraction.sign * EaseOut.transform(abs(fraction))
                }
            }
        }

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val animationScope = rememberCoroutineScope()
        var currentIndex by remember { mutableIntStateOf(selectedIndex) }
        var lastHapticIndex by remember { mutableIntStateOf(selectedIndex) }
        val latestOnSelect by rememberUpdatedState(onSelect)
        // 宿主传入覆写 State 时：药丸位置完全由页面轻推进度驱动（Tap 立刻触发换页，不再等药丸先落位），
        // 避免“药丸先到、页面后到”的脱节。
        val externallyDriven = pillPositionOverride != null

        val dampedDragAnimation = remember(animationScope) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                pressedScale = 78f / 56f,
                onDragStarted = {},
                onDragStopped = {
                    val animation = this
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    lastHapticIndex = targetIndex
                    val switched = targetIndex != currentIndex
                    if (switched) currentIndex = targetIndex
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            Motion.spec(Motion.Settle, 0.5f)
                        )
                    }
                    if (switched) {
                        // 点击与拖动松手走同一套落位弹簧：立刻开始落位、同时换页，不再等药丸回弹完才切。
                        latestOnSelect(targetIndex)
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    val hoverIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    if (hoverIndex != lastHapticIndex) {
                        lastHapticIndex = hoverIndex
                        fitHaptics.tick()
                    }
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        // 覆写是否正在进行（读取 State 建立依赖，变回 null 时重组会触发下方 LaunchedEffect 重新落位）。
        val overrideActive by remember(pillPositionOverride) {
            derivedStateOf { pillPositionOverride?.value != null }
        }
        // 拖拽松手后接入外部换页进度时，外部进度是从旧标签（from）的 0 起步的，而药丸此刻已经在松手位置
        // （目标附近）。若直接按进度值渲染，药丸会先被拉回旧标签再滑过去。这里记下接管瞬间药丸的实际位置，
        // 把 [from, to] 的进度重映射为“从松手位置接入终点”，落点动画保持连续不回头。
        var handoverFrom by remember { mutableFloatStateOf(Float.NaN) }
        var handoverStart by remember { mutableFloatStateOf(Float.NaN) }
        val currentSelectedIndex by rememberUpdatedState(selectedIndex)
        val pillPosition: () -> Float = remember(dampedDragAnimation, pillPositionOverride) {
            {
                val override = pillPositionOverride?.value
                if (override == null) {
                    dampedDragAnimation.value
                } else {
                    val from = handoverFrom
                    val start = handoverStart
                    val to = currentSelectedIndex.toFloat()
                    if (from.isNaN() || start.isNaN() || abs(to - from) < 0.0001f) {
                        override
                    } else {
                        val t = ((override - from) / (to - from)).fastCoerceIn(0f, 1f)
                        start + (to - start) * t
                    }
                }
            }
        }
        LaunchedEffect(selectedIndex, overrideActive, externallyDriven) {
            if (overrideActive) {
                // 轻推动画进行中：药丸由外部进度逐帧驱动，不在这里改位置
                currentIndex = selectedIndex
                return@LaunchedEffect
            }
            if (externallyDriven) {
                // 不能抢在外部换页进度接管之前把药丸直接 snap 到新标签：那样点击时药丸会瞬移，
                // 外部进度随后从旧标签起步也带不出滑动动效。等一两帧看进度是否接管；
                // 确实没有过渡（例如外部路由变化）再直接落位。
                currentIndex = selectedIndex
                kotlinx.coroutines.withTimeoutOrNull(150) {
                    androidx.compose.runtime.snapshotFlow { overrideActive }.first { it }
                }
                if (!overrideActive) {
                    dampedDragAnimation.snapTo(selectedIndex.toFloat())
                }
            } else if (currentIndex != selectedIndex) {
                currentIndex = selectedIndex
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }
        // 覆写模式：把内部位置随时对齐到外部进度。
        if (pillPositionOverride != null) {
            LaunchedEffect(pillPositionOverride) {
                androidx.compose.runtime.snapshotFlow { pillPositionOverride.value }
                    .collect { v ->
                        if (v != null) {
                            if (handoverFrom.isNaN()) {
                                handoverFrom = v
                                handoverStart = dampedDragAnimation.value
                            }
                            dampedDragAnimation.snapTo(v)
                        } else {
                            handoverFrom = Float.NaN
                            handoverStart = Float.NaN
                            // 换页进度结束（或本就没在过渡）：收掉点击时按下的玻璃按压/放大态
                            dampedDragAnimation.releasePress()
                        }
                    }
            }
        }

        val interactiveHighlight = remember(animationScope, externallyDriven, pillPosition) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    val position = pillPosition()
                    Offset(
                        if (isLtr) (position + 0.5f) * tabWidth + panelOffsetState.value
                        else size.width - (position + 0.5f) * tabWidth + panelOffsetState.value,
                        size.height / 2f
                    )
                }
            )
        }

        val scaleProvider: () -> Float = remember(dampedDragAnimation) {
            { lerp(1f, 1.16f, dampedDragAnimation.pressProgress) }
        }

        val selectTab: (Int) -> Unit = remember(dampedDragAnimation, externallyDriven) {
            { index ->
                if (index != currentIndex) {
                    fitHaptics.tick()
                    lastHapticIndex = index
                    currentIndex = index
                    // 药丸用和拖动松手相同的快速落位弹簧，同时立刻换页，不再等回弹结束。
                    dampedDragAnimation.animateToValue(index.toFloat())
                    latestOnSelect(index)
                }
            }
        }

        val tabContent: @Composable RowScope.() -> Unit = remember(tabs, contentColor, scaleProvider, selectTab, currentIndex) {
            {
                tabs.forEachIndexed { index, tab ->
                    BottomBarTabItem(
                        tab = tab,
                        color = contentColor,
                        selected = index == currentIndex,
                        scale = scaleProvider,
                        onClick = { selectTab(index) }
                    )
                }
            }
        }

        BottomBarGlass(
            backdrop = backdrop,
            tabsBackdrop = tabsBackdrop,
            pillBackdrop = pillBackdrop,
            accentFilter = accentFilter,
            containerColor = containerColor,
            isLightTheme = isLightTheme,
            tabsCount = tabsCount,
            tabWidth = tabWidth,
            isLtr = isLtr,
            selectedIndex = currentIndex,
            panelOffsetState = panelOffsetState,
            dampedDragAnimation = dampedDragAnimation,
            interactiveHighlight = interactiveHighlight,
            pillPosition = pillPosition,
            pillColorOverride = pillColorOverride,
            rimHighlight = rimHighlight,
            content = tabContent
        )
    }
}

/** Suspends until the pill has arrived at [index] and its press bounce has settled (or timeout). */
private suspend fun waitForPillArrival(animation: DampedDragAnimation, index: Int) {
    kotlinx.coroutines.withTimeoutOrNull(500) {
        androidx.compose.runtime.snapshotFlow {
            abs(animation.value - index) < 0.01f && animation.pressProgress < 0.02f
        }
            .filter { it }
            .first()
    }
}

/**
 * The three Catalog glass surfaces (bar, hidden tinted row recorded into tabsBackdrop, sliding pill).
 * Every parameter is a stable / remembered instance so this composable is skipped when only
 * `selectedIndex` (in the caller) changes. Modifier lambdas are remembered as well so
 * `DrawBackdropElement.equals` keeps returning true and the RenderEffect chains are not rebuilt.
 */
@Composable
private fun BottomBarGlass(
    backdrop: Backdrop,
    tabsBackdrop: LayerBackdrop,
    pillBackdrop: Backdrop,
    accentFilter: ColorFilter,
    containerColor: Color,
    isLightTheme: Boolean,
    tabsCount: Int,
    tabWidth: Float,
    isLtr: Boolean,
    selectedIndex: Int,
    panelOffsetState: State<Float>,
    dampedDragAnimation: DampedDragAnimation,
    interactiveHighlight: InteractiveHighlight,
    pillPosition: () -> Float,
    pillColorOverride: Color?,
    rimHighlight: Boolean,
    content: @Composable RowScope.() -> Unit
) {
    val capsuleShape: () -> Shape = remember { { Capsule() } }
    val previewLight = isLightTheme && LocalFitLightEdgeHighlightPreview.current
    val mainHighlight: () -> Highlight? = remember(rimHighlight, isLightTheme, previewLight) {
        // 深色模式 / 浅色高光预览：不用整圈高光描边，改由外层 fitGlassEdgeHighlight 画内收高光
        { if (rimHighlight && isLightTheme && !previewLight) Highlight.Default else null }
    }
    val density = LocalDensity.current
    val pillWidthPx = with(density) { 72.dp.toPx() }
    val panelTranslation: GraphicsLayerScope.() -> Unit = remember(panelOffsetState) {
        { translationX = panelOffsetState.value }
    }
    val containerSurface: DrawScope.() -> Unit = remember(containerColor) {
        { drawRect(containerColor) }
    }
    val mainEffects: BackdropEffectScope.() -> Unit = remember {
        {
            vibrancy()
            blur(8.dp.toPx())
            lens(24.dp.toPx(), 24.dp.toPx())
        }
    }
    val mainLayerBlock: GraphicsLayerScope.() -> Unit = remember(dampedDragAnimation) {
        {
            val progress = dampedDragAnimation.pressProgress
            // 整条点击形变减半（原来 16dp/宽）。
            val scale = lerp(1f, 1f + 8.dp.toPx() / size.width, progress)
            scaleX = scale
            scaleY = scale
        }
    }
    val hiddenEffects: BackdropEffectScope.() -> Unit = remember(dampedDragAnimation) {
        {
            val progress = dampedDragAnimation.pressProgress
            vibrancy()
            blur(8.dp.toPx())
            lens(
                24.dp.toPx() * progress,
                24.dp.toPx() * progress
            )
        }
    }
    val hiddenHighlight: () -> Highlight? = remember(dampedDragAnimation) {
        { Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress) }
    }
    // 静态药丸 72dp × 64dp，长按/拖动时宽高按同一比例放大（DampedDragAnimation 的 pressedScale = 78/56），
    // 药丸本体整体变大、两端仍是等比例放大后的半圆；不能只拉宽或做非等比缩放，否则两端曲率会变尖。
    val pillTranslation: GraphicsLayerScope.() -> Unit = remember(dampedDragAnimation, panelOffsetState, tabWidth, isLtr, pillPosition, pillWidthPx) {
        {
            // 位置在 graphicsLayer 延迟读取，逐帧只重绘不重组；外部进度驱动时由 pillPosition 完成接管重映射
            val position = pillPosition()
            translationX =
                if (isLtr) position * tabWidth + panelOffsetState.value + (tabWidth - pillWidthPx) / 2f
                else size.width - (position + 1f) * tabWidth + panelOffsetState.value + (tabWidth - pillWidthPx) / 2f
        }
    }
    val pillEffects: BackdropEffectScope.() -> Unit = remember(dampedDragAnimation) {
        {
            val progress = dampedDragAnimation.pressProgress
            lens(
                10.dp.toPx() * progress,
                14.dp.toPx() * progress,
                chromaticAberration = true
            )
        }
    }
    val pillHighlight: () -> Highlight? = remember(dampedDragAnimation) {
        { Highlight.Default.copy(alpha = dampedDragAnimation.pressProgress) }
    }
    val pillShadow: () -> Shadow? = remember(dampedDragAnimation) {
        { Shadow(alpha = dampedDragAnimation.pressProgress) }
    }
    val pillInnerShadow: () -> InnerShadow? = remember(dampedDragAnimation) {
        {
            val progress = dampedDragAnimation.pressProgress
            InnerShadow(
                radius = 8.dp * progress,
                alpha = progress
            )
        }
    }
    // 按压/拖动时宽高等比放大（78/56），两端圆弧保持正圆、曲率不变；再叠加拖动速度的轻微拉伸反馈。
    val pillLayerBlock: GraphicsLayerScope.() -> Unit = remember(dampedDragAnimation) {
        {
            scaleX = dampedDragAnimation.scaleX
            scaleY = dampedDragAnimation.scaleY
            val velocity = dampedDragAnimation.velocity / 10f
            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
        }
    }
    val pillSurface: DrawScope.() -> Unit = remember(dampedDragAnimation, isLightTheme, pillColorOverride) {
        {
            val progress = dampedDragAnimation.pressProgress
            val base = if (isLightTheme) Color.Black.copy(0.1f)
            else pillColorOverride ?: FitDarkPalette.BarPill.copy(FitDarkPalette.BarPillAlpha)
            drawRect(
                base,
                alpha = 1f - progress
            )
            drawRect(Color.Black.copy(alpha = 0.03f * progress))
        }
    }

    val barShadowMargin = with(density) { 80.dp.toPx() }
    val barShadowRadiusPx = with(density) { 24.dp.toPx() }
    val barShadowOffsetYPx = barShadowRadiusPx / 6f
    var barDrawSize by remember { mutableStateOf(IntSize.Zero) }
    val barShadowImage by remember(barDrawSize, barShadowRadiusPx, barShadowOffsetYPx) {
        derivedStateOf {
            val w = barDrawSize.width
            val h = barDrawSize.height
            if (w <= 0 || h <= 0) null
            else createStaticCapsuleShadowBitmap(w, h, barShadowRadiusPx, barShadowOffsetYPx, barShadowMargin.toInt())
        }
    }
    val barShadowDrawModifier = remember(barShadowImage, barShadowMargin) {
        Modifier.drawBehind {
            barShadowImage?.let { img ->
                drawImage(img, topLeft = Offset(-barShadowMargin, -barShadowMargin))
            }
        }
    }
    Row(
        Modifier
            .onSizeChanged { barDrawSize = it }
            .then(barShadowDrawModifier)
            .graphicsLayer(panelTranslation)
            .drawBackdrop(
                backdrop = backdrop,
                shape = capsuleShape,
                shadow = { null },
                effects = mainEffects,
                highlight = mainHighlight,
                layerBlock = mainLayerBlock,
                onDrawSurface = containerSurface
            )
            .then(
                when {
                    previewLight && rimHighlight -> Modifier.fitGlassEdgeHighlight(
                        Capsule(), alpha = 0.95f, light = true, lightShadowAlpha = 0.15f
                    )
                    !isLightTheme && rimHighlight -> Modifier.fitGlassEdgeHighlight(Capsule(), alpha = 0.30f)
                    else -> Modifier
                }
            )
            .then(interactiveHighlight.modifier)
            .height(72.dp)
            .fillMaxWidth()
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )

    Row(
        Modifier
            .clearAndSetSemantics {}
            .alpha(0f)
            .layerBackdrop(tabsBackdrop)
            .graphicsLayer(panelTranslation)
            .drawBackdrop(
                backdrop = backdrop,
                shape = capsuleShape,
                effects = hiddenEffects,
                highlight = hiddenHighlight,
                onDrawSurface = containerSurface
            )
            .then(interactiveHighlight.modifier)
            .height(64.dp)
            .fillMaxWidth()
            .padding(horizontal = 4.dp)
            .graphicsLayer(colorFilter = accentFilter),
        verticalAlignment = Alignment.CenterVertically,
        content = content
    )

    Box(
        Modifier
            .padding(horizontal = 4.dp)
            .graphicsLayer(pillTranslation)
            .then(interactiveHighlight.gestureModifier)
            .then(dampedDragAnimation.modifier)
            .drawBackdrop(
                backdrop = pillBackdrop,
                shape = capsuleShape,
                effects = pillEffects,
                highlight = pillHighlight,
                shadow = pillShadow,
                innerShadow = pillInnerShadow,
                layerBlock = pillLayerBlock,
                onDrawSurface = pillSurface
            )
            .height(64.dp)
            .width(72.dp)
    )
}

@Composable
private fun RowScope.BottomBarTabItem(
    tab: LiquidTab,
    color: Color,
    selected: Boolean,
    scale: () -> Float,
    onClick: () -> Unit
) {
    val scaleBlock: GraphicsLayerScope.() -> Unit = remember(scale) {
        {
            val currentScale = scale()
            scaleX = currentScale
            scaleY = currentScale
        }
    }
    Column(
        Modifier
            .clip(Capsule())
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .semantics {
                this.selected = selected
                contentDescription = tab.label
            }
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer(scaleBlock),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (tab.iconRes != null) {
            val iconFilter = remember(color) { ColorFilter.tint(color) }
            Box(
                Modifier
                    .size(28.dp)
                    .paint(
                        painter = painterResource(tab.iconRes),
                        colorFilter = iconFilter
                    )
            )
        }
        // 默认只显示图标；只有选中的入口才显示中文名（同时保留无障碍 contentDescription）。
        if (selected) {
            BasicText(
                text = tab.label,
                style = TextStyle(color = color, fontSize = 12.sp),
                maxLines = 1,
                softWrap = false
            )
        }
    }
}

@Composable
private fun OpaqueBottomBar(
    tabs: List<LiquidTab>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    fallbackTint: Color,
    dark: Boolean
) {
    val accent = MaterialTheme.colorScheme.primary
    val baseColor = if (dark) Color.White else Color.Black
    Box(
        modifier
            .clip(Capsule())
            .background(fallbackTint),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            Modifier.fillMaxSize().padding(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            tabs.forEachIndexed { index, tab ->
                val selected = index == selectedIndex
                val color = if (selected) accent else baseColor.copy(alpha = if (dark) 0.72f else 0.6f)
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(Capsule())
                        .background(if (selected) accent.copy(alpha = 0.14f) else Color.Transparent)
                        .clickable(role = Role.Tab) { onSelect(index) }
                        .semantics {
                            this.selected = selected
                            contentDescription = tab.label
                        },
                    verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (tab.iconRes != null) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = null,
                            tint = color,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                    if (selected) {
                        BasicText(
                            text = tab.label,
                            style = TextStyle(color = color, fontSize = 12.sp),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}





/**
 * 用软件 Canvas 一次性预渲染底栏胶囊外阴影（24dp 半径、下移 1/6、黑色 α0.1，中心透明抠掉），
 * 替代 backdrop 库默认 ShadowNode（每帧在嵌套 RenderNode 里做 BlurMaskFilter + BlendMode.Clear 重录，
 * 真机上按压/切路由瞬间会出现 1 帧阴影与玻璃模糊跳变）。预渲染位图每帧只 drawImage，完全静止不闪。
 */
private fun createStaticCapsuleShadowBitmap(
    w: Int,
    h: Int,
    radiusPx: Float,
    offsetYPx: Float,
    marginPx: Int
): androidx.compose.ui.graphics.ImageBitmap {
    val bw = w + marginPx * 2
    val bh = h + marginPx * 2 + kotlin.math.ceil(offsetYPx).toInt() + 4
    val bmp = android.graphics.Bitmap.createBitmap(bw, bh, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bmp)
    val m = marginPx.toFloat()
    val shadowPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = android.graphics.Color.argb(15, 0, 0, 0) // 匹配原默认阴影在真机上的视觉浓度
        maskFilter = android.graphics.BlurMaskFilter(radiusPx, android.graphics.BlurMaskFilter.Blur.NORMAL)
    }
    canvas.drawRoundRect(m, m + offsetYPx, m + w, m + offsetYPx + h, h / 2f, h / 2f, shadowPaint)
    val clearPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
    }
    canvas.drawRoundRect(m, m, m + w, m + h, h / 2f, h / 2f, clearPaint)
    return bmp.asImageBitmap()
}
