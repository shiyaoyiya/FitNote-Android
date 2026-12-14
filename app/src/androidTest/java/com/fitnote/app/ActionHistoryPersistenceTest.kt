package com.fitnote.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionHistoryService
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.ActionHistoryRules
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ActionHistoryPersistenceTest {
    @Test
    fun renamingKeepsTheSameActionIdentityAndEveryRenamedHistoryRecord() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val db = AppDatabase.get(context)
        val suffix = System.nanoTime().toString().takeLast(8)
        val actionId = "history-$suffix"
        val dao = db.dao()
        dao.putAction(ActionEntity(actionId, "历史原名$suffix", categories = "chest", categoryName = "胸部"))
        dao.putEntry(EntryEntity("e1-$suffix", "2026-12-13", actionId = actionId, position = 0, type = "NORMAL"))
        dao.putStages(listOf(StageEntity("s1-$suffix", "e1-$suffix", 0, reps = 8, weightKg = 50.0)))

        val result = ActionHistoryService(db).renameAction(actionId, "  历史新名$suffix  ")

        assertTrue(result.ok)
        val renamed = dao.actions().single { it.id == actionId }
        assertEquals("历史新名$suffix", renamed.name)
        val history = ActionHistoryRules.sessions(renamed, dao.entries(), dao.stages())
        assertEquals(listOf("e1-$suffix"), history.single().entries.map { it.entryId })
        assertEquals(400.0, history.single().totalVolumeKg, 0.001)
        assertEquals(actionId, dao.entries().single { it.id == "e1-$suffix" }.actionId)
    }
}
