package com.fitnote.app.data

import androidx.room.withTransaction
import java.time.LocalDate

sealed interface DayTypeResult {
    data class Saved(
        val day: DayEntity?,
        val aerobic: DayTemplateEntity? = null
    ) : DayTypeResult

    data class Rejected(val message: String) : DayTypeResult
}

/**
 * Stores the non-strength type of one calendar date as one transaction.
 *
 * Aerobic information uses the existing day-template snapshot consumed by the
 * compatibility backup format. Rest information stays on the day row.
 */
class DayTypeService(private val database: AppDatabase) {
    private val dao = database.dao()

    suspend fun saveRest(date: String, reason: String, color: String): DayTypeResult =
        database.withTransaction {
            if (!isValidDate(date)) return@withTransaction DayTypeResult.Rejected("日期格式无效")
            val normalizedReason = reason.trim()
            if (normalizedReason.isEmpty()) {
                return@withTransaction DayTypeResult.Rejected("请填写休息理由")
            }
            val normalizedColor = normalizeColor(color)
                ?: return@withTransaction DayTypeResult.Rejected("请选择有效的颜色")
            val aerobicIds = dao.dayTemplates()
                .filter { it.date == date && it.isAerobic }
                .mapTo(mutableSetOf()) { it.id }
            if (dao.entries().any {
                    it.date == date && !it.isPlaceholder &&
                        (it.templateId == null || it.templateId !in aerobicIds)
                }
            ) {
                return@withTransaction DayTypeResult.Rejected("这一天已有训练记录，不能设为休息日")
            }

            removeAerobic(date)
            dao.deleteStagesForDay(date)
            dao.deleteEntriesForDay(date)
            dao.deleteDayActionsForDay(date)
            dao.deleteDayTemplatesForDay(date)
            val saved = DayEntity(
                date = date,
                isRestDay = true,
                color = normalizedColor,
                restReason = normalizedReason
            )
            dao.putDay(saved)
            DayTypeResult.Saved(saved)
        }

    suspend fun saveAerobic(date: String, name: String, minutes: Double, color: String): DayTypeResult =
        database.withTransaction {
            if (!isValidDate(date)) return@withTransaction DayTypeResult.Rejected("日期格式无效")
            val normalizedName = name.trim()
            if (normalizedName.isEmpty()) return@withTransaction DayTypeResult.Rejected("请填写有氧名称")
            if (!minutes.isFinite() || minutes <= 0.0) {
                return@withTransaction DayTypeResult.Rejected("有氧时长必须大于 0 分钟")
            }
            val normalizedColor = normalizeColor(color)
                ?: return@withTransaction DayTypeResult.Rejected("请选择有效的颜色")

            removeAerobic(date)
            val nextPosition = (dao.dayTemplates()
                .filter { it.date == date && !it.isAerobic }
                .maxOfOrNull { it.position } ?: -1) + 1
            val aerobic = DayTemplateEntity(
                id = AEROBIC_PREFIX + date,
                date = date,
                name = normalizedName,
                color = normalizedColor,
                position = nextPosition,
                isAerobic = true,
                aerobicMinutes = minutes
            )
            val day = (dao.days().firstOrNull { it.date == date } ?: DayEntity(date)).copy(
                isRestDay = false,
                color = "",
                restReason = ""
            )
            dao.putDay(day)
            dao.putDayTemplates(listOf(aerobic))
            DayTypeResult.Saved(day, aerobic)
        }

    suspend fun clearType(date: String): DayTypeResult =
        database.withTransaction {
            if (!isValidDate(date)) return@withTransaction DayTypeResult.Rejected("日期格式无效")
            val existing = dao.days().firstOrNull { it.date == date }
            val hadAerobic = dao.dayTemplates().any { it.date == date && it.isAerobic }
            val hadRest = existing?.isRestDay == true
            if (!hadAerobic && !hadRest) return@withTransaction DayTypeResult.Saved(existing)

            removeAerobic(date)
            val hasOtherFacts = dao.dayTemplates().any { it.date == date } ||
                dao.dayActions().any { it.date == date } ||
                dao.entries().any { it.date == date && !it.isPlaceholder } ||
                listOfNotNull(
                    existing?.startedAt,
                    existing?.lastActiveAt,
                    existing?.finishedAt,
                    existing?.reopenedAt
                ).isNotEmpty()
            if (existing == null || !hasOtherFacts) {
                dao.deleteStagesForDay(date)
                dao.deleteEntriesForDay(date)
                dao.deleteDay(date)
                DayTypeResult.Saved(null)
            } else {
                val cleared = existing.copy(isRestDay = false, color = "", restReason = "")
                dao.putDay(cleared)
                DayTypeResult.Saved(cleared)
            }
        }

    private suspend fun removeAerobic(date: String) {
        dao.deleteStagesForAerobicTemplates(date)
        dao.deleteEntriesForAerobicTemplates(date)
        dao.deleteDayActionsForAerobicTemplates(date)
        dao.deleteAerobicDayTemplatesForDay(date)
    }

    private fun isValidDate(value: String): Boolean =
        runCatching { LocalDate.parse(value).toString() == value }.getOrDefault(false)

    private fun normalizeColor(value: String): String? {
        val candidate = value.trim().uppercase()
        return candidate.takeIf { Regex("#[0-9A-F]{6}").matches(it) }
    }

    private companion object {
        const val AEROBIC_PREFIX = "aerobic:"
    }
}
