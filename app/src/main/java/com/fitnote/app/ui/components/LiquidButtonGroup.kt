package com.fitnote.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import kotlin.math.abs
import kotlin.math.min

data class LiquidButtonGroupOption(
    val key: String,
    val label: String,
    val enabled: Boolean = true,
    val testTag: String? = null,
    val emphasized: Boolean = false
)

/**
 * 组件库（mochi）同款「融球按钮组」：
 * - 每个选项是独立胶囊（间距 8dp），选中/强调项主色实心，其余项浅色实心，不再套一条大轨道；
 * - 按住某个按钮时它整体放大，旁边的按钮被吸近，按钮之间用凹形液桥连接成融球效果；
 * - 松手回弹、选中项颜色平滑过渡，并保留点击刻度震动与原有 testTag / 无障碍语义。
 */
@Composable
fun LiquidButtonGroup(
    options: List<LiquidButtonGroupOption>,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 42.dp,
    compact: Boolean = false,
    role: Role = Role.RadioButton
) {
    if (options.isEmpty()) return
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val haptics = rememberFitHaptics()
    val gap = 8.dp
    val gapPx = with(density) { gap.toPx() }
    val capsuleHeight = height - 4.dp
    val capsuleHeightPx = with(density) { capsuleHeight.toPx() }
    val attractionPx = with(density) { 3.dp.toPx() }
    val overlapPx = with(density) { 5.dp.toPx() }
    val textSize = if (compact) 12.5f else 13.5f

    val pressAnims = remember(options.map { it.key }) {
        options.associate { it.key to Animatable(0f) }
    }
    var pressedKey by remember { mutableStateOf<String?>(null) }
    val pressedIndex = options.indexOfFirst { it.key == pressedKey }

    val fillColors = options.map { option ->
        val active = option.key == selectedKey || option.emphasized
        val target = when {
            !option.enabled -> colors.onSurface.copy(alpha = 0.04f)
            active -> colors.primary
            dark -> Color.White.copy(alpha = 0.12f)
            else -> colors.surfaceVariant.copy(alpha = 0.82f)
        }
        animateColorAsState(target, tween(200), label = "fusion-fill-${option.key}").value
    }
    val textColors = options.map { option ->
        val active = option.key == selectedKey || option.emphasized
        val target = when {
            !option.enabled -> colors.onSurfaceVariant.copy(alpha = 0.38f)
            active -> Color.White
            else -> colors.onSurface
        }
        animateColorAsState(target, tween(200), label = "fusion-text-${option.key}").value
    }

    BoxWithConstraints(modifier.fillMaxWidth().height(height)) {
        Canvas(Modifier.fillMaxSize()) {
            val count = options.size
            val btnW = ((size.width - gapPx * (count - 1)) / count).coerceAtLeast(1f)
            val cy = size.height / 2f
            val pressedAmt = pressedKey?.let { pressAnims[it]?.value } ?: 0f
            val pi = options.indexOfFirst { it.key == pressedKey }
            val rects = List(count) { index ->
                val selfPress = pressAnims[options[index].key]?.value ?: 0f
                val scale = 1f + 0.055f * selfPress
                val w = btnW * scale
                val h = capsuleHeightPx * scale
                val baseCx = index * (btnW + gapPx) + btnW / 2f
                val shift = if (pi >= 0 && index != pi && pi in options.indices) {
                    val dist = abs(index - pi)
                    if (dist <= 2) {
                        val dir = if (index < pi) 1f else -1f
                        dir * attractionPx * pressedAmt / dist
                    } else 0f
                } else 0f
                val cx = baseCx + shift
                Rect(cx - w / 2f, cy - h / 2f, cx + w / 2f, cy + h / 2f)
            }
            // 先画融球液桥，再画按钮胶囊，液桥两端藏在胶囊里，接缝处圆滑连成一体。
            if (pi in options.indices && pressedAmt > 0.01f) {
                listOf(pi - 1, pi + 1).forEach { j ->
                    if (j in options.indices) {
                        drawFusionBridge(
                            a = rects[j],
                            b = rects[pi],
                            colorA = fillColors[j],
                            colorB = fillColors[pi],
                            amount = pressedAmt,
                            capsuleHeight = capsuleHeightPx,
                            overlapPx = overlapPx
                        )
                    }
                }
            }
            rects.forEachIndexed { index, rect ->
                val radius = rect.height / 2f
                drawRoundRect(
                    color = fillColors[index],
                    topLeft = rect.topLeft,
                    size = rect.size,
                    cornerRadius = CornerRadius(radius, radius)
                )
            }
        }
        Row(
            Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalAlignment = Alignment.CenterVertically
        ) {
            options.forEachIndexed { index, option ->
                val interaction = remember(option.key) { MutableInteractionSource() }
                val isPressed by interaction.collectIsPressedAsState()
                val pressAnim = pressAnims.getValue(option.key)
                LaunchedEffect(isPressed, option.enabled) {
                    if (isPressed && option.enabled) {
                        pressedKey = option.key
                        pressAnim.animateTo(1f, Motion.spec(Motion.PressDown))
                    } else {
                        if (pressedKey == option.key) pressedKey = null
                        pressAnim.animateTo(0f, Motion.spec(Motion.PressRelease))
                    }
                }
                val active = option.key == selectedKey || option.emphasized
                Box(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .zIndex(if (isPressed) 1f else 0f)
                        .graphicsLayer {
                            val selfP = pressAnim.value
                            val pKey = pressedKey
                            val pIdx = if (pKey == null) -1 else options.indexOfFirst { it.key == pKey }
                            val pAmt = if (pKey == null) 0f else (pressAnims[pKey]?.value ?: 0f)
                            scaleX = 1f + 0.055f * selfP
                            scaleY = 1f + 0.055f * selfP
                            translationX = if (pIdx >= 0 && pIdx != index) {
                                val dist = abs(index - pIdx)
                                if (dist <= 2) {
                                    val dir = if (index < pIdx) 1f else -1f
                                    dir * attractionPx * pAmt / dist
                                } else 0f
                            } else 0f
                        }
                        .clip(RoundedCornerShape(percent = 50))
                        .semantics { if (selectedKey != null) selected = (selectedKey == option.key) }
                        .then(if (option.testTag != null) Modifier.testTag(option.testTag) else Modifier)
                        .clickable(
                            interactionSource = interaction,
                            indication = null,
                            enabled = option.enabled,
                            role = if (selectedKey != null) role else Role.Button,
                            onClick = {
                                haptics.tick()
                                onSelect(option.key)
                            }
                        )
                        .padding(horizontal = if (compact) 4.dp else 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = option.label,
                        color = textColors[index],
                        fontSize = textSize.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false
                    )
                }
            }
        }
    }
}

private fun DrawScope.drawFusionBridge(
    a: Rect,
    b: Rect,
    colorA: Color,
    colorB: Color,
    amount: Float,
    capsuleHeight: Float,
    overlapPx: Float
) {
    val leftIsA = a.center.x <= b.center.x
    val left = if (leftIsA) a else b
    val right = if (leftIsA) b else a
    val colorLeft = if (leftIsA) colorA else colorB
    val colorRight = if (leftIsA) colorB else colorA
    val x0 = left.right - overlapPx
    val x1 = right.left + overlapPx
    if (x1 - x0 < 1f) return
    val cy = (left.center.y + right.center.y) / 2f
    val halfA = left.height * 0.30f
    val halfB = right.height * 0.30f
    val neckHalf = min(left.height, right.height) * (0.08f + 0.14f * amount.coerceIn(0f, 1f))
    if (neckHalf >= min(halfA, halfB)) return
    val midX = (x0 + x1) / 2f
    val path = Path().apply {
        moveTo(x0, cy - halfA)
        cubicTo(midX, cy - halfA, midX, cy - neckHalf, x1, cy - halfB)
        lineTo(x1, cy + halfB)
        cubicTo(midX, cy + halfB, midX, cy + neckHalf, x0, cy + halfA)
        close()
    }
    drawPath(
        path = path,
        brush = Brush.horizontalGradient(
            colors = listOf(colorLeft, colorRight),
            startX = x0,
            endX = x1
        )
    )
}

/** 统一的全页面返回按钮：圆形液态玻璃底 + 返回箭头，替代各页面散落的文字“返回”和裸箭头。 */
@Composable
fun GlassBackButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentDescription: String = "返回",
    size: Dp = 42.dp
) {
    LiquidGlassIconButton(
        iconRes = com.fitnote.app.R.drawable.ic_arrow_back,
        contentDescription = contentDescription,
        onClick = onClick,
        modifier = modifier,
        size = size
    )
}