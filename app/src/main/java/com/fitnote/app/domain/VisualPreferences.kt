package com.fitnote.app.domain

enum class GlassFallbackReason {
    NONE,
    USER_DISABLED,
    REDUCED_MOTION,
    REDUCED_TRANSPARENCY
}

data class SystemVisualState(
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    val highContrast: Boolean = false
)

data class VisualEffectsPlan(
    val useBackdrop: Boolean,
    val useBubbleFill: Boolean,
    val useOpaqueFallback: Boolean,
    val fallbackReason: GlassFallbackReason
)

/**
 * Resolves the liquid glass presentation.
 *
 * Liquid glass is FitNote's only visual style: there is no user-facing switch and legacy
 * `liquidGlassEnabled` values in old backups are ignored. Only system-level readability
 * signals (reduce transparency / high contrast) degrade glass to an opaque surface.
 * Reduced motion no longer disables glass because the glass itself is static.
 */
object VisualPreferences {
    fun resolve(settings: ThemeSettings, system: SystemVisualState): VisualEffectsPlan {
        val degraded = system.reduceTransparency || system.highContrast
        return VisualEffectsPlan(
            useBackdrop = !degraded,
            useBubbleFill = settings.bubbleFill,
            useOpaqueFallback = degraded,
            fallbackReason = if (degraded) GlassFallbackReason.REDUCED_TRANSPARENCY else GlassFallbackReason.NONE
        )
    }
}