package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.domain.BodyweightMode
import com.fitnote.app.domain.Entry
import com.fitnote.app.domain.Stage
import com.fitnote.app.domain.TrainingRules
import com.fitnote.app.trainingtext.TrainingTextActionDecision
import com.fitnote.app.trainingtext.MAX_TRAINING_TEXT_CHARS
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextImportResult
import com.fitnote.app.trainingtext.TrainingTextMatch
import com.fitnote.app.trainingtext.TrainingTextService
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTrainingTextImportTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun previewParsesOriginalFormatsWithoutWritingAnything() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            dao.putAction(ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"))
            dao.putAction(ActionEntity("a:squat", "深蹲", categories = "legs", categoryName = "腿部"))
            val service = TrainingTextService(db)

            val preview = service.preview(
                date = "2026-12-15",
                text = """
                    1. 卧推
                    第1组：10次 × 50kg
                    第2组：8次 × 55kg
                    深蹲：3组 8次 80kg
                    硬拉 5×100 5×110
                    弯举：50kg×4 10个
                """.trimIndent()
            )

            assertEquals(listOf("卧推", "深蹲", "硬拉", "弯举"), preview.actions.map { it.sourceName })
            assertEquals(
                listOf(10 to 50.0, 8 to 55.0),
                preview.actions[0].sets.map { it.reps to it.weightKg }
            )
            assertEquals(List(3) { 8 to 80.0 }, preview.actions[1].sets.map { it.reps to it.weightKg })
            assertEquals(listOf(5 to 100.0, 5 to 110.0), preview.actions[2].sets.map { it.reps to it.weightKg })
            assertEquals(List(4) { 10 to 50.0 }, preview.actions[3].sets.map { it.reps to it.weightKg })
            assertEquals(0, dao.days().size)
            assertEquals(0, dao.dayTemplates().size)
            assertEquals(0, dao.dayActions().size)
            assertEquals(0, dao.entries().size)
            assertEquals(0, dao.stages().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun previewCoversOriginalWeightFirstChineseSetAndPlainRepetitionForms() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val service = TrainingTextService(db)
            val preview = service.preview(
                "2026-12-15",
                """
                    6月18日：胸背腿
                    卧推：
                    10次 50kg
                    硬拉 80kg 8个 8个
                    推举 20×15个 四组
                    弯举 20×15个
                    3D推举 10×25
                """.trimIndent()
            )

            assertTrue(preview.issues.isEmpty())
            assertEquals(listOf("卧推", "硬拉", "推举", "弯举", "3D推举"), preview.actions.map { it.sourceName })
            assertEquals(listOf(10 to 50.0), preview.actions[0].sets.map { it.reps to it.weightKg })
            assertEquals(listOf(8 to 80.0, 8 to 80.0), preview.actions[1].sets.map { it.reps to it.weightKg })
            assertEquals(List(4) { 15 to 20.0 }, preview.actions[2].sets.map { it.reps to it.weightKg })
            assertEquals(listOf(15 to 20.0), preview.actions[3].sets.map { it.reps to it.weightKg })
            assertEquals(listOf(10 to 25.0), preview.actions[4].sets.map { it.reps to it.weightKg })
            assertEquals(0, db.dao().entries().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun previewIgnoresFreeTextTitleLinesAndRejectsOversizedInputWithoutWrites() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putAction(ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"))
            val service = TrainingTextService(db)

            val preview = service.preview(
                "2026-12-15",
                "胸日\n卧推：10次 × 50kg\n训练状态不错"
            )
            assertTrue(preview.issues.isEmpty())
            assertEquals(listOf("卧推"), preview.actions.map { it.sourceName })

            val before = snapshot(dao)
            val oversized = runCatching {
                service.preview("2026-12-15", "x".repeat(MAX_TRAINING_TEXT_CHARS + 1))
            }.exceptionOrNull()
            assertTrue(oversized is IllegalArgumentException)
            assertEquals(before, snapshot(dao))
        } finally {
            db.close()
        }
    }

    @Test
    fun repeatedSectionsAndRemovedOrPlaceholderDayStateAreReconciledAtomicallyAndIdempotently() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            dao.putAction(ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"))
            dao.putDayTemplates(listOf(DayTemplateEntity("s:day", "2026-12-15", "当天训练", "#378BFF")))
            dao.putDayActions(
                listOf(
                    DayActionEntity(
                        date = "2026-12-15",
                        templateId = "s:day",
                        actionId = "a:bench",
                        position = 0,
                        targetSets = 2,
                        included = false
                    )
                )
            )
            dao.putEntry(
                EntryEntity(
                    id = "p:day",
                    date = "2026-12-15",
                    templateId = "s:day",
                    actionId = "a:bench",
                    position = 0,
                    type = "NORMAL",
                    isPlaceholder = true
                )
            )
            val service = TrainingTextService(db)
            val preview = service.preview(
                "2026-12-15",
                "1. 卧推\n10×50\n8×55\n2. 卧推：12×60"
            )
            val request = TrainingTextImportRequest(
                mapOf("action:0" to TrainingTextActionDecision.Existing("a:bench"))
            )

            val first = service.confirm(preview, request)
            assertTrue(first is TrainingTextImportResult.Imported && !first.repeatedConfirmation)
            val link = dao.dayActions().single()
            assertTrue(link.included)
            assertEquals(3, link.targetSets)
            assertTrue(dao.entries().none { it.isPlaceholder })
            val entries = dao.entries().sortedBy { it.position }
            assertEquals(3, entries.size)
            assertEquals(listOf(0, 1, 2), entries.map { it.position })
            assertEquals(3, dao.stages().size)
            assertTrue(entries.all { it.actionId == "a:bench" && !it.isPlaceholder })

            val afterFirst = snapshot(dao)
            val second = service.confirm(preview, request)
            assertTrue(second is TrainingTextImportResult.Imported && second.repeatedConfirmation)
            assertEquals(afterFirst, snapshot(dao))
        } finally {
            db.close()
        }
    }

    @Test
    fun confirmedExistingAndNewActionsBecomeNativeEntriesStagesAndStableIdentities() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            val unilateral = ActionEntity(
                "a:pulldown", "单臂下拉", categories = "back", categoryName = "背部",
                isUnilateral = true, bodyweightMode = "EXTERNAL"
            )
            dao.putCategories(
                listOf(
                    CategoryEntity("chest", "胸部", isDefault = true),
                    CategoryEntity("back", "背部", isDefault = true, position = 1)
                )
            )
            dao.putActions(listOf(ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"), unilateral))
            val service = TrainingTextService(db)
            val preview = service.preview(
                "2026-12-15",
                "卧推 10×50 8×55\n单臂下拉 10×40\n绳索夹胸 12×20"
            )

            val result = service.confirm(
                preview,
                TrainingTextImportRequest(
                    mapOf(
                        preview.actions[2].key to
                            TrainingTextActionDecision.Create("绳索夹胸（已确认）", "chest")
                    )
                )
            )

            assertTrue(result is com.fitnote.app.trainingtext.TrainingTextImportResult.Imported)
            val entries = dao.entries()
            val stages = dao.stages()
            assertEquals(4, entries.size)
            val benchEntries = entries.filter { it.actionId == "a:bench" }.sortedBy { it.position }
            val pullEntry = entries.single { it.actionId == "a:pulldown" }
            assertEquals(2, benchEntries.size)
            assertEquals(listOf(10, 8), benchEntries.map { entry -> stages.single { it.entryId == entry.id }.reps })
            val newAction = dao.actions().single { it.name == "绳索夹胸（已确认）" }
            assertEquals("chest", newAction.categories)
            assertEquals("胸部", newAction.categoryName)
            assertTrue(dao.actionCategories().any { it.actionId == newAction.id && it.categoryId == "chest" })
            val newEntry = entries.single { it.actionId == newAction.id }
            assertTrue(entries.all { it.date == "2026-12-15" && it.type == "NORMAL" && !it.isPlaceholder })
            assertEquals(4, stages.size)
            assertTrue(stages.all { it.reps > 0 && it.weightKg > 0.0 })

            fun volume(entryId: String, action: ActionEntity): Double {
                val entry = entries.single { it.id == entryId }
                return TrainingRules.entryTotal(
                    Entry(
                        entry.id, entry.actionId, com.fitnote.app.domain.SetType.NORMAL, false,
                        stages.filter { it.entryId == entry.id }.sortedBy { it.position }.map {
                            Stage(it.id, it.position, it.reps, it.weightKg)
                        }
                    ),
                    BodyweightMode.valueOf(action.bodyweightMode),
                    action.isUnilateral
                )
            }
            assertEquals(800.0, volume(pullEntry.id, unilateral), 0.0)
            assertEquals(240.0, volume(newEntry.id, newAction), 0.0)
            assertEquals("导入训练", dao.dayTemplates().single().name)
            assertEquals(3, dao.dayActions().size)
        } finally {
            db.close()
        }
    }

    @Test
    fun fuzzyCandidatesAndNewActionConfirmationsGateOneAllOrNothingImport() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putCategories(
                listOf(
                    CategoryEntity("chest", "胸部", isDefault = true),
                    CategoryEntity("back", "背部", isDefault = true, position = 1)
                )
            )
            dao.putActions(
                listOf(
                    ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部"),
                    ActionEntity("a:pushdown", "绳索下压", categories = "back", categoryName = "背部"),
                    ActionEntity("a:extension", "绳索臂屈伸", categories = "back", categoryName = "背部")
                )
            )
            val service = TrainingTextService(db)
            val preview = service.preview(
                "2026-12-15",
                "卧推训练 10×50\n绳索 10×20\n全新动作 5×10"
            )

            assertEquals(listOf(TrainingTextMatch.FUZZY, TrainingTextMatch.AMBIGUOUS, TrainingTextMatch.NEW),
                preview.actions.map { it.match })
            assertEquals(listOf("a:bench"), preview.actions[0].candidates.map { it.actionId })
            assertEquals(setOf("a:pushdown", "a:extension"), preview.actions[1].candidates.map { it.actionId }.toSet())
            assertTrue(preview.actions[2].candidates.isEmpty())
            val baseline = Snapshot(dao.days().size, dao.dayTemplates().size, dao.dayActions().size,
                dao.entries().size, dao.stages().size, dao.actions().size)

            // 多候选未选择、新动作未确认时，现有动作也不能先写入。
            assertTrue(service.confirm(preview, TrainingTextImportRequest()) is TrainingTextImportResult.Rejected)
            assertEquals(baseline, snapshot(dao))
            val onlyFuzzyChoice = TrainingTextImportRequest(
                mapOf(preview.actions[1].key to TrainingTextActionDecision.Existing("a:extension"))
            )
            assertTrue(service.confirm(preview, onlyFuzzyChoice) is TrainingTextImportResult.Rejected)
            assertEquals(baseline, snapshot(dao))

            val imported = service.confirm(
                preview,
                TrainingTextImportRequest(
                    mapOf(
                        preview.actions[1].key to TrainingTextActionDecision.Existing("a:extension"),
                        preview.actions[2].key to TrainingTextActionDecision.Create("器械推胸", "chest")
                    )
                )
            )
            assertTrue(imported is TrainingTextImportResult.Imported)
            val newAction = dao.actions().single { it.name == "器械推胸" }
            assertEquals(4, dao.actions().size)
            assertEquals("a:bench", dao.entries().single { it.position == 0 && it.actionId == "a:bench" }.actionId)
            assertEquals("a:extension", dao.entries().single { it.actionId == "a:extension" }.actionId)
            assertEquals(newAction.id, dao.entries().single { it.actionId == newAction.id }.actionId)
        } finally {
            db.close()
        }
    }

    @Test
    fun invalidMixedTextNeverWritesTheValidSubset() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            dao.putAction(ActionEntity("a:bench", "卧推", categories = "chest"))
            val service = TrainingTextService(db)
            val preview = service.preview(
                "2026-12-15",
                "卧推 10×50\n第2组：这一组没有次数和重量\n深蹲 8×80"
            )

            assertFalse(preview.canConfirm)
            assertTrue(preview.issues.any { it.line == 2 })
            val baseline = snapshot(dao)
            assertTrue(service.confirm(preview, TrainingTextImportRequest()) is TrainingTextImportResult.Rejected)
            assertEquals(baseline, snapshot(dao))
        } finally {
            db.close()
        }
    }

    @Test
    fun repeatedConfirmationIsIdempotentAndPreCommitFaultRollsBackEverything() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            val dao = db.dao()
            dao.putCategories(listOf(CategoryEntity("chest", "胸部", isDefault = true)))
            dao.putAction(ActionEntity("a:bench", "卧推", categories = "chest"))
            val service = TrainingTextService(db)

            val failedPreview = service.preview("2026-12-15", "卧推 10×50\n新动作 8×20")
            val baseline = snapshot(dao)
            assertTrue(runCatching {
                service.confirmWithFaultInjection(
                    failedPreview,
                    TrainingTextImportRequest(
                        mapOf(failedPreview.actions[1].key to TrainingTextActionDecision.Create("新动作", "chest"))
                    )
                ) { error("模拟提交失败") }
            }.isFailure)
            assertEquals(baseline, snapshot(dao))

            val preview = service.preview("2026-12-15", "卧推 10×50 10×50")
            val first = service.confirm(preview, TrainingTextImportRequest())
            assertTrue(first is TrainingTextImportResult.Imported && !first.repeatedConfirmation)
            val afterFirst = snapshot(dao)
            val second = service.confirm(preview, TrainingTextImportRequest())
            assertTrue(second is TrainingTextImportResult.Imported && second.repeatedConfirmation)
            assertEquals(afterFirst, snapshot(dao))
            assertEquals(2, dao.entries().size)
            assertEquals(2, dao.stages().size)
            assertEquals(1, dao.days().size)
        } finally {
            db.close()
        }
    }

    private data class Snapshot(
        val days: Int,
        val snapshots: Int,
        val dayActions: Int,
        val entries: Int,
        val stages: Int,
        val actions: Int
    )

    private suspend fun snapshot(dao: com.fitnote.app.data.FitNoteDao) = Snapshot(
        dao.days().size,
        dao.dayTemplates().size,
        dao.dayActions().size,
        dao.entries().size,
        dao.stages().size,
        dao.actions().size
    )
}
