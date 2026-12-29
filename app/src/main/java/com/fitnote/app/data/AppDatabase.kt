package com.fitnote.app.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        ActionEntity::class, TemplateEntity::class, TemplateActionEntity::class,
        DayEntity::class, DayTemplateEntity::class, DayActionEntity::class,
        EntryEntity::class, StageEntity::class, BodyProfileEntity::class,
        WeightRecordEntity::class, AnniversaryEntity::class, PlanEntity::class,
        PlanSlotEntity::class, BackupRecordEntity::class, TrainingDraftEntity::class,
        RestTimerEntity::class, CategoryEntity::class, SubcategoryEntity::class,
        ActionCategoryEntity::class, ActionSubcategoryEntity::class, TrainingPreferencesEntity::class,
        StatConfigEntity::class, StatBaselineEntity::class, PlanImportBackupEntity::class,
        PlanShareImportEntity::class
    ],
    version = 8,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): FitNoteDao

    companion object {
        @Volatile private var instance: AppDatabase? = null
        fun get(context: Context): AppDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext, AppDatabase::class.java, "fitnote.db"
            ).addMigrations(
                FitNoteMigrations.MIGRATION_1_2,
                FitNoteMigrations.MIGRATION_2_3,
                FitNoteMigrations.MIGRATION_3_4,
                FitNoteMigrations.MIGRATION_4_5,
                FitNoteMigrations.MIGRATION_5_6,
                FitNoteMigrations.MIGRATION_6_7,
                FitNoteMigrations.MIGRATION_7_8
            ).build().also { instance = it }
        }
    }
}
