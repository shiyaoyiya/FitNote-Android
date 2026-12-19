package com.fitnote.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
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
fun Modifier.fitGlassCardSurface(shape: Shape = RoundedCornerShape(24.dp)): Modifier {
    val effects = LocalVisualEffects.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val opaque = effects.useOpaqueFallback
    val fillBrush: Brush = when {
        opaque -> Brush.verticalGradient(listOf(colors.surface.copy(alpha = .97f), colors.surface.copy(alpha = .97f)))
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
    height: Dp = 44.dp
) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(percent = 50)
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
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.CenterStart
    ) {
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
            modifier = Modifier.fillMaxWidth().then(inputModifier),
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
            cursorBrush = SolidColor(colors.primary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onSearch() })
        )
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
    val shape = RoundedCornerShape(16.dp)
    Column(modifier) {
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
                        modifier = Modifier.fillMaxWidth().then(inputModifier),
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
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier
            .fitGlassCardSurface(shape)
            .then(
                if (onClick != null) {
                    Modifier.clip(shape).clickable(onClick = onClick)
                } else Modifier
            )
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content
    )
}