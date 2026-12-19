package com.fitnote.app.data

import android.content.Context
import com.fitnote.app.domain.StatBaselineRules
import com.fitnote.app.domain.StatPartDisplayConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Persists the part-status list ordering and hidden parts independently from backups/schema. */
class StatPartDisplayStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("stat_part_display", Context.MODE_PRIVATE)
    private val _config = MutableStateFlow(read())
    val config: StateFlow<StatPartDisplayConfig> = _config.asStateFlow()

    private fun read(): StatPartDisplayConfig {
        val order = prefs.getString(KEY_ORDER, "").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val hidden = prefs.getString(KEY_HIDDEN, "").orEmpty()
            .split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        return sanitize(StatPartDisplayConfig(order, hidden))
    }

    fun update(transform: (StatPartDisplayConfig) -> StatPartDisplayConfig) {
        val next = sanitize(transform(_config.value))
        prefs.edit()
            .putString(KEY_ORDER, next.order.joinToString(","))
            .putString(KEY_HIDDEN, next.hidden.joinToString(","))
            .apply()
        _config.value = next
    }

    private fun sanitize(config: StatPartDisplayConfig): StatPartDisplayConfig {
        val valid = StatBaselineRules.partsById.keys
        val order = config.order.filter { it in valid }.distinct()
        val hidden = config.hidden.filter { it in valid }.toSet()
        return StatPartDisplayConfig(order, hidden)
    }

    private companion object {
        const val KEY_ORDER = "order"
        const val KEY_HIDDEN = "hidden"
    }
}