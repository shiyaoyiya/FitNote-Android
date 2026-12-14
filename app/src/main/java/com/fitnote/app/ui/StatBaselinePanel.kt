package com.fitnote.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.StatBaselineRepository
import com.fitnote.app.data.StatBaselineSaveResult
import com.fitnote.app.domain.StatBaselineCalculator
import com.fitnote.app.domain.StatBaselineInput
import com.fitnote.app.domain.StatBaselineRange
import com.fitnote.app.domain.StatBaselineRules
import com.fitnote.app.domain.StatRangeMode
import com.fitnote.app.domain.StatTrainingStatus
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun StatBaselinePanel(
    vm: FitNoteViewModel,
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>
) {
    val savedConfig by vm.statConfig.collectAsStateWithLifecycle()
    val baselines by vm.statBaselines.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    val config = remember(savedConfig, baselines) {
        StatBaselineRepository.configFrom(savedConfig, baselines)
    }
    val assessments = remember(
        entries, stages, actions, days, dayTemplates, categories, subcategories,
        actionCategories, actionSubcategories, config
    ) {
        StatBaselineCalculator.calculate(
            entries, stages, actions, categories, subcategories,
            actionCategories, actionSubcategories, days, dayTemplates, config
        )
    }
    val repository = remember(vm) { StatBaselineRepository(vm.db) }
    val scope = rememberCoroutineScope()
    var adaptive by remember(config) { mutableStateOf(config?.adaptive ?: false) }
    val inputs = remember(config) {
        mutableStateMapOf<String, StatBaselineInput>().apply {
            StatBaselineRules.parts.forEach { part ->
                val range = config?.ranges?.get(part.id) ?: part.defaultRange
                put(part.id, StatBaselineInput(displayRangeNumber(range.low), displayRangeNumber(range.high)))
            }
        }
    }
    var message by remember { mutableStateOf<String?>(null) }
    var invalidPart by remember { mutableStateOf<String?>(null) }

    Panel(Modifier.fillMaxWidth()) {
        Text(
            "原版训练基线与状态",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "状态只反映近 14 天有效组与基线区间的比较，用于观察训练分布，不是医疗结论。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("自适应基线", fontWeight = FontWeight.SemiBold)
                Text(
                    if (adaptive) "按前 8 周每训练日均值 ±30%；历史不足两天时回退固定区间。"
                    else "固定区间按组/周比较；开启后优先用个人近 8 周历史。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(
                checked = adaptive,
                onCheckedChange = {
                    adaptive = it
                    message = null
                    invalidPart = null
                },
                modifier = Modifier.testTag("stat-baseline-adaptive")
            )
        }
        if (config == null) {
            Text(
                "尚未保存基线，九个部位当前显示“未知”。填写或确认自适应设置后保存即可启用。",
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("stat-baseline-unconfigured")
            )
        }
        assessments.forEach { assessment ->
            HorizontalDivider()
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        assessment.partName,
                        Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold
                    )
                    val statusColor = when (assessment.status) {
                        StatTrainingStatus.HIGH -> MaterialTheme.colorScheme.error
                        StatTrainingStatus.NORMAL -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Text(
                        assessment.status.label,
                        color = statusColor,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("stat-baseline-status-${assessment.partId}")
                    )
                }
                val metricText = when (assessment.rangeMode) {
                    StatRangeMode.ADAPTIVE_PER_TRAINING_DAY -> {
                        "${formatDecimal(assessment.metricValue)} 组/训练日，区间 " +
                            "${formatDecimal(assessment.rangeLow)}–${formatDecimal(assessment.rangeHigh)}；" +
                            "8 周历史 ${assessment.adaptiveHistory.sets} 组 / ${assessment.adaptiveHistory.days} 日"
                    }
                    StatRangeMode.FIXED_WEEKLY -> {
                        "折算 ${formatDecimal(assessment.metricValue)} 组/周，固定区间 " +
                            "${formatDecimal(assessment.rangeLow)}–${formatDecimal(assessment.rangeHigh)} 组/周"
                    }
                    null -> assessment.reason ?: "暂无可用结果"
                }
                Text(metricText, style = MaterialTheme.typography.bodySmall)
                if (assessment.window.days > 0) {
                    Text(
                        "近 14 天 ${assessment.window.sets} 个有效组 / ${assessment.window.days} 个训练日",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                assessment.reason?.takeIf { assessment.rangeMode == StatRangeMode.ADAPTIVE_PER_TRAINING_DAY }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
        HorizontalDivider()
        Text("自定义固定区间（组/周，仅支持非负数字）", fontWeight = FontWeight.SemiBold)
        StatBaselineRules.parts.forEach { part ->
            val input = inputs[part.id] ?: StatBaselineInput("", "")
            Column {
                Text(
                    part.name,
                    color = if (invalidPart == part.id) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = input.low,
                        onValueChange = {
                            inputs[part.id] = input.copy(low = it)
                            message = null
                            invalidPart = null
                        },
                        enabled = !adaptive,
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stat-baseline-low-${part.id}"),
                        label = { Text("下限") }
                    )
                    OutlinedTextField(
                        value = input.high,
                        onValueChange = {
                            inputs[part.id] = input.copy(high = it)
                            message = null
                            invalidPart = null
                        },
                        enabled = !adaptive,
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("stat-baseline-high-${part.id}"),
                        label = { Text("上限") }
                    )
                }
            }
        }
        message?.let {
            Text(
                it,
                color = if (invalidPart != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("stat-baseline-message")
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = {
                    scope.launch {
                        when (val result = repository.save(adaptive, inputs.toMap())) {
                            is StatBaselineSaveResult.Saved -> {
                                message = if (adaptive) "基线已保存：优先自适应，历史不足时回退固定区间"
                                else "固定基线已保存"
                                invalidPart = null
                            }
                            is StatBaselineSaveResult.Invalid -> {
                                message = result.message
                                invalidPart = result.partId
                            }
                            is StatBaselineSaveResult.Failed -> {
                                message = result.message
                                invalidPart = "storage"
                            }
                        }
                    }
                },
                modifier = Modifier.testTag("stat-baseline-save")
            ) { Text("保存基线") }
            TextButton(onClick = {
                adaptive = false
                StatBaselineRules.parts.forEach { part ->
                    val range = part.defaultRange
                    inputs[part.id] = StatBaselineInput(displayRangeNumber(range.low), displayRangeNumber(range.high))
                }
                message = "已还原默认值，点击保存后生效"
                invalidPart = null
            }) { Text("重置默认") }
        }
    }
}

private fun displayRangeNumber(value: Double): String =
    if (value == value.roundToInt().toDouble()) value.roundToInt().toString()
    else String.format(Locale.US, "%.1f", value)

private fun formatDecimal(value: Double?): String {
    if (value == null || !value.isFinite()) return "—"
    val rounded = (value * 100.0).roundToInt() / 100.0
    return if (rounded == rounded.roundToInt().toDouble()) rounded.roundToInt().toString()
    else String.format(Locale.US, "%.2f", rounded).trimEnd('0').trimEnd('.')
}
