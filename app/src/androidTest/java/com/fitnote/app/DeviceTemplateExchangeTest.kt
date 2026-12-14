package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.ExchangedAction
import com.fitnote.app.backup.ExchangedTemplate
import com.fitnote.app.backup.ExchangedTemplateAction
import com.fitnote.app.backup.TemplateActionDecision
import com.fitnote.app.backup.TemplateExchangeDocument
import com.fitnote.app.backup.TemplateExchangeFormat
import com.fitnote.app.backup.TemplateExchangeService
import com.fitnote.app.backup.TemplateImportRequest
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTemplateExchangeTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun realRoomExportContainsOnlySelectedTemplatesAndRoundTripsIntoAnotherDatabase() = runBlocking {
        val sourceDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val targetDb = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        try {
            seedDatabase(sourceDb.dao())
            val exported = TemplateExchangeService(sourceDb).export(setOf("local-chest"))
            val document = TemplateExchangeFormat.parse(exported)
            assertEquals(listOf("胸日"), document.templates.map { it.name })
            assertEquals(listOf("a:bench"), document.actions.map { it.id })
            assertEquals(listOf("a:bench" to 2), document.templates.single().actions
                .map { it.actionId to it.targetSets })
            assertEquals("#111111", document.templates.single().color)

            // 目标库为空时动作是未知动作，未明确确认前不能导入；确认新建后模板关系和语义完整保留。
            val targetService = TemplateExchangeService(targetDb)
            val targetPreview = targetService.preview(exported)
            assertEquals(setOf("a:bench"), targetPreview.unknownActions.map { it.id }.toSet())
            assertTrue(runCatching {
                targetService.import(document, TemplateImportRequest())
            }.isFailure)
            assertEquals(0, targetDb.dao().templates().size)

            targetService.import(
                document,
                TemplateImportRequest(actionDecisions = mapOf("a:bench" to TemplateActionDecision.Create))
            )
            val imported = targetDb.dao().templates().single()
            assertEquals("local-chest", imported.id)
            assertEquals("胸日", imported.name)
            assertEquals("#111111", imported.color)
            assertEquals(listOf("a:bench" to 2), targetDb.dao().templateActions()
                .filter { it.templateId == imported.id }.sortedBy { it.position }
                .map { it.actionId to it.targetSets })
            val importedAction = targetDb.dao().actions().single()
            assertEquals("卧推", importedAction.name)
            assertEquals("EXTERNAL", importedAction.bodyweightMode)
            assertEquals("chest", importedAction.categories)

            // 导出是只读操作，源库的训练日事实和模板关系保持原样。
            assertEquals(listOf("a:bench" to 2), sourceDb.dao().templateActions()
                .filter { it.templateId == "local-chest" }.sortedBy { it.position }
                .map { it.actionId to it.targetSets })
            assertEquals(1, sourceDb.dao().entries().size)
        } finally {
            sourceDb.close()
            targetDb.close()
        }
    }

    @Test
    fun realRoomImportHonorsSkipOverwriteMappingCreationAndIsIdempotentWithoutTouchingHistory() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.dao()
        val service = TemplateExchangeService(db)
        try {
            seedDatabase(dao)
            val source = sourceDocumentText()
            val document = TemplateExchangeFormat.parse(source)
            val preview = service.preview(source)
            assertEquals("local-chest", preview.templates.single { it.sourceId == "in:chest" }.existingTemplateId)
            assertNull(preview.templates.single { it.sourceId == "in:new" }.existingTemplateId)
            assertEquals(setOf("new:pull", "new:press"), preview.unknownActions.map { it.id }.toSet())

            val historyBefore = historyRows(dao)

            // 冲突模板保持跳过，只导入无冲突模板；未知动作明确映射到已有划船。
            service.import(
                document,
                TemplateImportRequest(
                    overwriteTemplateIds = emptySet(),
                    actionDecisions = mapOf(
                        "new:press" to TemplateActionDecision.Create,
                        "new:pull" to TemplateActionDecision.MapTo("a:row")
                    )
                )
            )
            assertEquals("胸日", dao.templates().single { it.id == "local-chest" }.name)
            assertEquals("#111111", dao.templates().single { it.id == "local-chest" }.color)
            assertEquals(listOf("a:bench" to 2), dao.templateActions()
                .filter { it.templateId == "local-chest" }.sortedBy { it.position }
                .map { it.actionId to it.targetSets })

            val imported = dao.templates().single { it.name == "新计划" }
            assertEquals("#E56388", imported.color)
            assertEquals(listOf("a:row" to 5), dao.templateActions()
                .filter { it.templateId == imported.id }.sortedBy { it.position }
                .map { it.actionId to it.targetSets })
            assertNull(dao.actions().firstOrNull { it.name == "高位下拉" })
            assertTrue(dao.actions().any { it.id == "a:row" && it.name == "划船" })
            assertEquals(historyBefore, historyRows(dao))
            assertEquals(source, sourceDocumentText())

            // 第二次明确覆盖同名胸日并新建肩推；导入关系保留顺序、组数、颜色和动作语义。
            val secondPreview = service.preview(source)
            assertEquals(setOf("new:press", "new:pull"), secondPreview.unknownActions.map { it.id }.toSet())
            service.import(
                document,
                TemplateImportRequest(
                    overwriteTemplateIds = setOf("in:chest", "in:new"),
                    actionDecisions = mapOf(
                        "new:press" to TemplateActionDecision.Create,
                        "new:pull" to TemplateActionDecision.MapTo("a:row")
                    )
                )
            )
            val overwritten = dao.templates().single { it.id == "local-chest" }
            assertEquals("#ABCDEF", overwritten.color)
            assertEquals(listOf("a:bench" to 4, "new:press" to 3), dao.templateActions()
                .filter { it.templateId == "local-chest" }.sortedBy { it.position }
                .map { it.actionId to it.targetSets })
            val press = dao.actions().single { it.id == "new:press" }
            assertEquals("肩推", press.name)
            assertEquals("ASSISTED", press.bodyweightMode)
            assertTrue(press.isUnilateral)
            assertEquals("chest", press.categories)
            assertTrue(dao.actionCategories().any { it.actionId == "new:press" && it.categoryId == "chest" })
            assertEquals(historyBefore, historyRows(dao))

            // 重复覆盖同一文档不产生重复模板、动作或关系。
            val countBefore = Snapshot(
                dao.templates().size, dao.actions().size, dao.templateActions().size,
                dao.actionCategories().size, dao.actionSubcategories().size
            )
            service.import(
                document,
                TemplateImportRequest(
                    overwriteTemplateIds = setOf("in:chest", "in:new"),
                    actionDecisions = mapOf("new:pull" to TemplateActionDecision.MapTo("a:row"))
                )
            )
            assertEquals(
                countBefore,
                Snapshot(
                    dao.templates().size, dao.actions().size, dao.templateActions().size,
                    dao.actionCategories().size, dao.actionSubcategories().size
                )
            )
            assertEquals(historyBefore, historyRows(dao))
        } finally {
            db.close()
        }
    }

    @Test
    fun invalidChoicesAndDatabaseFailureRollBackAllWrites() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.dao()
        val service = TemplateExchangeService(db)
        try {
            seedDatabase(dao)
            val source = sourceDocumentText()
            val document = TemplateExchangeFormat.parse(source)
            val baseline = Snapshot(
                dao.templates().size, dao.actions().size, dao.templateActions().size,
                dao.actionCategories().size, dao.actionSubcategories().size
            )
            val historyBefore = historyRows(dao)

            // 冲突被明确覆盖，但未知动作没有决定，整个导入必须在任何写入前拒绝。
            val unresolved = TemplateImportRequest(
                overwriteTemplateIds = setOf("in:chest", "in:new"),
                actionDecisions = emptyMap()
            )
            assertTrue(runCatching { service.import(document, unresolved) }.isFailure)
            assertEquals(baseline, Snapshot(
                dao.templates().size, dao.actions().size, dao.templateActions().size,
                dao.actionCategories().size, dao.actionSubcategories().size
            ))

            // 两个未知动作映射到同一动作会让模板出现重复动作，必须在写入前失败。
            val duplicateMapped = TemplateImportRequest(
                overwriteTemplateIds = setOf("in:chest", "in:new"),
                actionDecisions = mapOf(
                    "new:press" to TemplateActionDecision.MapTo("a:bench"),
                    "new:pull" to TemplateActionDecision.MapTo("a:row")
                )
            )
            assertTrue(runCatching { service.import(document, duplicateMapped) }.isFailure)
            assertEquals(baseline, Snapshot(
                dao.templates().size, dao.actions().size, dao.templateActions().size,
                dao.actionCategories().size, dao.actionSubcategories().size
            ))

            // 模拟事务提交前数据库故障，所有已写入的模板、动作和关系都必须回滚。
            val valid = TemplateImportRequest(
                overwriteTemplateIds = setOf("in:chest", "in:new"),
                actionDecisions = mapOf(
                    "new:press" to TemplateActionDecision.Create,
                    "new:pull" to TemplateActionDecision.Create
                )
            )
            assertTrue(runCatching {
                service.importWithFaultInjection(document, valid) { error("模拟提交失败") }
            }.isFailure)
            assertEquals(baseline, Snapshot(
                dao.templates().size, dao.actions().size, dao.templateActions().size,
                dao.actionCategories().size, dao.actionSubcategories().size
            ))
            assertEquals("#111111", dao.templates().single { it.id == "local-chest" }.color)
            assertNull(dao.actions().firstOrNull { it.id == "new:press" })
            assertEquals(historyBefore, historyRows(dao))
        } finally {
            db.close()
        }
    }

    @Test
    fun creatingAnActionNeverOverwritesArchivedOrSoftDeletedHistory() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = db.dao()
        val service = TemplateExchangeService(db)
        try {
            seedDatabase(dao)
            val archived = ActionEntity(
                id = "new:press",
                name = "历史肩推",
                categories = "chest",
                archived = true,
                createdAt = 10L
            )
            val deleted = ActionEntity(
                id = "new:pull",
                name = "历史高位下拉",
                categories = "back",
                deletedAt = 20L,
                createdAt = 10L
            )
            dao.putActions(listOf(archived, deleted))
            dao.putTemplateActions(listOf(
                TemplateActionEntity("local-back", archived.id, 1, 3),
                TemplateActionEntity("local-back", deleted.id, 2, 4)
            ))
            val oldLinks = dao.templateActions().filter { it.templateId == "local-back" }

            val document = TemplateExchangeFormat.parse(sourceDocumentText())
            val preview = service.preview(sourceDocumentText())
            assertEquals(setOf("new:press", "new:pull"), preview.unknownActions.map { it.id }.toSet())
            val request = TemplateImportRequest(
                overwriteTemplateIds = setOf("in:chest", "in:new"),
                actionDecisions = mapOf(
                    "new:press" to TemplateActionDecision.Create,
                    "new:pull" to TemplateActionDecision.Create
                )
            )

            service.import(document, request)

            assertEquals(archived, dao.actions().single { it.id == archived.id })
            assertEquals(deleted, dao.actions().single { it.id == deleted.id })
            assertEquals(oldLinks, dao.templateActions().filter { it.templateId == "local-back" })
            val created = dao.actions().filter { it.id !in setOf("a:bench", "a:row", archived.id, deleted.id) }
            assertEquals(2, created.size)
            assertTrue(created.all { it.deletedAt == null && !it.archived })
            assertEquals(setOf("肩推", "高位下拉"), created.map { it.name }.toSet())
            val importedLinks = dao.templateActions().filter { it.templateId in setOf("local-chest", "in:new") }
            assertTrue(importedLinks.none { it.actionId in setOf(archived.id, deleted.id) })
            assertTrue(created.all { action -> importedLinks.any { it.actionId == action.id } })

            val snapshot = Snapshot(
                dao.templates().size,
                dao.actions().size,
                dao.templateActions().size,
                dao.actionCategories().size,
                dao.actionSubcategories().size
            )
            val repeated = service.preview(sourceDocumentText())
            assertTrue(repeated.unknownActions.isEmpty())
            service.import(document, request)
            assertEquals(snapshot, Snapshot(
                dao.templates().size,
                dao.actions().size,
                dao.templateActions().size,
                dao.actionCategories().size,
                dao.actionSubcategories().size
            ))
            assertEquals(archived, dao.actions().single { it.id == archived.id })
            assertEquals(deleted, dao.actions().single { it.id == deleted.id })
        } finally {
            db.close()
        }
    }

    private suspend fun seedDatabase(dao: com.fitnote.app.data.FitNoteDao) {
        dao.putCategories(listOf(CategoryEntity("chest", "胸部", true, 0), CategoryEntity("back", "背部", true, 1)))
        dao.putActions(listOf(
            ActionEntity("a:bench", "卧推", categories = "chest", categoryName = "胸部", bodyweightMode = "EXTERNAL"),
            ActionEntity("a:row", "划船", categories = "back", categoryName = "背部", bodyweightMode = "EXTERNAL")
        ))
        dao.putActionCategories(listOf(ActionCategoryEntity("a:bench", "chest"), ActionCategoryEntity("a:row", "back")))
        dao.putTemplates(listOf(
            TemplateEntity("local-chest", "胸日", "#111111", 0),
            TemplateEntity("local-back", "背日", "#222222", 1)
        ))
        dao.putTemplateActions(listOf(TemplateActionEntity("local-chest", "a:bench", 0, 2)))
        dao.putDay(DayEntity("2026-12-14", color = "#111111", startedAt = 100, lastActiveAt = 200, finishedAt = 300))
        dao.putDayTemplates(listOf(DayTemplateEntity("snapshot-1", "2026-12-14", "旧胸日", "#111111", 0)))
        dao.putDayActions(listOf(DayActionEntity("2026-12-14", "snapshot-1", "a:bench", 0, 2)))
        dao.putEntry(EntryEntity("entry-1", "2026-12-14", "snapshot-1", "a:bench", 0, "NORMAL", false, 100, 200))
        dao.putStage(StageEntity("stage-1", "entry-1", 0, 8, 60.0))
    }

    private fun sourceDocumentText(): String = TemplateExchangeFormat.encode(
        TemplateExchangeDocument(
            actions = listOf(
                ExchangedAction("a:bench", "卧推", listOf("chest"), categoryName = "胸部", bodyweightMode = "EXTERNAL"),
                ExchangedAction(
                    "new:press", "肩推", listOf("chest"), categoryName = "胸部",
                    isUnilateral = true, bodyweightMode = "ASSISTED"
                ),
                ExchangedAction("new:pull", "高位下拉", listOf("back"), categoryName = "背部", bodyweightMode = "EXTERNAL")
            ),
            templates = listOf(
                ExchangedTemplate(
                    "in:chest", "胸日", "#ABCDEF",
                    listOf(
                        ExchangedTemplateAction("a:bench", "卧推", 4),
                        ExchangedTemplateAction("new:press", "肩推", 3)
                    )
                ),
                ExchangedTemplate(
                    "in:new", "新计划", "#E56388",
                    listOf(ExchangedTemplateAction("new:pull", "高位下拉", 5))
                )
            )
        )
    )

    private suspend fun historyRows(dao: com.fitnote.app.data.FitNoteDao): HistorySnapshot = HistorySnapshot(
        dao.days(), dao.dayTemplates(), dao.dayActions(), dao.entries(), dao.stages()
    )
}

private data class Snapshot(
    val templates: Int,
    val actions: Int,
    val templateActions: Int,
    val actionCategories: Int,
    val actionSubcategories: Int
)

private data class HistorySnapshot(
    val days: List<DayEntity>,
    val dayTemplates: List<DayTemplateEntity>,
    val dayActions: List<DayActionEntity>,
    val entries: List<EntryEntity>,
    val stages: List<StageEntity>
)
