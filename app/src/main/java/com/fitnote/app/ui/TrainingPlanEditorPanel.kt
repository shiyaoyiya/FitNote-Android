package com.fitnote.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules
import com.fitnote.app.planexchange.PlanExchangeDialog

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@Composable
internal fun TrainingPlanEditorPanel(
    vm: FitNoteViewModel,
    templates: List<TemplateEntity>,
    nav: NavController
) {
    val savedPlan by vm.plan.collectAsStateWithLifecycle()
    val savedSlots by vm.planSlots.collectAsStateWithLifecycle()
    var showTextExchange by remember { mutableStateOf(false) }
    val active = remember(templates) {
        templates.filter { it.deletedAt == null }.sortedWith(
            compareBy<TemplateEntity> { it.position }.thenBy { it.id }
        )
    }
    val activeIds = remember(active) { active.mapTo(mutableSetOf()) { it.id } }
    var mode by remember(savedPlan?.mode) {
        mutableStateOf(TrainingPlanRules.normalizeMode(savedPlan?.mode.orEmpty()))
    }
    var length by remember(savedPlan?.cycleLength) {
        mutableIntStateOf(TrainingPlanRules.planLength("cycle", savedPlan?.cycleLength ?: 3))
    }
    val slots = remember(mode, savedSlots, activeIds) {
        mutableStateMapOf<Int, String>().apply {
            savedSlots.asSequence()
                .filter { TrainingPlanRules.normalizeMode(it.mode) == mode && it.enabled }
                .forEach { slot ->
                    slot.templateId?.takeIf { it in activeIds }?.let { put(slot.dayIndex, it) }
                }
        }
    }
    val count = TrainingPlanRules.planLength(mode, length)
    val savedMode = TrainingPlanRules.normalizeMode(savedPlan?.mode.orEmpty())
    val savedMap = savedSlots.asSequence()
        .filter { TrainingPlanRules.normalizeMode(it.mode) == savedMode && it.enabled }
        .mapNotNull { slot -> slot.templateId?.takeIf { it in activeIds }?.let { slot.dayIndex to it } }
        .toMap()
    val currentMap = slots.filterKeys { it in 0 until count }.toMap()
    val dirty = mode != savedMode ||
        (mode == "cycle" && count != TrainingPlanRules.planLength("cycle", savedPlan?.cycleLength ?: 3)) ||
        currentMap != savedMap

    fun useMode(next: String) {
        mode = next
        if (next == "cycle") {
            length = TrainingPlanRules.planLength("cycle", savedPlan?.cycleLength ?: 3)
        }
    }

    fun removeCycleDay(index: Int) {
        if (count <= 1) return
        for (position in index until count - 1) {
            val next = slots[position + 1]
            if (next == null) slots.remove(position) else slots[position] = next
        }
        slots.remove(count - 1)
        length = count - 1
    }

    fun restore() {
        mode = savedMode
        length = TrainingPlanRules.planLength("cycle", savedPlan?.cycleLength ?: 3)
        slots.clear()
        slots.putAll(savedMap)
    }

    Panel(Modifier.fillMaxWidth().testTag("training-plan-panel")) {
        Text("分化计划", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("设置循环或按周计划，首页会依据最近训练记录推断当前建议。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        savedPlan?.let {
            Text(
                if (it.enabled) "原版分化计划：已启用" else "原版分化计划：已停用，内容仍保留",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                mode == "cycle",
                { useMode("cycle") },
                label = { Text("按天数") },
                modifier = Modifier.testTag("plan-mode-cycle")
            )
            FilterChip(
                mode == "weekly",
                { useMode("weekly") },
                label = { Text("按周") },
                modifier = Modifier.testTag("plan-mode-week")
            )
        }
        if (mode == "cycle") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("循环长度 $length 天", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                TextButton(
                    onClick = {
                        if (count < TrainingPlanRules.MAX_CYCLE_DAYS) length = count + 1
                    },
                    enabled = count < TrainingPlanRules.MAX_CYCLE_DAYS,
                    modifier = Modifier.testTag("plan-cycle-add")
                ) { Text("添加一天") }
                TextButton(
                    onClick = { removeCycleDay(count - 1) },
                    enabled = count > 1,
                    modifier = Modifier.testTag("plan-cycle-remove")
                ) { Text("删除末天") }
            }
        }
        if (active.isEmpty()) {
            Text("当前没有可用模板；可先保存休息计划，或创建模板后安排训练。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            TextButton(onClick = { nav.navigate("template/_new") }) { Text("去创建模板") }
        }
        repeat(count) { index ->
            val current = slots[index]?.let { id -> active.firstOrNull { it.id == id } }
            val stored = savedSlots.firstOrNull {
                TrainingPlanRules.normalizeMode(it.mode) == mode && it.dayIndex == index
            }
            val missing = current == null && stored?.enabled == true &&
                (stored.templateId == null || stored.templateId !in activeIds)
            Column(
                Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("plan-day-$index")
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (mode == "weekly") WEEKDAY_LABELS[index] else "第 ${index + 1} 天",
                        Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold
                    )
                    FilterChip(
                        selected = current != null,
                        onClick = {
                            if (active.isNotEmpty()) slots[index] = active.first().id
                        },
                        enabled = active.isNotEmpty(),
                        label = { Text("训练日") },
                        modifier = Modifier.testTag("plan-day-$index-training")
                    )
                    FilterChip(
                        selected = current == null,
                        onClick = { slots.remove(index) },
                        label = { Text("休息日") },
                        modifier = Modifier.testTag("plan-day-$index-rest")
                    )
                }
                if (current != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "模板：${current.name}",
                            Modifier.weight(1f).testTag("plan-day-$index-template-name"),
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = {
                                val at = active.indexOfFirst { it.id == current.id }
                                slots[index] = active[(at + 1) % active.size].id
                            },
                            modifier = Modifier.testTag("plan-day-$index-template")
                        ) { Text("更换模板") }
                        if (mode == "cycle" && count > 1) {
                            TextButton(
                                onClick = { removeCycleDay(index) },
                                modifier = Modifier.testTag("plan-day-$index-remove")
                            ) { Text("删除此日") }
                        }
                    }
                } else if (missing) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "原模板“${stored.templateName.ifBlank { "已缺失" }}”不可用；请选择训练模板或保存为休息。",
                            modifier = Modifier.weight(1f).testTag("plan-day-$index-missing"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (mode == "cycle" && count > 1) {
                            TextButton(
                                onClick = { removeCycleDay(index) },
                                modifier = Modifier.testTag("plan-day-$index-remove")
                            ) { Text("删除此日") }
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (mode == "weekly") "按周计划本日休息" else "本日为休息，不计入力量训练容量",
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (mode == "cycle" && count > 1) {
                            TextButton(
                                onClick = { removeCycleDay(index) },
                                modifier = Modifier.testTag("plan-day-$index-remove")
                            ) { Text("删除此日") }
                        }
                    }
                }
            }
        }
        Text(
            if (dirty) "有未保存的更改" else "计划已保存",
            color = if (dirty) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.testTag("plan-save-state")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Button(
                onClick = {
                    vm.savePlan(
                        mode,
                        length,
                        slots.filterKeys { it in 0 until count }.map { it.key to it.value }
                    )
                },
                modifier = Modifier.testTag("plan-save")
            ) { Text("保存计划") }
            TextButton(onClick = { restore() }, modifier = Modifier.testTag("plan-restore")) { Text("还原") }
        }
        TextButton(
            onClick = { showTextExchange = true },
            modifier = Modifier.testTag("plan-exchange-open")
        ) { Text("复制 / 导入计划文本") }
    }
    if (showTextExchange) {
        PlanExchangeDialog(
            plan = savedPlan,
            slots = savedSlots,
            templates = templates,
            onDismiss = { showTextExchange = false },
            onConfirm = { importedMode, importedLength, importedSlots ->
                vm.savePlan(importedMode, importedLength, importedSlots)
                showTextExchange = false
            }
        )
    }
}
