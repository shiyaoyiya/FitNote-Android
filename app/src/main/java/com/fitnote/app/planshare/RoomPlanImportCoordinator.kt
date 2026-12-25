package com.fitnote.app.planshare

import androidx.room.withTransaction
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanImportBackupEntity
import com.fitnote.app.data.PlanShareImportEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.util.UUID

/**
 * 计划导入落地与备份恢复的 Room 协调器。所有写操作在单事务内完成：
 * 备份 → 落地新模板/动作/槽位 → 写 plans 行 → 记录来源；失败时本地不做任何改动。
 */
class RoomPlanImportCoordinator(
    private val db: AppDatabase,
    private val now: () -> Long = System::currentTimeMillis
) : PlanImportOperations {
    private val dao = db.dao()
    private val gson = Gson()

    data class ApplyResult(
        val localTemplateIds: List<String>,
        val mode: String,
        val length: Int
    )

    override suspend fun priorImport(serverUrl: String, remotePlanId: Long): PlanShareImportEntity? =
        dao.planShareImport(serverUrl.trim().trimEnd('/'), remotePlanId)

    suspend fun hasBackup(): Boolean = dao.planImportBackup() != null

    /** 基于本地现有数据规划一次导入（不落库）。 */
    override suspend fun planImport(snapshot: PlanSnapshot): PlanImportPlan =
        PlanImportPlanner.plan(snapshot, dao.actions(), dao.templates())

    override suspend fun applyImport(
        serverUrl: String,
        remotePlanId: Long,
        snapshot: PlanSnapshot,
        plan: PlanImportPlan
    ): ApplyResult = db.withTransaction {
        val normalizedServer = serverUrl.trim().trimEnd('/')
        val currentPlan = dao.plan()
        val currentSlots = dao.planSlots()

        // 1. 备份导入前的整套状态（plans 行 + 两种 mode 全部槽位），单份覆盖。
        dao.putPlanImportBackup(
            PlanImportBackupEntity(
                id = 1,
                planJson = gson.toJson(currentPlan ?: PlanEntity()),
                slotsJson = gson.toJson(currentSlots),
                createdAt = now()
            )
        )

        // 2. 新建缺失动作；复用的既有动作不做任何改动。
        val timestamp = now()
        plan.templates.forEach { plannedTemplate ->
            plannedTemplate.actions.filter { it.createsAction }.forEach { plannedAction ->
                dao.putAction(
                    ActionEntity(
                        id = plannedAction.localActionId,
                        name = plannedAction.remoteName,
                        createdAt = timestamp,
                        archived = false
                    )
                )
            }
        }

        // 3. 内嵌模板逐个新建副本，position 追加到现有模板末尾。
        val existingTemplates = dao.templates()
        var nextPosition = existingTemplates
            .filter { it.deletedAt == null }
            .maxOfOrNull { it.position }?.plus(1) ?: 0
        plan.templates.forEach { plannedTemplate ->
            dao.putTemplate(
                TemplateEntity(
                    id = plannedTemplate.localTemplateId,
                    name = plannedTemplate.snapshotName,
                    color = plannedTemplate.color,
                    position = nextPosition++,
                    deletedAt = null
                )
            )
            dao.deleteTemplateActions(plannedTemplate.localTemplateId)
            dao.putTemplateActions(
                plannedTemplate.actions.mapIndexed { index, plannedAction ->
                    TemplateActionEntity(
                        templateId = plannedTemplate.localTemplateId,
                        actionId = plannedAction.localActionId,
                        position = index,
                        targetSets = plannedAction.targetSets
                    )
                }
            )
        }

        // 4. 只清空同一种 mode 的槽位，按快照写 0..N-1 天；另一种 mode 原封不动。
        dao.clearPlanSlots(snapshot.mode)
        val plannedByDay = plan.templates.associateBy { it.dayIndex }
        val newSlots = (0 until snapshot.length).map { dayIndex ->
            val planned = plannedByDay[dayIndex]
            if (planned != null) {
                PlanSlotEntity(
                    mode = snapshot.mode,
                    dayIndex = dayIndex,
                    position = dayIndex,
                    enabled = true,
                    templateId = planned.localTemplateId,
                    templateName = planned.snapshotName
                )
            } else {
                PlanSlotEntity(
                    mode = snapshot.mode,
                    dayIndex = dayIndex,
                    position = dayIndex,
                    enabled = false,
                    templateId = null,
                    templateName = ""
                )
            }
        }
        dao.putPlanSlots(newSlots)

        // 5. 更新 plans 行：导入 mode / 天数 / 启用 / 从第 1 天开始。
        dao.putPlan(
            (currentPlan ?: PlanEntity()).copy(
                enabled = true,
                mode = snapshot.mode,
                cycleLength = if (snapshot.mode == "weekly") 7 else snapshot.length,
                startOffset = 0,
                lastActiveDate = ""
            )
        )

        // 6. 记录来源。
        val localTemplateIds = plan.templates.map { it.localTemplateId }
        dao.putPlanShareImport(
            PlanShareImportEntity(
                id = UUID.randomUUID().toString(),
                serverUrl = normalizedServer,
                remotePlanId = remotePlanId,
                importedAt = now(),
                localTemplateIds = gson.toJson(localTemplateIds)
            )
        )

        ApplyResult(
            localTemplateIds = localTemplateIds,
            mode = snapshot.mode,
            length = snapshot.length
        )
    }

    /** 整套还原导入前的 plans 行与两种 mode 槽位；不删除导入生成的模板副本。 */
    suspend fun restoreLatestBackup(): Boolean = db.withTransaction {
        val backup = dao.planImportBackup() ?: return@withTransaction false
        val restoredPlan = runCatching {
            gson.fromJson(backup.planJson, PlanEntity::class.java)
        }.getOrNull() ?: return@withTransaction false
        val restoredSlots = runCatching {
            val type = object : TypeToken<List<PlanSlotEntity>>() {}.type
            gson.fromJson<List<PlanSlotEntity>>(backup.slotsJson, type)
        }.getOrNull() ?: emptyList()

        dao.clearPlanSlots()
        dao.putPlan(restoredPlan.copy(id = 1))
        dao.putPlanSlots(restoredSlots)
        true
    }
}
