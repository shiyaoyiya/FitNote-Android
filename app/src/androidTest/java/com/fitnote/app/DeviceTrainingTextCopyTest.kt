package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextImportResult
import com.fitnote.app.trainingtext.TrainingTextService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingTextCopyTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun copyUsesCurrentNonPlaceholderFactsAndRoundTripsGroupsAndStages() = runBlocking {
        val source = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val target = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = source.dao()
            dao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            dao.putActions(
                listOf(
                    ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"),
                    ActionEntity("a:pushdown", "绳索下压", categories = "chest", categoryName = "胸部")
                )
            )
            dao.putDay(DayEntity("2026-12-15", color = "#378BFF"))
            dao.putDayTemplates(listOf(DayTemplateEntity("snap:chest", "2026-12-15", "胸日", "#378BFF")))
            dao.putDayActions(
                listOf(
                    DayActionEntity("2026-12-15", "snap:chest", "a:bench", 0, 3),
                    DayActionEntity("2026-12-15", "snap:chest", "a:pushdown", 1, 1)
                )
            )
            dao.putEntries(
                listOf(
                    EntryEntity("e1", "2026-12-15", "snap:chest", "a:bench", 0, "NORMAL"),
                    EntryEntity("e2", "2026-12-15", "snap:chest", "a:bench", 1, "DROP"),
                    EntryEntity("placeholder", "2026-12-15", "snap:chest", "a:bench", 2, "NORMAL", true),
                    EntryEntity("e3", "2026-12-15", "snap:chest", "a:pushdown", 0, "NORMAL")
                )
            )
            dao.putStages(
                listOf(
                    StageEntity("s1", "e1", 0, 10, 50.0),
                    StageEntity("s2", "e2", 0, 10, 50.0),
                    StageEntity("s3", "e2", 1, 8, 40.0),
                    StageEntity("s4", "placeholder", 0, 99, 99.0),
                    StageEntity("s5", "e3", 0, 12, 25.0)
                )
            )
            val service = TrainingTextService(source)

            val copied = service.copyDay("2026-12-15")

            assertEquals(
                "12月15日：胸日\n" +
                    "1. 卧推\n" +
                    "第1组：10次 × 50kg\n" +
                    "第2组[递减]：10次 × 50kg + 8次 × 40kg\n" +
                    "2. 绳索下压\n" +
                    "第1组：12次 × 25kg",
                copied
            )
            assertNull(service.copyDay("2026-12-14"))

            val targetDao = target.dao()
            targetDao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            targetDao.putActions(dao.actions())
            val targetService = TrainingTextService(target)
            val preview = targetService.preview("2026-12-15", copied!!)
            assertEquals(listOf("卧推", "绳索下压"), preview.actions.map { it.sourceName })
            assertEquals(listOf("NORMAL", "DROP", "NORMAL"),
                preview.actions.flatMap { it.sets }.map { it.type.name })
            assertEquals(1, preview.actions[0].sets.single { it.type.name == "NORMAL" }.stages.size)
            assertEquals(2, preview.actions[0].sets.single { it.type.name == "DROP" }.stages.size)

            val result = targetService.confirm(preview, TrainingTextImportRequest())
            assertTrue(result is TrainingTextImportResult.Imported)
            val imported = targetDao.entries().single { it.type == "DROP" }
            val dropStages = targetDao.stages().filter { it.entryId == imported.id }.sortedBy { it.position }
            assertEquals(listOf(10 to 50.0, 8 to 40.0), dropStages.map { it.reps to it.weightKg })
            assertEquals(4, targetDao.stages().size)
        } finally {
            source.close()
            target.close()
        }
    }
}
