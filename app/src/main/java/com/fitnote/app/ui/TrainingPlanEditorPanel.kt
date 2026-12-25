package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules
import com.fitnote.app.planexchange.PlanExchangeDialog
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.fitGlassCardSurface
import com.fitnote.app.ui.components.fitLiquidGlassSurface

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

@Composable
internal fun TrainingPlanEditorPanel(
    vm: FitNoteViewModel,
    templates: List<TemplateEntity>,
    nav: NavController
) {
    val savedPlan by vm.plan.collectAsStateWithLifecycle()
    val savedSlots by vm.planSlots.collectAsStateWithLifecycle()
    val hasBackup by vm.hasImportBackup.collectAsStateWithLifecycle()
    // 导出计划文本时在正文里展示每天模板的动作与目标组数（只用于人读展示，不参与导入匹配）。
    val allActions by vm.actions.collectAsStateWithLifecycle()
    val allTemplateActions by vm.templateActions.collectAsStateWithLifecycle()
    // 每次进入分化计划页都重新核对导入前备份是否存在：从计划广场导入后无需重启即可「恢复导入前的计划」。
    LaunchedEffect(Unit) { vm.refreshImportBackup() }
    var showTextExchange by remember { mutableStateOf(false) }
    var pickerIndex by remember { mutableStateOf<Int?>(null) }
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

    fun dayLabel(index: Int): String =
        if (mode == "weekly") WEEKDAY_LABELS.getOrElse(index) { "周 ${index + 1}" } else "第 ${index + 1} 天"

    // 整张面板随页面滚动：用轻量的渐变玻璃卡片底（不采样背景做实时模糊/折射），
    // 否则整块大面板每帧都要重算一次全尺寸模糊+折射，页面滑动掉帧明显。
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("training-plan-panel")
            .fitGlassCardSurface(RoundedCornerShape(28.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("分化计划", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("设置循环或按周计划，首页会依据最近训练记录推断当前建议。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        savedPlan?.let {
            Text(
                if (it.enabled) "原版分化计划：已启用" else "原版分化计划：已停用，内容仍保留",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidGlassFilterChip(
                selected = mode == "cycle",
                onClick = { useMode("cycle") },
                label = "按天数",
                modifier = Modifier.weight(1f).testTag("plan-mode-cycle")
            )
            LiquidGlassFilterChip(
                selected = mode == "weekly",
                onClick = { useMode("weekly") },
                label = "按周",
                modifier = Modifier.weight(1f).testTag("plan-mode-week")
            )
        }
        if (mode == "cycle") {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("循环长度 $length 天", Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                LiquidGlassButton(
                    text = "添加一天",
                    onClick = {
                        if (count < TrainingPlanRules.MAX_CYCLE_DAYS) length = count + 1
                    },
                    enabled = count < TrainingPlanRules.MAX_CYCLE_DAYS,
                    compact = true,
                    modifier = Modifier.testTag("plan-cycle-add")
                )
                LiquidGlassButton(
                    text = "删除末天",
                    onClick = { removeCycleDay(count - 1) },
                    enabled = count > 1,
                    compact = true,
                    modifier = Modifier.testTag("plan-cycle-remove")
                )
            }
        }
        if (active.isEmpty()) {
            Text("当前没有可用模板；可先保存休息计划，或创建模板后安排训练。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            LiquidGlassButton(
                text = "去创建模板",
                onClick = { nav.navigate("template/_new") },
                tint = MaterialTheme.colorScheme.primary,
                compact = true
            )
        }
        repeat(count) { index ->
            val current = slots[index]?.let { id -> active.firstOrNull { it.id == id } }
            val stored = savedSlots.firstOrNull {
                TrainingPlanRules.normalizeMode(it.mode) == mode && it.dayIndex == index
            }
            val missing = current == null && stored?.enabled == true &&
                (stored.templateId == null || stored.templateId !in activeIds)
            val dayShape = RoundedCornerShape(18.dp)
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("plan-day-$index")
                    .fitLiquidGlassSurface(
                        shape = dayShape,
                        blurRadius = 3.dp,
                        refractionHeight = 12.dp,
                        refractionAmount = 20.dp,
                        depthEffect = true,
                        shadowRadius = 8.dp,
                        shadowOffsetY = 2.dp,
                        shadowAlpha = 0.10f,
                        surfaceColor = if (current != null) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.07f)
                        } else {
                            null
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        dayLabel(index),
                        Modifier.weight(1f),
                        fontWeight = FontWeight.SemiBold
                    )
                    LiquidGlassFilterChip(
                        selected = current != null,
                        onClick = {
                            if (active.isNotEmpty()) pickerIndex = index
                        },
                        label = "训练日",
                        enabled = active.isNotEmpty(),
                        modifier = Modifier.testTag("plan-day-$index-training")
                    )
                    LiquidGlassFilterChip(
                        selected = current == null,
                        onClick = { slots.remove(index) },
                        label = "休息日",
                        modifier = Modifier.testTag("plan-day-$index-rest")
                    )
                }
                if (current != null) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "模板：${current.name}",
                            Modifier.weight(1f).testTag("plan-day-$index-template-name"),
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        LiquidGlassButton(
                            text = "更换模板",
                            onClick = { pickerIndex = index },
                            compact = true,
                            modifier = Modifier.testTag("plan-day-$index-template")
                        )
                        if (mode == "cycle" && count > 1) {
                            LiquidGlassButton(
                                text = "删除此日",
                                onClick = { removeCycleDay(index) },
                                compact = true,
                                modifier = Modifier.testTag("plan-day-$index-remove")
                            )
                        }
                    }
                } else if (missing) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            "原模板“${stored.templateName.ifBlank { "已缺失" }}”不可用；请选择训练模板或保存为休息。",
                            modifier = Modifier.weight(1f).testTag("plan-day-$index-missing"),
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (mode == "cycle" && count > 1) {
                            LiquidGlassButton(
                                text = "删除此日",
                                onClick = { removeCycleDay(index) },
                                compact = true,
                                modifier = Modifier.testTag("plan-day-$index-remove")
                            )
                        }
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            if (mode == "weekly") "按周计划本日休息" else "本日为休息，不计入力量训练容量",
                            Modifier.weight(1f),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodySmall
                        )
                        if (mode == "cycle" && count > 1) {
                            LiquidGlassButton(
                                text = "删除此日",
                                onClick = { removeCycleDay(index) },
                                compact = true,
                                modifier = Modifier.testTag("plan-day-$index-remove")
                            )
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
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            LiquidGlassButton(
                text = "保存计划",
                onClick = {
                    vm.savePlan(
                        mode,
                        length,
                        slots.filterKeys { it in 0 until count }.map { it.key to it.value }
                    )
                },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("plan-save")
            )
            LiquidGlassButton(
                text = "还原",
                onClick = { restore() },
                compact = true,
                modifier = Modifier.testTag("plan-restore")
            )
        }
        LiquidGlassButton(
            text = "复制 / 导入计划文本",
            onClick = { showTextExchange = true },
            modifier = Modifier.fillMaxWidth().testTag("plan-exchange-open")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassButton(
                text = "分享当前计划",
                onClick = { nav.navigate("plan-sharing?autoPublish=true") },
                modifier = Modifier.weight(1f).testTag("plan-share-current")
            )
            LiquidGlassButton(
                text = "恢复导入前的计划",
                onClick = { vm.restoreImportedPlan() },
                enabled = hasBackup,
                modifier = Modifier.weight(1f).testTag("plan-restore-import")
            )
        }
    }
    pickerIndex?.let { index ->
        val current = slots[index]?.let { id -> active.firstOrNull { it.id == id } }
        GlassDialog(visible = true, onDismissRequest = { pickerIndex = null }) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
                    .testTag("plan-template-picker"),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                // 标题行：标题 + 右上角 × 关闭（原底部「取消」文字按钮不再保留；选中某个模板即生效并关闭）。
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "选择模板 · ${dayLabel(index)}",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    DialogCloseIcon(onClick = { pickerIndex = null }, modifier = Modifier.testTag("plan-template-picker-close"))
                }
                Text(
                    current?.let { "当前：${it.name}" } ?: "请选择一个本地模板",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                active.forEach { template ->
                    val selected = current?.id == template.id
                    val shape = RoundedCornerShape(18.dp)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .testTag("plan-template-option-${template.id}")
                            .fitLiquidGlassSurface(
                                shape = shape,
                                blurRadius = 3.dp,
                                refractionHeight = 12.dp,
                                refractionAmount = 20.dp,
                                shadowEnabled = false,
                                surfaceColor = if (selected) {
                                    MaterialTheme.colorScheme.primary.copy(alpha = 0.20f)
                                } else {
                                    null
                                }
                            )
                            .clip(shape)
                            .clickable {
                                slots[index] = template.id
                                pickerIndex = null
                            }
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(colorFromHex(template.color, MaterialTheme.colorScheme.primary))
                        )
                        Text(
                            template.name,
                            Modifier.weight(1f),
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                        if (selected) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_check),
                                contentDescription = "当前模板",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
    if (showTextExchange) {
        PlanExchangeDialog(
            plan = savedPlan,
            slots = savedSlots,
            templates = templates,
            actions = allActions,
            templateActions = allTemplateActions,
            onDismiss = { showTextExchange = false },
            onConfirm = { importedMode, importedLength, importedSlots ->
                vm.savePlan(importedMode, importedLength, importedSlots)
                showTextExchange = false
            }
        )
    }
}