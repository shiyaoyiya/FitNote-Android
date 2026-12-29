package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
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
 * Flat solid card for page content: opaque fill (light #FFFFFF / dark #1C1C1C) with a soft drop
 * shadow, no gradient and no highlight rim. Cards are attached to the page and scroll with it,
 * so the decorative glass look was dropped; real glass is reserved for floating layers/controls.
 */
@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val effects = LocalVisualEffects.current
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val opaque = effects.useOpaqueFallback
    val fill: Color = if (dark) Color(0xFF222225) else Color.White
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
            .background(fill, shape)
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