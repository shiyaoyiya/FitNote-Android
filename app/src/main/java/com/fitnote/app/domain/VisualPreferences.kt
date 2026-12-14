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
    val highContrastText: Boolean = false
)

data class VisualEffectPlan(
    val useBackdrop: Boolean,
    val useOpaqueFallback: Boolean,
    val useBubbleFill: Boolean,
    val fallbackReason: GlassFallbackReason
) {
    val statusLabel: String
        get() = when (fallbackReason) {
            GlassFallbackReason.NONE -> "玻璃：完整"
            GlassFallbackReason.USER_DISABLED -> "玻璃：已关闭"
            GlassFallbackReason.REDUCED_MOTION,
            GlassFallbackReason.REDUCED_TRANSPARENCY -> "玻璃：纯色降级"
        }
}

/**
 * Resolves manual visual preferences together with accessibility choices.
 *
 * Liquid glass stays opt-in. Reduced motion follows the user's automatic-degrade
 * preference, while an explicit reduced-transparency or high-contrast system need
 * always produces an opaque, readable surface.
 */
object VisualPreferences {
    fun resolve(settings: ThemeSettings, system: SystemVisualState): VisualEffectPlan {
        val reason = when {
            !settings.liquidGlassEnabled -> GlassFallbackReason.USER_DISABLED
            system.reduceTransparency || system.highContrastText -> GlassFallbackReason.REDUCED_TRANSPARENCY
            system.reduceMotion && settings.glassAutoDegrade -> GlassFallbackReason.REDUCED_MOTION
            else -> GlassFallbackReason.NONE
        }
        return VisualEffectPlan(
            useBackdrop = reason == GlassFallbackReason.NONE,
            useOpaqueFallback = reason == GlassFallbackReason.REDUCED_MOTION ||
                reason == GlassFallbackReason.REDUCED_TRANSPARENCY,
            useBubbleFill = settings.bubbleFill,
            fallbackReason = reason
        )
    }
}
