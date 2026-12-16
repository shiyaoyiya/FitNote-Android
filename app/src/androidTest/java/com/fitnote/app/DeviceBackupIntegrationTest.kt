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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class DeviceBackupIntegrationTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val context = instrumentation.targetContext

    @Test
    fun version10BackupSurvivesRealRoomOverwriteIdempotenceMergeAndExport() = runBlocking {
        val text = instrumentation.context.assets.open("fitnote-smoke-backup.json").bufferedReader().use { it.readText() }
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val gateway = BackupGateway(db)
        val dao = db.dao()
        try {
            val parsed = gateway.preview(text)
            assertEquals(2, parsed.summary.days)
            assertEquals(2, parsed.summary.actions)
            assertEquals(1, parsed.summary.templates)
            assertEquals(3, parsed.summary.entries)
            assertEquals(4, parsed.summary.stages)
            assertEquals(1, parsed.summary.ignoredEmptyDays)

            gateway.restore(parsed, overwrite = true)
            assertEquals(2, dao.days().size)
            assertEquals(2, dao.actions().size)
            assertEquals(1, dao.templates().size)
            assertEquals(2, dao.templateActions().size)
            assertEquals(1, dao.dayTemplates().size)
            assertEquals(2, dao.dayActions().size)
            assertEquals(3, dao.entries().size)
            assertEquals(4, dao.stages().size)
            assertEquals(2, dao.weights().size)
            assertNotNull(dao.profile())
            assertEquals(1, dao.anniversaries().size)
            assertTrue(dao.days().first { it.date == "2026-12-12" }.isRestDay)
            assertTrue(dao.days().none { it.date == "2026-12-11" })

            repeat(2) { gateway.restore(parsed, overwrite = true) }
            assertEquals(2, dao.days().size)
            assertEquals(2, dao.actions().size)
            assertEquals(3, dao.entries().size)
            assertEquals(4, dao.stages().size)

            val exported = gateway.export()
            val again = BackupFormatCheck.parse(exported)
            assertEquals(2, again.summary.days)
            assertEquals(2, again.summary.actions)
            assertEquals(1, again.summary.templates)
            assertEquals(3, again.entries.size)
            assertEquals(4, again.stages.size)

            dao.putDay(DayEntity("2026-12-10", color = "#18B68C"))
            dao.putDay(DayEntity("2026-12-12", isRestDay = false, color = "#E56388"))
            gateway.restore(parsed, overwrite = false)
            assertEquals(3, dao.days().size)
            assertTrue(dao.days().any { it.date == "2026-12-10" })
            assertTrue(dao.days().first { it.date == "2026-12-12" }.isRestDay)
            assertEquals(3, dao.entries().size)
            assertFalse(dao.days().any { it.date == "2026-12-11" })
        } finally {
            db.close()
        }
    }

    @Test
    fun automaticBackupRetainsOnlySevenNewestSuccessfulFilesOnDeviceStorage() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val gateway = BackupGateway(db)
        val directory = File(context.cacheDir, "backup-retention-test-${System.nanoTime()}").apply { mkdirs() }
        try {
            repeat(9) { index ->
                gateway.saveAutoBackup("session-$index", directory)
                Thread.sleep(3)
            }
            val files = directory.listFiles { file -> file.isFile && file.name.endsWith(".json") }.orEmpty()
            assertEquals(7, files.size)
            assertEquals(9, db.dao().backupRecords().count { it.success })
            files.forEach { assertTrue(com.fitnote.app.backup.BackupFormat.parse(it.readText()).summary.days == 0) }
            assertTrue(files.all { it.length() > 0 })
        } finally {
            directory.deleteRecursively()
            db.close()
        }
    }
}

private object BackupFormatCheck {
    fun parse(text: String) = com.fitnote.app.backup.BackupFormat.parse(text)
}
