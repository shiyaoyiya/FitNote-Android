package com.fitnote.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.offset
import kotlinx.coroutines.delay
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties

data class GlassDropdownOption(
    val value: String,
    val label: String,
    val testTag: String? = null
)

/**
 * 胶囊形液态玻璃下拉选择器（模板广场标签筛选、统计页部位选择共用）。
 * 点击后在触发胶囊正下方展开实底玻璃菜单（空间不足时自动翻到上方），避免底下滚动内容透上来影响可读性。
 */
@Composable
fun GlassDropdown(
    label: String,
    selectedLabel: String,
    selectedValue: String,
    options: List<GlassDropdownOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    menuTestTag: String? = null,
    minMenuWidth: Dp = 178.dp,
    maxMenuHeight: Dp = 292.dp,
    loadingText: String? = null,
    triggerHeight: Dp = 34.dp,
    textStyle: TextStyle? = null,
    footer: (@Composable (dismiss: () -> Unit) -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val density = LocalDensity.current
    val labelTextStyle = textStyle ?: MaterialTheme.typography.bodySmall
    var expanded by remember { mutableStateOf(false) }
    val fitHaptics = rememberFitHaptics()
    var triggerWidthPx by remember { mutableIntStateOf(0) }
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 180f else 0f,
        animationSpec = Motion.spec(Motion.Control),
        label = "glassDropdownArrow"
    )
    val shape = RoundedCornerShape(percent = 50)
    val gapPx = with(density) { 6.dp.roundToPx() }
    val marginPx = with(density) { 12.dp.roundToPx() }
    val menuWidth = with(density) {
        maxOf(triggerWidthPx, minMenuWidth.roundToPx()).toDp()
    }
    Box(modifier.semantics(mergeDescendants = true) {}) {
        Row(
            Modifier
                .fillMaxWidth()
                .height(triggerHeight)
                .onGloballyPositioned { triggerWidthPx = it.size.width }
                .fitLiquidGlassSurface(
                    shape = shape,
                    blurRadius = 4.dp,
                    refractionHeight = 12.dp,
                    refractionAmount = 20.dp,
                    depthEffect = true,
                    // 展开时胶囊染上一层主色，明确提示当前菜单已打开。
                    surfaceColor = if (expanded) colors.primary.copy(alpha = 0.22f) else null,
                    shadowRadius = 8.dp,
                    shadowOffsetY = 2.dp
                )
                .clip(shape)
                .clickable {
                    fitHaptics.selection()
                    expanded = !expanded
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (label.isNotEmpty()) {
                Text(
                    label,
                    style = labelTextStyle,
                    color = colors.onSurfaceVariant,
                    maxLines = 1
                )
            }
            Text(
                selectedLabel,
                modifier = Modifier.weight(1f),
                style = labelTextStyle,
                fontWeight = FontWeight.SemiBold,
                color = if (expanded) colors.primary else colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(4.dp))
            Text(
                "▾",
                style = labelTextStyle,
                color = if (expanded) colors.primary else colors.onSurfaceVariant,
                modifier = Modifier.graphicsLayer { rotationZ = arrowRotation }
            )
        }
        // 托盘式展开 / 收回（#71）：展开从触发胶囊下方长出，收回缩回出发方向；减弱动态直接切。
        var rendered by remember { mutableStateOf(expanded) }
        val motionEnabled = LocalMotionEnabled.current
        LaunchedEffect(expanded) {
            if (expanded) rendered = true
            else {
                delay(if (motionEnabled) 160 else 0)
                rendered = false
            }
        }
        if (rendered || expanded) {
            Popup(
                popupPositionProvider = remember(gapPx, marginPx) {
                    AnchoredDropdownPositionProvider(gapPx, marginPx)
                },
                onDismissRequest = { expanded = false },
                properties = PopupProperties(focusable = true)
            ) {
                AnimatedVisibility(
                    visible = expanded || !motionEnabled,
                    enter = if (motionEnabled) {
                        expandVertically(tween(300), expandFrom = Alignment.Top) +
                            fadeIn(tween(180)) +
                            slideInVertically(tween(300)) { it / 6 }
                    } else {
                        androidx.compose.animation.EnterTransition.None
                    },
                    exit = if (motionEnabled) {
                        shrinkVertically(tween(150), shrinkTowards = Alignment.Top) +
                            fadeOut(tween(120))
                    } else {
                        androidx.compose.animation.ExitTransition.None
                    }
                ) {
                GlassPanel(
                    modifier = Modifier
                        .width(menuWidth)
                        .then(if (menuTestTag != null) Modifier.testTag(menuTestTag) else Modifier),
                    shape = RoundedCornerShape(18.dp),
                    contentPadding = PaddingValues(6.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                    solidSurface = true
                ) {
                    val selectedIndex = options.indexOfFirst { it.value == selectedValue }
                    val highlightY by animateDpAsState(
                        targetValue = ((selectedIndex.coerceAtLeast(0)) * 42).dp,
                        animationSpec = tween(220),
                        label = "dropdownHighlightY"
                    )
                    Box {
                        // 选中高亮块滑动到新选项位置（#71）。
                        if (selectedIndex >= 0) {
                            Box(
                                Modifier
                                    .offset(y = highlightY)
                                    .fillMaxWidth()
                                    .height(40.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(colors.primary.copy(alpha = 0.13f))
                            )
                        }
                        Column(
                            Modifier
                                .heightIn(max = maxMenuHeight)
                                .verticalScroll(rememberScrollState())
                        ) {
                            options.forEach { option ->
                                GlassDropdownMenuItem(
                                    label = option.label,
                                    selected = option.value == selectedValue,
                                    testTag = option.testTag,
                                    onClick = {
                                        fitHaptics.selection()
                                        expanded = false
                                        onSelect(option.value)
                                    }
                                )
                            }
                            if (options.isEmpty() && loadingText != null) {
                                Text(
                                    loadingText,
                                    modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 12.dp),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (footer != null) {
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                            color = colors.onSurface.copy(alpha = 0.08f)
                        )
                        footer { expanded = false }
                    }
                }
                }
            }
        }
    }
}

@Composable
private fun GlassDropdownMenuItem(
    label: String,
    selected: Boolean,
    testTag: String?,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 40.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color.Transparent)
            .semantics { this.selected = selected }
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) colors.primary else colors.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        if (selected) {
            Spacer(Modifier.width(6.dp))
            Text("✓", color = colors.primary, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        }
    }
}

/** 锚定在触发胶囊正下方（空间不足时翻到上方）并对齐左边缘的弹出菜单定位器。 */
private class AnchoredDropdownPositionProvider(
    private val gapPx: Int,
    private val marginPx: Int
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize
    ): IntOffset {
        val maxX = (windowSize.width - popupContentSize.width - marginPx).coerceAtLeast(marginPx)
        val x = anchorBounds.left.coerceIn(marginPx, maxX)
        val below = anchorBounds.bottom + gapPx
        val maxY = (windowSize.height - popupContentSize.height - marginPx).coerceAtLeast(marginPx)
        val y = if (below <= maxY) {
            below
        } else {
            (anchorBounds.top - gapPx - popupContentSize.height).coerceIn(marginPx, maxY)
        }
        return IntOffset(x, y)
    }
}


