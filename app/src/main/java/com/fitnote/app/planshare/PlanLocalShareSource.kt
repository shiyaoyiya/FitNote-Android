package com.fitnote.app.planshare

import com.fitnote.app.data.AppDatabase
import com.fitnote.app.planexchange.PlanTextCodec

/** Room 实现的本地计划读取与快照冻结来源。 */
class RoomLocalPlanShareSource(
    private val db: AppDatabase
) : LocalPlanShareSource {
    override suspend fun freeze(): Result<FrozenLocalPlan> {
        val dao = db.dao()
        return PlanLocalSnapshotBuilder.build(
            plan = dao.plan(),
            slots = dao.planSlots(),
            templates = dao.templates(),
            actions = dao.actions(),
            templateActions = dao.templateActions()
        ).map { FrozenLocalPlan(snapshot = it.snapshot, mode = it.mode, length = it.length) }
    }

    override suspend fun exportText(): Result<String> {
        val dao = db.dao()
        return PlanTextCodec.export(
            plan = dao.plan(),
            slots = dao.planSlots(),
            templates = dao.templates(),
            actions = dao.actions(),
            templateActions = dao.templateActions()
        )
    }
}
