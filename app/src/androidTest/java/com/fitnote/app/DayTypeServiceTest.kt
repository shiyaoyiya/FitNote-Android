package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayActionChangeResult
import com.fitnote.app.data.DayActionService
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.DayTypeResult
import com.fitnote.app.data.DayTypeService
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.data.TemplateRepository
import com.fitnote.app.domain.AnnualDayKind
import com.fitnote.app.domain.AnnualOverviewCalculator
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.domain.TrainingSummaryCalculator
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextImportResult
import com.fitnote.app.trainingtext.TrainingTextService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DayTypeServiceTest {
    @Test
    fun restReasonAndColorSurviveRestartAndCompatibleBackup() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitnote-day-type-rest-${System.nanoTime()}.db"
        context.deleteDatabase(databaseName)
        var database = openDatabase(databaseName)
        try {
            val result = DayTypeService(database).saveRest(
                date = "2026-12-10",
                reason = "  腿伤休整  ",
                color = "#e56388"
            )
            assertTrue(result is DayTypeResult.Saved)

            database.close()
            database = openDatabase(databaseName)
            assertEquals("腿伤休整", database.dao().days().single().restReason)
            assertEquals("#E56388", database.dao().days().single().color)

            val exported = BackupGateway(database).export()
            val parsed = BackupFormat.parse(exported)
            assertEquals("腿伤休整", parsed.days.single().restReason)

            val restoredName = "$databaseName-restored"
            context.deleteDatabase(restoredName)
            var restored = openDatabase(restoredName)
            try {
                BackupGateway(restored).restore(parsed, overwrite = true)
                restored.close()
                restored = openDatabase(restoredName)
                val day = restored.dao().days().single()
                assertTrue(day.isRestDay)
                assertEquals("腿伤休整", day.restReason)
                assertEquals("#E56388", day.color)
            } finally {
                restored.close()
                context.deleteDatabase(restoredName)
            }
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun aerobicSurvivesRestartWithoutChangingStrengthAndCanBeCancelledWithoutLosingIt() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitnote-day-type-aerobic-${System.nanoTime()}.db"
        context.deleteDatabase(databaseName)
        var database = openDatabase(databaseName)
        val date = "2026-12-11"
        try {
            database.dao().putAction(ActionEntity("bench", "卧推"))
            database.dao().putDay(DayEntity(date))
            database.dao().putDayTemplates(listOf(DayTemplateEntity("strength", date, "胸日", "#378BFF")))
            database.dao().putDayActions(listOf(DayActionEntity(date, "strength", "bench", 0, 2)))
            database.dao().putEntry(EntryEntity("entry", date, "strength", "bench", 0, "NORMAL"))
            database.dao().putStage(StageEntity("stage", "entry", 0, reps = 10, weightKg = 50.0))

            val saved = DayTypeService(database).saveAerobic(
                date = date,
                name = "  慢跑  ",
                minutes = 35.0,
                color = "#ccaa00"
            )
            assertTrue(saved is DayTypeResult.Saved)

            database.close()
            database = openDatabase(databaseName)
            val aerobic = database.dao().dayTemplates().single { it.isAerobic }
            assertEquals("慢跑", aerobic.name)
            assertEquals(35.0, aerobic.aerobicMinutes!!, 0.0)
            assertEquals("#CCAA00", aerobic.color)
            assertTrue(database.dao().dayTemplates().any { it.id == "strength" })
            assertTrue(database.dao().days().single().run { !isRestDay && restReason.isEmpty() })

            val overview = AnnualOverviewCalculator.calculate(
                2026,
                database.dao().days(),
                database.dao().dayTemplates(),
                database.dao().entries(),
                database.dao().stages(),
                database.dao().actions(),
                today = java.time.LocalDate.parse("2025-12-31")
            )
            assertEquals(AnnualDayKind.STRENGTH_AND_AEROBIC, overview.day(java.time.LocalDate.parse(date))!!.kind)
            val summary = TrainingSummaryCalculator.calculate(
                database.dao().entries(),
                database.dao().stages(),
                database.dao().actions(),
                database.dao().days(),
                database.dao().dayTemplates(),
                SummaryPeriod.MONTH,
                2026,
                12
            )
            assertEquals(1, summary.totals.effectiveSets)
            assertEquals(500.0, summary.totals.volumeKg, 0.0)

            val parsed = BackupFormat.parse(BackupGateway(database).export())
            val backupAerobic = parsed.dayTemplates.single { it.isAerobic }
            assertEquals("慢跑", backupAerobic.name)
            assertEquals(35.0, backupAerobic.aerobicMinutes!!, 0.0)
            assertEquals("#CCAA00", backupAerobic.color)

            val restoredName = "$databaseName-restored"
            context.deleteDatabase(restoredName)
            var restored = openDatabase(restoredName)
            try {
                BackupGateway(restored).restore(parsed, overwrite = true)
                restored.close()
                restored = openDatabase(restoredName)
                val restoredAerobic = restored.dao().dayTemplates().single { it.isAerobic }
                assertEquals("慢跑", restoredAerobic.name)
                assertEquals(35.0, restoredAerobic.aerobicMinutes!!, 0.0)
                assertEquals("#CCAA00", restoredAerobic.color)
                assertTrue(restored.dao().dayTemplates().any { !it.isAerobic && it.name == "胸日" })
                val restoredSummary = TrainingSummaryCalculator.calculate(
                    restored.dao().entries(),
                    restored.dao().stages(),
                    restored.dao().actions(),
                    restored.dao().days(),
                    restored.dao().dayTemplates(),
                    SummaryPeriod.MONTH,
                    2026,
                    12
                )
                assertEquals(1, restoredSummary.totals.effectiveSets)
                assertEquals(500.0, restoredSummary.totals.volumeKg, 0.0)
            } finally {
                restored.close()
                context.deleteDatabase(restoredName)
            }

            assertTrue(DayTypeService(database).clearType(date) is DayTypeResult.Saved)
            assertTrue(database.dao().dayTemplates().none { it.isAerobic })
            assertEquals("strength", database.dao().dayTemplates().single().id)
            assertEquals(1, database.dao().entries().size)
            assertTrue(database.dao().days().single().run { !isRestDay && restReason.isEmpty() })
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun replacingAndCancellingAerobicCannotLeaveEntriesThatTurnIntoStrengthFacts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val databaseName = "fitnote-day-type-aerobic-orphans-${System.nanoTime()}.db"
        context.deleteDatabase(databaseName)
        var database = openDatabase(databaseName)
        val date = "2026-12-12"
        try {
            database.dao().putAction(ActionEntity("run", "跑步"))
            database.dao().putDay(DayEntity(date))
            database.dao().putDayTemplates(
                listOf(
                    DayTemplateEntity(
                        "old-aerobic",
                        date,
                        "旧跑步",
                        "#378BFF",
                        isAerobic = true,
                        aerobicMinutes = 20.0
                    )
                )
            )
            database.dao().putEntry(EntryEntity("old-entry", date, "old-aerobic", "run", 0, "NORMAL"))
            database.dao().putStage(StageEntity("old-stage", "old-entry", 0, 10, 100.0))

            assertTrue(
                DayTypeService(database).saveAerobic(date, "新跑步", 30.0, "#18B68C") is DayTypeResult.Saved
            )
            assertTrue(database.dao().entries().isEmpty())
            assertTrue(database.dao().stages().isEmpty())

            assertTrue(DayTypeService(database).clearType(date) is DayTypeResult.Saved)
            assertTrue(database.dao().dayTemplates().isEmpty())
            assertTrue(database.dao().days().isEmpty())
            assertTrue(database.dao().entries().isEmpty())
        } finally {
            database.close()
            context.deleteDatabase(databaseName)
        }
    }

    @Test
    fun restCleanupStrengthSelectionAndTextImportKeepOnlyMeaningfulDayFacts() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val date = "2026-12-13"
        try {
            val dao = database.dao()
            dao.putAction(ActionEntity("bench", "卧推"))
            dao.putTemplate(TemplateEntity("plan", "胸日", "#378BFF"))
            dao.putTemplateActions(listOf(TemplateActionEntity("plan", "bench", 0, 3)))
            dao.putDay(DayEntity(date))
            dao.putDayTemplates(listOf(DayTemplateEntity("old-strength", date, "旧计划", "#378BFF")))
            dao.putDayActions(listOf(DayActionEntity(date, "old-strength", "bench", 0, 3)))
            dao.putEntry(
                EntryEntity(
                    id = "p:only",
                    date = date,
                    templateId = "old-strength",
                    actionId = "bench",
                    position = 0,
                    type = "NORMAL",
                    isPlaceholder = true
                )
            )

            val dayTypes = DayTypeService(database)
            assertTrue(dayTypes.saveRest(date, "恢复", "#F59E42") is DayTypeResult.Saved)
            assertTrue(dao.entries().isEmpty())
            assertTrue(dao.dayTemplates().isEmpty())
            assertTrue(dayTypes.clearType(date) is DayTypeResult.Saved)
            assertTrue(dao.days().isEmpty())

            assertTrue(dayTypes.saveAerobic(date, "慢跑", 30.0, "#18B68C") is DayTypeResult.Saved)
            assertTrue(DayActionService(database).add(date, "bench") is DayActionChangeResult.Rejected)
            assertTrue(dao.dayActions().isEmpty())
            assertTrue(TemplateRepository(database).applyToDay(date, "plan"))
            val strength = dao.dayTemplates().single { !it.isAerobic }
            assertTrue(dao.dayTemplates().any { it.isAerobic })
            assertEquals(DayActionChangeResult.AlreadyPresent, DayActionService(database).add(date, "bench"))
            assertEquals(strength.id, dao.dayActions().single().templateId)

            assertTrue(dayTypes.clearType(date) is DayTypeResult.Saved)
            assertTrue(dao.dayTemplates().none { it.isAerobic })
            assertTrue(dao.dayTemplates().any { !it.isAerobic })
            assertTrue(dao.days().single().run { !isRestDay && color.isEmpty() && restReason.isEmpty() })

            val restDate = "2026-12-14"
            assertTrue(dayTypes.saveRest(restDate, "主动恢复", "#E56388") is DayTypeResult.Saved)
            val textImport = TrainingTextService(database)
            val preview = textImport.preview(restDate, "卧推：10次 × 50kg")
            val imported = textImport.confirm(preview, TrainingTextImportRequest())
            assertTrue(imported is TrainingTextImportResult.Imported)
            assertTrue(dao.days().single { it.date == restDate }.run {
                !isRestDay && color.isEmpty() && restReason.isEmpty()
            })
        } finally {
            database.close()
        }
    }

    private fun openDatabase(name: String): AppDatabase =
        Room.databaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext.applicationContext,
            AppDatabase::class.java,
            name
        ).addMigrations(com.fitnote.app.data.FitNoteMigrations.MIGRATION_1_2).build()
}
