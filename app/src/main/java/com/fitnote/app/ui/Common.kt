package com.fitnote.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.GlassSurface
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalVisualEffectPlan

@Composable
fun ScreenTitle(title: String, subtitle: String? = null, action: (@Composable () -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        action?.invoke()
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    val effects = LocalVisualEffectPlan.current
    val backdrop = LocalGlassBackdrop.current
    val tint = MaterialTheme.colorScheme.surface.copy(alpha = .78f)
    val solidTint = MaterialTheme.colorScheme.surface.copy(alpha = .97f)
    val panelContent: @Composable () -> Unit = {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { content() }
    }
    if (backdrop != null && (effects.useBackdrop || effects.useOpaqueFallback)) {
        GlassSurface(
            backdrop = backdrop,
            modifier = modifier,
            shape = shape,
            tint = tint,
            liquid = effects.useBackdrop,
            fallbackTint = solidTint,
            content = { panelContent() }
        )
    } else {
        ElevatedCard(
            modifier,
            shape = shape,
            colors = CardDefaults.elevatedCardColors(containerColor = tint)
        ) {
            panelContent()
        }
    }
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
