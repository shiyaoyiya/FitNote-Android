package com.fitnote.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToastTimingTest {

    @Test
    fun `normal toast lasts 2200ms and undo lasts 5000ms`() {
        assertEquals(2200L, ToastTiming.NORMAL_MS)
        assertEquals(5000L, ToastTiming.UNDO_MS)
        assertFalse(ToastTiming.shouldDismiss(ToastTiming.NORMAL_MS, 2199L, paused = false))
        assertTrue(ToastTiming.shouldDismiss(ToastTiming.NORMAL_MS, 2200L, paused = false))
        assertFalse(ToastTiming.shouldDismiss(ToastTiming.UNDO_MS, 4900L, paused = false))
        assertTrue(ToastTiming.shouldDismiss(ToastTiming.UNDO_MS, 5000L, paused = false))
    }

    @Test
    fun `paused toast does not expire or lose remaining time`() {
        assertTrue(ToastTiming.shouldDismiss(ToastTiming.NORMAL_MS, 9999L, paused = true).not())
        assertEquals(1200L, ToastTiming.remainingMs(ToastTiming.NORMAL_MS, 1000L, paused = true))
    }

    @Test
    fun `remaining time never goes negative`() {
        assertEquals(0L, ToastTiming.remainingMs(ToastTiming.NORMAL_MS, 3000L, paused = false))
    }

    @Test
    fun `queue keeps order and dismisses first`() {
        FitToastBus.clear()
        FitToastBus.show("第一条")
        FitToastBus.showUndo("第二条", onUndo = {})
        assertEquals(2, FitToastBus.queue.size)
        assertEquals("第一条", FitToastBus.queue.first().message)
        assertEquals(2200L, FitToastBus.queue.first().durationMs)
        assertEquals("撤销", FitToastBus.queue[1].actionLabel)
        assertEquals(5000L, FitToastBus.queue[1].durationMs)
        FitToastBus.removeFirst()
        assertEquals("第二条", FitToastBus.queue.first().message)
        FitToastBus.removeFirst()
        assertTrue(FitToastBus.queue.isEmpty())
    }
}