package com.fitnote.app.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "actions")
data class ActionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categories: String = "",
    val subcategories: String = "",
    val categoryName: String = "",
    val createdAt: Long = 0,
    val isUnilateral: Boolean = false,
    val bodyweightMode: String = "EXTERNAL",
    val deletedAt: Long? = null,
    val archived: Boolean = false
)

@Entity(tableName = "templates")
data class TemplateEntity(
    @PrimaryKey val id: String,
    val name: String,
    val color: String,
    val position: Int = 0,
    val deletedAt: Long? = null
)

@Entity(tableName = "template_actions", primaryKeys = ["templateId", "actionId"])
data class TemplateActionEntity(
    val templateId: String,
    val actionId: String,
    val position: Int,
    val targetSets: Int
)

@Entity(tableName = "days")
data class DayEntity(
    @PrimaryKey val date: String,
    val isRestDay: Boolean = false,
    val color: String = "",
    val startedAt: Long? = null,
    val lastActiveAt: Long? = null,
    val finishedAt: Long? = null,
    val reopenedAt: Long? = null
)

@Entity(tableName = "day_templates")
data class DayTemplateEntity(
    @PrimaryKey val id: String,
    val date: String,
    val name: String,
    val color: String,
    val position: Int = 0,
    val isAerobic: Boolean = false
)

@Entity(tableName = "day_actions", primaryKeys = ["date", "templateId", "actionId"])
data class DayActionEntity(
    val date: String,
    val templateId: String,
    val actionId: String,
    val position: Int,
    val targetSets: Int
)

@Entity(tableName = "entries")
data class EntryEntity(
    @PrimaryKey val id: String,
    val date: String,
    val templateId: String? = null,
    val actionId: String,
    val position: Int,
    val type: String,
    val isPlaceholder: Boolean = false,
    val createdAt: Long = 0,
    val updatedAt: Long = 0
)

@Entity(tableName = "stages")
data class StageEntity(
    @PrimaryKey val id: String,
    val entryId: String,
    val position: Int,
    val reps: Int,
    val weightKg: Double
)

@Entity(tableName = "body_profile")
data class BodyProfileEntity(
    @PrimaryKey val id: Int = 1,
    val gender: String,
    val birthYearMonth: String,
    val heightCm: Double,
    val weightKg: Double,
    val activityFactor: Double,
    val updatedAt: Long
)

@Entity(tableName = "weight_records")
data class WeightRecordEntity(
    @PrimaryKey val date: String,
    val weightKg: Double,
    val updatedAt: Long
)

@Entity(tableName = "anniversaries")
data class AnniversaryEntity(
    @PrimaryKey val id: String,
    val title: String,
    val date: String,
    val showOnHome: Boolean = true
)

@Entity(tableName = "plans")
data class PlanEntity(
    @PrimaryKey val id: Int = 1,
    val mode: String = "cycle",
    val cycleLength: Int = 3
)

@Entity(tableName = "plan_slots", primaryKeys = ["dayIndex", "templateId"])
data class PlanSlotEntity(
    val dayIndex: Int,
    val templateId: String
)

@Entity(tableName = "backup_records")
data class BackupRecordEntity(
    @PrimaryKey val sessionKey: String,
    val generatedAt: Long,
    val path: String,
    val success: Boolean,
    val error: String? = null
)

@Entity(tableName = "training_drafts")
data class TrainingDraftEntity(
    @PrimaryKey val date: String,
    val templateId: String?,
    val scrollOffset: Int,
    val weightInput: String,
    val repsInput: String,
    val selectedActionId: String?,
    val updatedAt: Long
)

@Entity(tableName = "rest_timer")
data class RestTimerEntity(
    @PrimaryKey val id: Int = 1,
    val endAt: Long? = null,
    val durationSeconds: Int = 90,
    val label: String = "",
    val running: Boolean = false
)
