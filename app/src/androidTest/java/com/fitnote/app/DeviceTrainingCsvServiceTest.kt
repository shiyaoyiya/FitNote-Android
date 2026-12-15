package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.trainingexport.TrainingCsvExporter
import com.fitnote.app.trainingexport.TrainingCsvService
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingCsvServiceTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.of(2026, 12, 15)

    @Test
    fun exportReadsCurrentFactsWithoutChangingRoomAndSkipsNonExportableSets() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = database.dao()
            dao.putActions(
                listOf(
                    ActionEntity("a:bench", "卧推"),
                    ActionEntity("a:assisted", "辅助引体", bodyweightMode = "ASSISTED"),
                    ActionEntity("a:body", "引体向上", bodyweightMode = "BODYWEIGHT"),
                    ActionEntity("a:row", "单臂,划船", isUnilateral = true)
                )
            )
            dao.putDayTemplates(
                listOf(
                    DayTemplateEntity("s:aerobic", "2026-12-14", "慢跑", "#00AA00", aerobicMinutes = 30.0, isAerobic = true),
                    DayTemplateEntity("s:strength", "2026-12-15", "胸,背", "#378BFF")
                )
            )
            dao.putDayActions(
                listOf(
                    DayActionEntity("2026-12-15", "s:strength", "a:bench", 0, 3),
                    DayActionEntity("2026-12-15", "s:strength", "a:row", 1, 1),
                    DayActionEntity("2026-12-15", "s:strength", "a:assisted", 2, 1),
                    DayActionEntity("2026-12-15", "s:strength", "a:body", 3, 1)
                )
            )
            dao.putEntries(
                listOf(
                    EntryEntity("e1", "2026-12-15", "s:strength", "a:bench", 0, "NORMAL"),
                    EntryEntity("e2", "2026-12-15", "s:strength", "a:bench", 1, "DROP"),
                    EntryEntity("placeholder", "2026-12-15", "s:strength", "a:bench", 2, "NORMAL", true),
                    EntryEntity("e3", "2026-12-15", "s:strength", "a:assisted", 0, "NORMAL"),
                    EntryEntity("e4", "2026-12-15", "s:strength", "a:body", 0, "NORMAL"),
                    EntryEntity("e5", "2026-12-15", "s:strength", "a:row", 0, "NORMAL")
                )
            )
            dao.putStages(
                listOf(
                    StageEntity("s1", "e1", 0, 8, 60.0),
                    StageEntity("s2", "e2", 0, 8, 50.0),
                    StageEntity("s3", "e2", 1, 6, 40.0),
                    StageEntity("s4", "placeholder", 0, 99, 100.0),
                    StageEntity("s5", "e3", 0, 5, 10.0),
                    StageEntity("s6", "e4", 0, 8, 0.0),
                    StageEntity("s7", "e5", 0, 6, 15.0)
                )
            )
            val before = listOf(
                dao.actions(),
                dao.dayTemplates(),
                dao.dayActions(),
                dao.entries(),
                dao.stages()
            )

            val document = TrainingCsvService(database).exportRecent(today)

            assertEquals(
                TrainingCsvExporter.HEADER + "\n" +
                    "2026-12-14,慢跑,（有氧）,-,30,-\n" +
                    "2026-12-15,\"胸,背\",卧推,2,1120,22\n" +
                    "2026-12-15,\"胸,背\",\"单臂,划船\",1,180,6",
                document.text
            )
            assertEquals(3, document.dataRows)
            assertTrue(document.hasData)
            assertEquals(
                before,
                listOf(
                    dao.actions(),
                    dao.dayTemplates(),
                    dao.dayActions(),
                    dao.entries(),
                    dao.stages()
                )
            )
        } finally {
            database.close()
        }
    }

    @Test
    fun emptyDataAndTheInclusiveNinetyDayWindowAreReportedCorrectly() = runBlocking {
        val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = database.dao()
            val service = TrainingCsvService(database)

            val empty = service.exportRecent(today)
            assertEquals(TrainingCsvExporter.HEADER, empty.text)
            assertFalse(empty.hasData)

            dao.putDayTemplates(
                listOf(
                    DayTemplateEntity("s:old", "2026-09-15", "过期", "#000000", isAerobic = true),
                    DayTemplateEntity("s:boundary", "2026-09-16", "边界", "#000000", isAerobic = true),
                    DayTemplateEntity("s:future", "2026-12-16", "未来", "#000000", isAerobic = true)
                )
            )

            val window = service.exportRecent(today)

            assertEquals(
                TrainingCsvExporter.HEADER + "\n" +
                    "2026-09-16,边界,（有氧）,-,0,-",
                window.text
            )
            assertEquals(1, window.dataRows)
        } finally {
            database.close()
        }
    }
}
