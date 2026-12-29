package com.fitnote.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import com.kyant.backdrop.shadow.InnerShadow
import com.kyant.backdrop.shadow.Shadow

/** Brighter, tighter rim light than Highlight.Default to lean toward the iOS 26 lens look. */
internal fun fitGlassHighlight(): Highlight = Highlight(
    width = 0.75.dp,
    blurRadius = 0.375.dp,
    alpha = 1f,
    style = HighlightStyle.Default(
        color = Color.White.copy(alpha = 0.55f),
        angle = 45f,
        falloff = 1.2f
    )
)

/**
 * 深色改版色板（对齐手机麻薯 Mochi Demo 深色实拍 + 已定稿的深色改造方案）：
 * - 画布 #131316、卡片 #222225、输入框/胶囊填充 #333337、Tonal/按钮底 #343438；
 * - 主色 #3F8FF7、主文字纯白、次文字 #95959B、危险红 #EB534E；
 * - 底栏玻璃 #4E4E53·40%（亮度两次各降 20% 后的定稿）、选中药丸白色 22%；
 * - 弹窗玻璃 #26262A·80%、下拉面板 #222225·64%、弹窗内按钮 #343438·58%。
 */
internal object FitDarkPalette {
    val Canvas = Color(0xFF131316)
    val Card = Color(0xFF222225)
    val Field = Color(0xFF333337)
    val Tonal = Color(0xFF343438)
    val Primary = Color(0xFF3F8FF7)
    val OnSurface = Color(0xFFFFFFFF)
    val OnSurfaceVariant = Color(0xFF95959B)
    val Error = Color(0xFFEB534E)
    val Divider = Color(0xFF3A3A3E)
    val BarGlass = Color(0xFF4E4E53)
    const val BarGlassAlpha = 0.40f
    val BarPill = Color(0xFFFFFFFF)
    const val BarPillAlpha = 0.22f
    val DialogTint = Color(0xFF26262A)
    const val DialogTintAlpha = 0.80f
    val ButtonSurface = Color(0xFF343438)
    const val ButtonSurfaceAlpha = 0.62f
    val DialogButton = Color(0xFF343438)
    const val DialogButtonAlpha = 0.58f
    val MenuPanel = Color(0xFF222225)
    const val MenuPanelAlpha = 0.64f
}

/** 弹窗内容层标记：true 时弹窗里的按钮不再画高光边（只保留弹窗面板本身的高光）。 */
val LocalFitGlassInsideDialog = compositionLocalOf { false }

/**
 * 浅色模式高光方案预览开关：仅在「浅色高光」调试页内打开，让原版浅色组件改用内收高光
 * （顶部白高光 + 两侧/底部淡灰阴影），用来和现状做前后对比；不影响业务默认。
 */
val LocalFitLightEdgeHighlightPreview = compositionLocalOf { false }

/**
 * 深色模式玻璃「内收极浅高光」：替代整圈高光描边。
 * - 沿形状内壁（往内缩 1dp）画一圈 0.75dp 细亮线，用 horizontalGradient 控制明暗：
 *   中间最亮（白 α≈0.26–0.30），向左右柔和渐隐；长胶囊/圆角矩形会顺着圆角自然过渡到两端圆弧，
 *   左右最外侧渐隐到透明（视觉上仍没有硬边）；圆形/圆形按钮走同一套，自动形成贴圆内壁的细环。
 * - 浅色模式调用方不启用。
 */
internal fun Modifier.fitGlassEdgeHighlight(
    shape: Shape,
    alpha: Float = 0.28f,
    lineHeight: Dp = 0.75.dp,
    circular: Boolean = false,
    inset: Dp = 1.dp,
    light: Boolean = false,
    lightShadowAlpha: Float = 0.15f
): Modifier = drawWithContent {
    drawContent()
    val outline = shape.createOutline(size, layoutDirection, this)
    val clip = Path().apply { addOutline(outline) }
    clipPath(clip) {
        val w = size.width
        val h = size.height
        val t = lineHeight.toPx()
        val inPx = inset.toPx()
        val half = inPx + t / 2f
        // 注意：kyant 的 Capsule 走 roundedRectangleOutline 返回的是 Outline.Generic（路径轮廓），
        // 不能只认 Outline.Rounded，否则会退化成直角矩形描边、被胶囊裁掉两端，圆弧上根本没有高光。
        // 这里直接按形状求圆角半径，统一画内缩圆角矩形描边；clipPath 仍用真实轮廓兜底。
        val baseCorner: Float = when (outline) {
            is androidx.compose.ui.graphics.Outline.Rounded -> outline.roundRect.topLeftCornerRadius.x
            else -> when (shape) {
                is androidx.compose.foundation.shape.CornerBasedShape -> listOf(
                    shape.topStart, shape.topEnd, shape.bottomEnd, shape.bottomStart
                ).maxOf { it.toPx(size, this) }.coerceIn(0f, minOf(w, h) / 2f)
                else -> minOf(w, h) / 2f // Capsule 等胶囊/圆形：半径取短边一半
            }
        }
        val cornerPx = maxOf(0f, baseCorner - half)
        val left = half
        val top = half
        val rectW = (w - half * 2f).coerceAtLeast(0f)
        val rectH = (h - half * 2f).coerceAtLeast(0f)
        if (light) {
            // 浅色：下半圈冷灰细阴影（顶部透明 → 两侧/底部微显），只落在两侧下圆弧与底边
            val shadowBrush = Brush.verticalGradient(
                0f to Color(0xFF5B6072).copy(alpha = 0f),
                0.56f to Color(0xFF5B6072).copy(alpha = lightShadowAlpha * 0.35f),
                1f to Color(0xFF5B6072).copy(alpha = lightShadowAlpha),
                startY = 0f,
                endY = h
            )
            drawRoundRect(
                brush = shadowBrush,
                topLeft = Offset(left, top),
                size = Size(rectW, rectH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = t + 0.5.dp.toPx())
            )
            // 上半圈白色高光（顶部中间最亮、向左右渐隐），只画到 56% 高度，下半圈不画白线
            val whiteBrush = Brush.horizontalGradient(
                0f to Color.White.copy(alpha = 0f),
                0.04f to Color.White.copy(alpha = alpha * 0.22f),
                0.09f to Color.White.copy(alpha = alpha * 0.50f),
                0.15f to Color.White.copy(alpha = alpha * 0.76f),
                0.24f to Color.White.copy(alpha = alpha * 0.92f),
                0.36f to Color.White.copy(alpha = alpha),
                0.50f to Color.White.copy(alpha = alpha),
                0.64f to Color.White.copy(alpha = alpha),
                0.76f to Color.White.copy(alpha = alpha * 0.92f),
                0.85f to Color.White.copy(alpha = alpha * 0.76f),
                0.91f to Color.White.copy(alpha = alpha * 0.50f),
                0.96f to Color.White.copy(alpha = alpha * 0.22f),
                1f to Color.White.copy(alpha = 0f),
                startX = 0f,
                endX = w
            )
            clipRect(left = 0f, top = 0f, right = w, bottom = h * 0.56f) {
                drawRoundRect(
                    brush = whiteBrush,
                    topLeft = Offset(left, top),
                    size = Size(rectW, rectH),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
                    style = Stroke(width = t)
                )
            }
        } else {
            // 亮区往两端延伸得更远、过渡更缓：一直亮到接近圆弧中段，再柔和收暗到两端的透明
            val brush = Brush.horizontalGradient(
                0f to Color.White.copy(alpha = 0f),
                0.03f to Color.White.copy(alpha = alpha * 0.16f),
                0.07f to Color.White.copy(alpha = alpha * 0.42f),
                0.12f to Color.White.copy(alpha = alpha * 0.68f),
                0.18f to Color.White.copy(alpha = alpha * 0.88f),
                0.28f to Color.White.copy(alpha = alpha * 0.97f),
                0.36f to Color.White.copy(alpha = alpha),
                0.50f to Color.White.copy(alpha = alpha),
                0.64f to Color.White.copy(alpha = alpha),
                0.72f to Color.White.copy(alpha = alpha * 0.97f),
                0.82f to Color.White.copy(alpha = alpha * 0.88f),
                0.88f to Color.White.copy(alpha = alpha * 0.68f),
                0.93f to Color.White.copy(alpha = alpha * 0.42f),
                0.97f to Color.White.copy(alpha = alpha * 0.16f),
                1f to Color.White.copy(alpha = 0f),
                startX = 0f,
                endX = w
            )
            drawRoundRect(
                brush = brush,
                topLeft = Offset(left, top),
                size = Size(rectW, rectH),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(cornerPx, cornerPx),
                style = Stroke(width = t)
            )
        }
    }
}

/**
 * 键盘展开期间弹窗/底部弹层的降级态：暂停实时 blur/lens 采样，但不能退成纯色白卡，
 * 而是用半透明渐变底 + 亮边描边 + 柔和阴影维持静态磨砂玻璃观感。
 */
val LocalStaticGlassStyle = compositionLocalOf { false }

/**
 * 静态磨砂玻璃表面：完全不采样背景（无运行时着色器），只靠渐变底、亮边与阴影保留玻璃质感。
 * 用于键盘展开期间的弹窗卡片、底部弹层，以及其中输入框/按钮/标签的玻璃降级态。
 */
internal fun Modifier.fitStaticGlassSurface(
    shape: Shape,
    dark: Boolean,
    tint: Color? = null,
    surfaceColor: Color? = null,
    shadowRadius: Dp = 0.dp,
    shadowOffsetY: Dp = 2.dp,
    shadowAlpha: Float? = null,
    rimAlpha: Float = 1f,
    borderWidth: Dp = 1.dp
): Modifier {
    val fill: Brush = when {
        tint != null -> Brush.verticalGradient(
            listOf(tint.copy(alpha = 0.96f), tint.copy(alpha = 0.86f))
        )
        surfaceColor != null -> {
            val top = surfaceColor.copy(alpha = (surfaceColor.alpha + 0.30f).coerceAtMost(0.90f))
            val bottom = surfaceColor.copy(alpha = (surfaceColor.alpha + 0.20f).coerceAtMost(0.84f))
            Brush.verticalGradient(listOf(top, bottom))
        }
        dark -> Brush.verticalGradient(
            listOf(Color(0xFF26262A).copy(alpha = 0.995f), Color(0xFF1E1E21).copy(alpha = 0.985f))
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.995f), Color(0xFFF1F5FC).copy(alpha = 0.985f))
        )
    }
    val rim: Brush = if (dark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.10f * rimAlpha), Color.White.copy(alpha = 0.03f * rimAlpha))
        )
    } else {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.95f * rimAlpha), Color(0xFFB4C0D6).copy(alpha = 0.55f * rimAlpha))
        )
    }
    val base = if (shadowRadius > 0.dp) {
        val alpha = shadowAlpha ?: if (dark) 0.35f else 0.10f
        Modifier.shadow(
            elevation = shadowRadius,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = alpha),
            spotColor = Color.Black.copy(alpha = alpha)
        )
    } else Modifier
    return base
        .background(fill, shape)
        .border(borderWidth, rim, shape)
}

/**
 * In-page liquid glass surface (capsule field, bar, pill...) sampled from the ambient backdrop.
 * Mirrors [LiquidGlassButton]: vibrancy -> blur -> lens, bright rim highlight, soft shadow and
 * inner light; when backdrop is unavailable or the system asks to reduce transparency it degrades
 * to a translucent solid surface instead.
 */
@Composable
fun Modifier.fitLiquidGlassSurface(
    shape: Shape,
    blurRadius: Dp = 4.dp,
    refractionHeight: Dp = 16.dp,
    refractionAmount: Dp = 26.dp,
    depthEffect: Boolean = true,
    chromaticAberration: Boolean = false,
    tint: Color? = null,
    surfaceColor: Color? = null,
    shadowRadius: Dp = 12.dp,
    shadowOffsetY: Dp = 3.dp,
    shadowAlpha: Float? = null,
    shadowEnabled: Boolean = true,
    innerLight: Float? = null,
    fallbackColor: Color? = null,
    allowLightEdgeHighlight: Boolean = true
): Modifier {
    val backdrop = LocalSurfaceBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val previewLight = !dark && allowLightEdgeHighlight && LocalFitLightEdgeHighlightPreview.current
    val useGlass = backdrop != null && !visual.useOpaqueFallback
    if (!useGlass || backdrop == null) {
        if (LocalStaticGlassStyle.current && !visual.useOpaqueFallback) {
            // 输入框等控件用自身的半透明底色（fallbackColor / 错误色）叠在静态磨砂卡片上，保持层次可辨。
            return this.fitStaticGlassSurface(
                shape = shape,
                dark = dark,
                tint = tint,
                surfaceColor = surfaceColor ?: fallbackColor,
                shadowRadius = if (shadowEnabled) shadowRadius else 0.dp,
                shadowOffsetY = shadowOffsetY,
                shadowAlpha = shadowAlpha
            )
        }
        val fallback = fallbackColor ?: if (dark) FitDarkPalette.Tonal.copy(alpha = 0.92f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        return this
            .background(fallback, shape)
            .then(
                if (dark) Modifier
                else Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
            )
    }
    val baseSurface = surfaceColor ?: if (dark) FitDarkPalette.ButtonSurface.copy(alpha = FitDarkPalette.ButtonSurfaceAlpha)
        else Color(0xFFFAFAFA).copy(alpha = 0.5f)
    val resolvedShadowAlpha = shadowAlpha ?: if (dark) 0.32f else 0.12f
    val resolvedInnerLight = innerLight ?: if (dark) 0.06f else if (previewLight) 0.10f else 0.5f
    val noEdge = LocalFitGlassInsideDialog.current
    return this.then(
        Modifier.drawBackdrop(
            backdrop = backdrop,
            shape = { shape },
            effects = {
                vibrancy()
                blur(blurRadius.toPx())
                lens(
                    refractionHeight = refractionHeight.toPx(),
                    refractionAmount = refractionAmount.toPx(),
                    depthEffect = depthEffect,
                    chromaticAberration = chromaticAberration
                )
            },
            highlight = { if (dark || previewLight) null else fitGlassHighlight() },
            shadow = if (shadowEnabled) {
                {
                    Shadow(
                        radius = shadowRadius,
                        offset = DpOffset(0.dp, shadowOffsetY),
                        color = if (previewLight) Color(0xFF5B6072).copy(alpha = 0.14f)
                        else Color.Black.copy(alpha = resolvedShadowAlpha)
                    )
                }
            } else null,
            innerShadow = {
                InnerShadow(
                    radius = 8.dp,
                    offset = DpOffset(0.dp, 1.dp),
                    color = Color.White.copy(alpha = resolvedInnerLight)
                )
            },
            onDrawSurface = {
                if (tint != null) {
                    drawRect(tint, blendMode = BlendMode.Hue)
                    drawRect(tint.copy(alpha = 0.75f))
                } else {
                    drawRect(baseSurface)
                }
            }
        )
    ).then(
        when {
            dark && !noEdge -> Modifier.fitGlassEdgeHighlight(shape, alpha = 0.26f, circular = shape == CircleShape)
            previewLight && !noEdge -> Modifier.fitGlassEdgeHighlight(
                shape,
                alpha = 0.95f,
                circular = shape == CircleShape,
                light = true,
                lightShadowAlpha = 0.15f
            )
            else -> Modifier
        }
    )
}

/** 扁平卡片填充色：浅色 #FFFFFF，深色 #222225（对齐麻薯深色卡片，不透明纯色，无渐变、无高光描边）。 */
val FlatCardLight = Color(0xFFFFFFFF)
val FlatCardDark = FitDarkPalette.Card

@Composable
fun flatCardColor(): Color {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    return if (dark) FlatCardDark else FlatCardLight
}

/**
 * 内容卡片用的扁平纯色表面：贴在页面/卡片/面板里、随内容滚动的卡片一律用它。
 * 纯色填充（浅 #FFFFFF / 深 #1C1C1C）+ 原有柔和投影，无渐变、无高亮描边。
 */
@Composable
fun Modifier.fitFlatCardSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    color: Color? = null,
    shadowElevation: Dp = 10.dp,
    shadowAlpha: Float? = null
): Modifier {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val opaque = LocalVisualEffects.current.useOpaqueFallback
    val fill = color ?: if (dark) FlatCardDark else FlatCardLight
    val alpha = shadowAlpha ?: if (dark) .38f else .10f
    val base = if (!opaque && shadowElevation > 0.dp) {
        Modifier.shadow(
            elevation = shadowElevation,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = alpha),
            spotColor = Color.Black.copy(alpha = alpha)
        )
    } else Modifier
    return this.then(base).background(fill, shape)
}

/**
 * Card surface for [GlassPanel]. In-flow cards that scroll with content are flat solid cards
 * (see [fitFlatCardSurface]); only floating overlays (dropdown menus, popup action menus) pass
 * [floating] = true to keep the light glass gradient fill / rim / soft shadow.
 */
@Composable
fun Modifier.fitGlassCardSurface(
    shape: Shape = RoundedCornerShape(24.dp),
    solidSurface: Boolean = false,
    floating: Boolean = false
): Modifier {
    val effects = LocalVisualEffects.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val opaque = effects.useOpaqueFallback
    if (!floating) {
        return this.fitFlatCardSurface(
            shape = shape,
            shadowElevation = 10.dp,
            shadowAlpha = if (dark) .38f else .10f
        )
    }
    val fillBrush: Brush = when {
        // 弹出菜单等浮层使用更实的底色，避免下层内容透上来影响文字可读性。
        solidSurface || opaque -> Brush.verticalGradient(
            listOf(colors.surface.copy(alpha = .97f), colors.surface.copy(alpha = .93f))
        )
        dark -> Brush.verticalGradient(listOf(Color.White.copy(alpha = .115f), Color.White.copy(alpha = .05f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = .74f), Color.White.copy(alpha = .46f)))
    }
    val rimBrush: Brush = when {
        opaque -> Brush.verticalGradient(listOf(colors.outlineVariant.copy(alpha = .6f), colors.outlineVariant.copy(alpha = .35f)))
        dark -> Brush.verticalGradient(listOf(Color.White.copy(alpha = .30f), Color.White.copy(alpha = .05f)))
        else -> Brush.verticalGradient(listOf(Color.White.copy(alpha = .95f), Color.White.copy(alpha = .28f)))
    }
    val shadowAlpha = if (dark) .38f else .10f
    return this
        .shadow(
            elevation = if (opaque) 0.dp else 10.dp,
            shape = shape,
            clip = false,
            ambientColor = Color.Black.copy(alpha = shadowAlpha),
            spotColor = Color.Black.copy(alpha = shadowAlpha)
        )
        .background(fillBrush, shape)
        .border(1.dp, rimBrush, shape)
}

/**
 * Capsule liquid-glass search field shared by the template square and the sharing manager.
 */
@Composable
fun GlassSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
    inputModifier: Modifier = Modifier,
    height: Dp = 44.dp,
    leadingIconRes: Int? = null,
    showClear: Boolean = false,
    clearContentDescription: String = "清除搜索",
    clearTestTag: String? = null,
    onClear: () -> Unit = {}
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(percent = 50)
    val dark = colors.background.luminance() < 0.5f
    var focused by remember { mutableStateOf(false) }
    val focusGlow = if (focused) 1f else 0f
    Box(
        if (dark) {
            // 深色改版：麻薯实拍纯色胶囊 #333337，无描边、无亮边
            modifier
                .height(height)
                .clip(shape)
                .background(FitDarkPalette.Field)
        } else {
            modifier
                .height(height)
                .fitLiquidGlassSurface(
                    shape = shape,
                    blurRadius = 4.dp,
                    refractionHeight = 16.dp,
                    refractionAmount = 26.dp,
                    depthEffect = true,
                    shadowRadius = 10.dp,
                    shadowOffsetY = 2.dp,
                    allowLightEdgeHighlight = false
                )
                .border(1.5.dp, colors.primary.copy(alpha = 0.55f * focusGlow), shape)
        }
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (leadingIconRes != null) {
                Icon(
                    painter = painterResource(leadingIconRes),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.width(8.dp))
            }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) {
                    Text(
                        placeholder,
                        color = if (dark) FitDarkPalette.OnSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.8f),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.then(inputModifier),
                    singleLine = true,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                    cursorBrush = SolidColor(colors.primary),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSearch() })
                )
            }
            AnimatedVisibility(
                visible = showClear,
                enter = fadeIn(tween(140)) + scaleIn(tween(140), initialScale = 0.8f),
                exit = fadeOut(tween(120)) + scaleOut(tween(120), targetScale = 0.8f)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .size(28.dp)
                            .clip(CircleShape)
                            .clickable(role = Role.Button, onClick = onClear)
                            .semantics { this.contentDescription = clearContentDescription }
                            .then(if (clearTestTag != null) Modifier.testTag(clearTestTag) else Modifier),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(com.fitnote.app.R.drawable.ic_close),
                            contentDescription = null,
                            tint = colors.onSurfaceVariant,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

/**
 * Glass-styled text input (label + liquid glass field + optional supporting text) used by glass
 * dialogs/forms so they no longer fall back to plain Material OutlinedTextField chrome.
 */
@Composable
fun GlassInputField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    enabled: Boolean = true,
    singleLine: Boolean = false,
    minLines: Int = 1,
    maxLines: Int = Int.MAX_VALUE,
    isError: Boolean = false,
    inputModifier: Modifier = Modifier,
    supportingText: (@Composable () -> Unit)? = null
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val shape: Shape = when {
        !dark -> RoundedCornerShape(16.dp)
        singleLine -> RoundedCornerShape(percent = 50)
        else -> RoundedCornerShape(20.dp)
    }
    var focused by remember { mutableStateOf(false) }
    val focusGlow = if (focused) 1f else 0f
    val shake = remember { Animatable(0f) }
    val density = LocalDensity.current
    val motionEnabled = LocalMotionEnabled.current
    var previousError by remember { mutableStateOf(false) }
    Column(modifier) {
        Box(
            if (dark) {
                // 深色改版：麻薯实拍纯色输入框——#333337 胶囊、错误态红 12%，不加描边/亮边
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) 50.dp else 96.dp)
                    .clip(shape)
                    .background(if (isError) colors.error.copy(alpha = 0.12f) else FitDarkPalette.Field)
                    .padding(horizontal = 18.dp, vertical = 12.dp)
            } else {
                Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (singleLine) 50.dp else 96.dp)
                    .fitLiquidGlassSurface(
                        shape = shape,
                        blurRadius = 3.dp,
                        refractionHeight = 14.dp,
                        refractionAmount = 22.dp,
                        shadowEnabled = false,
                        surfaceColor = if (isError) colors.errorContainer.copy(alpha = .45f) else null,
                        fallbackColor = colors.surfaceVariant.copy(alpha = .45f),
                        allowLightEdgeHighlight = false
                    )
                    .border(
                        1.5.dp,
                        if (isError) colors.error.copy(alpha = 0.75f)
                        else colors.primary.copy(alpha = 0.55f * focusGlow),
                        shape
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            }
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) colors.error else if (dark) FitDarkPalette.OnSurfaceVariant else colors.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth()) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (dark) FitDarkPalette.OnSurfaceVariant else colors.onSurfaceVariant.copy(alpha = 0.55f)
                        )
                    }
                    BasicTextField(
                        value = value,
                        onValueChange = onValueChange,
                        modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused }.then(inputModifier),
                        enabled = enabled,
                        singleLine = singleLine,
                        minLines = if (singleLine) 1 else minLines,
                        maxLines = if (singleLine) 1 else maxLines,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = .5f)
                        ),
                        cursorBrush = SolidColor(colors.primary)
                    )
                }
            }
        }
        supportingText?.let {
            Box(Modifier.padding(top = 4.dp, start = 4.dp)) { it() }
        }
    }
}

/**
 * Lightweight glass card for list content, matching [Panel]'s gradient fill / rim / soft shadow
 * (no per-card backdrop sampling so long lists stay smooth), with optional click handling whose
 * ripple is clipped to the glass shape.
 */
@Composable
fun GlassPanel(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    shape: Shape = RoundedCornerShape(24.dp),
    contentPadding: PaddingValues = PaddingValues(18.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(6.dp),
    solidSurface: Boolean = false,
    floating: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fitGlassCardSurface(shape, solidSurface = solidSurface, floating = floating)
            .then(
                if (onClick != null) {
                    Modifier
                        .clip(shape)
                        .clickable(onClick = onClick)
                        .fitPressFeedback(pressDelayMs = 90)
                } else Modifier
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content
    )
}


