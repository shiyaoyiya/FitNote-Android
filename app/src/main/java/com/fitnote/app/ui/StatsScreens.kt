package com.fitnote.app.ui

import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.ProgressiveBlurFade

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.zIndex
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.PartTrendCalculator
import com.fitnote.app.domain.PartTrendResult
import com.fitnote.app.domain.PartTrendWindow
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.domain.TrainingSummaryCalculator
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

@Composable
fun StatsScreen(vm: FitNoteViewModel, nav: NavController, header: @Composable () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val visual = LocalVisualEffects.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    var headerHeightPx by remember { mutableIntStateOf(0) }
    val headerHeight = with(density) { headerHeightPx.toDp() }

    Box(Modifier.fillMaxSize()) {
        // Page content scrolls underneath the transparent title + segmented tabs header.
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            // 两个 tab 常驻组合、用层级切换：切 tab 时不必重建页面再重算一遍汇总，
            // 点下去立刻就在另一页上，滚动位置也能保留。
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (tab == 0) 1f else 0f }
                    .zIndex(if (tab == 0) 1f else 0f)
            ) {
                TrainingSetsTab(vm, headerHeight + 8.dp)
            }
            Box(
                Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = if (tab == 1) 1f else 0f }
                    .zIndex(if (tab == 1) 1f else 0f)
            ) {
                PartStatusTab(vm, headerHeight + 8.dp)
            }
        }
        if (visual.useOpaqueFallback) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(headerHeight)
                    .background(colors.background)
            )
        } else {
            // Mirrored progressive blur: clearest at the bottom edge, more blurred toward the top,
            // so the scrolling stats cards stay visible under the glass-like header.
            ProgressiveBlurFade(
                backdrop = combined,
                tint = colors.background,
                tintIntensity = if (dark) 0.72f else 0.55f,
                fromTop = true,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(headerHeight + 24.dp)
            )
        }
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            Column(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .onSizeChanged { headerHeightPx = it.height }
                    .statusBarsPadding()
                    .padding(top = 8.dp, bottom = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                header()
                ScreenTitle(subtitle = "所有指标由已保存的训练事实重新计算")
                GlassSegmentedTabs(
                    options = listOf("训练组数", "部位状态"),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    testTagPrefix = "stats-tab"
                )
            }
        }
    }
}

@Composable
private fun TrainingSetsTab(vm: FitNoteViewModel, topPadding: Dp) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()

    val today = remember { LocalDate.now() }
    val thisMonth = remember { YearMonth.from(today) }
    var selectedMonth by remember { mutableStateOf(thisMonth) }
    var pickerOpen by remember { mutableStateOf(false) }
    var selectedTargetId by remember { mutableStateOf(PartTrendCalculator.ORIGINAL_CHEST) }

    val earliest = remember(entries, stages, actions, days, dayTemplates) {
        TrainingSummaryCalculator.earliestTrainingMonth(entries, stages, actions, days, dayTemplates)
    }
    val minimumMonth = (earliest ?: thisMonth).coerceAtMost(thisMonth)
    LaunchedEffect(minimumMonth) {
        if (selectedMonth < minimumMonth) selectedMonth = minimumMonth
        if (selectedMonth > thisMonth) selectedMonth = thisMonth
    }
    val summary = remember(entries, stages, actions, days, dayTemplates, selectedMonth) {
        TrainingSummaryCalculator.calculate(
            entries, stages, actions, days, dayTemplates,
            SummaryPeriod.MONTH, selectedMonth.year, selectedMonth.monthValue
        )
    }
    val sets = summary.totals.effectiveSets
    val previousSets = summary.previousTotals.effectiveSets
    val setsDelta = sets - previousSets
    val deltaText = when {
        setsDelta > 0 -> "较上月 +$setsDelta 组"
        setsDelta < 0 -> "较上月 $setsDelta 组"
        else -> "与上月持平"
    }
    val attendedDays = summary.days.count { it.effectiveSets > 0 }
    val denominator = if (selectedMonth == thisMonth) today.dayOfMonth else selectedMonth.lengthOfMonth()
    val attendancePercent = if (denominator > 0) (attendedDays * 100.0 / denominator).roundToInt() else 0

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
    val trend: PartTrendResult? = remember(
        entries, stages, actions, categories, subcategories, actionCategories, actionSubcategories,
        days, dayTemplates, selectedTargetId, selectedMonth
    ) {
        if (catalog.isEmpty()) null else PartTrendCalculator.calculate(
            entries, stages, actions, categories, subcategories, actionCategories, actionSubcategories,
            days, dayTemplates, selectedTargetId, SummaryPeriod.MONTH, selectedMonth.year, selectedMonth.monthValue,
            PartTrendWindow.THIRTY, referenceDate = null
        )
    }
    val activeId = trend?.selectedId ?: selectedTargetId
    val selectedTop = catalog.firstOrNull { target -> target.id == activeId || target.options.any { it.id == activeId } }
    val periodLabel = "${selectedMonth.year}年${selectedMonth.monthValue}月"

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = topPadding, bottom = LocalBottomContentInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Centered month picker with previous / next month shortcuts.
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            LiquidGlassButton(
                text = "‹ 上月",
                onClick = { selectedMonth = selectedMonth.minusMonths(1) },
                enabled = selectedMonth > minimumMonth,
                compact = true,
                modifier = Modifier.testTag("stats-month-prev")
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                TextButton(
                    onClick = { pickerOpen = true },
                    modifier = Modifier.testTag("stats-month-picker-open")
                ) {
                    Text("$periodLabel ▾", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
            }
            LiquidGlassButton(
                text = "下月 ›",
                onClick = { selectedMonth = selectedMonth.plusMonths(1) },
                enabled = selectedMonth < thisMonth,
                compact = true,
                modifier = Modifier.testTag("stats-month-next")
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Panel(Modifier.weight(1f).testTag("stats-sets-card")) {
                Text("训练组数", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(
                    "$sets",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("stats-sets-value")
                )
                Text("有效组 · $deltaText", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.testTag("stats-sets-change"))
            }
            Panel(Modifier.weight(1f).testTag("stats-attendance-card")) {
                Text(
                    if (selectedMonth == thisMonth) "本月出勤率" else "${selectedMonth.monthValue}月出勤率",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "$attendancePercent%",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("stats-attendance-value")
                )
                Text(
                    "$attendedDays/$denominator 天 · 有有效组即出勤",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.testTag("stats-attendance-days")
                )
            }
        }
        Panel(Modifier.fillMaxWidth().testTag("stats-sets-chart-panel")) {
            Text("各部位组数分布 · $periodLabel", fontWeight = FontWeight.SemiBold)
            if (catalog.isEmpty()) {
                Text("正在载入身体部位与子部位…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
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
                trend?.let { value ->
                    val totalSets = value.buckets.sumOf { it.effectiveSets }
                    Text(
                        "合计 $totalSets 组",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("part-trend-period-value")
                    )
                    if (value.buckets.isEmpty()) {
                        Text("所选月份没有该部位的有效力量记录。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        BoxWithConstraints(Modifier.fillMaxWidth().testTag("part-trend-chart")) {
                            val slotWidth = 44.dp
                            val contentWidth = maxOf(maxWidth, slotWidth * value.buckets.size.toFloat())
                            Column(
                                Modifier.horizontalScroll(rememberScrollState()).width(contentWidth)
                            ) {
                                PartTrendBarChart(
                                    value.buckets,
                                    SummaryDimension.EFFECTIVE_SETS,
                                    MaterialTheme.colorScheme.primary,
                                    Modifier.fillMaxWidth().height(160.dp)
                                )
                                Spacer(Modifier.height(4.dp))
                                Row(Modifier.fillMaxWidth()) {
                                    value.buckets.forEach { bucket ->
                                        Column(
                                            Modifier.weight(1f),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                bucket.label,
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                maxLines = 1
                                            )
                                            Text(
                                                "${bucket.effectiveSets}组",
                                                textAlign = TextAlign.Center,
                                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                                fontWeight = FontWeight.SemiBold,
                                                maxLines = 1
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (pickerOpen) {
        YearMonthPickerDialog(
            initial = selectedMonth,
            minimum = minimumMonth,
            maximum = thisMonth,
            onSelect = { picked ->
                selectedMonth = picked
                pickerOpen = false
            },
            onDismiss = { pickerOpen = false }
        )
    }
}

@Composable
private fun YearMonthPickerDialog(
    initial: YearMonth,
    minimum: YearMonth,
    maximum: YearMonth,
    onSelect: (YearMonth) -> Unit,
    onDismiss: () -> Unit
) {
    var year by remember { mutableIntStateOf(initial.year) }
    val colors = MaterialTheme.colorScheme
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(26.dp),
            color = colors.surface,
            tonalElevation = 6.dp,
            shadowElevation = 12.dp,
            modifier = Modifier.width(320.dp).testTag("stats-month-picker-dialog")
        ) {
            Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("选择月份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(
                        onClick = { year -= 1 },
                        enabled = year > minimum.year,
                        modifier = Modifier.testTag("picker-prev-year")
                    ) { Text("‹ 上年") }
                    Text(
                        "$year 年",
                        Modifier.weight(1f).testTag("picker-year-label"),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium
                    )
                    TextButton(
                        onClick = { year += 1 },
                        enabled = year < maximum.year,
                        modifier = Modifier.testTag("picker-next-year")
                    ) { Text("下年 ›") }
                }
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    (1..12 step 4).forEach { start ->
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            (start until start + 4).forEach { month ->
                                val candidate = YearMonth.of(year, month)
                                val enabled = candidate >= minimum && candidate <= maximum
                                val selected = candidate == initial
                                Surface(
                                    onClick = { if (enabled) onSelect(candidate) },
                                    enabled = enabled,
                                    shape = RoundedCornerShape(14.dp),
                                    color = if (selected) colors.primary else colors.surfaceVariant.copy(alpha = .45f),
                                    contentColor = if (selected) colors.onPrimary else colors.onSurface,
                                    modifier = Modifier.weight(1f).height(44.dp).testTag("picker-month-$month")
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Text("${month}月", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartStatusTab(vm: FitNoteViewModel, topPadding: Dp) {
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val subcategories by vm.subcategories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val actionSubcategories by vm.actionSubcategories.collectAsStateWithLifecycle()
    var baselineSettingsOpen by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp)
            .padding(top = topPadding, bottom = LocalBottomContentInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        PartStatusPanel(
            entries, stages, actions, days, dayTemplates,
            categories, subcategories, actionCategories, actionSubcategories,
            onOpenBaselineSettings = { baselineSettingsOpen = true }
        )
        HorizontalDivider()
        StatBaselineStatusPanel(vm, entries, stages, actions)
        Spacer(Modifier.height(24.dp))
    }
    if (baselineSettingsOpen) {
        StatBaselineSettingsDialog(vm, onDismiss = { baselineSettingsOpen = false })
    }
}