package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceIncrementalBackupTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun incrementalPatchAlwaysMergesByDateIsIdempotentAndRollsBackOnFailure() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val gateway = BackupGateway(db)
        val dao = db.dao()
        suspend fun weightFor(date: String): Double {
            val parsed = gateway.preview(gateway.export())
            val entryIds = parsed.entries.filter { it.date == date }.map { it.id }.toSet()
            return parsed.stages.single { it.entryId in entryIds }.weightKg
        }
        try {
            gateway.restore(gateway.preview(snapshot("full", "2026-12-10" to 50, "2026-12-11" to 60)), overwrite = true)
            dao.putDay(DayEntity("2026-12-09", color = "#000000"))

            // An incremental file is a patch even if a caller requests overwrite.
            repeat(2) {
                gateway.restore(
                    gateway.preview(snapshot("incremental", "2026-12-11" to 65, "2026-12-12" to 70)),
                    overwrite = true
                )
            }

            assertEquals(setOf("2026-12-09", "2026-12-10", "2026-12-11", "2026-12-12"), dao.days().map { it.date }.toSet())
            assertEquals(50.0, weightFor("2026-12-10"), 0.0)
            assertEquals(65.0, weightFor("2026-12-11"), 0.0)
            assertEquals(70.0, weightFor("2026-12-12"), 0.0)
            assertEquals(3, dao.entries().size)

            val before = gateway.preview(gateway.export())
            val failed = runCatching {
                gateway.restoreWithFaultInjection(
                    gateway.preview(snapshot("incremental", "2026-12-12" to 99)),
                    overwrite = true
                ) { error("模拟增量提交失败") }
            }
            assertTrue(failed.isFailure)
            val after = gateway.preview(gateway.export())
            assertEquals(before.days, after.days)
            assertEquals(before.entries, after.entries)
            assertEquals(before.stages, after.stages)
            assertEquals(70.0, weightFor("2026-12-12"), 0.0)
            assertFalse(dao.days().any { it.date == "2026-12-13" })
        } finally {
            db.close()
        }
    }

    private fun snapshot(type: String, vararg days: Pair<String, Int>): String {
        val dayData = days.joinToString(",") { (date, weight) ->
            """"$date":{"templates":{"胸日":{"color":"#123456","actionOrder":["卧推"],"actionSets":{"卧推":1}}},"entries":{"卧推":[{"fitnoteId":"entry-$date","type":"normal","isPlaceholder":false,"stages":[{"reps":8,"weight":$weight}]}]}}"""
        }
        return """{"version":"1.0","backupType":"$type","baselineFingerprint":"baseline","data":{"fitness_actions":[{"id":"bench","name":"卧推"}],"fitness_templates":[{"id":"t1","name":"胸日","actionOrder":["卧推"],"actionSets":{"卧推":1}}],"fitness_daydata":{$dayData}}}"""
    }
}
