package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualPreferencesTest {
    @Test
    fun originalDefaultsUseSolidSurfaceAndBubbleFill() {
        val plan = VisualPreferences.resolve(ThemeSettings(), SystemVisualState())

        assertFalse(plan.useBackdrop)
        assertTrue(plan.useOpaqueFallback)
        assertTrue(plan.useBubbleFill)
        assertEquals(GlassFallbackReason.USER_DISABLED, plan.fallbackReason)
    }

    @Test
    fun manualGlassAndBubbleChoicesAreIndependent() {
        val glassOnly = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = true, bubbleFill = false),
            SystemVisualState()
        )
        val bubblesOnly = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = false, bubbleFill = true),
            SystemVisualState()
        )

        assertTrue(glassOnly.useBackdrop)
        assertFalse(glassOnly.useOpaqueFallback)
        assertFalse(glassOnly.useBubbleFill)
        assertFalse(bubblesOnly.useBackdrop)
        assertTrue(bubblesOnly.useOpaqueFallback)
        assertTrue(bubblesOnly.useBubbleFill)
    }

    @Test
    fun reducedMotionUsesTheConfiguredAutomaticFallback() {
        val automatic = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = true),
            SystemVisualState(reduceMotion = true)
        )
        val manual = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = false),
            SystemVisualState(reduceMotion = true)
        )

        assertFalse(automatic.useBackdrop)
        assertTrue(automatic.useOpaqueFallback)
        assertEquals(GlassFallbackReason.REDUCED_MOTION, automatic.fallbackReason)
        assertTrue(manual.useBackdrop)
        assertEquals(GlassFallbackReason.NONE, manual.fallbackReason)
    }

    @Test
    fun reducedTransparencyAndHighContrastAlwaysKeepAnOpaqueSurface() {
        listOf(
            SystemVisualState(reduceTransparency = true),
            SystemVisualState(highContrast = true)
        ).forEach { system ->
            val plan = VisualPreferences.resolve(
                ThemeSettings(liquidGlassEnabled = true, glassAutoDegrade = false),
                system
            )

            assertFalse(plan.useBackdrop)
            assertTrue(plan.useOpaqueFallback)
            assertEquals(GlassFallbackReason.REDUCED_TRANSPARENCY, plan.fallbackReason)
        }
    }

    @Test
    fun switchingGlassOffNeverChangesBubblePreference() {
        val before = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = true, bubbleFill = true),
            SystemVisualState()
        )
        val after = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = false, bubbleFill = true),
            SystemVisualState()
        )

        assertTrue(before.useBubbleFill)
        assertTrue(after.useBubbleFill)
    }
}
