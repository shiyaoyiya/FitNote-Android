package com.fitnote.app.ui.components

import kotlin.math.abs
import kotlin.math.min
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DragReorderStateTest {
    private val spacing = 8f

    private fun slotTopPx(state: DragReorderState, heights: Map<String, Int>, id: String): Float {
        var top = 0f
        for (key in state.order) {
            if (key == id) return top
            top += heights.getValue(key) + spacing
        }
        error("missing $id")
    }

    /**
     * 用 4px 的小步长把卡片拖过整个列表，每一步都检查「被拖卡片视觉位置 == 起始位置 + 手指位移」。
     * 高低卡片混排时，换位后偏移量补偿算错就会在这一步出现跳变（手指跟不上 / 卡片一格一格顶过去）。
     */
    private fun dragAndAssertSticky(
        order: List<String>,
        heights: Map<String, Int>,
        draggedId: String,
        totalDelta: Float
    ): DragReorderState {
        val state = DragReorderState(spacing, fallbackItemHeightPx = 92f)
        state.sync(order)
        order.forEach { state.recordHeight(it, heights.getValue(it)) }
        state.start(draggedId)
        val startTop = slotTopPx(state, heights, draggedId)
        val direction = if (totalDelta > 0f) 1f else -1f
        var moved = 0f
        var remaining = abs(totalDelta)
        while (remaining > 0f) {
            val dy = direction * min(4f, remaining)
            state.dragBy(dy)
            moved += dy
            val visualTop = slotTopPx(state, heights, draggedId) + state.dragOffsetY
            assertEquals("手指位移 $moved 时被拖卡片不能跳位", startTop + moved, visualTop, 0.01f)
            remaining -= abs(dy)
        }
        assertEquals(draggedId, state.draggingId)
        return state
    }

    @Test
    fun shortCardDraggedDownOverTallCardsStaysUnderFinger() {
        val heights = mapOf("short" to 120, "tallA" to 420, "tallB" to 380, "mid" to 240)
        val state = dragAndAssertSticky(
            order = listOf("short", "tallA", "tallB", "mid"),
            heights = heights,
            draggedId = "short",
            totalDelta = 1400f
        )
        assertEquals(listOf("tallA", "tallB", "mid", "short"), state.order.toList())
    }

    @Test
    fun tallCardDraggedUpOverShortCardsStaysUnderFinger() {
        val heights = mapOf("shortA" to 110, "shortB" to 150, "shortC" to 130, "tall" to 440)
        val state = dragAndAssertSticky(
            order = listOf("shortA", "shortB", "shortC", "tall"),
            heights = heights,
            draggedId = "tall",
            totalDelta = -1400f
        )
        assertEquals(listOf("tall", "shortA", "shortB", "shortC"), state.order.toList())
    }

    @Test
    fun mixedHeightsDraggedBothDirectionsStayUnderFinger() {
        val heights = mapOf("a" to 160, "b" to 400, "c" to 120, "d" to 300, "e" to 180)
        val order = listOf("a", "b", "c", "d", "e")

        // 从中部卡片向下拖再原路拖回
        val down = dragAndAssertSticky(order, heights, draggedId = "c", totalDelta = 900f)
        assertTrue(down.order.indexOf("c") > order.indexOf("c"))
        down.dragBy(-1200f)
        assertEquals("a", down.order.first())
        assertEquals("c", down.order[1])
        down.dragBy(1200f)
        assertEquals("c", down.order.last())
    }
}