package com.fitnote.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.EaseOut
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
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
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

/**
 * 顶部子页切换胶囊 — 按 Kyant0 Backdrop Catalog 的 `LiquidBottomTabs` / `LiquidBottomTab` 配方移植，
 * 与底部导航栏共用同一套玻璃语言和手势：
 * - 外层轨道：capsule、vibrancy + blur 8dp + lens(24dp, 24dp)，容器色 #FAFAFA 40% / #121212 40%；
 * - 药丸：采样 combined(页面 backdrop, 主题色染色文字层)，折射出选中项的主题色文字，
 *   按压轻微放大（1.12x，随轨道高度自适应），带 drag 跟手高光与横向拖动切页；
 * - 按压整条轨道 1 + 16dp/宽度 放大并给出高光；选中项用 MaterialTheme.colorScheme.primary，
 *   未选中项用轨道基础内容色，与底部导航栏完全一致；
 * - 玻璃不可用 / 关闭背景采样时回落到实体胶囊轨道 + 主题色药丸。
 */
@Composable
internal fun GlassSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    testTagPrefix: String = "template-tab",
    barHeight: Dp = 44.dp,
    tabTestTags: List<String>? = null
) {
    val surfaceBackdrop = LocalSurfaceBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val useGlass = surfaceBackdrop != null && !visual.useOpaqueFallback && options.size > 1
    val containerModifier = modifier
        .height(barHeight)
        .semantics { stateDescription = if (useGlass) "液态玻璃已启用" else "实体表面降级" }
    if (!useGlass || surfaceBackdrop == null) {
        OpaqueSegmentedTabs(options, selectedIndex, onSelect, containerModifier, testTagPrefix, barHeight)
        return
    }

    val isLightTheme = !dark
    val accentColor = MaterialTheme.colorScheme.primary
    val containerColor =
        if (isLightTheme) Color(0xFFFAFAFA).copy(0.4f)
        else FitDarkPalette.BarGlass.copy(FitDarkPalette.BarGlassAlpha)
    val contentColor = if (isLightTheme) Color.Black else Color.White

    val tabsCount = options.size
    val tabsBackdrop = rememberLayerBackdrop()
    val pillBackdrop = rememberCombinedBackdrop(surfaceBackdrop, tabsBackdrop)
    val accentFilter = remember(accentColor) { ColorFilter.tint(accentColor) }

    BoxWithConstraints(
        containerModifier,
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
        val latestOnSelect by rememberUpdatedState(onSelect)

        val dampedDragAnimation = remember(animationScope, tabsCount) {
            DampedDragAnimation(
                animationScope = animationScope,
                initialValue = selectedIndex.toFloat(),
                valueRange = 0f..(tabsCount - 1).toFloat(),
                visibilityThreshold = 0.001f,
                initialScale = 1f,
                // 轨道比底栏矮：1.39x 会顶出外壳，收到 1.12x 仍有明确的按压反馈。
                pressedScale = 1.12f,
                onDragStarted = {},
                onDragStopped = {
                    val targetIndex = targetValue.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
                    if (targetIndex != currentIndex) {
                        currentIndex = targetIndex
                        latestOnSelect(targetIndex)
                    }
                    animateToValue(targetIndex.toFloat())
                    animationScope.launch {
                        offsetAnimation.animateTo(
                            0f,
                            Motion.spec(Motion.Settle, 0.5f)
                        )
                    }
                },
                onDrag = { _, dragAmount ->
                    updateValue(
                        (targetValue + dragAmount.x / tabWidth * if (isLtr) 1f else -1f)
                            .fastCoerceIn(0f, (tabsCount - 1).toFloat())
                    )
                    animationScope.launch {
                        offsetAnimation.snapTo(offsetAnimation.value + dragAmount.x)
                    }
                }
            )
        }

        LaunchedEffect(selectedIndex) {
            if (currentIndex != selectedIndex) {
                currentIndex = selectedIndex
                dampedDragAnimation.animateToValue(selectedIndex.toFloat())
            }
        }

        val interactiveHighlight = remember(animationScope) {
            InteractiveHighlight(
                animationScope = animationScope,
                position = { size, _ ->
                    Offset(
                        if (isLtr) (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffsetState.value
                        else size.width - (dampedDragAnimation.value + 0.5f) * tabWidth + panelOffsetState.value,
                        size.height / 2f
                    )
                }
            )
        }

        val scaleProvider: () -> Float = remember(dampedDragAnimation) {
            { lerp(1f, 1.2f, dampedDragAnimation.pressProgress) }
        }

        val selectTab: (Int) -> Unit = remember(dampedDragAnimation) {
            { index ->
                if (index != currentIndex) {
                    currentIndex = index
                    latestOnSelect(index)
                    dampedDragAnimation.animateToValue(index.toFloat())
                } else {
                    dampedDragAnimation.release()
                }
            }
        }

        val tabContent: @Composable RowScope.() -> Unit =
            remember(options, contentColor, testTagPrefix, tabTestTags, scaleProvider, selectTab, dampedDragAnimation) {
                {
                    options.forEachIndexed { index, label ->
                        SegmentedTabItem(
                            label = label,
                            color = contentColor,
                            scale = scaleProvider,
                            testTag = tabTestTags?.getOrNull(index) ?: "$testTagPrefix-$index",
                            animation = dampedDragAnimation,
                            onClick = { selectTab(index) }
                        )
                    }
                }
            }

        SegmentedTabsGlass(
            backdrop = surfaceBackdrop,
            tabsBackdrop = tabsBackdrop,
            pillBackdrop = pillBackdrop,
            accentFilter = accentFilter,
            containerColor = containerColor,
            isLightTheme = isLightTheme,
            tabsCount = tabsCount,
            tabWidth = tabWidth,
            isLtr = isLtr,
            barHeight = barHeight,
            panelOffsetState = panelOffsetState,
            dampedDragAnimation = dampedDragAnimation,
            interactiveHighlight = interactiveHighlight,
            content = tabContent
        )
    }
}

@Composable
private fun SegmentedTabsGlass(
    backdrop: Backdrop,
    tabsBackdrop: LayerBackdrop,
    pillBackdrop: Backdrop,
    accentFilter: ColorFilter,
    containerColor: Color,
    isLightTheme: Boolean,
    tabsCount: Int,
    tabWidth: Float,
    isLtr: Boolean,
    barHeight: Dp,
    panelOffsetState: State<Float>,
    dampedDragAnimation: DampedDragAnimation,
    interactiveHighlight: InteractiveHighlight,
    content: @Composable RowScope.() -> Unit
) {
    val capsuleShape: () -> Shape = remember { { Capsule() } }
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
            val scale = lerp(1f, 1f + 16.dp.toPx() / size.width, progress)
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
    val pillTranslation: GraphicsLayerScope.() -> Unit =
        remember(dampedDragAnimation, panelOffsetState, tabWidth, isLtr) {
            {
                translationX =
                    if (isLtr) dampedDragAnimation.value * tabWidth + panelOffsetState.value
                    else size.width - (dampedDragAnimation.value + 1f) * tabWidth + panelOffsetState.value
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
    val pillLayerBlock: GraphicsLayerScope.() -> Unit = remember(dampedDragAnimation) {
        {
            scaleX = dampedDragAnimation.scaleX
            scaleY = dampedDragAnimation.scaleY
            val velocity = dampedDragAnimation.velocity / 10f
            scaleX /= 1f - (velocity * 0.75f).fastCoerceIn(-0.2f, 0.2f)
            scaleY *= 1f - (velocity * 0.25f).fastCoerceIn(-0.2f, 0.2f)
        }
    }
    val pillSurface: DrawScope.() -> Unit = remember(dampedDragAnimation, isLightTheme) {
        {
            val progress = dampedDragAnimation.pressProgress
            drawRect(
                if (isLightTheme) Color.Black.copy(0.1f)
                else FitDarkPalette.BarPill.copy(FitDarkPalette.BarPillAlpha),
                alpha = 1f - progress
            )
            drawRect(Color.Black.copy(alpha = 0.03f * progress))
        }
    }

    Row(
        Modifier
            .graphicsLayer(panelTranslation)
            .drawBackdrop(
                backdrop = backdrop,
                shape = capsuleShape,
                effects = mainEffects,
                layerBlock = mainLayerBlock,
                onDrawSurface = containerSurface
            )
            .then(interactiveHighlight.modifier)
            .height(barHeight)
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
            .height(barHeight - 8.dp)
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
            .height(barHeight - 8.dp)
            .fillMaxWidth(1f / tabsCount)
    )
}

@Composable
private fun RowScope.SegmentedTabItem(
    label: String,
    color: Color,
    scale: () -> Float,
    testTag: String,
    animation: DampedDragAnimation,
    onClick: () -> Unit
) {
    val scaleBlock: GraphicsLayerScope.() -> Unit = remember(scale) {
        {
            val currentScale = scale()
            scaleX = currentScale
            scaleY = currentScale
        }
    }
    Box(
        Modifier
            .clip(Capsule())
            // 按到未选中的分段时立刻触发整条轨道的按压回弹（点击后再切页，页面被替换也能看到弹起）。
            .pointerInput(animation) {
                inspectDragGestures(
                    onDragStart = { animation.press() },
                    onDragEnd = { animation.release() },
                    onDragCancel = { animation.release() }
                ) { _, _ -> }
            }
            .clickable(
                interactionSource = null,
                indication = null,
                role = Role.Tab,
                onClick = onClick
            )
            .fillMaxHeight()
            .weight(1f)
            .graphicsLayer(scaleBlock)
            .testTag(testTag),
        contentAlignment = Alignment.Center
    ) {
        BasicText(
            text = label,
            style = TextStyle(
                color = color,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium
            ),
            maxLines = 1,
            softWrap = false
        )
    }
}

/** 实体降级：实体胶囊轨道 + 主题色药丸（无玻璃可用时）。 */
@Composable
private fun OpaqueSegmentedTabs(
    options: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier,
    testTagPrefix: String,
    barHeight: Dp
) {
    val colors = MaterialTheme.colorScheme
    val capsuleShape = Capsule()
    val pos = remember { Animatable(selectedIndex.toFloat()) }
    LaunchedEffect(selectedIndex) {
        pos.animateTo(
            selectedIndex.toFloat(),
            Motion.spec(Motion.Control, 0.001f)
        )
    }
    BoxWithConstraints(
        modifier
            .clip(capsuleShape)
            .background(colors.surfaceVariant.copy(alpha = 0.55f))
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.5f), capsuleShape),
        contentAlignment = Alignment.CenterStart
    ) {
        val density = LocalDensity.current
        val inset = 4.dp
        val insetPx = with(density) { inset.roundToPx() }
        val tabWidth = (maxWidth - inset * 2) / options.size
        val tabWidthPx = with(density) { tabWidth.toPx() }
        Box(
            Modifier
                .offset { IntOffset((tabWidthPx * pos.value).roundToInt() + insetPx, insetPx) }
                .width(tabWidth)
                .height(barHeight - inset * 2)
                .clip(capsuleShape)
                .background(colors.primary)
        )
        Row(Modifier.matchParentSize().padding(inset), verticalAlignment = Alignment.CenterVertically) {
            options.forEachIndexed { index, label ->
                val selected = index == selectedIndex
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(capsuleShape)
                        .clickable(
                            interactionSource = null,
                            indication = null,
                            role = Role.Tab,
                            onClick = { if (index != selectedIndex) onSelect(index) }
                        )
                        .testTag("$testTagPrefix-$index"),
                    contentAlignment = Alignment.Center
                ) {
                    BasicText(
                        text = label,
                        style = TextStyle(
                            color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                            fontSize = 14.sp,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        ),
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
    }
}