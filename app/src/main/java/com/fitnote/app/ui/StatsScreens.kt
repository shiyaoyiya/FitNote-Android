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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.Analytics
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.domain.TrainingPeriodSummary
import com.fitnote.app.domain.TrainingSummaryCalculator
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

@Composable
fun StatsScreen(vm: FitNoteViewModel, nav: NavController) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    var tab by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("训练统计", "所有指标由已保存的训练事实重新计算")
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf("训练量", "力量与 PR", "部位状态").forEachIndexed { i, label -> Tab(tab == i, { tab = i }, text = { Text(label) }) }
        }
        when (tab) {
            0 -> VolumeStats(entries, stages, actions, days, dayTemplates)
            1 -> StrengthStats(vm, actions, entries, stages, nav)
            else -> PartStats(vm, entries, stages, actions)
        }
    }
}

@Composable
private fun VolumeStats(
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    days: List<DayEntity>,
    dayTemplates: List<DayTemplateEntity>
) {
    val thisMonth = YearMonth.from(LocalDate.now())
    var period by remember { mutableStateOf(SummaryPeriod.MONTH) }
    var selectedMonth by remember { mutableStateOf(thisMonth) }
    var dimension by remember { mutableStateOf(SummaryDimension.TRAINING_DAYS) }
    val earliest = remember(entries, stages, actions, days, dayTemplates) {
        TrainingSummaryCalculator.earliestTrainingMonth(entries, stages, actions, days, dayTemplates)
    }
    val minimumMonth = (earliest ?: thisMonth).coerceAtMost(thisMonth)
    LaunchedEffect(minimumMonth) {
        if (selectedMonth < minimumMonth) selectedMonth = minimumMonth
    }
    val summary = remember(entries, stages, actions, days, dayTemplates, period, selectedMonth) {
        TrainingSummaryCalculator.calculate(
            entries, stages, actions, days, dayTemplates,
            period, selectedMonth.year, selectedMonth.monthValue
        )
    }
    val periodLabel = when (period) {
        SummaryPeriod.MONTH -> "${selectedMonth.year}年${selectedMonth.monthValue}月"
        SummaryPeriod.YEAR -> "${selectedMonth.year}年"
    }
    val previousLabel = when (period) {
        SummaryPeriod.MONTH -> selectedMonth.minusMonths(1).let { "${it.year}年${it.monthValue}月" }
        SummaryPeriod.YEAR -> "${selectedMonth.year - 1}年"
    }
    val canGoPrevious = when (period) {
        SummaryPeriod.MONTH -> selectedMonth > minimumMonth
        SummaryPeriod.YEAR -> selectedMonth.year > minimumMonth.year
    }
    val canGoNext = selectedMonth < thisMonth
    fun movePeriod(step: Long) {
        selectedMonth = when (period) {
            SummaryPeriod.MONTH -> selectedMonth.plusMonths(step).coerceIn(minimumMonth, thisMonth)
            SummaryPeriod.YEAR -> selectedMonth.plusYears(step)
                .let { candidate -> YearMonth.of(candidate.year.coerceIn(minimumMonth.year, thisMonth.year), candidate.monthValue) }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryPeriod.entries.forEach { option ->
                FilterChip(
                    selected = period == option,
                    onClick = { period = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("stats-summary-period-${option.name}")
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
            TextButton(
                onClick = { movePeriod(-1) },
                enabled = canGoPrevious,
                modifier = Modifier.testTag("stats-summary-previous")
            ) { Text("上一期") }
            Text(
                periodLabel,
                Modifier.weight(1f).testTag("stats-summary-period-label"),
                fontWeight = FontWeight.Bold,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
            TextButton(
                onClick = { movePeriod(1) },
                enabled = canGoNext,
                modifier = Modifier.testTag("stats-summary-next")
            ) { Text("下一期") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryDimension.entries.forEach { option ->
                FilterChip(
                    selected = dimension == option,
                    onClick = { dimension = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("stats-summary-dimension-${option.name}")
                )
            }
        }
        Panel(Modifier.fillMaxWidth().testTag("stats-summary-highlight")) {
            Text("所选期间", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.labelMedium)
            Text(
                "${dimension.label} ${dimensionValue(summary, dimension)}",
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.testTag("stats-summary-selected-value")
            )
            Text(
                "${changeText(summary, dimension)} · 对比 $previousLabel",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("stats-summary-selected-change")
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricCard(
                "训练天数",
                "${summary.totals.trainingDays}",
                Modifier.weight(1f).testTag("stats-summary-days"),
                changeText(summary, SummaryDimension.TRAINING_DAYS)
            )
            MetricCard(
                "有效组",
                "${summary.totals.effectiveSets}",
                Modifier.weight(1f).testTag("stats-summary-sets"),
                changeText(summary, SummaryDimension.EFFECTIVE_SETS)
            )
            MetricCard(
                "总容量",
                "${formatNumber(summary.totals.volumeKg)} kg",
                Modifier.weight(1f).testTag("stats-summary-volume"),
                changeText(summary, SummaryDimension.VOLUME)
            )
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("所选期间每日训练容量", fontWeight = FontWeight.SemiBold)
            if (summary.days.isEmpty()) Text("所选期间没有力量训练记录。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else BarChart(summary.days.takeLast(30), MaterialTheme.colorScheme.primary, height = 170)
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("训练日明细", fontWeight = FontWeight.SemiBold)
            summary.days.sortedByDescending { it.date }.take(40).forEach { d ->
                Row(Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
                    Text(d.date, Modifier.weight(1f)); Text("${d.effectiveSets}组 / ${formatNumber(d.volumeKg)}kg", style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier, change: String? = null) {
    Panel(modifier) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        if (change != null) {
            Text(change, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelSmall)
        }
    }
}

@Composable
private fun BarChart(values: List<com.fitnote.app.domain.TrainingSummaryDay>, color: Color, height: Int) {
    val max = values.maxOfOrNull { kotlin.math.abs(it.volumeKg) }?.coerceAtLeast(1.0) ?: 1.0
    Canvas(Modifier.fillMaxWidth().height(height.dp)) {
        val gap = 3.dp.toPx(); val width = ((size.width - gap * (values.size - 1).coerceAtLeast(0)) / values.size.coerceAtLeast(1)).coerceAtLeast(1f)
        values.forEachIndexed { i, item ->
            val h = (kotlin.math.abs(item.volumeKg) / max * size.height).toFloat().coerceAtLeast(2f)
            drawRoundRect(color.copy(alpha = .78f), Offset(i * (width + gap), size.height - h), Size(width, h), CornerRadius(3f, 3f))
        }
    }
}

private fun dimensionValue(summary: TrainingPeriodSummary, dimension: SummaryDimension): String =
    when (dimension) {
        SummaryDimension.TRAINING_DAYS -> "${summary.totals.trainingDays} 天"
        SummaryDimension.EFFECTIVE_SETS -> "${summary.totals.effectiveSets} 组"
        SummaryDimension.VOLUME -> "${formatNumber(summary.totals.volumeKg)} kg"
    }

private fun changeText(summary: TrainingPeriodSummary, dimension: SummaryDimension): String {
    val change = summary.change(dimension)
    val sign = if (change.absolute > 0.0) "+" else ""
    val absolute = when (dimension) {
        SummaryDimension.TRAINING_DAYS -> "$sign${change.absolute.toInt()} 天"
        SummaryDimension.EFFECTIVE_SETS -> "$sign${change.absolute.toInt()} 组"
        SummaryDimension.VOLUME -> "$sign${formatNumber(change.absolute)} kg"
    }
    val percent = change.percent?.let { value ->
        val percentSign = if (value > 0.0) "+" else ""
        " · $percentSign${formatNumber(value)}%"
    } ?: if (abs(summary.previousValue(dimension)) < 0.000_001) " · 上期无记录" else ""
    return "较上期 $absolute$percent"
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
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    val saved = remember(settings.partBaselines) {
        settings.partBaselines.split(',').mapNotNull { pair -> val p = pair.split('='); if (p.size == 2) p[0] to (p[1].toDoubleOrNull() ?: 0.0) else null }.toMap()
    }
    var custom by remember(settings.partBaselines) { mutableStateOf(settings.partBaselines) }
    val parsed = remember(custom) { custom.split(',').mapNotNull { pair -> val p = pair.split('='); if (p.size == 2) p[0] to (p[1].toDoubleOrNull() ?: 0.0) else null }.toMap() }
    val items = remember(entries, stages, actions, parsed) { Analytics.partAssessments(entries, stages, actions, LocalDate.now(), parsed) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PartTrendPanel(
            entries, stages, actions, days, dayTemplates,
            categories, subcategories, actionCategories, actionSubcategories
        )
        HorizontalDivider()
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
