package com.fitnote.app.planshare

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlanSnapshotCodecTest {

    private fun sample() = PlanSnapshot(
        version = 1,
        mode = "cycle",
        length = 3,
        days = listOf(
            SnapshotDay(1, SnapshotDay.KIND_TRAINING, "胸部", "#378BFF", listOf(SnapshotAction("卧推", 4))),
            SnapshotDay(2, SnapshotDay.KIND_REST, null, null, emptyList()),
            SnapshotDay(3, SnapshotDay.KIND_TRAINING, "背部", "#18B68C", listOf(SnapshotAction("下拉", 5)))
        )
    )

    @Test
    fun encodeDecodeRoundTripPreservesPlan() {
        val encoded = PlanSnapshotCodec.encode(sample())
        val decoded = PlanSnapshotCodec.decode(encoded).getOrThrow()
        assertEquals("cycle", decoded.mode)
        assertEquals(3, decoded.length)
        assertEquals(2, decoded.trainingDayCount)
        assertEquals("卧推", decoded.days[0].actions[0].name)
        assertEquals(4, decoded.days[0].actions[0].targetSets)
        assertTrue(decoded.days[1].isTraining.not())
    }

    @Test
    fun decodesNestedStringPayload() {
        val encoded = PlanSnapshotCodec.encode(sample())
        // planData 可能是被多包一层的 JSON 字符串。
        val wrapped = "\"" + encoded.replace("\"", "\\\"") + "\""
        val decoded = PlanSnapshotCodec.decode(wrapped).getOrThrow()
        assertEquals("胸部", decoded.days[0].templateName)
    }

    @Test
    fun rejectsMalformedJson() {
        assertTrue(PlanSnapshotCodec.decode("").isFailure)
        assertTrue(PlanSnapshotCodec.decode("not-json").isFailure)
        assertTrue(PlanSnapshotCodec.decode("[1,2,3]").isFailure)
    }

    @Test
    fun rejectsInvalidSnapshotPayload() {
        val invalid = """{"version":1,"mode":"cycle","length":1,"days":[{"day":1,"kind":"training","templateName":"胸部","color":"#378BFF","actions":[]}]}"""
        assertTrue(PlanSnapshotCodec.decode(invalid).isFailure)
    }
}
