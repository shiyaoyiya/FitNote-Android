package com.fitnote.app

import android.app.Application
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.CategoryService
import com.fitnote.app.domain.BodyweightMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActionLibraryPersistenceTest {
    @Test
    fun editingClassificationReplacesRelationsAndClearingSubcategoriesDoesNotRestoreThem() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as Application
        val db = AppDatabase.get(app)
        CategoryService(db).ensureDefaults()
        val vm = FitNoteViewModel(app)
        val suffix = System.nanoTime().toString().takeLast(7)
        val name = "关系同步动作$suffix"

        vm.addOrUpdateAction(
            null, name, "chest", "chest:upper_chest", com.fitnote.app.domain.ActionRecordMode.STANDARD, BodyweightMode.EXTERNAL
        )
        val created = await { db.dao().actions().firstOrNull { it.name == name } }
        assertEquals("chest", created.categories)
        assertEquals(listOf("chest"), db.dao().actionCategories().filter { it.actionId == created.id }.map { it.categoryId })
        assertEquals(
            listOf("upper_chest"),
            db.dao().actionSubcategories().filter { it.actionId == created.id }.map { it.subcategoryId }
        )

        vm.addOrUpdateAction(
            created.id, name, "arms", "", com.fitnote.app.domain.ActionRecordMode.STANDARD, BodyweightMode.EXTERNAL, created.createdAt
        )
        awaitTrue {
            db.dao().actions().firstOrNull { it.id == created.id }?.categories == "arms" &&
                db.dao().actionCategories().none { it.actionId == created.id && it.categoryId == "chest" }
        }
        val updated = db.dao().actions().single { it.id == created.id }
        assertEquals("arms", updated.categories)
        assertEquals("", updated.subcategories)
        assertTrue(db.dao().actionSubcategories().none { it.actionId == created.id })
        assertEquals(listOf("arms"), db.dao().actionCategories().filter { it.actionId == created.id }.map { it.categoryId })
    }

    private suspend fun <T> await(condition: suspend () -> T?): T {
        val deadline = System.currentTimeMillis() + 5_000
        while (true) {
            condition()?.let { return it }
            check(System.currentTimeMillis() < deadline) { "等待动作分类保存超时" }
            delay(50)
        }
    }

    private suspend fun awaitTrue(condition: suspend () -> Boolean) {
        val deadline = System.currentTimeMillis() + 5_000
        while (!condition()) {
            check(System.currentTimeMillis() < deadline) { "等待动作分类保存超时" }
            delay(50)
        }
    }
}
