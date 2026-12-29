package com.fitnote.app

import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.FitNoteMigrations
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DatabaseMigrationTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun versionOneTrainingFactsAndPlanSurviveUpgrade() = runBlocking {
        val name = "fitnote-migration-${System.nanoTime()}.db"
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs() }
        val legacy = SQLiteDatabase.openOrCreateDatabase(file, null)
        try {
            listOf(
                "CREATE TABLE actions (id TEXT NOT NULL, name TEXT NOT NULL, categories TEXT NOT NULL, subcategories TEXT NOT NULL, categoryName TEXT NOT NULL, createdAt INTEGER NOT NULL, isUnilateral INTEGER NOT NULL, bodyweightMode TEXT NOT NULL, deletedAt INTEGER, archived INTEGER NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE templates (id TEXT NOT NULL, name TEXT NOT NULL, color TEXT NOT NULL, position INTEGER NOT NULL, deletedAt INTEGER, PRIMARY KEY(id))",
                "CREATE TABLE template_actions (templateId TEXT NOT NULL, actionId TEXT NOT NULL, position INTEGER NOT NULL, targetSets INTEGER NOT NULL, PRIMARY KEY(templateId, actionId))",
                "CREATE TABLE days (date TEXT NOT NULL, isRestDay INTEGER NOT NULL, color TEXT NOT NULL, startedAt INTEGER, lastActiveAt INTEGER, finishedAt INTEGER, reopenedAt INTEGER, PRIMARY KEY(date))",
                "CREATE TABLE day_templates (id TEXT NOT NULL, date TEXT NOT NULL, name TEXT NOT NULL, color TEXT NOT NULL, position INTEGER NOT NULL, isAerobic INTEGER NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE day_actions (date TEXT NOT NULL, templateId TEXT NOT NULL, actionId TEXT NOT NULL, position INTEGER NOT NULL, targetSets INTEGER NOT NULL, PRIMARY KEY(date, templateId, actionId))",
                "CREATE TABLE entries (id TEXT NOT NULL, date TEXT NOT NULL, templateId TEXT, actionId TEXT NOT NULL, position INTEGER NOT NULL, type TEXT NOT NULL, isPlaceholder INTEGER NOT NULL, createdAt INTEGER NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE stages (id TEXT NOT NULL, entryId TEXT NOT NULL, position INTEGER NOT NULL, reps INTEGER NOT NULL, weightKg REAL NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE body_profile (id INTEGER NOT NULL, gender TEXT NOT NULL, birthYearMonth TEXT NOT NULL, heightCm REAL NOT NULL, weightKg REAL NOT NULL, activityFactor REAL NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE weight_records (date TEXT NOT NULL, weightKg REAL NOT NULL, updatedAt INTEGER NOT NULL, PRIMARY KEY(date))",
                "CREATE TABLE anniversaries (id TEXT NOT NULL, title TEXT NOT NULL, date TEXT NOT NULL, showOnHome INTEGER NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE plans (id INTEGER NOT NULL, mode TEXT NOT NULL, cycleLength INTEGER NOT NULL, PRIMARY KEY(id))",
                "CREATE TABLE plan_slots (dayIndex INTEGER NOT NULL, templateId TEXT NOT NULL, PRIMARY KEY(dayIndex, templateId))",
                "CREATE TABLE backup_records (sessionKey TEXT NOT NULL, generatedAt INTEGER NOT NULL, path TEXT NOT NULL, success INTEGER NOT NULL, error TEXT, PRIMARY KEY(sessionKey))",
                "CREATE TABLE training_drafts (date TEXT NOT NULL, templateId TEXT, scrollOffset INTEGER NOT NULL, weightInput TEXT NOT NULL, repsInput TEXT NOT NULL, selectedActionId TEXT, updatedAt INTEGER NOT NULL, PRIMARY KEY(date))",
                "CREATE TABLE rest_timer (id INTEGER NOT NULL, endAt INTEGER, durationSeconds INTEGER NOT NULL, label TEXT NOT NULL, running INTEGER NOT NULL, PRIMARY KEY(id))"
            ).forEach(legacy::execSQL)
            legacy.execSQL("INSERT INTO actions VALUES ('a1','卧推','chest','','胸部',1,0,'EXTERNAL',NULL,0)")
            legacy.execSQL("INSERT INTO templates VALUES ('t1','胸日','#378BFF',0,NULL)")
            legacy.execSQL("INSERT INTO template_actions VALUES ('t1','a1',0,3)")
            legacy.execSQL("INSERT INTO days VALUES ('2026-12-01',0,'#378BFF',NULL,NULL,NULL,NULL)")
            legacy.execSQL("INSERT INTO day_templates VALUES ('s1','2026-12-01','胸日','#378BFF',0,0)")
            legacy.execSQL("INSERT INTO day_actions VALUES ('2026-12-01','s1','a1',0,3)")
            legacy.execSQL("INSERT INTO entries VALUES ('e1','2026-12-01','s1','a1',0,'NORMAL',0,1,2)")
            legacy.execSQL("INSERT INTO stages VALUES ('g1','e1',0,8,50.0)")
            legacy.execSQL("INSERT INTO plans VALUES (1,'cycle',3)")
            legacy.execSQL("INSERT INTO plan_slots VALUES (0,'t1')")
            legacy.execSQL("INSERT INTO plan_slots VALUES (2,'t1')")
            legacy.version = 1
        } finally {
            legacy.close()
        }

        val db = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(
                FitNoteMigrations.MIGRATION_1_2,
                FitNoteMigrations.MIGRATION_2_3,
                FitNoteMigrations.MIGRATION_3_4,
                FitNoteMigrations.MIGRATION_4_5,
                FitNoteMigrations.MIGRATION_5_6,
                FitNoteMigrations.MIGRATION_6_7,
                FitNoteMigrations.MIGRATION_7_8
            )
            .allowMainThreadQueries()
            .build()
        try {
            val dao = db.dao()
            assertEquals("卧推", dao.actions().single().name)
            assertEquals("#378BFF", dao.dayTemplates().single().color)
            assertNull(dao.dayTemplates().single().aerobicMinutes)
            assertTrue(dao.dayActions().single().included)
            assertEquals(50.0, dao.stages().single().weightKg, 0.0)
            assertEquals("", dao.days().single().restReason)
            val plan = dao.plan()!!
            assertTrue(plan.enabled)
            assertEquals(0, plan.startOffset)
            assertEquals("", plan.lastActiveDate)
            assertEquals(3, plan.cycleLength)
            assertEquals(listOf(0, 2), dao.planSlots().filter { it.mode == "cycle" }.map { it.dayIndex })
            assertTrue(dao.planSlots().all { it.enabled && it.templateId == "t1" && it.templateName == "胸日" })
        } finally {
            db.close()
            context.deleteDatabase(name)
            file.delete()
        }
    }
}
