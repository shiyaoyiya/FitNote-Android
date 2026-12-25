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
        assertEquals(SessionState.ACTIVE, TrainingRules.resolveSession(facts(1, planned = 0, started = start, active = start), start + 14 * 60_000L + 59_000L, zone).state)
    }

    @Test fun `idle fifteen minutes completes at last operation`() {
        val start = at(12)
        val r = TrainingRules.resolveSession(facts(1, planned = 0, started = start, active = start), start + 15 * 60_000L, zone)
        assertEquals(SessionState.COMPLETED, r.state)
        assertEquals(start, r.endedAt)
        assertTrue(r.shouldPersistCompletion)
    }

    @Test fun `configured idle threshold replaces default and rejects unsupported values`() {
        val start = at(12)
        val thirtyMinutes = facts(1, planned = 0, started = start, active = start)
        assertEquals(
            SessionState.ACTIVE,
            TrainingRules.resolveSession(thirtyMinutes, start + 29 * 60_000L + 59_000L, zone, idleMinutes = 30).state
        )
        val completed = TrainingRules.resolveSession(thirtyMinutes, start + 30 * 60_000L, zone, idleMinutes = 30)
        assertEquals(SessionState.COMPLETED, completed.state)
        assertEquals(start, completed.endedAt)

        val fourteen = facts(1, planned = 0, started = start, active = start)
        assertEquals(
            SessionState.ACTIVE,
            TrainingRules.resolveSession(fourteen, start + 14 * 60_000L, zone, idleMinutes = 45).state
        )
        assertEquals(
            SessionState.COMPLETED,
            TrainingRules.resolveSession(fourteen, start + 15 * 60_000L, zone, idleMinutes = 0).state
        )
    }

    @Test fun `manual finish completes immediately and later set activity reopens the session`() {
        val start = at(12)
        val active = start + 60_000L
        val finish = start + 120_000L
        val finished = TrainingRules.resolveSession(
            facts(1, planned = 5, started = start, active = active, finished = finish),
            finish + 1_000L,
            zone,
            idleMinutes = 120
        )
        assertEquals(SessionState.COMPLETED, finished.state)
        assertEquals(finish, finished.endedAt)
        assertFalse(finished.shouldPersistCompletion)

        val edited = finish + 60_000L
        val reopened = TrainingRules.resolveSession(
            facts(1, planned = 5, started = start, active = edited, reopened = edited),
            edited + 1_000L,
            zone,
            idleMinutes = 120
        )
        assertEquals(SessionState.ACTIVE, reopened.state)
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
        assertEquals(400.0 * (1 + 8.0 / 30), TrainingRules.estimatedOneRm(400.0, 8), 0.001)
        // 新口径：自重与辅助不计入 kg 容量；负重自重只按附加重量计容量。
        assertEquals(0.0, TrainingRules.entryTotal(normal, BodyweightMode.BODYWEIGHT, false), 0.001)
        assertEquals(0.0, TrainingRules.entryTotal(normal, BodyweightMode.ASSISTED, false), 0.001)
        assertEquals(400.0, TrainingRules.entryTotal(normal, BodyweightMode.WEIGHTED, false), 0.001)
        assertEquals(800.0, TrainingRules.entryTotal(normal, BodyweightMode.WEIGHTED, true), 0.001)
        assertEquals(0.0, TrainingRules.entryTotal(normal.copy(isPlaceholder = true), BodyweightMode.EXTERNAL, true), 0.001)
        assertFalse(TrainingRules.resolveSession(facts(1, planned = 1, started = at(12), active = at(12)), at(12, 1), zone).state == SessionState.TODO)
    }

    @Test fun `entry mode and side override the library rule per set`() {
        val bodyweight = Entry("1", "a", SetType.NORMAL, false, listOf(Stage("s", 0, 12, 0.0)), mode = BodyweightMode.BODYWEIGHT)
        val assisted = Entry("2", "a", SetType.NORMAL, false, listOf(Stage("s", 0, 8, 20.0)), mode = BodyweightMode.ASSISTED)
        val weightedRight = Entry("3", "a", SetType.NORMAL, false, listOf(Stage("s", 0, 10, 60.0)), side = SetSide.RIGHT.key, mode = BodyweightMode.WEIGHTED)
        // 每条记录按自己的模式计算，而不是动作库里的固定模式。
        assertEquals(0.0, TrainingRules.entryTotal(bodyweight, BodyweightMode.ASSISTED, true), 0.001)
        assertEquals(0.0, TrainingRules.entryTotal(assisted, BodyweightMode.WEIGHTED, true), 0.001)
        // 带侧别的记录只算这一侧一次，不再按单侧动作 ×2。
        assertEquals(600.0, TrainingRules.entryTotal(weightedRight, BodyweightMode.WEIGHTED, true), 0.001)
        // 没有侧别的旧记录沿用 ×2。
        assertEquals(1200.0, TrainingRules.entryTotal(weightedRight.copy(side = null), BodyweightMode.WEIGHTED, true), 0.001)
        assertEquals(BodyweightMode.BODYWEIGHT, TrainingRules.entryMode("BODYWEIGHT", "WEIGHTED"))
        assertEquals(BodyweightMode.WEIGHTED, TrainingRules.entryMode(null, "WEIGHTED"))
        assertEquals(BodyweightMode.EXTERNAL, TrainingRules.entryMode("BOGUS", "UNKNOWN"))
        assertEquals("LEFT", TrainingRules.normalizeSide(" left "))
        assertEquals("RIGHT", TrainingRules.normalizeSide("RIGHT"))
        assertEquals(null, TrainingRules.normalizeSide("BOTH"))
        assertEquals(SetSide.LEFT, SetSide.RIGHT.other)
        assertEquals(5, TimerSound.entries.size)
        assertEquals(TimerSound.CHIME, TimerSound.fromKey("unknown"))
        assertEquals(TimerSound.VIBRATE_ONLY, TimerSound.fromKey(" vibrate_only "))
    }

    @Test fun `recorded set count pairs left and right records into complete sets`() {
        assertEquals(3, TrainingRules.recordedSetCount(listOf(null, null, null)))
        assertEquals(1, TrainingRules.recordedSetCount(listOf("RIGHT", "LEFT")))
        assertEquals(1, TrainingRules.recordedSetCount(listOf("RIGHT", "LEFT", "RIGHT")))
        assertEquals(0, TrainingRules.recordedSetCount(listOf("RIGHT")))
        assertEquals(2, TrainingRules.recordedSetCount(listOf(null, "RIGHT", "LEFT")))
    }
}
