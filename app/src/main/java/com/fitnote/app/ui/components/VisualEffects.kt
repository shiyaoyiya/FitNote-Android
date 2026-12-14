package com.fitnote.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import com.fitnote.app.domain.VisualPreferences
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.domain.ThemeSettings
import com.kyant.backdrop.Backdrop

val LocalVisualEffects = staticCompositionLocalOf {
    VisualPreferences.resolve(ThemeSettings(), SystemVisualState())
}

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
