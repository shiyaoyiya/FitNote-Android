package com.fitnote.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SliderStepAndEdgeTest {

    private val range = 15f..300f

    @Test
    fun `slider snaps to multiples of five`() {
        assertEquals(15f, snapSliderValue(15f, range, 5f), 1e-4f)
        assertEquals(15f, snapSliderValue(16.4f, range, 5f), 1e-4f)
        assertEquals(15f, snapSliderValue(17.4f, range, 5f), 1e-4f)
        assertEquals(20f, snapSliderValue(17.6f, range, 5f), 1e-4f)
        assertEquals(20f, snapSliderValue(22.4f, range, 5f), 1e-4f)
        assertEquals(25f, snapSliderValue(22.6f, range, 5f), 1e-4f)
        assertEquals(300f, snapSliderValue(298f, range, 5f), 1e-4f)
        assertEquals(300f, snapSliderValue(999f, range, 5f), 1e-4f)
        assertEquals(15f, snapSliderValue(0f, range, 5f), 1e-4f)
    }

    @Test
    fun `legacy non multiple value falls back to nearest step`() {
        // 旧偏好 22 秒 → 20 秒；23 秒 → 25 秒
        assertEquals(20f, snapSliderValue(22f, range, 5f), 1e-4f)
        assertEquals(25f, snapSliderValue(23f, range, 5f), 1e-4f)
    }

    @Test
    fun `no step size keeps continuous clamped value`() {
        assertEquals(42.3f, snapSliderValue(42.3f, range, 0f), 1e-4f)
        assertEquals(15f, snapSliderValue(2f, range, 0f), 1e-4f)
    }

    @Test
    fun `edge stretch saturates at max and respects sign`() {
        val max = 26.25f // 约 10dp @ 420dpi
        val right = sliderEdgeStretchPx(10000f, max)
        val left = sliderEdgeStretchPx(-10000f, max)
        assertTrue(right > max * 0.99f && right <= max + 1e-4f)
        assertTrue(left < -max * 0.99f && left >= -max - 1e-4f)
        assertEquals(0f, sliderEdgeStretchPx(0f, max), 0f)
    }

    @Test
    fun `edge stretch grows monotonically with drag`() {
        val max = 26.25f
        var previous = 0f
        for (px in listOf(2f, 8f, 20f, 60f, 200f)) {
            val current = sliderEdgeStretchPx(px, max)
            assertTrue("越拖越远", current > previous)
            assertTrue(current < max)
            previous = current
        }
    }
}