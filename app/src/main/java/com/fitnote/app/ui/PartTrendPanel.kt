package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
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
import com.fitnote.app.domain.PartTrendWindow
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.ui.components.LiquidGlassButton
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

/** Bar chart over part-trend buckets (used by the training-sets page, sets dimension). */
@Composable
fun PartTrendBarChart(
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

/** "部位状态" sub-page: part chips + recent training window + wording; the chart now lives on the sets page. */
@Composable
fun PartStatusPanel(
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    days: List<DayEntity>,
    dayTemplates: List<DayTemplateEntity>,
    categories: List<CategoryEntity>,
    subcategories: List<SubcategoryEntity>,
    actionCategories: List<ActionCategoryEntity>,
    actionSubcategories: List<ActionSubcategoryEntity>,
    onOpenBaselineSettings: () -> Unit = {}
) {
    val thisMonth = remember { YearMonth.from(LocalDate.now()) }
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
    val result = remember(
        entries, stages, actions, categories, subcategories, actionCategories, actionSubcategories,
        days, dayTemplates, selectedTargetId, window
    ) {
        if (catalog.isEmpty()) null else PartTrendCalculator.calculate(
            entries, stages, actions, categories, subcategories, actionCategories, actionSubcategories,
            days, dayTemplates, selectedTargetId, SummaryPeriod.MONTH, thisMonth.year, thisMonth.monthValue,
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

    Column(
        Modifier.fillMaxWidth().testTag("part-trend-section"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "近期窗口沿用原版部位对比口径，只按主动作分类，并把上斜方、竖脊肌及小腿、臀部分开显示。同一大类内仅使用首先选择的子部位，窗口以最新有效训练事实为锚。",
                Modifier.weight(1f),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            LiquidGlassButton(
                text = "基线设置",
                onClick = onOpenBaselineSettings,
                compact = true,
                modifier = Modifier.testTag("stat-baseline-settings-open")
            )
        }
        if (catalog.isEmpty()) {
            Text("正在载入身体部位与子部位…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@Column
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            catalog.forEach { target ->
                FilterChip(
                    selected = target.id == selectedTop?.id,
                    onClick = { selectedTargetId = target.options.firstOrNull()?.id ?: target.id },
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
        result?.let { value ->
            Panel(Modifier.fillMaxWidth().testTag("part-trend-window-panel")) {
                Text("$selectedOptionName · 近期训练窗口", fontWeight = FontWeight.SemiBold)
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
                        Modifier.weight(0.8f).testTag("part-trend-window-days"),
                        "part-trend-window-days-value"
                    )
                    PartTrendMetric(
                        "有效组",
                        "${value.totals.effectiveSets}",
                        Modifier.weight(0.8f).testTag("part-trend-window-sets"),
                        "part-trend-window-sets-value"
                    )
                    PartTrendMetric(
                        "窗口容量",
                        "${formatNumber(value.totals.volumeKg)} kg",
                        Modifier.weight(1.5f).testTag("part-trend-window-volume"),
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