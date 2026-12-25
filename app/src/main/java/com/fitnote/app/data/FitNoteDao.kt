package com.fitnote.app.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface FitNoteDao {
    @Query("SELECT * FROM actions ORDER BY name")
    fun observeActions(): Flow<List<ActionEntity>>
    @Query("SELECT * FROM templates ORDER BY position, rowid")
    fun observeTemplates(): Flow<List<TemplateEntity>>
    @Query("SELECT * FROM template_actions ORDER BY position")
    fun observeTemplateActions(): Flow<List<TemplateActionEntity>>
    @Query("SELECT * FROM days ORDER BY date DESC")
    fun observeDays(): Flow<List<DayEntity>>
    @Query("SELECT * FROM days WHERE date BETWEEN :start AND :end ORDER BY date")
    fun observeDaysInRange(start: String, end: String): Flow<List<DayEntity>>
    @Query("SELECT * FROM day_templates ORDER BY date, position, id")
    fun observeDayTemplates(): Flow<List<DayTemplateEntity>>
    @Query("SELECT * FROM day_actions ORDER BY date, position")
    fun observeDayActions(): Flow<List<DayActionEntity>>
    @Query("SELECT * FROM entries ORDER BY date, position")
    fun observeEntries(): Flow<List<EntryEntity>>
    @Query("SELECT * FROM stages ORDER BY entryId, position")
    fun observeStages(): Flow<List<StageEntity>>
    @Query("SELECT * FROM body_profile WHERE id=1")
    fun observeProfile(): Flow<BodyProfileEntity?>
    @Query("SELECT * FROM weight_records ORDER BY date")
    fun observeWeights(): Flow<List<WeightRecordEntity>>
    @Query("SELECT * FROM anniversaries ORDER BY date")
    fun observeAnniversaries(): Flow<List<AnniversaryEntity>>
    @Query("SELECT * FROM plans WHERE id=1")
    fun observePlan(): Flow<PlanEntity?>
    @Query("SELECT * FROM plan_slots ORDER BY dayIndex")
    fun observePlanSlots(): Flow<List<PlanSlotEntity>>
    @Query("SELECT * FROM categories ORDER BY position, id")
    fun observeCategories(): Flow<List<CategoryEntity>>
    @Query("SELECT * FROM categories ORDER BY position, id")
    suspend fun categories(): List<CategoryEntity>
    @Query("SELECT * FROM subcategories ORDER BY categoryId, position, id")
    fun observeSubcategories(): Flow<List<SubcategoryEntity>>
    @Query("SELECT * FROM subcategories ORDER BY categoryId, position, id")
    suspend fun subcategories(): List<SubcategoryEntity>
    @Query("SELECT * FROM action_categories ORDER BY actionId, categoryId")
    fun observeActionCategories(): Flow<List<ActionCategoryEntity>>
    @Query("SELECT * FROM action_categories ORDER BY actionId, categoryId")
    suspend fun actionCategories(): List<ActionCategoryEntity>
    @Query("SELECT * FROM action_subcategories ORDER BY actionId, categoryId, subcategoryId")
    fun observeActionSubcategories(): Flow<List<ActionSubcategoryEntity>>
    @Query("SELECT * FROM action_subcategories ORDER BY actionId, categoryId, subcategoryId")
    suspend fun actionSubcategories(): List<ActionSubcategoryEntity>
    @Query("SELECT * FROM training_preferences WHERE id=1")
    fun observePreferences(): Flow<TrainingPreferencesEntity?>
    @Query("SELECT * FROM training_preferences WHERE id=1")
    suspend fun preferences(): TrainingPreferencesEntity?
    @Query("SELECT * FROM stat_config WHERE id=1")
    fun observeStatConfig(): Flow<StatConfigEntity?>
    @Query("SELECT * FROM stat_config WHERE id=1")
    suspend fun statConfig(): StatConfigEntity?
    @Query("SELECT * FROM stat_baselines ORDER BY bodyPartId")
    fun observeStatBaselines(): Flow<List<StatBaselineEntity>>
    @Query("SELECT * FROM stat_baselines ORDER BY bodyPartId")
    suspend fun statBaselines(): List<StatBaselineEntity>
    @Query("SELECT * FROM backup_records ORDER BY generatedAt DESC")
    fun observeBackupRecords(): Flow<List<BackupRecordEntity>>
    @Query("SELECT * FROM training_drafts WHERE date=:date")
    fun observeDraft(date: String): Flow<TrainingDraftEntity?>
    @Query("SELECT * FROM training_drafts WHERE date=:date")
    suspend fun draft(date: String): TrainingDraftEntity?
    @Query("SELECT * FROM rest_timer WHERE id=1")
    fun observeTimer(): Flow<RestTimerEntity?>
    @Query("SELECT * FROM plan_import_backups WHERE id=1")
    suspend fun planImportBackup(): PlanImportBackupEntity?
    @Query("SELECT * FROM plan_share_imports ORDER BY importedAt DESC")
    suspend fun planShareImports(): List<PlanShareImportEntity>
    @Query("SELECT * FROM plan_share_imports WHERE serverUrl=:serverUrl AND remotePlanId=:remotePlanId ORDER BY importedAt DESC LIMIT 1")
    suspend fun planShareImport(serverUrl: String, remotePlanId: Long): PlanShareImportEntity?

    @Query("SELECT * FROM actions ORDER BY name")
    suspend fun actions(): List<ActionEntity>
    @Query("SELECT * FROM templates ORDER BY position, rowid")
    suspend fun templates(): List<TemplateEntity>
    @Query("SELECT * FROM template_actions ORDER BY position")
    suspend fun templateActions(): List<TemplateActionEntity>
    @Query("SELECT * FROM days ORDER BY date")
    suspend fun days(): List<DayEntity>
    @Query("SELECT * FROM day_templates ORDER BY date, position, id")
    suspend fun dayTemplates(): List<DayTemplateEntity>
    @Query("SELECT * FROM day_actions ORDER BY date, position")
    suspend fun dayActions(): List<DayActionEntity>
    @Query("SELECT * FROM entries ORDER BY date, position")
    suspend fun entries(): List<EntryEntity>
    @Query("SELECT * FROM stages ORDER BY entryId, position")
    suspend fun stages(): List<StageEntity>
    @Query("SELECT * FROM body_profile WHERE id=1")
    suspend fun profile(): BodyProfileEntity?
    @Query("SELECT * FROM weight_records ORDER BY date")
    suspend fun weights(): List<WeightRecordEntity>
    @Query("SELECT * FROM anniversaries ORDER BY date")
    suspend fun anniversaries(): List<AnniversaryEntity>
    @Query("SELECT * FROM plans WHERE id=1")
    suspend fun plan(): PlanEntity?
    @Query("SELECT * FROM plan_slots ORDER BY dayIndex")
    suspend fun planSlots(): List<PlanSlotEntity>
    @Query("SELECT * FROM backup_records ORDER BY generatedAt DESC")
    suspend fun backupRecords(): List<BackupRecordEntity>
    @Query("SELECT * FROM rest_timer WHERE id=1")
    suspend fun timer(): RestTimerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAction(action: ActionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putActions(actions: List<ActionEntity>)
    // 模板编辑必须用 UPSERT 而不是 INSERT OR REPLACE：REPLACE 会删旧行再插（rowid 变最大），
    // 一旦历史数据 position 有重复，被编辑的模板就会掉到列表最下方。
    @Upsert
    suspend fun putTemplate(template: TemplateEntity)
    @Upsert
    suspend fun putTemplates(templates: List<TemplateEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTemplateAction(action: TemplateActionEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTemplateActions(actions: List<TemplateActionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDay(day: DayEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDays(days: List<DayEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDayTemplates(items: List<DayTemplateEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDayActions(items: List<DayActionEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putEntry(entry: EntryEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putEntries(items: List<EntryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putStage(stage: StageEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putStages(items: List<StageEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putProfile(profile: BodyProfileEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putWeights(items: List<WeightRecordEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putWeight(item: WeightRecordEntity)
    @Query("DELETE FROM weight_records WHERE date = :date")
    suspend fun deleteWeight(date: String)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAnniversaries(items: List<AnniversaryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putAnniversary(item: AnniversaryEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlan(plan: PlanEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlanSlots(items: List<PlanSlotEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putCategories(items: List<CategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putSubcategories(items: List<SubcategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putActionCategories(items: List<ActionCategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putActionSubcategories(items: List<ActionSubcategoryEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPreferences(item: TrainingPreferencesEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putStatConfig(item: StatConfigEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putStatBaselines(items: List<StatBaselineEntity>)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putBackupRecord(item: BackupRecordEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putDraft(item: TrainingDraftEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putTimer(item: RestTimerEntity)
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlanImportBackup(item: PlanImportBackupEntity)
    @Query("DELETE FROM plan_import_backups WHERE id=1")
    suspend fun clearPlanImportBackup()
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putPlanShareImport(item: PlanShareImportEntity)

    @Query("DELETE FROM actions") suspend fun clearActions()
    @Query("DELETE FROM templates") suspend fun clearTemplates()
    @Query("DELETE FROM template_actions") suspend fun clearTemplateActions()
    @Query("DELETE FROM days") suspend fun clearDays()
    @Query("DELETE FROM day_templates") suspend fun clearDayTemplates()
    @Query("DELETE FROM day_actions") suspend fun clearDayActions()
    @Query("DELETE FROM entries WHERE date=:date") suspend fun deleteEntriesForDay(date: String)
    @Query("DELETE FROM stages WHERE entryId IN (SELECT id FROM entries WHERE date=:date)") suspend fun deleteStagesForDay(date: String)
    @Query("DELETE FROM entries") suspend fun clearEntries()
    @Query("DELETE FROM stages") suspend fun clearStages()
    @Query("DELETE FROM day_templates WHERE date=:date") suspend fun deleteDayTemplatesForDay(date: String)
    @Query("DELETE FROM day_templates WHERE date=:date AND isAerobic=0")
    suspend fun deleteStrengthDayTemplatesForDay(date: String)
    @Query("DELETE FROM day_actions WHERE date=:date") suspend fun deleteDayActionsForDay(date: String)
    @Query("DELETE FROM day_actions WHERE date=:date AND templateId IN " +
        "(SELECT id FROM day_templates WHERE date=:date AND isAerobic=1)")
    suspend fun deleteDayActionsForAerobicTemplates(date: String)
    @Query("DELETE FROM day_templates WHERE date=:date AND isAerobic=1")
    suspend fun deleteAerobicDayTemplatesForDay(date: String)
    @Query("DELETE FROM stages WHERE entryId IN " +
        "(SELECT id FROM entries WHERE date=:date AND templateId IN " +
        "(SELECT id FROM day_templates WHERE date=:date AND isAerobic=1))")
    suspend fun deleteStagesForAerobicTemplates(date: String)
    @Query("DELETE FROM entries WHERE date=:date AND templateId IN " +
        "(SELECT id FROM day_templates WHERE date=:date AND isAerobic=1)")
    suspend fun deleteEntriesForAerobicTemplates(date: String)
    @Query("DELETE FROM days WHERE date=:date") suspend fun deleteDay(date: String)
    @Query("DELETE FROM template_actions WHERE templateId=:templateId") suspend fun deleteTemplateActions(templateId: String)
    @Query("DELETE FROM body_profile") suspend fun clearProfile()
    @Query("DELETE FROM weight_records") suspend fun clearWeights()
    @Query("DELETE FROM anniversaries") suspend fun clearAnniversaries()
    @Query("DELETE FROM plans") suspend fun clearPlans()
    @Query("DELETE FROM plan_slots") suspend fun clearPlanSlots()
    @Query("DELETE FROM plan_slots WHERE mode=:mode") suspend fun clearPlanSlots(mode: String)
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM subcategories") suspend fun clearSubcategories()
    @Query("DELETE FROM action_categories") suspend fun clearActionCategories()
    @Query("DELETE FROM action_subcategories") suspend fun clearActionSubcategories()
    @Query("DELETE FROM categories WHERE id=:id") suspend fun deleteCategory(id: String)
    @Query("DELETE FROM subcategories WHERE categoryId=:categoryId AND id=:id") suspend fun deleteSubcategory(categoryId: String, id: String)
    @Query("DELETE FROM subcategories WHERE categoryId=:categoryId") suspend fun deleteSubcategoriesForCategory(categoryId: String)
    @Query("DELETE FROM action_categories WHERE actionId=:actionId AND categoryId=:categoryId")
    suspend fun deleteActionCategory(actionId: String, categoryId: String)
    @Query("DELETE FROM action_categories WHERE actionId=:actionId")
    suspend fun deleteActionCategoriesForAction(actionId: String)
    @Query("DELETE FROM action_subcategories WHERE categoryId=:categoryId AND subcategoryId=:subcategoryId")
    suspend fun deleteActionSubcategoriesForSubcategory(categoryId: String, subcategoryId: String)
    @Query("DELETE FROM action_subcategories WHERE categoryId=:categoryId")
    suspend fun deleteActionSubcategoriesForCategory(categoryId: String)
    @Query("DELETE FROM action_subcategories WHERE actionId=:actionId")
    suspend fun deleteActionSubcategoriesForAction(actionId: String)
    @Query("DELETE FROM training_preferences") suspend fun clearPreferences()
    @Query("DELETE FROM stat_config") suspend fun clearStatConfig()
    @Query("DELETE FROM stat_baselines") suspend fun clearStatBaselines()
    @Query("DELETE FROM training_drafts") suspend fun clearDrafts()
    @Query("DELETE FROM anniversaries WHERE id=:id") suspend fun deleteAnniversary(id: String)
    @Query("DELETE FROM training_drafts WHERE date=:date") suspend fun deleteDraft(date: String)
    @Query("DELETE FROM stages WHERE entryId=:entryId") suspend fun deleteStagesForEntry(entryId: String)
    @Query("DELETE FROM entries WHERE id=:entryId") suspend fun deleteEntry(entryId: String)
}
