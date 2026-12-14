package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualPreferencesTest {
    @Test
    fun liquidGlassIsOffByDefaultEvenWhenTheSystemCanAnimateBackdrops() {
        val plan = VisualPreferences.resolve(
            settings = ThemeSettings(),
            system = SystemVisualState()
        )

        assertFalse(plan.useBackdrop)
        assertEquals(GlassFallbackReason.USER_DISABLED, plan.fallbackReason)
        assertTrue(plan.useBubbleFill)
    }

    @Test
    fun enabledLiquidGlassUsesBackdropOnlyWithoutReducedTransparency() {
        val plan = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = true),
            system = SystemVisualState()
        )

        assertTrue(plan.useBackdrop)
        assertEquals(GlassFallbackReason.NONE, plan.fallbackReason)
    }

    @Test
    fun reduceMotionHonorsTheAutomaticFallbackPreference() {
        val automatic = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = true),
            system = SystemVisualState(reduceMotion = true)
        )
        val manual = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = false),
            system = SystemVisualState(reduceMotion = true)
        )

        assertEquals(GlassFallbackReason.REDUCED_MOTION, automatic.fallbackReason)
        assertFalse(automatic.useBackdrop)
        assertEquals(GlassFallbackReason.NONE, manual.fallbackReason)
        assertTrue(manual.useBackdrop)
    }

    @Test
    fun reducedTransparencyAndHighContrastAlwaysForceReadableSolidSurfaces() {
        val transparency = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = false),
            system = SystemVisualState(reduceTransparency = true)
        )
        val highContrast = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = false),
            system = SystemVisualState(highContrastText = true)
        )

        assertEquals(GlassFallbackReason.REDUCED_TRANSPARENCY, transparency.fallbackReason)
        assertFalse(transparency.useBackdrop)
        assertTrue(transparency.useOpaqueFallback)
        assertEquals(GlassFallbackReason.REDUCED_TRANSPARENCY, highContrast.fallbackReason)
        assertFalse(highContrast.useBackdrop)
        assertTrue(highContrast.useOpaqueFallback)
    }

    @Test
    fun bubbleFillRemainsAnIndependentManualPreference() {
        val enabled = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = false, bubbleFill = true),
            system = SystemVisualState(reduceMotion = true)
        )
        val disabled = VisualPreferences.resolve(
            settings = ThemeSettings(liquidGlassEnabled = true, bubbleFill = false),
            system = SystemVisualState()
        )

        assertTrue(enabled.useBubbleFill)
        assertFalse(disabled.useBubbleFill)
        assertTrue(disabled.useBackdrop)
    }
}
