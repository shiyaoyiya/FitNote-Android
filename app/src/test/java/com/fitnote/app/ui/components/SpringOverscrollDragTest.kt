package com.fitnote.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class SpringOverscrollDragTest {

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
        val res = resolveOverscrollDrag(currentOffset = -82f, scrollDelta = 10f)
        assertRes(-72f, 10f, 0f, res)
    }

    @Test
    fun `top bounce dragging up past zero hands leftover delta to list scroll`() {
        val res = resolveOverscrollDrag(currentOffset = -82f, scrollDelta = 100f)
        assertRes(0f, 82f, 18f, res)
    }

    @Test
    fun `dragging outward while overscrolled is swallowed and does not add overscroll`() {
        // 顶部回弹时继续往下拖（scrollDelta 为负）
        val res = resolveOverscrollDrag(currentOffset = -82f, scrollDelta = -10f)
        assertRes(-82f, -10f, 0f, res)
    }

    @Test
    fun `bottom bounce dragging down first cancels overscroll and then scrolls`() {
        val partial = resolveOverscrollDrag(currentOffset = 60f, scrollDelta = -30f)
        assertRes(30f, -30f, 0f, partial)
        val full = resolveOverscrollDrag(currentOffset = 60f, scrollDelta = -100f)
        assertRes(0f, -60f, -40f, full)
    }

    @Test
    fun `no overscroll passes delta straight through`() {
        val res = resolveOverscrollDrag(currentOffset = 0f, scrollDelta = 25f)
        assertRes(0f, 0f, 25f, res)
    }
}