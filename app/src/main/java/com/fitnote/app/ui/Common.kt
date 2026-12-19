package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.LocalVisualEffects

@Composable
fun ScreenTitle(title: String? = null, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            if (!title.isNullOrEmpty()) Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.invoke()
    }
}

/**
 * Lightweight glass card for page content: translucent gradient fill with a bright top rim
 * and soft drop shadow. It deliberately does not sample the backdrop per card — real-time
 * refraction is reserved for fixed foreground layers (tab bar, sheets) so scrolling stays smooth.
 * Under system reduce-transparency / high-contrast it falls back to an opaque surface.
 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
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
    Column(
        modifier
            .shadow(
                elevation = if (opaque) 0.dp else 10.dp,
                shape = shape,
                clip = false,
                ambientColor = Color.Black.copy(alpha = shadowAlpha),
                spotColor = Color.Black.copy(alpha = shadowAlpha)
            )
            .background(fillBrush, shape)
            .border(1.dp, rimBrush, shape)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

@Composable
fun EmptyHint(text: String) {
    Panel(Modifier.fillMaxWidth()) { Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

fun colorFromHex(value: String, fallback: Color = Color(0xFF378BFF)): Color = runCatching {
    val clean = value.removePrefix("#").let { if (it.length == 6) "FF$it" else it }
    Color(android.graphics.Color.parseColor("#$clean"))
}.getOrDefault(fallback)

fun formatNumber(value: Double): String = if (value == value.toLong().toDouble()) value.toLong().toString() else "%.1f".format(value)