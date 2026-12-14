package com.fitnote.app

import androidx.room.Room
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fitnote.app.backup.BackupFormat
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.FitNoteMigrations
import com.fitnote.app.data.TrainingPreferencesEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class CompatibilityRoundTripTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun supportedFactsSurviveRestartMergeIdempotenceAndFailedOverwriteRollback() = runBlocking {
        val name = "fitnote-compatibility-${System.nanoTime()}.db"
        val file = context.getDatabasePath(name)
        fun open() = Room.databaseBuilder(context, AppDatabase::class.java, name)
            .addMigrations(FitNoteMigrations.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

        var db = open()
        try {
            val gateway = BackupGateway(db)
            val original = BackupFormat.parse(original("2026-12-12", "腿伤休整"))
            db.dao().putPreferences(
                TrainingPreferencesEntity(defaultRestSeconds = 120, glassAutoDegrade = false, partBaselines = "native")
            )
            gateway.restore(original, overwrite = true)
            assertEquals("腿伤休整", db.dao().days().single { it.date == "2026-12-10" }.restReason)
            assertEquals(35.0, db.dao().dayTemplates().single { it.date == "2026-12-11" }.aerobicMinutes!!, 0.0)
            assertEquals(60, db.dao().preferences()!!.idleMinutes)
            assertEquals(120, db.dao().preferences()!!.defaultRestSeconds)
            assertFalse(db.dao().preferences()!!.glassAutoDegrade)
            assertEquals("native", db.dao().preferences()!!.partBaselines)
            assertEquals(2, db.dao().planSlots().count { it.mode == "cycle" })
            assertEquals(7, db.dao().planSlots().count { it.mode == "weekly" })
            assertEquals(10.0, db.dao().statBaselines().single { it.bodyPartId == "chest" }.low, 0.0)

            db.close()
            db = open()
            val restarted = db.dao()
            assertEquals("腿伤休整", restarted.days().single { it.date == "2026-12-10" }.restReason)
            assertEquals("自定义", restarted.categories().single { it.id == "custom" }.name)
            assertEquals("upper", restarted.subcategories().single().id)
            assertEquals("repsFirst", restarted.preferences()!!.entryOrder)
            assertTrue(restarted.preferences()!!.liquidGlassEnabled)
            assertEquals(1, restarted.planSlots().count { it.mode == "cycle" && it.enabled })
            assertTrue(restarted.statConfig()!!.adaptive)

            val exportedBefore = BackupFormat.parse(BackupGateway(db).export())
            assertEquals(original.preferences, exportedBefore.preferences)
            assertEquals(original.categories, exportedBefore.categories)
            assertEquals(original.subcategories, exportedBefore.subcategories)
            assertEquals(original.planSlots, exportedBefore.planSlots)
            assertEquals(original.statBaselines, exportedBefore.statBaselines)
            assertEquals(original.days, exportedBefore.days)
            assertEquals(original.dayTemplates, exportedBefore.dayTemplates)

            val incoming = BackupFormat.parse(original("2026-12-20", "出差"))
            db.dao().putDay(DayEntity("2026-01-01", color = "#000000"))
            repeat(2) { BackupGateway(db).restore(incoming, overwrite = false) }
            assertTrue(db.dao().days().any { it.date == "2026-01-01" })
            assertEquals(1, db.dao().categories().count { it.id == "chest" })
            assertEquals(1, db.dao().subcategories().count { it.id == "upper" })
            assertEquals(1, db.dao().preferences()!!.id)
            assertEquals(2, db.dao().planSlots().count { it.mode == "cycle" })
            assertEquals(7, db.dao().planSlots().count { it.mode == "weekly" })

            val beforeFailure = BackupGateway(db).export()
            val wouldReplace = BackupFormat.parse(original("2027-01-01", "替换"))
            try {
                BackupGateway(db).restoreWithFaultInjection(wouldReplace, overwrite = true) { error("模拟提交失败") }
                fail("故障注入应使导入失败")
            } catch (expected: IllegalStateException) {
                assertEquals("模拟提交失败", expected.message)
            }
            val afterFailure = BackupGateway(db).export()
            val before = BackupFormat.parse(beforeFailure)
            val after = BackupFormat.parse(afterFailure)
            assertEquals(before.preferences, after.preferences)
            assertEquals(before.categories, after.categories)
            assertEquals(before.planSlots, after.planSlots)
            assertEquals(before.statBaselines, after.statBaselines)
            assertEquals(before.days, after.days)
            assertFalse(after.days.any { it.date == "2027-01-01" })
        } finally {
            if (db.isOpen) db.close()
            context.deleteDatabase(name)
            file.delete()
        }
    }

    private fun original(date: String, reason: String): String = """
        {"version":"1.0","backupType":"full","data":{
          "fitness_categories":[
            {"id":"chest","name":"胸部","isDefault":true,"order":0,"subcategories":[{"id":"upper","name":"上胸"}]},
            {"id":"custom","name":"自定义","isDefault":false,"order":1,"subcategories":[]}
          ],
          "fitness_actions":[{"id":"bench","name":"卧推","categories":["chest"],"subcategories":{"chest":["upper"]}}],
          "fitness_templates":[{"id":"t1","name":"胸日","actions":["卧推"],"actionSets":{"卧推":2}}],
          "fitness_day_settings":{
            "isDarkMode":false,"autoFillData":true,"bubbleFill":false,"weightFirst":true,"idleMinutes":60,
            "todayTrainBtnVisible":false,"liquidGlassEnabled":true,
            "splitPlan":{"enabled":true,"mode":"cycle","startOffset":1,"lastActiveDate":"2026-12-11",
              "cycleDays":[{"template":"胸日","enabled":true},{"template":null,"enabled":false}],
              "weekPlan":[{"template":"胸日","enabled":true},{"template":null,"enabled":false},{"template":null,"enabled":false},
                {"template":null,"enabled":false},{"template":null,"enabled":false},{"template":null,"enabled":false},{"template":null,"enabled":false}]}
          },
          "training_stat_config":{"adaptive":true,"version":2,"customRanges":{"chest":{"low":10,"high":20}}},
          "fitness_daydata":{
            "2026-12-10":{"color":"#ABCDEF","isRestDay":true,"templates":{"$reason":{"totalWeight":0,"actionWeights":{}}}},
            "2026-12-11":{"templates":{"慢跑":{"color":"#CCAA00","isAerobic":true,"totalWeight":35,"actionWeights":{}}}},
            "$date":{"templates":{"胸日":{"color":"#123456","actionOrder":["卧推"],"actionSets":{"卧推":2}}},
              "entries":{"卧推":[{"stages":[{"reps":8,"weight":50}]}]}}
          }
        }}
    """.trimIndent()
}
