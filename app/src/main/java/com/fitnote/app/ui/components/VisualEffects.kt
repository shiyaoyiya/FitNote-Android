package com.fitnote.app.ui.components

import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.staticCompositionLocalOf
import com.fitnote.app.domain.GlassFallbackReason
import com.fitnote.app.domain.VisualEffectPlan
import com.kyant.backdrop.Backdrop

val LocalGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

val LocalVisualEffectPlan = compositionLocalOf {
    VisualEffectPlan(
        useBackdrop = false,
        useOpaqueFallback = false,
        useBubbleFill = true,
        fallbackReason = GlassFallbackReason.USER_DISABLED
    )
}
