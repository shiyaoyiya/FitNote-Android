package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.domain.Analytics
import java.time.LocalDate

@Composable
fun StatsScreen(vm: FitNoteViewModel, nav: NavController) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("训练统计", "所有指标由已保存的训练事实重新计算")
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf("训练量", "力量与 PR", "部位状态").forEachIndexed { i, label -> Tab(tab == i, { tab = i }, text = { Text(label) }) }
        }
        when (tab) {
            0 -> VolumeStats(entries, stages, actions)
            1 -> StrengthStats(vm, actions, entries, stages, nav)
            else -> PartStats(vm, entries, stages, actions)
        }
    }
}

@Composable
private fun VolumeStats(entries: List<com.fitnote.app.data.EntryEntity>, stages: List<com.fitnote.app.data.StageEntity>, actions: List<com.fitnote.app.data.ActionEntity>) {
    val all = remember(entries, stages, actions) { Analytics.dailyTraining(entries, stages, actions) }
    var range by remember { mutableIntStateOf(30) }
    val cutoff = LocalDate.now().minusDays((range - 1).toLong()).toString()
    val facts = if (range == 0) all else all.filter { it.date >= cutoff }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(7 to "7 天", 30 to "30 天", 0 to "全部").forEach { (v, label) -> FilterChip(range == v, { range = v }, label = { Text(label) }) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard("总容量", "${formatNumber(facts.sumOf { it.volumeKg })} kg", Modifier.weight(1f))
            MetricCard("有效组", "${facts.sumOf { it.sets }}", Modifier.weight(1f))
            MetricCard("次数", "${facts.sumOf { it.reps }}", Modifier.weight(1f))
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("每日训练容量", fontWeight = FontWeight.SemiBold)
            if (facts.isEmpty()) Text("所选时间没有训练记录。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else BarChart(facts.takeLast(30), MaterialTheme.colorScheme.primary, height = 170)
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("训练日明细", fontWeight = FontWeight.SemiBold)
            facts.sortedByDescending { it.date }.take(40).forEach { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(d.date, Modifier.weight(1f)); Text("${d.sets}组 / ${d.reps}次 / ${formatNumber(d.volumeKg)}kg", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    Panel(modifier) { Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant); Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold) }
}

@Composable
private fun BarChart(values: List<com.fitnote.app.domain.DailyTraining>, color: Color, height: Int) {
    val max = values.maxOfOrNull { kotlin.math.abs(it.volumeKg) }?.coerceAtLeast(1.0) ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val gap = 3.dp.toPx(); val width = ((size.width - gap * (values.size - 1).coerceAtLeast(0)) / values.size.coerceAtLeast(1)).coerceAtLeast(1f)
        values.forEachIndexed { i, item ->
            val h = (kotlin.math.abs(item.volumeKg) / max * size.height).toFloat().coerceAtLeast(2f)
            drawRoundRect(color.copy(alpha = .78f), Offset(i * (width + gap), size.height - h), Size(width, h), CornerRadius(3f, 3f))
        }
    }
}

@Composable
private fun StrengthStats(
    vm: FitNoteViewModel, actions: List<com.fitnote.app.data.ActionEntity>, entries: List<com.fitnote.app.data.EntryEntity>,
    stages: List<com.fitnote.app.data.StageEntity>, nav: NavController
) {
    val records = remember(entries, stages, actions) { Analytics.strengthRecords(entries, stages, actions).sortedByDescending { it.oneRm } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("估算 1RM 使用旧版 Epley 口径；选择动作查看历史最佳和对应训练日。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (records.isEmpty()) EmptyHint("还没有可估算的负重组记录。")
        records.forEach { record ->
            val action = actions.firstOrNull { it.id == record.actionId }
            Panel(Modifier.fillMaxWidth().clickable { nav.navigate("day/${record.date}") }) {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(action?.name ?: "归档动作", fontWeight = FontWeight.Bold)
                        Text("${record.weightKg} kg × ${record.reps} 次 · ${record.date}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                    }
                    Column(horizontalAlignment = androidx.compose.ui.Alignment.End) { Text("${"%.1f".format(record.oneRm)} kg", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold); Text("估算 1RM / PR", style = MaterialTheme.typography.labelSmall) }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun PartStats(
    vm: FitNoteViewModel, entries: List<com.fitnote.app.data.EntryEntity>, stages: List<com.fitnote.app.data.StageEntity>,
    actions: List<com.fitnote.app.data.ActionEntity>
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val statConfig by vm.statConfig.collectAsStateWithLifecycle()
    val statBaselines by vm.statBaselines.collectAsStateWithLifecycle()
    val saved = remember(settings.partBaselines) {
        settings.partBaselines.split(',').mapNotNull { pair -> val p = pair.split('='); if (p.size == 2) p[0] to (p[1].toDoubleOrNull() ?: 0.0) else null }.toMap()
    }
    var custom by remember(settings.partBaselines) { mutableStateOf(settings.partBaselines) }
    val parsed = remember(custom) { custom.split(',').mapNotNull { pair -> val p = pair.split('='); if (p.size == 2) p[0] to (p[1].toDoubleOrNull() ?: 0.0) else null }.toMap() }
    val items = remember(entries, stages, actions, parsed) { Analytics.partAssessments(entries, stages, actions, LocalDate.now(), parsed) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("十四天窗口内的训练负荷，与自定义或自适应基线比较。这里只反映训练分布，不用于诊断健康状态。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        statConfig?.let { config ->
            Panel(Modifier.fillMaxWidth()) {
                Text("原版训练基线（组 / 周）", fontWeight = FontWeight.SemiBold)
                Text(if (config.adaptive) "自适应基线：开启" else "固定周区间", color = MaterialTheme.colorScheme.primary)
                statBaselines.forEach { baseline ->
                    val labels = mapOf(
                        "chest" to "胸部", "back" to "背部", "legs" to "腿部", "glutes" to "臀部",
                        "front_delt" to "前束", "side_delt" to "中束", "rear_delt" to "后束",
                        "biceps" to "二头", "triceps" to "三头"
                    )
                    Row(Modifier.fillMaxWidth()) {
                        Text(labels[baseline.bodyPartId] ?: baseline.bodyPartId, Modifier.weight(1f))
                        Text("${formatNumber(baseline.low)} ~ ${formatNumber(baseline.high)}")
                    }
                }
            }
        }
        if (items.any { it.loadKg > 0 }) {
            Panel(Modifier.fillMaxWidth()) {
                Text("近 14 天部位负荷", fontWeight = FontWeight.SemiBold)
                items.forEach { item ->
                    val ratio = if (item.baselineKg > 0) (item.loadKg / item.baselineKg).coerceIn(0.0, 2.0).toFloat() else if (item.loadKg > 0) 1f else 0f
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row { Text(Analytics.partNames[item.part] ?: item.part, Modifier.weight(1f)); Text("${formatNumber(item.loadKg)} / ${formatNumber(item.baselineKg)} kg · ${item.status}") }
                        LinearProgressIndicator(progress = { ratio }, Modifier.fillMaxWidth())
                    }
                }
            }
        } else EmptyHint("最近十四天没有可归入部位的训练负荷。")
        Panel(Modifier.fillMaxWidth()) {
            Text("自定义基线（kg，逗号分隔）", fontWeight = FontWeight.SemiBold)
            OutlinedTextField(custom, { custom = it }, Modifier.fillMaxWidth(), label = { Text("例如 chest=12000, legs=18000") }, supportingText = { Text("留空的部位使用自适应基线；自定义值优先。") })
            Button(onClick = { vm.updateSettings { it.copy(partBaselines = custom) } }) { Text("保存基线") }
        }
        Spacer(Modifier.height(24.dp))
    }
}
