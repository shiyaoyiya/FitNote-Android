package com.fitnote.app.ui.components

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.fitnote.app.domain.VisualPreferences
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.domain.ThemeSettings
import com.kyant.backdrop.Backdrop

val LocalVisualEffects = staticCompositionLocalOf {
    VisualPreferences.resolve(ThemeSettings(), SystemVisualState())
}

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/**
 * Backdrop recorded from the ambient background only. In-page glass controls (buttons, toggles,
 * sliders) live inside the page layer that feeds [LocalGlassBackdrop]; letting them draw that same
 * layer would make a RenderNode reference itself. Sampling the ambient layer is safe and still
 * gives live vibrancy / blur / lens refraction.
 */
val LocalSurfaceBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** True while composing the content of a glass bottom sheet, so nested glass drops its own shadow. */
val LocalGlassOnGlass = staticCompositionLocalOf { false }

/** Bottom inset scrollable pages add so their last item can scroll clear of the floating glass tab bar. */
val LocalBottomContentInset = staticCompositionLocalOf { 0.dp }

/** Height of the floating glass tab bar plus its margins. */
val GlassTabBarInset: Dp = 112.dp