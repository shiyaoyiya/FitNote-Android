package com.fitnote.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = FitNoteBlue,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDCEEFF),
    onPrimaryContainer = Color(0xFF003A75),
    secondary = FitNoteBlue,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFDCEEFF),
    onSecondaryContainer = Color(0xFF003A75),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = Color(0xFFE8EEF6),
    onSurfaceVariant = LightSecondaryText
)

private val DarkColors = darkColorScheme(
    primary = FitNoteBlueDark,
    onPrimary = Color.White,
    primaryContainer = Color(0xFF343438),
    onPrimaryContainer = Color.White,
    secondary = Color(0xFFC7C7CC),
    onSecondary = Color(0xFF2A2A2D),
    secondaryContainer = Color(0xFF343438),
    onSecondaryContainer = Color.White,
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = Color(0xFF333337),
    onSurfaceVariant = DarkSecondaryText,
    outline = Color(0xFF8E8E93),
    outlineVariant = Color(0xFF3A3A3E),
    error = Color(0xFFEB534E),
    onError = Color.White
)

@Composable
fun FitNoteTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = FitNoteTypography,
    ) {
        Surface(color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onBackground, content = content)
    }
}
