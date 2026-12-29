package com.fitnote.app.data

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

object FitNoteMigrations {
    /**
     * 动作记录方式三选一：新增 recordMode；旧单侧动作先全部落 WEIGHT_X2（单侧计重×2），
     * 历史里出现过左右侧别有效记录的动作自动升级为 SIDE_SPLIT（分侧训练）。
     */
    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE actions ADD COLUMN recordMode TEXT NOT NULL DEFAULT 'STANDARD'")
            db.execSQL("UPDATE actions SET recordMode = 'WEIGHT_X2' WHERE isUnilateral = 1")
            db.execSQL(
                "UPDATE actions SET recordMode = 'SIDE_SPLIT' WHERE isUnilateral = 1 AND id IN (" +
                    "SELECT DISTINCT actionId FROM entries WHERE isPlaceholder = 0 AND side IS NOT NULL AND TRIM(side) <> '')"
            )
        }
    }

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS plan_import_backups (" +
                    "id INTEGER NOT NULL PRIMARY KEY, " +
                    "planJson TEXT NOT NULL, " +
                    "slotsJson TEXT NOT NULL, " +
                    "createdAt INTEGER NOT NULL)"
            )
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS plan_share_imports (" +
                    "id TEXT NOT NULL PRIMARY KEY, " +
                    "serverUrl TEXT NOT NULL, " +
                    "remotePlanId INTEGER NOT NULL, " +
                    "importedAt INTEGER NOT NULL, " +
                    "localTemplateIds TEXT NOT NULL)"
            )
        }
    }

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN showQuickWeightEntry INTEGER NOT NULL DEFAULT 0")
        }
    }

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE entries ADD COLUMN side TEXT")
            db.execSQL("ALTER TABLE entries ADD COLUMN mode TEXT")
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN sideRestEnabled INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN sideRestSeconds INTEGER NOT NULL DEFAULT 60")
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN timerSound TEXT NOT NULL DEFAULT 'CHIME'")
        }
    }

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN autoStartRest INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN chestBackLegRestSeconds INTEGER NOT NULL DEFAULT 180")
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN shoulderArmRestSeconds INTEGER NOT NULL DEFAULT 120")
            db.execSQL("ALTER TABLE training_preferences ADD COLUMN absRestSeconds INTEGER NOT NULL DEFAULT 60")
        }
    }

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE day_actions ADD COLUMN included INTEGER NOT NULL DEFAULT 1")
        }
    }

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE days ADD COLUMN restReason TEXT NOT NULL DEFAULT ''")
            db.execSQL("ALTER TABLE day_templates ADD COLUMN aerobicMinutes REAL")
            db.execSQL("ALTER TABLE plans ADD COLUMN enabled INTEGER NOT NULL DEFAULT 1")
            db.execSQL("ALTER TABLE plans ADD COLUMN startOffset INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE plans ADD COLUMN lastActiveDate TEXT NOT NULL DEFAULT ''")

            db.execSQL(
                "CREATE TABLE plan_slots_v2 (mode TEXT NOT NULL, dayIndex INTEGER NOT NULL, " +
                    "position INTEGER NOT NULL, enabled INTEGER NOT NULL, templateId TEXT, templateName TEXT NOT NULL, " +
                    "PRIMARY KEY(mode, dayIndex))"
            )
            db.execSQL(
                "INSERT OR REPLACE INTO plan_slots_v2(mode, dayIndex, position, enabled, templateId, templateName) " +
                    "SELECT COALESCE((SELECT CASE WHEN mode IN ('week', 'weekly') THEN 'weekly' ELSE 'cycle' END " +
                    "FROM plans WHERE id=1), 'cycle'), plan_slots.dayIndex, plan_slots.dayIndex, 1, plan_slots.templateId, " +
                    "COALESCE((SELECT name FROM templates WHERE id=plan_slots.templateId), '') FROM plan_slots"
            )
            db.execSQL("DROP TABLE plan_slots")
            db.execSQL("ALTER TABLE plan_slots_v2 RENAME TO plan_slots")

            db.execSQL(
                "CREATE TABLE categories (id TEXT NOT NULL, name TEXT NOT NULL, isDefault INTEGER NOT NULL, " +
                    "position INTEGER NOT NULL, PRIMARY KEY(id))"
            )
            db.execSQL(
                "CREATE TABLE subcategories (categoryId TEXT NOT NULL, id TEXT NOT NULL, name TEXT NOT NULL, " +
                    "position INTEGER NOT NULL, PRIMARY KEY(categoryId, id))"
            )
            db.execSQL(
                "CREATE TABLE action_categories (actionId TEXT NOT NULL, categoryId TEXT NOT NULL, " +
                    "PRIMARY KEY(actionId, categoryId))"
            )
            db.execSQL(
                "CREATE TABLE action_subcategories (actionId TEXT NOT NULL, categoryId TEXT NOT NULL, " +
                    "subcategoryId TEXT NOT NULL, PRIMARY KEY(actionId, categoryId, subcategoryId))"
            )
            db.execSQL(
                "CREATE TABLE training_preferences (id INTEGER NOT NULL, themeMode TEXT NOT NULL, " +
                    "defaultRestSeconds INTEGER NOT NULL DEFAULT 90, autoFill INTEGER NOT NULL DEFAULT 1, " +
                    "entryOrder TEXT NOT NULL, showTodayEntry INTEGER NOT NULL DEFAULT 1, " +
                    "glassAutoDegrade INTEGER NOT NULL DEFAULT 1, bubbleFill INTEGER NOT NULL DEFAULT 1, " +
                    "liquidGlassEnabled INTEGER NOT NULL DEFAULT 0, idleMinutes INTEGER NOT NULL DEFAULT 90, " +
                    "partBaselines TEXT NOT NULL DEFAULT '', " +
                    "PRIMARY KEY(id))"
            )
            db.execSQL(
                "CREATE TABLE stat_config (id INTEGER NOT NULL, adaptive INTEGER NOT NULL, " +
                    "sourceVersion INTEGER NOT NULL, PRIMARY KEY(id))"
            )
            db.execSQL(
                "CREATE TABLE stat_baselines (bodyPartId TEXT NOT NULL, low REAL NOT NULL, high REAL NOT NULL, " +
                    "PRIMARY KEY(bodyPartId))"
            )
        }
    }
}
