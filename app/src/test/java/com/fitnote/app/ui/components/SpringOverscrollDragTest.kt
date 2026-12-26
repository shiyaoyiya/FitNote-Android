package com.fitnote.app.ui.components

import kotlin.math.abs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SpringOverscrollDragTest {

    private val maxPx = 84f // 约 32dp @ 420dpi

    private fun assertRes(
        expectedNextOffset: Float,
        expectedConsumedByOffset: Float,
        expectedListDelta: Float,
        actual: OverscrollDragResolution,
    ) {
        assertEquals(expectedNextOffset, actual.nextOffset, 1e-4f)
        assertEquals(expectedConsumedByOffset, actual.consumedByOffsetScroll, 1e-4f)
        assertEquals(expectedListDelta, actual.listScrollDelta, 1e-4f)
    }

    @Test
    fun `top bounce dragging up first cancels overscroll one to one`() {
        // 顶部回弹 offset 为负（内容下移）；手指上滑 scrollDelta 为正
        val res = resolveOverscrollDrag(currentOffset = -82f, scrollDelta = 10f, maxOverscrollPx = maxPx)
        assertRes(-72f, 10f, 0f, res)
    }

    @Test
    fun `top bounce dragging up past zero hands leftover delta to list scroll`() {
        val res = resolveOverscrollDrag(currentOffset = -82f, scrollDelta = 100f, maxOverscrollPx = maxPx)
        assertRes(0f, 82f, 18f, res)
    }

    @Test
    fun `dragging outward while overscrolled grows with rubber band resistance`() {
        // 顶部回弹时继续往下拖（scrollDelta 为负）：位移按指数饱和增长，不再是直接吞掉不增加
        val res = resolveOverscrollDrag(currentOffset = -20f, scrollDelta = -10f, maxOverscrollPx = maxPx)
        val expected = -(20f + (maxPx - 20f) * (1f - kotlin.math.exp(-DEFAULT_RUBBER_BAND * 10f / maxPx)))
        assertEquals(expected, res.nextOffset, 1e-2f)
        assertTrue("往外拖应继续增加越界位移", abs(res.nextOffset) > 20f)
        assertRes(res.nextOffset, -10f, 0f, res)
    }

    @Test
    fun `outward drag saturates and never exceeds max overscroll`() {
        var offset = 0f
        repeat(200) {
            offset = rubberBandStep(currentOffset = offset, delta = -30f, maxOverscrollPx = maxPx)
        }
        assertTrue("应逼近上限", abs(offset) > maxPx * 0.99f)
        assertTrue("不得超过上限", abs(offset) <= maxPx + 1e-4f)
    }

    @Test
    fun `rubber band initial resistance is about 0_65`() {
        val tiny = 0.01f
        val next = rubberBandStep(currentOffset = 0f, delta = tiny, maxOverscrollPx = maxPx)
        assertEquals(DEFAULT_RUBBER_BAND, next / tiny, 1e-3f)
    }

    @Test
    fun `zero max overscroll produces no displacement`() {
        assertEquals(0f, rubberBandStep(currentOffset = 0f, delta = 50f, maxOverscrollPx = 0f), 0f)
    }

    @Test
    fun `bottom bounce dragging down first cancels overscroll and then scrolls`() {
        val partial = resolveOverscrollDrag(currentOffset = 60f, scrollDelta = -30f, maxOverscrollPx = maxPx)
        assertRes(30f, -30f, 0f, partial)
        val full = resolveOverscrollDrag(currentOffset = 60f, scrollDelta = -100f, maxOverscrollPx = maxPx)
        assertRes(0f, -60f, -40f, full)
    }

    @Test
    fun `no overscroll passes delta straight through`() {
        val res = resolveOverscrollDrag(currentOffset = 0f, scrollDelta = 25f, maxOverscrollPx = maxPx)
        assertRes(0f, 0f, 25f, res)
    }
}