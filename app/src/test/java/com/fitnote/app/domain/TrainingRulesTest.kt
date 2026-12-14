package com.fitnote.app.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TrainingRulesTest {
    private val zone = ZoneId.of("Asia/Shanghai")
    private val date = LocalDate.of(2026, 12, 14)
    private fun at(hour: Int, minute: Int = 0): Long = date.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
    private fun facts(valid: Int = 0, planned: Int = 3, started: Long? = null, active: Long? = null, finished: Long? = null, reopened: Long? = null) =
        SessionFacts(date.toString(), false, planned, valid, started, active, finished, reopened)

    @Test fun `no valid set remains todo`() {
        assertEquals(SessionState.TODO, TrainingRules.resolveSession(facts(), at(12), zone).state)
    }

    @Test fun `first valid set starts and idle timeout keeps active before fifteen minutes`() {
        val start = at(12)
        assertEquals(SessionState.ACTIVE, TrainingRules.resolveSession(facts(1, started = start, active = start), start + 14 * 60_000L + 59_000L, zone).state)
    }

    @Test fun `idle fifteen minutes completes at last operation`() {
        val start = at(12)
        val r = TrainingRules.resolveSession(facts(1, started = start, active = start), start + 15 * 60_000L, zone)
        assertEquals(SessionState.COMPLETED, r.state)
        assertEquals(start, r.endedAt)
        assertTrue(r.shouldPersistCompletion)
    }

    @Test fun `meeting every target completes immediately`() {
        val start = at(12)
        assertEquals(SessionState.COMPLETED, TrainingRules.resolveSession(facts(3, started = start, active = start + 60_000L), start + 60_000L, zone).state)
    }

    @Test fun `editing after completion reopens without instantly completing again`() {
        val start = at(12)
        val edit = start + 120_000L
        val r = TrainingRules.resolveSession(facts(3, started = start, active = edit, reopened = edit), edit + 1000L, zone)
        assertEquals(SessionState.ACTIVE, r.state)
    }

    @Test fun `rest and imported historical facts are stable`() {
        assertEquals(SessionState.REST, TrainingRules.resolveSession(SessionFacts(date.toString(), isRestDay = true), at(12), zone).state)
        assertEquals(SessionState.COMPLETED, TrainingRules.resolveSession(facts(2, started = at(8)), at(12), zone).state)
    }

    @Test fun `crossing day completes an unfinished session at its last operation`() {
        val start = at(23, 50)
        val nextDay = LocalDate.of(2026, 12, 15).atTime(0, 5).atZone(zone).toInstant().toEpochMilli()
        val r = TrainingRules.resolveSession(facts(1, started = start, active = start), nextDay, zone)
        assertEquals(SessionState.COMPLETED, r.state)
        assertEquals(start, r.endedAt)
    }

    @Test fun `mode, placeholders and unilateral calculations follow fixed rules`() {
        val normal = Entry("1", "a", SetType.NORMAL, false, listOf(Stage("s", 0, 8, 50.0)))
        assertEquals(400.0, TrainingRules.entryTotal(normal, BodyweightMode.EXTERNAL, false), 0.001)
        assertEquals(800.0, TrainingRules.entryTotal(normal, BodyweightMode.EXTERNAL, true), 0.001)
        assertEquals(-400.0, TrainingRules.entryTotal(normal, BodyweightMode.ASSISTED, false), 0.001)
        assertEquals(0.0, TrainingRules.entryTotal(normal.copy(isPlaceholder = true), BodyweightMode.EXTERNAL, true), 0.001)
        assertEquals(400.0 * (1 + 8.0 / 30), TrainingRules.estimatedOneRm(400.0, 8), 0.001)
        assertFalse(TrainingRules.resolveSession(facts(1, planned = 1, started = at(12), active = at(12)), at(12, 1), zone).state == SessionState.TODO)
    }
}
