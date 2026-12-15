package com.fitnote.app.backup

import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class IncrementalBackupServiceTest {
    @Test
    fun `incremental export requires a successful baseline`() = runBlocking {
        val service = IncrementalBackupService(
            exportFull = { snapshot(mapOf("2026-12-01" to "50")) },
            baselineStore = MemoryBaselineStore()
        )

        val failure = runCatching { service.prepareIncremental() }.exceptionOrNull()

        assertTrue(failure is BaselineBackupRequiredException)
    }

    @Test
    fun `incremental export contains only added or changed dates and identifies its baseline`() = runBlocking {
        val store = MemoryBaselineStore()
        val baseline = snapshot(mapOf("2026-12-01" to "50", "2026-12-02" to "60"))
        var current = baseline
        val service = IncrementalBackupService(exportFull = { current }, baselineStore = store)
        service.recordSuccessfulBackup(baseline)

        current = snapshot(
            mapOf(
                "2026-12-01" to "50",
                "2026-12-02" to "65",
                "2026-12-03" to "70"
            )
        )
        val prepared = service.prepareIncremental()
        val root = JsonParser.parseString(prepared.content).asJsonObject
        val days = root.getAsJsonObject("data").getAsJsonObject("fitness_daydata")

        assertEquals("incremental", root.get("backupType").asString)
        assertEquals("2026-12-01T00:00:00Z", root.get("baselineBackupTime").asString)
        assertEquals(64, root.get("baselineFingerprint").asString.length)
        assertEquals(setOf("2026-12-02", "2026-12-03"), days.keySet())
        assertFalse(days.has("2026-12-01"))
        assertFalse(prepared.content.contains("deprecatedMetric"))
        assertEquals(current, prepared.snapshotToCommit)
    }

    @Test
    fun `successful incremental export advances only to the snapshot that was exported`() = runBlocking {
        val store = MemoryBaselineStore()
        val first = snapshot(mapOf("2026-12-01" to "50"))
        var current = snapshot(mapOf("2026-12-01" to "55", "2026-12-02" to "60"))
        val service = IncrementalBackupService(exportFull = { current }, baselineStore = store)
        service.recordSuccessfulBackup(first)

        val prepared = service.prepareIncremental()
        // A change after preparation must be picked up by the next incremental export.
        current = snapshot(mapOf("2026-12-01" to "55", "2026-12-02" to "62"))
        service.recordSuccessfulBackup(prepared.snapshotToCommit)
        val next = service.prepareIncremental()
        val days = JsonParser.parseString(next.content).asJsonObject
            .getAsJsonObject("data").getAsJsonObject("fitness_daydata")

        assertEquals(setOf("2026-12-02"), days.keySet())
        assertEquals(62, days.getAsJsonObject("2026-12-02").get("value").asInt)
    }

    @Test
    fun `file baseline survives restart and failed replacement keeps the old baseline`() = runBlocking {
        val directory = Files.createTempDirectory("fitnote-baseline-test").toFile()
        val file = File(directory, "baseline.json")
        try {
            val first = snapshot(mapOf("2026-12-01" to "50"))
            val store = FileBackupBaselineStore(file)
            store.writeSnapshot(first)
            assertEquals(first, FileBackupBaselineStore(file).readSnapshot())

            val restarted = IncrementalBackupService(
                exportFull = { snapshot(mapOf("2026-12-01" to "50", "2026-12-02" to "60")) },
                baselineStore = FileBackupBaselineStore(file)
            )
            val prepared = restarted.prepareIncremental()
            val days = JsonParser.parseString(prepared.content).asJsonObject
                .getAsJsonObject("data").getAsJsonObject("fitness_daydata")
            assertEquals(setOf("2026-12-02"), days.keySet())

            File(file.parentFile, file.name + ".tmp").writeText("incomplete")
            assertEquals(first, FileBackupBaselineStore(file).readSnapshot())
        } finally {
            directory.deleteRecursively()
        }
    }

    private fun snapshot(days: Map<String, String>): String {
        val dayJson = days.entries.joinToString(",") { (date, value) ->
            """"$date":{"value":${value.toInt()},"entries":{"训练":[{"stages":[{"reps":8,"weight":${value.toInt()}}]}]}}"""
        }
        return """{"version":"1.0","backupType":"full","backupTime":"2026-12-01T00:00:00Z","data":{"fitness_daydata":{$dayJson}}}"""
    }

    private class MemoryBaselineStore : BackupBaselineStore {
        private var snapshot: String? = null
        override fun readSnapshot(): String? = snapshot
        override fun writeSnapshot(snapshot: String) {
            this.snapshot = snapshot
        }
    }
}
