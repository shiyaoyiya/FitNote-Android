package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.data.ActionCategoryEntity
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.ActionSubcategoryEntity
import com.fitnote.app.data.CategoryEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.SubcategoryEntity
import com.fitnote.app.domain.PartTrendBucket
import com.fitnote.app.domain.PartTrendCalculator
import com.fitnote.app.domain.PartTrendResult
import com.fitnote.app.domain.PartTrendTarget
import com.fitnote.app.domain.PartTrendWindow
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.domain.TrainingSummaryCalculator
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs
import kotlin.math.roundToLong

@Composable
fun PartTrendPanel(
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    days: List<DayEntity>,
    dayTemplates: List<DayTemplateEntity>,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>
) {
    val thisMonth = remember { YearMonth.from(LocalDate.now()) }
    var period by remember { mutableStateOf(SummaryPeriod.MONTH) }
    var selectedMonth by remember { mutableStateOf(thisMonth) }
    var dimension by remember { mutableStateOf(SummaryDimension.VOLUME) }
    var window by remember { mutableStateOf(PartTrendWindow.FOURTEEN) }
    var selectedTargetId by remember { mutableStateOf(PartTrendCalculator.ORIGINAL_CHEST) }

    val catalog = remember(categories, subcategories) {
        PartTrendCalculator.catalog(categories, subcategories)
    }
    val validIds = remember(catalog) {
        catalog.flatMap { target -> listOf(target.id) + target.options.map { it.id } }.toSet()
    }
    LaunchedEffect(catalog) {
        if (selectedTargetId !in validIds) {
            selectedTargetId = catalog.firstOrNull()?.let { it.options.firstOrNull()?.id ?: it.id }.orEmpty()
        }
    }
    val earliest = remember(entries, stages, actions, days, dayTemplates) {
        TrainingSummaryCalculator.earliestTrainingMonth(entries, stages, actions, days, dayTemplates)
    }
    val minimumMonth = (earliest ?: thisMonth).coerceAtMost(thisMonth)
    LaunchedEffect(minimumMonth) {
        if (selectedMonth < minimumMonth) selectedMonth = minimumMonth
    }
    val result = remember(
        entries, stages, actions, categories, subcategories, actionCategories, actionSubcategories,
        days, dayTemplates, selectedTargetId, period, selectedMonth, window
    ) {
        if (catalog.isEmpty()) null else PartTrendCalculator.calculate(
            entries, stages, actions, categories, subcategories, actionCategories, actionSubcategories,
            days, dayTemplates, selectedTargetId, period, selectedMonth.year, selectedMonth.monthValue,
            window, referenceDate = null
        )
    }
    val activeId = result?.selectedId ?: selectedTargetId
    val selectedTop = catalog.firstOrNull { target ->
        target.id == activeId || target.options.any { it.id == activeId }
    }
    val selectedOptionName = selectedTop?.let { target ->
        target.options.firstOrNull { it.id == activeId }?.name ?: target.name
    } ?: "所选部位"

    val periodLabel = when (period) {
        SummaryPeriod.MONTH -> "${selectedMonth.year}年${selectedMonth.monthValue}月"
        SummaryPeriod.YEAR -> "${selectedMonth.year}年"
    }
    val canGoPrevious = when (period) {
        SummaryPeriod.MONTH -> selectedMonth > minimumMonth
        SummaryPeriod.YEAR -> selectedMonth.year > minimumMonth.year
    }
    val canGoNext = selectedMonth < thisMonth
    fun movePeriod(step: Long) {
        selectedMonth = when (period) {
            SummaryPeriod.MONTH -> selectedMonth.plusMonths(step).coerceIn(minimumMonth, thisMonth)
            SummaryPeriod.YEAR -> selectedMonth.plusYears(step).let { candidate ->
                YearMonth.of(
                    candidate.year.coerceIn(minimumMonth.year, thisMonth.year),
                    candidate.monthValue
                )
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().testTag("part-trend-section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text("细分部位趋势", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
        Text(
            "趋势按动作的全部分类归属展示；近期窗口沿用原版部位对比口径，只按主动作分类，并把上斜方、竖脊肌及小腿、臀部分开显示。同一大类内仅使用首先选择的子部位，窗口以最新有效训练事实为锚。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        if (catalog.isEmpty()) {
            Text("正在载入身体部位与子部位…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            catalog.forEach { target ->
                val selected = target.id == selectedTop?.id
                FilterChip(
                    selected = selected,
                    onClick = {
                        selectedTargetId = target.options.firstOrNull()?.id ?: target.id
                    },
                    label = { Text(target.name) },
                    modifier = Modifier.testTag("part-trend-part-${target.id}")
                )
            }
        }
        if (selectedTop != null && selectedTop.options.size > 1) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                selectedTop.options.forEach { option ->
                    FilterChip(
                        selected = option.id == activeId,
                        onClick = { selectedTargetId = option.id },
                        label = { Text(option.name) },
                        modifier = Modifier.testTag("part-trend-sub-${option.id}")
                    )
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SummaryPeriod.entries.forEach { option ->
                FilterChip(
                    selected = period == option,
                    onClick = { period = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("part-trend-period-${option.name}")
                )
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = { movePeriod(-1) },
                enabled = canGoPrevious,
                modifier = Modifier.testTag("part-trend-previous")
            ) { Text("上一期") }
            Text(
                periodLabel,
                Modifier.weight(1f).testTag("part-trend-period-label"),
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            TextButton(
                onClick = { movePeriod(1) },
                enabled = canGoNext,
                modifier = Modifier.testTag("part-trend-next")
            ) { Text("下一期") }
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryDimension.entries.forEach { option ->
                FilterChip(
                    selected = dimension == option,
                    onClick = { dimension = option },
                    label = { Text(option.label) },
                    modifier = Modifier.testTag("part-trend-metric-${option.name}")
                )
            }
        }
        result?.let { value ->
            Panel(Modifier.fillMaxWidth().testTag("part-trend-period-panel")) {
                Text("$selectedOptionName · $periodLabel", fontWeight = FontWeight.SemiBold)
                Text(
                    "${dimension.label} ${dimensionValue(periodValue(value.buckets, dimension), dimension)}",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.testTag("part-trend-period-value")
                )
                if (value.buckets.isEmpty()) {
                    Text(
                        "所选期间没有该部位的有效力量记录。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    PartTrendChart(
                        value.buckets,
                        dimension,
                        MaterialTheme.colorScheme.primary,
                        Modifier.fillMaxWidth().height(170.dp).testTag("part-trend-chart")
                    )
                    Row(Modifier.fillMaxWidth()) {
                        value.buckets.forEach { bucket ->
                            Text(
                                bucket.label,
                                Modifier.weight(1f),
                                textAlign = TextAlign.Center,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 9.sp),
                                maxLines = 1
                            )
                        }
                    }
                }
            }
            Panel(Modifier.fillMaxWidth().testTag("part-trend-window-panel")) {
                Text("近期训练窗口", fontWeight = FontWeight.SemiBold)
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PartTrendWindow.entries.forEach { option ->
                        FilterChip(
                            selected = window == option,
                            onClick = { window = option },
                            label = { Text(option.label) },
                            modifier = Modifier.testTag("part-trend-window-${option.days}")
                        )
                    }
                }
                val range = if (value.start != null && value.endInclusive != null) {
                    "${value.start} 至 ${value.endInclusive}"
                } else "暂无可统计事实"
                Text(range, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PartTrendMetric(
                        "训练天数",
                        "${value.totals.trainingDays}",
                        Modifier.weight(1f).testTag("part-trend-window-days"),
                        "part-trend-window-days-value"
                    )
                    PartTrendMetric(
                        "有效组",
                        "${value.totals.effectiveSets}",
                        Modifier.weight(1f).testTag("part-trend-window-sets"),
                        "part-trend-window-sets-value"
                    )
                    PartTrendMetric(
                        "窗口容量",
                        "${formatNumber(value.totals.volumeKg)} kg",
                        Modifier.weight(1f).testTag("part-trend-window-volume"),
                        "part-trend-window-volume-value"
                    )
                }
                Text(
                    "平均每周折算 ${value.totals.averageWeeklySets} 组/周 · ${formatNumber(value.totals.averageWeeklyVolumeKg)} kg/周",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("part-trend-window-weekly")
                )
            }
        }
    }
}

@Composable
private fun PartTrendMetric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    valueTag: String
) {
    Panel(modifier) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            Modifier.testTag(valueTag),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun PartTrendChart(
    values: List<PartTrendBucket>,
    dimension: SummaryDimension,
    color: Color,
    modifier: Modifier = Modifier
) {
    val numbers = values.map { it.value(dimension) }
    val max = numbers.maxOfOrNull { abs(it) }?.coerceAtLeast(1.0) ?: 1.0
    Canvas(modifier) {
        val gap = 5.dp.toPx()
        val width = ((size.width - gap * (numbers.size - 1).coerceAtLeast(0)) /
            numbers.size.coerceAtLeast(1)).coerceAtLeast(1f)
        numbers.forEachIndexed { index, value ->
            val height = (abs(value) / max * size.height).toFloat().coerceAtLeast(2f)
            drawRoundRect(
                color.copy(alpha = .78f),
                Offset(index * (width + gap), size.height - height),
                Size(width, height),
                CornerRadius(4f, 4f)
            )
        }
    }
}

private fun periodValue(buckets: List<PartTrendBucket>, dimension: SummaryDimension): Double =
    when (dimension) {
        SummaryDimension.TRAINING_DAYS -> buckets.sumOf { it.trainingDays }.toDouble()
        SummaryDimension.EFFECTIVE_SETS -> buckets.sumOf { it.effectiveSets }.toDouble()
        SummaryDimension.VOLUME -> buckets.sumOf { it.volumeKg }.let { (it * 100.0).roundToLong() / 100.0 }
    }

private fun dimensionValue(value: Double, dimension: SummaryDimension): String = when (dimension) {
    SummaryDimension.TRAINING_DAYS -> "${value.toInt()} 天"
    SummaryDimension.EFFECTIVE_SETS -> "${value.toInt()} 组"
    SummaryDimension.VOLUME -> "${formatNumber(value)} kg"
}
