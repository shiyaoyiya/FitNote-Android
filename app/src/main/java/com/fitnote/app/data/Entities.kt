package com.fitnote.app.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import com.fitnote.app.domain.TrainingRules

@Entity(tableName = "actions")
data class ActionEntity(
    @PrimaryKey val id: String,
    val name: String,
    val categories: String = "",
    val subcategories: String = "",
    val categoryName: String = "",
    val createdAt: Long = 0,
    /** 旧字段：是否按单侧记重（容量×2）；新代码统一读 [recordMode]，这里保留用于旧备份兼容，写入时保持同步。 */
    val isUnilateral: Boolean = false,
    /** 动作级记录方式：STANDARD / WEIGHT_X2 / SIDE_SPLIT；空串表示旧数据，按 isUnilateral 回退。 */
    @ColumnInfo(defaultValue = "'STANDARD'") val recordMode: String = "",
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
    @ColumnInfo(defaultValue = "''") val restReason: String = "",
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
    val isAerobic: Boolean = false,
    val aerobicMinutes: Double? = null
)

@Entity(tableName = "day_actions", primaryKeys = ["date", "templateId", "actionId"])
data class DayActionEntity(
    val date: String,
    val templateId: String,
    val actionId: String,
    val position: Int,
    val targetSets: Int,
    @ColumnInfo(defaultValue = "1") val included: Boolean = true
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
    val updatedAt: Long = 0,
    /** 单边休息开启时记录的侧别：LEFT / RIGHT；为空表示常规整组或旧记录。 */
    val side: String? = null,
    /** 每组自选的自重类模式：BODYWEIGHT / ASSISTED / WEIGHTED；为空时沿用动作库模式。 */
    val mode: String? = null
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
    @ColumnInfo(defaultValue = "1") val enabled: Boolean = true,
    val mode: String = "cycle",
    val cycleLength: Int = 3,
    @ColumnInfo(defaultValue = "0") val startOffset: Int = 0,
    @ColumnInfo(defaultValue = "''") val lastActiveDate: String = ""
)

@Entity(tableName = "plan_slots", primaryKeys = ["mode", "dayIndex"])
data class PlanSlotEntity(
    val mode: String,
    val dayIndex: Int,
    val position: Int = dayIndex,
    val enabled: Boolean = true,
    val templateId: String? = null,
    val templateName: String = ""
)

@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey val id: String,
    val name: String,
    val isDefault: Boolean = false,
    val position: Int = 0
)

@Entity(tableName = "subcategories", primaryKeys = ["categoryId", "id"])
data class SubcategoryEntity(
    val categoryId: String,
    val id: String,
    val name: String,
    val position: Int = 0
)

@Entity(tableName = "action_categories", primaryKeys = ["actionId", "categoryId"])
data class ActionCategoryEntity(
    val actionId: String,
    val categoryId: String
)

@Entity(tableName = "action_subcategories", primaryKeys = ["actionId", "categoryId", "subcategoryId"])
data class ActionSubcategoryEntity(
    val actionId: String,
    val categoryId: String,
    val subcategoryId: String
)

@Entity(tableName = "training_preferences")
data class TrainingPreferencesEntity(
    @PrimaryKey val id: Int = 1,
    val themeMode: String = "light",
    @ColumnInfo(defaultValue = "90") val defaultRestSeconds: Int = 90,
    @ColumnInfo(defaultValue = "1") val autoFill: Boolean = true,
    val entryOrder: String = "weightFirst",
    @ColumnInfo(defaultValue = "1") val showTodayEntry: Boolean = true,
    @ColumnInfo(defaultValue = "0") val showQuickWeightEntry: Boolean = false,
    @ColumnInfo(defaultValue = "1") val glassAutoDegrade: Boolean = true,
    @ColumnInfo(defaultValue = "1") val bubbleFill: Boolean = true,
    @ColumnInfo(defaultValue = "0") val liquidGlassEnabled: Boolean = false,
    // 已有表的列默认值保持不变；应用内未配置时统一回退到十五分钟。
    @ColumnInfo(defaultValue = "90") val idleMinutes: Int = TrainingRules.DEFAULT_IDLE_MINUTES,
    @ColumnInfo(defaultValue = "''") val partBaselines: String = "",
    @ColumnInfo(defaultValue = "1") val autoStartRest: Boolean = true,
    @ColumnInfo(defaultValue = "180") val chestBackLegRestSeconds: Int = 180,
    @ColumnInfo(defaultValue = "120") val shoulderArmRestSeconds: Int = 120,
    @ColumnInfo(defaultValue = "60") val absRestSeconds: Int = 60,
    @ColumnInfo(defaultValue = "0") val sideRestEnabled: Boolean = false,
    @ColumnInfo(defaultValue = "60") val sideRestSeconds: Int = 60,
    @ColumnInfo(defaultValue = "'CHIME'") val timerSound: String = "CHIME"
)

@Entity(tableName = "stat_config")
data class StatConfigEntity(
    @PrimaryKey val id: Int = 1,
    val adaptive: Boolean = false,
    val sourceVersion: Int = 2
)

@Entity(tableName = "stat_baselines")
data class StatBaselineEntity(
    @PrimaryKey val bodyPartId: String,
    val low: Double,
    val high: Double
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

/**
 * 计划分享导入前的整套分化计划备份（单行，每次导入覆盖）。
 * `planJson` 序列化导入前的 `plans` 行字段；`slotsJson` 序列化两种 mode 的全部槽位。
 * 恢复时整套还原；导入生成的模板副本不随备份删除。
 */
@Entity(tableName = "plan_import_backups")
data class PlanImportBackupEntity(
    @PrimaryKey val id: Int = 1,
    val planJson: String,
    val slotsJson: String,
    val createdAt: Long
)

/**
 * 本地计划分享导入来源记录：同一份远端计划可被多次导入（每次仍新建模板副本），
 * 这里保留全部历史，查询时按 serverUrl + remotePlanId 取最新一条用于重复导入提示。
 */
@Entity(tableName = "plan_share_imports")
data class PlanShareImportEntity(
    @PrimaryKey val id: String,
    val serverUrl: String,
    val remotePlanId: Long,
    val importedAt: Long,
    val localTemplateIds: String
)
