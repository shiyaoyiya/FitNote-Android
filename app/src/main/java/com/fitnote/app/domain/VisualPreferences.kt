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
 * Resolves the user's visual choices together with platform accessibility signals.
 * A visual preference only changes presentation; it never gates an action or its data.
 */
object VisualPreferences {
    fun resolve(settings: ThemeSettings, system: SystemVisualState): VisualEffectsPlan {
        val useBackdrop: Boolean
        val reason: GlassFallbackReason
        when {
            system.reduceTransparency || system.highContrast -> {
                useBackdrop = false
                reason = GlassFallbackReason.REDUCED_TRANSPARENCY
            }
            !settings.liquidGlassEnabled -> {
                useBackdrop = false
                reason = GlassFallbackReason.USER_DISABLED
            }
            settings.glassAutoDegrade && system.reduceMotion -> {
                useBackdrop = false
                reason = GlassFallbackReason.REDUCED_MOTION
            }
            else -> {
                useBackdrop = true
                reason = GlassFallbackReason.NONE
            }
        }
        return VisualEffectsPlan(
            useBackdrop = useBackdrop,
            useBubbleFill = settings.bubbleFill,
            useOpaqueFallback = !useBackdrop,
            fallbackReason = reason
        )
    }
}
