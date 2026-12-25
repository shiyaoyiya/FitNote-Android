package com.fitnote.app.planshare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSnapshotRulesTest {

    private fun training(day: Int, name: String, actions: List<SnapshotAction>) =
        SnapshotDay(day, SnapshotDay.KIND_TRAINING, name, "#378BFF", actions)

    private fun rest(day: Int) = SnapshotDay(day, SnapshotDay.KIND_REST, null, null, emptyList())

    @Test
    fun validSnapshotPassesAndDerivedSummaryIsCorrect() {
        val snapshot = PlanSnapshot(
            version = 1,
            mode = "cycle",
            length = 3,
            days = listOf(
                training(1, "胸部", listOf(SnapshotAction("卧推", 4), SnapshotAction("飞鸟", 3))),
                rest(2),
                training(3, "背部", listOf(SnapshotAction("下拉", 5)))
            )
        )
        assertTrue(PlanSnapshotRules.validate(snapshot).isSuccess)
        assertEquals(2, snapshot.trainingDayCount)
        assertEquals(2, snapshot.templateCount)
        assertEquals(3, snapshot.actionCount)
        assertEquals(12, snapshot.totalSets)
        assertEquals(3, snapshot.dayStrip.size)
        assertEquals(SnapshotDay.KIND_REST, snapshot.dayStrip[1].kind)
    }

    @Test
    fun allRestSnapshotIsRejected() {
        val snapshot = PlanSnapshot(
            version = 1, mode = "cycle", length = 2,
            days = listOf(rest(1), rest(2))
        )
        assertTrue(PlanSnapshotRules.validate(snapshot).isFailure)
    }

    @Test
    fun invalidTargetSetsAreRejected() {
        val snapshot = PlanSnapshot(
            version = 1, mode = "cycle", length = 1,
            days = listOf(training(1, "胸部", listOf(SnapshotAction("卧推", 21))))
        )
        assertTrue(PlanSnapshotRules.validate(snapshot).isFailure)
    }

    @Test
    fun cycleLongerThanFourteenIsRejected() {
        val days = (1..15).map {
            if (it == 1) training(it, "胸部", listOf(SnapshotAction("卧推", 4))) else rest(it)
        }
        val snapshot = PlanSnapshot(version = 1, mode = "cycle", length = 15, days = days)
        assertTrue(PlanSnapshotRules.validate(snapshot).isFailure)
    }

    @Test
    fun weeklyMustBeSevenDays() {
        val snapshot = PlanSnapshot(
            version = 1, mode = "weekly", length = 6,
            days = (1..6).map { rest(it) }
        )
        assertTrue(PlanSnapshotRules.validate(snapshot).isFailure)
    }

    @Test
    fun dayNumbersMustMatchLength() {
        val snapshot = PlanSnapshot(
            version = 1, mode = "cycle", length = 2,
            days = listOf(training(1, "胸部", listOf(SnapshotAction("卧推", 4))), training(3, "背部", emptyList()))
        )
        assertTrue(PlanSnapshotRules.validate(snapshot).isFailure)
    }

    @Test
    fun colorIsNormalizedToRrggbb() {
        assertEquals("#378BFF", PlanSnapshotRules.normalizeColor(null))
        assertEquals("#AABBCC", PlanSnapshotRules.normalizeColor("#aabbcc"))
        assertEquals("#378BFF", PlanSnapshotRules.normalizeColor("bad-color"))
    }

    @Test
    fun unsupportedVersionIsRejected() {
        val snapshot = PlanSnapshot(
            version = 2, mode = "cycle", length = 1,
            days = listOf(training(1, "胸部", listOf(SnapshotAction("卧推", 4))))
        )
        assertTrue(PlanSnapshotRules.validate(snapshot).isFailure)
        assertFalse(PlanSnapshotRules.validate(snapshot).isSuccess)
    }
}
