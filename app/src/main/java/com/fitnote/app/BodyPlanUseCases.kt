package com.fitnote.app

import androidx.room.withTransaction
import com.fitnote.app.data.AnniversaryEntity
import com.fitnote.app.data.AppDatabase
import com.fitnote.app.data.BodyProfileEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.WeightRecordEntity
import com.fitnote.app.domain.BodyProfile
import com.fitnote.app.domain.BodyProfileRules
import com.fitnote.app.domain.TrainingPlanRules
import java.time.LocalDate
import java.util.UUID

/** Body, anniversary and split-plan use cases kept independent from UI state. */
class BodyPlanUseCases(
    private val db: AppDatabase,
    private val today: () -> String,
    private val now: () -> Long,
    private val notify: (String) -> Unit
) {
    private val dao = db.dao()

    suspend fun saveBodyProfile(
        gender: String,
        birth: String,
        height: Double,
        weight: Double,
        factor: Double
    ) {
        val canonicalGender = BodyProfileRules.normalizeGender(gender)
        val errors = BodyProfileRules.validateProfile(
            BodyProfile(canonicalGender ?: gender, birth, height, weight, factor),
            LocalDate.now()
        )
        if (canonicalGender == null || errors.isNotEmpty()) {
            notify(errors.firstOrNull()?.message ?: "性别需为男或女")
            return
        }
        val timestamp = now()
        dao.putProfile(
            BodyProfileEntity(
                gender = canonicalGender,
                birthYearMonth = birth,
                heightCm = height,
                weightKg = weight,
                activityFactor = factor,
                updatedAt = timestamp
            )
        )
        dao.putWeight(WeightRecordEntity(today(), weight, timestamp))
        notify("身体档案已保存")
    }

    suspend fun recordWeight(date: String, weight: Double) {
        val errors = BodyProfileRules.validateWeight(date, weight, LocalDate.now())
        if (errors.isNotEmpty()) {
            notify(errors.first().message)
            return
        }
        val timestamp = now()
        dao.putWeight(WeightRecordEntity(date, weight, timestamp))
        if (date == today()) {
            dao.profile()?.let { dao.putProfile(it.copy(weightKg = weight, updatedAt = timestamp)) }
        }
    }

    suspend fun deleteWeight(date: String) {
        if (runCatching { LocalDate.parse(date) }.isFailure) return
        dao.deleteWeight(date)
        notify("已删除 $date 的体重记录")
    }

    suspend fun saveAnniversary(id: String?, title: String, date: String, show: Boolean) {
        if (title.isBlank() || runCatching { LocalDate.parse(date) }.isFailure) {
            notify("请填写标题和有效日期")
            return
        }
        dao.putAnniversary(AnniversaryEntity(id ?: UUID.randomUUID().toString(), title.trim(), date, show))
        notify("纪念日已保存")
    }

    suspend fun deleteAnniversary(id: String) {
        dao.deleteAnniversary(id)
        notify("纪念日已删除")
    }

    suspend fun savePlan(
        mode: String,
        cycleLength: Int,
        slots: List<Pair<Int, String>>,
        announce: Boolean = true
    ) {
        val canonicalMode = TrainingPlanRules.normalizeMode(mode)
        val count = TrainingPlanRules.planLength(canonicalMode, cycleLength)
        db.withTransaction {
            val current = dao.plan()
            val activeTemplates = dao.templates().filter { it.deletedAt == null }.associateBy { it.id }
            val chosen = slots.toMap()
                .filterKeys { it in 0 until count }
                .mapValues { (_, templateId) -> activeTemplates[templateId] }
                .filterValues { it != null }
                .mapValues { (_, template) -> requireNotNull(template) }
            val sameMode = current != null && TrainingPlanRules.normalizeMode(current.mode) == canonicalMode
            dao.putPlan(
                (current ?: PlanEntity()).copy(
                    enabled = true,
                    mode = canonicalMode,
                    cycleLength = if (canonicalMode == "cycle") {
                        count
                    } else {
                        (current?.cycleLength ?: 3).coerceIn(1, TrainingPlanRules.MAX_CYCLE_DAYS)
                    },
                    startOffset = if (sameMode) Math.floorMod(current.startOffset, count) else 0,
                    lastActiveDate = if (sameMode) current.lastActiveDate else ""
                )
            )
            dao.clearPlanSlots(canonicalMode)
            dao.putPlanSlots((0 until count).map { index ->
                val template = chosen[index]
                PlanSlotEntity(
                    mode = canonicalMode,
                    dayIndex = index,
                    position = index,
                    enabled = template != null,
                    templateId = template?.id,
                    templateName = template?.name.orEmpty()
                )
            })
        }
        // 分化计划页改为自动保存：静默写入，由页面自己弹「已保存 · 撤销」提示，避免每改一次冒一条横幅。
        if (announce) notify("分化计划已保存")
    }
}
