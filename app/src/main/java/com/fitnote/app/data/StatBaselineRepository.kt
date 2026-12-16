package com.fitnote.app.data

import androidx.room.withTransaction
import com.fitnote.app.domain.StatBaselineConfig
import com.fitnote.app.domain.StatBaselineInput
import com.fitnote.app.domain.StatBaselineRange
import com.fitnote.app.domain.StatBaselineRules
import com.fitnote.app.domain.StatBaselineValidation
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

sealed interface StatBaselineSaveResult {
    data class Saved(val config: StatBaselineConfig) : StatBaselineSaveResult
    data class Invalid(val message: String, val partId: String? = null) : StatBaselineSaveResult
    data class Failed(val message: String) : StatBaselineSaveResult
}

class StatBaselineRepository(private val db: AppDatabase) {
    suspend fun save(
        adaptive: Boolean,
        inputs: Map<String, StatBaselineInput>
    ): StatBaselineSaveResult {
        val config = when (val validation = StatBaselineRules.validateInputs(adaptive, inputs)) {
            is StatBaselineValidation.Invalid -> return StatBaselineSaveResult.Invalid(validation.message, validation.partId)
            is StatBaselineValidation.Valid -> validation.config
        }
        return withContext(Dispatchers.IO) {
            try {
                db.withTransaction {
                    val dao = db.dao()
                    dao.putStatConfig(StatConfigEntity(adaptive = config.adaptive, sourceVersion = 2))
                    dao.clearStatBaselines()
                    dao.putStatBaselines(config.ranges.map { (id, range) ->
                        StatBaselineEntity(id, range.low, range.high)
                    })
                }
                StatBaselineSaveResult.Saved(config)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                StatBaselineSaveResult.Failed("保存失败，原基线未改变")
            }
        }
    }

    companion object {
        fun configFrom(
            entity: StatConfigEntity?,
            baselines: List<StatBaselineEntity>
        ): StatBaselineConfig? {
            if (entity == null) return null
            return StatBaselineConfig(
                adaptive = entity.adaptive,
                ranges = baselines.associate { it.bodyPartId to StatBaselineRange(it.low, it.high) }
            )
        }
    }
}
