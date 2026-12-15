package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayActionChangeResult
import com.fitnote.app.data.DayActionEntity
import com.fitnote.app.data.DayActionService
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DayActionServiceTest {
    private lateinit var db: AppDatabase
    private lateinit var service: DayActionService
    private val date = "2026-12-15"
    private val otherDate = "2026-12-16"
    private val snapshot = "snapshot-current"
    private val otherSnapshot = "snapshot-other"

    @Before
    fun setUp() {
        db = Room.inMemoryDatabaseBuilder(
            InstrumentationRegistry.getInstrumentation().targetContext,
            AppDatabase::class.java
        ).allowMainThreadQueries().build()
        service = DayActionService(db)
        runBlocking {
            db.dao().putActions(
                listOf(
                    ActionEntity("a:bench", "卧推", categories = "chest"),
                    ActionEntity("a:row", "划船", categories = "back"),
                    ActionEntity("a:fly", "飞鸟", categories = "chest")
                )
            )
            db.dao().putTemplate(TemplateEntity("t:push", "推日", "#112233"))
            db.dao().putTemplateActions(
                listOf(
                    TemplateActionEntity("t:push", "a:bench", 0, 3),
                    TemplateActionEntity("t:push", "a:row", 1, 4)
                )
            )
            db.dao().putDays(listOf(DayEntity(date), DayEntity(otherDate)))
            db.dao().putDayTemplates(
                listOf(
                    DayTemplateEntity(snapshot, date, "推日", "#112233"),
                    DayTemplateEntity(otherSnapshot, otherDate, "推日", "#112233")
                )
            )
            db.dao().putDayActions(
                listOf(
                    DayActionEntity(date, snapshot, "a:bench", 0, 3),
                    DayActionEntity(date, snapshot, "a:row", 1, 4),
                    DayActionEntity(otherDate, otherSnapshot, "a:bench", 0, 3),
                    DayActionEntity(otherDate, otherSnapshot, "a:row", 1, 4)
                )
            )
        }
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun addingAndReorderingOnlyChangesTheSelectedDaysActiveActionSet() = runBlocking {
        val templateBefore = db.dao().templateActions()
        val otherDayBefore = db.dao().dayActions().filter { it.date == otherDate }

        assertEquals(DayActionChangeResult.Applied, service.add(date, "a:fly"))
        assertEquals(DayActionChangeResult.AlreadyPresent, service.add(date, "a:fly"))
        assertEquals(
            DayActionChangeResult.Applied,
            service.reorder(date, listOf("a:fly", "a:bench", "a:row"))
        )

        val current = db.dao().dayActions()
            .filter { it.date == date && it.included }
            .sortedBy { it.position }
        assertEquals(listOf("a:fly", "a:bench", "a:row"), current.map { it.actionId })
        assertEquals(listOf(0, 1, 2), current.map { it.position })
        assertEquals(0, current.first { it.actionId == "a:fly" }.targetSets)
        assertEquals(templateBefore, db.dao().templateActions())
        assertEquals(otherDayBefore, db.dao().dayActions().filter { it.date == otherDate })
    }

    @Test
    fun invalidReorderIsRejectedWithoutPartiallyChangingPositions() = runBlocking {
        val before = db.dao().dayActions().filter { it.date == date }

        assertTrue(service.reorder(date, listOf("a:row")) is DayActionChangeResult.Rejected)

        assertEquals(before, db.dao().dayActions().filter { it.date == date })
    }

    @Test
    fun removingAnActionWithValidSetsRequiresConfirmationAndCancelChangesNothing() = runBlocking {
        db.dao().putEntry(
            EntryEntity("e:bench", date, snapshot, "a:bench", 0, "NORMAL", createdAt = 10, updatedAt = 20)
        )
        db.dao().putStage(StageEntity("s:bench", "e:bench", 0, 8, 50.0))
        val dayActionsBefore = db.dao().dayActions()
        val entriesBefore = db.dao().entries()
        val stagesBefore = db.dao().stages()
        val templatesBefore = db.dao().templates()
        val templateActionsBefore = db.dao().templateActions()

        val pending = service.remove(date, "a:bench")

        assertTrue(pending is DayActionChangeResult.NeedsConfirmation)
        assertEquals(1, (pending as DayActionChangeResult.NeedsConfirmation).validSetCount)
        assertEquals(dayActionsBefore, db.dao().dayActions())
        assertEquals(entriesBefore, db.dao().entries())
        assertEquals(stagesBefore, db.dao().stages())
        assertEquals(templatesBefore, db.dao().templates())
        assertEquals(templateActionsBefore, db.dao().templateActions())
    }

    @Test
    fun confirmedRemovalKeepsTrainingFactsAndReaddingUsesTheSameActionIdentity() = runBlocking {
        db.dao().putEntry(
            EntryEntity("e:bench", date, snapshot, "a:bench", 0, "NORMAL", createdAt = 10, updatedAt = 20)
        )
        db.dao().putStage(StageEntity("s:bench", "e:bench", 0, 8, 50.0))
        val entriesBefore = db.dao().entries()
        val stagesBefore = db.dao().stages()

        assertEquals(
            DayActionChangeResult.Applied,
            service.remove(date, "a:bench", confirmed = true)
        )

        val removed = db.dao().dayActions().single { it.date == date && it.actionId == "a:bench" }
        assertFalse(removed.included)
        assertEquals(entriesBefore, db.dao().entries())
        assertEquals(stagesBefore, db.dao().stages())
        assertEquals("a:bench", db.dao().entries().single().actionId)

        assertEquals(DayActionChangeResult.Applied, service.add(date, "a:bench"))
        val restored = db.dao().dayActions().single { it.date == date && it.actionId == "a:bench" }
        assertTrue(restored.included)
        assertEquals(3, restored.targetSets)
        assertEquals(entriesBefore, db.dao().entries())
        assertEquals(stagesBefore, db.dao().stages())
    }

    @Test
    fun actionWithoutAValidSetCanBeRemovedImmediately() = runBlocking {
        db.dao().putEntry(
            EntryEntity("e:row-placeholder", date, snapshot, "a:row", 0, "NORMAL", isPlaceholder = true)
        )

        assertEquals(DayActionChangeResult.Applied, service.remove(date, "a:row"))

        assertFalse(
            db.dao().dayActions().single { it.date == date && it.actionId == "a:row" }.included
        )
    }

    @Test
    fun removedActionStaysHiddenAcrossCompatibleExportAndTransactionalRestore() = runBlocking {
        db.dao().putEntry(
            EntryEntity("e:bench", date, snapshot, "a:bench", 0, "NORMAL", createdAt = 10, updatedAt = 20)
        )
        db.dao().putStage(StageEntity("s:bench", "e:bench", 0, 8, 50.0))
        assertEquals(DayActionChangeResult.Applied, service.remove(date, "a:bench", confirmed = true))
        val entriesBefore = db.dao().entries()
        val stagesBefore = db.dao().stages()

        val parsed = BackupFormat.parse(BackupGateway(db).export())
        val exported = parsed.dayActions.single { it.date == date && it.actionId == "a:bench" }
        assertFalse(exported.included)
        assertEquals(3, exported.targetSets)

        BackupGateway(db).restore(parsed, overwrite = true)

        assertFalse(
            db.dao().dayActions().single { it.date == date && it.actionId == "a:bench" }.included
        )
        assertEquals("a:bench", db.dao().entries().single().actionId)
        assertEquals(entriesBefore.map { it.id to it.actionId }, db.dao().entries().map { it.id to it.actionId })
        assertEquals(
            stagesBefore.map { Triple(it.entryId, it.position, it.reps to it.weightKg) },
            db.dao().stages().map { Triple(it.entryId, it.position, it.reps to it.weightKg) }
        )
    }
}
