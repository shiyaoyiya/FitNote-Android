package com.fitnote.app.planshare

import com.fitnote.app.data.PlanShareImportEntity

/**
 * 计划导入落地的窄接口：Controller 只依赖这一层，Room 事务由协调器实现，
 * 便于在不碰数据库的单元测试里替换成假实现。
 */
interface PlanImportOperations {
    /** 基于本地数据规划一次导入（不落库）。 */
    suspend fun planImport(snapshot: PlanSnapshot): PlanImportPlan

    /** 单事务内落地导入，返回生成的本地模板 id 列表。 */
    suspend fun applyImport(
        serverUrl: String,
        remotePlanId: Long,
        snapshot: PlanSnapshot,
        plan: PlanImportPlan
    ): RoomPlanImportCoordinator.ApplyResult

    /** 查询同一分享之前是否导入过（取最新一条）。 */
    suspend fun priorImport(serverUrl: String, remotePlanId: Long): PlanShareImportEntity?
}
