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
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.onFocusChanged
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
            listOf(Color(0xFF25272C).copy(alpha = 0.995f), Color(0xFF15171C).copy(alpha = 0.985f))
        )
        else -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.995f), Color(0xFFF1F5FC).copy(alpha = 0.985f))
        )
    }
    val rim: Brush = if (dark) {
        Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.34f * rimAlpha), Color.White.copy(alpha = 0.08f * rimAlpha))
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
    fallbackColor: Color? = null
): Modifier {
    val backdrop = LocalSurfaceBackdrop.current
    val visual = LocalVisualEffects.current
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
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
        val fallback = fallbackColor ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)
        return this
            .background(fallback, shape)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f), shape)
    }
    val baseSurface = surfaceColor ?: if (dark) Color(0xFF121212).copy(alpha = 0.42f) else Color(0xFFFAFAFA).copy(alpha = 0.5f)
    val resolvedShadowAlpha = shadowAlpha ?: if (dark) 0.32f else 0.12f
    val resolvedInnerLight = innerLight ?: if (dark) 0.16f else 0.5f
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
            highlight = { fitGlassHighlight() },
            shadow = if (shadowEnabled) {
                {
                    Shadow(
                        radius = shadowRadius,
                        offset = DpOffset(0.dp, shadowOffsetY),
                        color = Color.Black.copy(alpha = resolvedShadowAlpha)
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
    )
}

/**
 * Lightweight glass card surface matching [GlassPanel]'s gradient fill / rim / soft shadow
 * (no per-card backdrop sampling so long lists stay smooth).
 */
@Composable
fun Modifier.fitGlassCardSurface(
    shape: Shape = G2RoundedCornerShape(24.dp),
    solidSurface: Boolean = false
): Modifier {
    val effects = LocalVisualEffects.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val opaque = effects.useOpaqueFallback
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
    var focused by remember { mutableStateOf(false) }
    val focusGlow by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(160),
        label = "searchFieldFocus"
    )
    Box(
        modifier
            .height(height)
            .fitLiquidGlassSurface(
                shape = shape,
                blurRadius = 4.dp,
                refractionHeight = 16.dp,
                refractionAmount = 26.dp,
                depthEffect = true,
                shadowRadius = 10.dp,
                shadowOffsetY = 2.dp
            )
            .border(1.5.dp, colors.primary.copy(alpha = 0.55f * focusGlow), shape)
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
                        color = colors.onSurfaceVariant.copy(alpha = 0.8f),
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
    val shape: Shape = G2RoundedCornerShape(16.dp)
    var focused by remember { mutableStateOf(false) }
    val focusGlow by animateFloatAsState(
        targetValue = if (focused) 1f else 0f,
        animationSpec = tween(160),
        label = "inputFieldFocus"
    )
    val shake = remember { Animatable(0f) }
    val density = LocalDensity.current
    val motionEnabled = LocalMotionEnabled.current
    var previousError by remember { mutableStateOf(false) }
    LaunchedEffect(isError, motionEnabled) {
        if (isError && !previousError && motionEnabled) {
            val amp = with(density) { 5.dp.toPx() }
            shake.animateTo(
                0f,
                keyframes {
                    durationMillis = 300
                    0f at 0
                    amp at 55
                    -amp * 0.8f at 115
                    amp * 0.5f at 175
                    -amp * 0.25f at 235
                    0f at 300
                }
            )
        }
        previousError = isError
    }
    Column(modifier.graphicsLayer { translationX = shake.value }) {
        Box(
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
                    fallbackColor = colors.surfaceVariant.copy(alpha = .45f)
                )
                .border(
                    1.5.dp,
                    if (isError) colors.error.copy(alpha = 0.75f)
                    else colors.primary.copy(alpha = 0.55f * focusGlow),
                    shape
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Column(Modifier.fillMaxWidth()) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (isError) colors.error else colors.onSurfaceVariant
                )
                Spacer(Modifier.height(4.dp))
                Box(Modifier.fillMaxWidth()) {
                    if (value.isEmpty() && placeholder.isNotEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium,
                            color = colors.onSurfaceVariant.copy(alpha = 0.55f)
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
    shape: Shape = G2RoundedCornerShape(24.dp),
    contentPadding: PaddingValues = PaddingValues(18.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.spacedBy(6.dp),
    solidSurface: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fitGlassCardSurface(shape, solidSurface = solidSurface)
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