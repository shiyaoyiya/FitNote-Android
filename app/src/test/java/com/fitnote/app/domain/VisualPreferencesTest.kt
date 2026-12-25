package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VisualPreferencesTest {
    @Test
    fun liquidGlassIsTheOnlyStyleAndIsOnByDefault() {
        val plan = VisualPreferences.resolve(ThemeSettings(), SystemVisualState())

        assertTrue(plan.useBackdrop)
        assertFalse(plan.useOpaqueFallback)
        assertTrue(plan.useBubbleFill)
        assertEquals(GlassFallbackReason.NONE, plan.fallbackReason)
    }

    @Test
    fun legacyGlassSwitchValueInOldBackupsIsIgnored() {
        val plan = VisualPreferences.resolve(
            ThemeSettings(liquidGlassEnabled = false, glassAutoDegrade = true),
            SystemVisualState()
        )

        assertTrue(plan.useBackdrop)
        assertFalse(plan.useOpaqueFallback)
        assertEquals(GlassFallbackReason.NONE, plan.fallbackReason)
    }

    @Test
    fun reducedMotionDoesNotDisableStaticGlass() {
        val plan = VisualPreferences.resolve(
            ThemeSettings(glassAutoDegrade = true),
            SystemVisualState(reduceMotion = true)
        )

        assertTrue(plan.useBackdrop)
        assertEquals(GlassFallbackReason.NONE, plan.fallbackReason)
    }

    @Test
    fun reducedTransparencyAndHighContrastKeepAnOpaqueSurface() {
        listOf(
            SystemVisualState(reduceTransparency = true),
            SystemVisualState(highContrast = true)
        ).forEach { system ->
            val plan = VisualPreferences.resolve(ThemeSettings(), system)

            assertFalse(plan.useBackdrop)
            assertTrue(plan.useOpaqueFallback)
            assertEquals(GlassFallbackReason.REDUCED_TRANSPARENCY, plan.fallbackReason)
        }
    }

    @Test
    fun bubbleFillStaysAnIndependentPreference() {
        val on = VisualPreferences.resolve(ThemeSettings(bubbleFill = true), SystemVisualState())
        val off = VisualPreferences.resolve(ThemeSettings(bubbleFill = false), SystemVisualState())

        assertTrue(on.useBubbleFill)
        assertFalse(off.useBubbleFill)
        assertTrue(on.useBackdrop)
        assertTrue(off.useBackdrop)
    }
}