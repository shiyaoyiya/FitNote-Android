package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryService
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.BackupGateway
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CategoryServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var service: CategoryService

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = CategoryService(db)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun categoryAndSubcategoryNamesRejectBlankAndDuplicatesAndKeepAtLeastOnePart() = runBlocking {
        service.ensureDefaults()
        val before = db.dao().categories()
        val blank = service.addCategory(" ")
        assertFalse(blank.ok)
        assertEquals("名称不能为空", blank.message)
        assertEquals(before, db.dao().categories())

        assertTrue(service.addCategory(" 自创部位 ").ok)
        val custom = db.dao().categories().single { it.name == "自创部位" }
        val duplicate = service.addCategory("自创部位")
        assertFalse(duplicate.ok)
        assertEquals("已存在同名部位", duplicate.message)
        assertEquals(1, db.dao().categories().count { it.name == "自创部位" })

        assertTrue(service.renameCategory(custom.id, "自创部位二").ok)
        assertEquals("自创部位二", db.dao().categories().single { it.id == custom.id }.name)
        assertFalse(service.renameCategory(custom.id, " ").ok)
        assertEquals("名称不能为空", service.renameCategory(custom.id, " ").message)
        assertFalse(service.renameCategory(custom.id, "胸部").ok)
        assertEquals("已存在同名部位", service.renameCategory(custom.id, "胸部").message)

        assertTrue(service.addSubcategory(custom.id, "上部").ok)
        val sub = db.dao().subcategories().single { it.categoryId == custom.id }
        assertFalse(service.addSubcategory(custom.id, "上部").ok)
        assertEquals("已存在同名子部位", service.addSubcategory(custom.id, "上部").message)
        assertTrue(service.renameSubcategory(custom.id, sub.id, "上部二").ok)
        assertTrue(service.addSubcategory(custom.id, "下部").ok)
        val lower = db.dao().subcategories().single { it.name == "下部" }
        assertFalse(service.renameSubcategory(custom.id, lower.id, "上部二").ok)
        assertEquals("已存在同名子部位", service.renameSubcategory(custom.id, lower.id, "上部二").message)
        assertFalse(service.renameSubcategory(custom.id, sub.id, " ").ok)
        assertEquals("名称不能为空", service.renameSubcategory(custom.id, sub.id, " ").message)
        assertTrue(service.deleteSubcategory(custom.id, sub.id).ok)
        assertTrue(db.dao().subcategories().none { it.id == sub.id })

        (db.dao().categories().map { it.id } - custom.id).forEach { assertTrue(service.deleteCategory(it).ok) }
        val last = service.deleteCategory(custom.id)
        assertFalse(last.ok)
        assertEquals("至少保留一个部位", last.message)
        assertEquals(listOf(custom.id), db.dao().categories().map { it.id })
    }

    @Test
    fun originalDefaultNamesUseStableIds() = runBlocking {
        service.ensureDefaults()
        assertEquals(
            mapOf("胸部" to "chest", "背部" to "back", "肩部" to "shoulders", "手臂" to "arms", "腿部" to "legs", "腹部" to "abs"),
            db.dao().categories().associate { it.name to it.id }
        )
        assertTrue(db.dao().categories().all { it.isDefault })
        assertEquals(16, db.dao().subcategories().size)
    }

    @Test
    fun customCategoryAndSubcategorySurviveActualDatabaseReopen() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val name = "fitnote-category-restart-${System.nanoTime()}.db"
        var fileDb = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .allowMainThreadQueries().build()
        val customId: String
        val subcategoryId: String
        try {
            val fileService = CategoryService(fileDb)
            fileService.ensureDefaults()
            assertTrue(fileService.addCategory("重启保留").ok)
            customId = fileDb.dao().categories().single { it.name == "重启保留" }.id
            assertTrue(fileService.addSubcategory(customId, "恢复训练").ok)
            subcategoryId = fileDb.dao().subcategories().single { it.categoryId == customId }.id
            fileDb.close()
            fileDb = Room.databaseBuilder(context, AppDatabase::class.java, name)
                .allowMainThreadQueries().build()
            assertEquals("重启保留", fileDb.dao().categories().single { it.id == customId }.name)
            assertEquals("恢复训练", fileDb.dao().subcategories().single { it.id == subcategoryId }.name)
        } finally {
            if (fileDb.isOpen) fileDb.close()
            context.deleteDatabase(name)
        }
    }

    @Test
    fun deletingReferencedCategoryRequiresTargetAndMigrationKeepsActionIdentityAndHistory() = runBlocking {
        service.ensureDefaults()
        db.dao().putAction(
            ActionEntity(
                id = "a:bench", name = "卧推", categories = "chest|back",
                subcategories = "chest:upper_chest", categoryName = "胸部", bodyweightMode = "EXTERNAL"
            )
        )
        db.dao().putAction(
            ActionEntity(
                id = "a:fly", name = "飞鸟", categories = "chest",
                categoryName = "胸部", bodyweightMode = "EXTERNAL"
            )
        )
        db.dao().putActionCategories(listOf(
            ActionCategoryEntity("a:bench", "chest"),
            ActionCategoryEntity("a:bench", "back"),
            ActionCategoryEntity("a:fly", "chest")
        ))
        db.dao().putActionSubcategories(listOf(ActionSubcategoryEntity("a:bench", "chest", "upper_chest")))
        db.dao().putEntry(EntryEntity("entry-1", "2026-12-15", null, "a:bench", 0, "NORMAL"))
        db.dao().putStage(StageEntity("stage-1", "entry-1", 0, 8, 50.0))

        val before = BackupGatewayForCategories.snapshot(db)
        val cancel = service.deleteCategory("chest")
        assertFalse(cancel.ok)
        assertTrue(cancel.needsMigration)
        assertEquals(2, cancel.affectedActions)
        assertTrue(cancel.message.contains("2 个动作"))
        assertEquals(before, BackupGatewayForCategories.snapshot(db))

        val invalidTarget = service.deleteCategory("chest", "missing")
        assertFalse(invalidTarget.ok)
        assertEquals("目标部位不存在", invalidTarget.message)
        assertEquals(before, BackupGatewayForCategories.snapshot(db))

        assertTrue(service.deleteCategory("chest", "back").ok)
        val action = db.dao().actions().single { it.id == "a:bench" }
        assertEquals("back", action.categories)
        assertEquals("", action.subcategories)
        assertEquals("背部", action.categoryName)
        assertEquals("back", db.dao().actions().single { it.id == "a:fly" }.categories)
        assertTrue(db.dao().categories().none { it.id == "chest" })
        assertEquals(listOf("back", "back"), db.dao().actionCategories().map { it.categoryId })
        assertTrue(db.dao().actionSubcategories().isEmpty())
        assertTrue(db.dao().subcategories().none { it.categoryId == "chest" })
        assertEquals("entry-1" to "a:bench", db.dao().entries().single().let { it.id to it.actionId })
        assertEquals(50.0, db.dao().stages().single().weightKg, 0.0)
    }

    @Test
    fun legacyNativeActionTextIsBackfilledBeforeDeletionAndMigratesWithoutChangingHistory() = runBlocking {
        db.dao().putAction(
            ActionEntity(
                id = "a:legacy", name = "旧版卧推", categories = "chest|back",
                subcategories = "chest:upper_chest", categoryName = "胸部", bodyweightMode = "EXTERNAL"
            )
        )
        db.dao().putEntry(EntryEntity("legacy-entry", "2026-12-15", null, "a:legacy", 0, "NORMAL"))
        db.dao().putStage(StageEntity("legacy-stage", "legacy-entry", 0, 8, 50.0))

        service.ensureDefaults()
        assertEquals(setOf("chest", "back"), db.dao().actionCategories().map { it.categoryId }.toSet())
        assertEquals(listOf("upper_chest"), db.dao().actionSubcategories().map { it.subcategoryId })

        val cancel = service.deleteCategory("chest")
        assertFalse(cancel.ok)
        assertTrue(cancel.needsMigration)
        assertEquals(1, cancel.affectedActions)
        assertTrue(db.dao().categories().any { it.id == "chest" })

        assertTrue(service.deleteCategory("chest", "back").ok)
        val action = db.dao().actions().single { it.id == "a:legacy" }
        assertEquals("back", action.categories)
        assertEquals("", action.subcategories)
        assertEquals("背部", action.categoryName)
        assertEquals(listOf("back"), db.dao().actionCategories().map { it.categoryId })
        assertTrue(db.dao().actionSubcategories().isEmpty())
        assertEquals("a:legacy", db.dao().entries().single().actionId)
        assertEquals(50.0, db.dao().stages().single().weightKg, 0.0)
    }

    @Test
    fun customCategoryAndSubcategoryIdsSurviveRestartAndBackupAndSubcategoryRemovalKeepsOtherRefs() = runBlocking {
        service.ensureDefaults()
        assertTrue(service.addCategory("康复").ok)
        val custom = db.dao().categories().single { it.name == "康复" }
        assertTrue(custom.id.startsWith("c:"))
        assertTrue(service.addSubcategory(custom.id, "肩袖").ok)
        val sub = db.dao().subcategories().single { it.categoryId == custom.id }
        db.dao().putAction(
            ActionEntity(
                id = "a:external", name = "外旋", categories = "${custom.id}|chest",
                subcategories = "${custom.id}:${sub.id}|chest:upper_chest", categoryName = "康复"
            )
        )
        db.dao().putActionCategories(listOf(ActionCategoryEntity("a:external", custom.id), ActionCategoryEntity("a:external", "chest")))
        db.dao().putActionSubcategories(listOf(
            ActionSubcategoryEntity("a:external", custom.id, sub.id),
            ActionSubcategoryEntity("a:external", "chest", "upper_chest")
        ))
        assertTrue(service.renameCategory(custom.id, "肩部康复").ok)
        assertEquals("肩部康复", db.dao().actions().single().categoryName)

        assertTrue(service.deleteSubcategory(custom.id, sub.id).ok)
        assertTrue(db.dao().actionSubcategories().none { it.subcategoryId == sub.id })
        assertEquals(listOf("chest"), db.dao().actionSubcategories().map { it.categoryId })
        assertEquals("chest:upper_chest", db.dao().actions().single().subcategories)

        val exported = BackupGateway(db).export()
        val parsed = BackupFormat.parse(exported)
        assertEquals(custom.id, parsed.categories.single { it.name == "肩部康复" }.id)
        assertTrue(parsed.categories.any { it.id == custom.id })
        assertTrue(parsed.actionCategories.any { it.actionId == "a:external" && it.categoryId == custom.id })

        val restored = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java
        ).allowMainThreadQueries().build()
        try {
            BackupGateway(restored).restore(parsed, overwrite = true)
            assertEquals(custom.id, restored.dao().categories().single { it.name == "肩部康复" }.id)
            assertEquals("chest:upper_chest", restored.dao().actions().single { it.id == "a:external" }.subcategories)
        } finally {
            restored.close()
        }
    }
}

private object BackupGatewayForCategories {
    suspend fun snapshot(db: AppDatabase) = com.fitnote.app.backup.BackupFormat.parse(
        com.fitnote.app.backup.BackupGateway(db).export()
    )
}
