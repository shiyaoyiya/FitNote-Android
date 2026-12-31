package com.fitnote.app.ui

import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.UnderlineTextTabs
import com.fitnote.app.ui.components.MochiDropdownSelector
import com.fitnote.app.ui.components.GlassDropdownOption
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.TopChromeFade
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.ResetScrollOnTabEnter
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.PartTrendCalculator
import com.fitnote.app.domain.PartTrendResult
import com.fitnote.app.domain.PartTrendWindow
import com.fitnote.app.domain.SummaryDimension
import com.fitnote.app.domain.SummaryPeriod
import com.fitnote.app.domain.StatPartDisplayRules
import com.fitnote.app.domain.TrainingSummaryCalculator
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToInt

private val YearMonthSaver = Saver<YearMonth, String>(
    save = { it.toString() },
    restore = { runCatching { YearMonth.parse(it) }.getOrNull() }
)

@Composable
fun StatsScreen(vm: FitNoteViewModel, nav: NavController, header: @Composable () -> Unit = {}) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // 只组合当前 tab：另一个 tab 延迟到进入页面后的下一帧（或首次切过去时）再组合，
    // 这样点进统计页的第一帧只有页面框架，重计算也不再和导航挤在同一帧。
    var composedMask by rememberSaveable { mutableIntStateOf(1 shl tab) }
    // 从另一个子页切回「训练组数」时递增，让柱状图生长动效重播一次（切走时该子页常驻组合，不会自己重建）。
    var setsTabReplay by remember { mutableIntStateOf(0) }
    // 顶部大页轻推期间目标页会提前组合（320ms 内还在屏外/全透明），若柱状图在组合首帧就开跑，
    // 在系统动画 0.5× 的机型上 375ms 的生长几乎全部发生在页面可见之前，看起来像“没触发”。
    // 这里等本页真正滑到位/可见后再递增一次，保证每次切进统计页都能完整看到从左往右生长。
    val tabSlide = LocalTopTabSlide.current
    val tabRoute = LocalTopTabRoute.current
    var pageVisible by remember { mutableStateOf(false) }
    var visibleReplay by remember { mutableIntStateOf(0) }
    LaunchedEffect(tabSlide, tabRoute) {
        val slide = tabSlide
        val route = tabRoute
        if (slide == null || route == null) {
            pageVisible = true
            visibleReplay += 1
            return@LaunchedEffect
        }
        snapshotFlow {
            if (slide.active) {
                slide.to == route && slide.progress >= TopTabLandedProgress
            } else {
                slide.currentRoute == route
            }
        }.distinctUntilChanged().collect { visible ->
            if (visible) {
                pageVisible = true
                visibleReplay += 1
            } else {
                // 页面常驻保活后，切走时不会销毁重建：必须先退出“可见”状态，
                // 否则切回时滑入期间仍按 ready=true 画出满高度柱子，滑到位后再重播一次，
                // 看起来就像先看到完整柱状图、再原地生长。复位后滑入期间保持 0 高度等待。
                pageVisible = false
            }
        }
    }
    val selectTab: (Int) -> Unit = { next ->
        if (next == 0 && tab != 0) setsTabReplay += 1
        composedMask = composedMask or (1 shl next)
        tab = next
    }
    LaunchedEffect(tabSlide, tabRoute, pageVisible) {
        if (!pageVisible) return@LaunchedEffect
        // 首帧画完先让整页轻推滑完，再补上隐藏的 tab；之前紧接着下一帧就补，
        // 部位概览热力图+基线面板的整页组合正好落在滑动中段，造成切换时第二帧掉帧。
        delay(420)
        composedMask = composedMask or (1 shl (1 - tab))
    }
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val visual = LocalVisualEffects.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    // 顶栏骨架与模板/备份页一致（TopChrome）：只用 header() + 分段切换，不再额外加内边距，
    // 也不再有标题下的小字说明，避免训练统计顶栏比其它主页面低一截。
    val chromeState = rememberTopChromeState()
    val headerHeight = chromeState.chromeHeight()

    Box(Modifier.fillMaxSize()) {
        // Page content scrolls underneath the transparent title + segmented tabs header.
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            // 已组合过的 tab 常驻、用层级切换：切 tab 时不必重建页面，滚动位置也能保留。
            if (composedMask and 1 != 0) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (tab == 0) 1f else 0f }
                        .zIndex(if (tab == 0) 1f else 0f)
                ) {
                    TrainingSetsTab(vm, headerHeight + 8.dp, visibleReplay * 1000 + setsTabReplay, pageVisible)
                }
            }
            if (composedMask and 2 != 0) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = if (tab == 1) 1f else 0f }
                        .zIndex(if (tab == 1) 1f else 0f)
                ) {
                    PartStatusTab(vm, headerHeight + 8.dp, staged = tab != 1)
                }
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
            TopChromeFade(
                state = chromeState,
                backdrop = combined,
                tintIntensity = if (dark) 0.72f else 0.55f,
                modifier = Modifier.align(Alignment.TopCenter)
            )
        }
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                header()
                UnderlineTextTabs(
                    options = listOf("训练组数", "部位状态"),
                    selectedIndex = tab,
                    onSelect = selectTab,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    testTagPrefix = "stats-tab"
                )
            }
        }
    }
}

@Composable
private fun TrainingSetsTab(vm: FitNoteViewModel, topPadding: Dp, replayEpoch: Int = 0, animateReady: Boolean = true) {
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
    // 选中的月份 / 部位跨标签切换保留，切走再回来不会被打回当前月和默认部位。
    var selectedMonth by rememberSaveable(stateSaver = YearMonthSaver) { mutableStateOf(thisMonth) }
    var pickerOpen by remember { mutableStateOf(false) }
    var pickerAnchor by remember { mutableStateOf(Rect.Zero) }
    var selectedTargetId by rememberSaveable { mutableStateOf(PartTrendCalculator.ORIGINAL_CHEST) }

    // 汇总 / 最早月份 / 部位趋势都放到后台线程算：进入页面第一帧先出框架，数据算完自动补上。
    val earliest = rememberBackgroundResult(
        "stats-earliest-month", entries, stages, actions, days, dayTemplates
    ) {
        TrainingSummaryCalculator.earliestTrainingMonth(entries, stages, actions, days, dayTemplates)
    }
    val minimumMonth = (earliest ?: thisMonth).coerceAtMost(thisMonth)
    LaunchedEffect(minimumMonth) {
        if (selectedMonth < minimumMonth) selectedMonth = minimumMonth
        if (selectedMonth > thisMonth) selectedMonth = thisMonth
    }
    val summary = rememberBackgroundResult(
        "stats-summary", entries, stages, actions, days, dayTemplates, selectedMonth
    ) {
        TrainingSummaryCalculator.calculate(
            entries, stages, actions, days, dayTemplates,
            SummaryPeriod.MONTH, selectedMonth.year, selectedMonth.monthValue
        )
    }
    val sets = summary?.totals?.effectiveSets
    val setsDelta = summary?.let { it.totals.effectiveSets - it.previousTotals.effectiveSets }
    val deltaText = when {
        setsDelta == null -> ""
        setsDelta > 0 -> "较上月 +$setsDelta 组"
        setsDelta < 0 -> "较上月 $setsDelta 组"
        else -> "与上月持平"
    }
    val attendedDays = summary?.days?.count { it.effectiveSets > 0 }
    val denominator = if (selectedMonth == thisMonth) today.dayOfMonth else selectedMonth.lengthOfMonth()
    val attendancePercent = if (attendedDays != null && denominator > 0) {
        (attendedDays * 100.0 / denominator).roundToInt()
    } else null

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
    val trend: PartTrendResult? = rememberBackgroundResult(
        "stats-part-trend",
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
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val pageScroll = rememberScrollState()
    ResetScrollOnTabEnter(pageScroll)

    Column(
        Modifier.fillMaxSize().verticalScroll(pageScroll, overscrollEffect = pageOverscrollEffect)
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
                    modifier = Modifier
                        .onGloballyPositioned { pickerAnchor = it.boundsInWindow() }
                        .testTag("stats-month-picker-open")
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
                    sets?.toString() ?: "",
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
                    attendancePercent?.let { "$it%" } ?: "",
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.testTag("stats-attendance-value")
                )
                Text(
                    if (attendedDays != null) "$attendedDays/$denominator 天 · 有有效组即出勤" else "",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.testTag("stats-attendance-days")
                )
            }
        }
        Panel(Modifier.fillMaxWidth().testTag("stats-sets-chart-panel")) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "各部位组数分布",
                    modifier = Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold
                )
                trend?.let { value ->
                    Text(
                        "合计 ${value.buckets.sumOf { it.effectiveSets }} 组",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.testTag("part-trend-period-value")
                    )
                }
            }
            if (catalog.isEmpty()) {
                Text("正在载入身体部位与子部位…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                val subOptions = selectedTop?.options.orEmpty()
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MochiDropdownSelector(
                        label = "大部位：",
                        selectedLabel = selectedTop?.name ?: "—",
                        selectedValue = selectedTop?.id.orEmpty(),
                        options = catalog.map { target ->
                            GlassDropdownOption(target.id, target.name, "part-trend-part-${target.id}")
                        },
                        onSelect = { picked ->
                            catalog.firstOrNull { it.id == picked }?.let { target ->
                                selectedTargetId = target.options.firstOrNull()?.id ?: target.id
                            }
                        },
                        modifier = Modifier.weight(1f).testTag("part-trend-part-dropdown")
                    )
                    MochiDropdownSelector(
                        label = "小部位：",
                        selectedLabel = subOptions.firstOrNull { it.id == activeId }?.name
                            ?: subOptions.firstOrNull()?.name ?: "—",
                        selectedValue = activeId,
                        options = subOptions.map { option ->
                            GlassDropdownOption(option.id, option.name, "part-trend-sub-${option.id}")
                        },
                        onSelect = { picked -> selectedTargetId = picked },
                        modifier = Modifier.weight(1f).testTag("part-trend-sub-dropdown")
                    )
                }
                trend?.let { value ->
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
                                    Modifier.fillMaxWidth().height(160.dp),
                                    replayKey = "$activeId|$replayEpoch",
                                    ready = animateReady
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
            sourceBounds = pickerAnchor,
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
    sourceBounds: Rect,
    onSelect: (YearMonth) -> Unit,
    onDismiss: () -> Unit
) {
    var year by remember { mutableIntStateOf(initial.year) }
    val colors = MaterialTheme.colorScheme
    // 改用 V4 动效（V1 原版液态玻璃 + 触发控件原位吐泡/飞回），但触发入口保留原来的文字按钮，
    // 面板尺寸、圆角、内边距与内容排版和原 GlassDialog 保持一致。
    GlassV4Dialog(
        visible = true,
        sourceBounds = sourceBounds,
        onDismissRequest = onDismiss,
        style = GlassV4DialogStyles.Large.copy(anchorCornerRadius = 20.dp)
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(20.dp)
                .testTag("stats-month-picker-dialog"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "选择月份",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("picker-close"))
            }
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
                            val shape = RoundedCornerShape(14.dp)
                            Box(
                                Modifier
                                    .weight(1f)
                                    .height(44.dp)
                                    .clip(shape)
                                    .background(
                                        when {
                                            selected -> colors.primary
                                            enabled -> colors.onSurface.copy(alpha = 0.07f)
                                            else -> colors.onSurface.copy(alpha = 0.03f)
                                        },
                                        shape
                                    )
                                    .clickable(enabled = enabled) { onSelect(candidate) }
                                    .testTag("picker-month-$month"),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    "${month}月",
                                    color = when {
                                        selected -> colors.onPrimary
                                        enabled -> colors.onSurface
                                        else -> colors.onSurface.copy(alpha = 0.35f)
                                    },
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PartStatusTab(vm: FitNoteViewModel, topPadding: Dp, staged: Boolean = false) {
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
    var baselineSettingsAnchor by remember { mutableStateOf(Rect.Zero) }
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val pageScroll = rememberScrollState()
    ResetScrollOnTabEnter(pageScroll)
    // 隐藏子页在后台补组合时把重活拆到多帧：外壳 → 部位概览（人体位图后台绘制）→ 基线面板外壳
    // → 基线列表每两帧只补 1 行。之前整页一次挂载会在进入统计页约 420ms 后产生明显长帧；
    // 每行都带液态玻璃开关，4 行一起组合仍有约 37ms 的 UI 长帧，所以按单行分帧。
    // 用户先切到本子页时 staged=false，直接整页组合，避免看到内容分批冒出来。
    val partDisplayConfig by vm.statPartDisplay.config.collectAsStateWithLifecycle()
    val visiblePartCount = remember(partDisplayConfig) {
        StatPartDisplayRules.orderedParts(partDisplayConfig).count { it.id !in partDisplayConfig.hidden }
    }
    var heatReady by remember { mutableStateOf(!staged) }
    var baselineRows by remember { mutableIntStateOf(if (staged) -1 else Int.MAX_VALUE) }
    LaunchedEffect(staged) {
        if (!staged) {
            heatReady = true
            baselineRows = Int.MAX_VALUE
            return@LaunchedEffect
        }
        // 等两帧再推进，确保每个阶段落在不同的渲染帧里。
        withFrameNanos { }
        withFrameNanos { }
        heatReady = true
        withFrameNanos { }
        withFrameNanos { }
        baselineRows = 0
        var next = 1
        while (next <= visiblePartCount) {
            withFrameNanos { }
            withFrameNanos { }
            baselineRows = next
            next++
        }
        withFrameNanos { }
        withFrameNanos { }
        baselineRows = Int.MAX_VALUE
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(pageScroll, overscrollEffect = pageOverscrollEffect)
            .padding(horizontal = 16.dp)
            .padding(top = topPadding, bottom = LocalBottomContentInset.current),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        if (heatReady) {
            BodyHeatmapPanel(
                entries = entries,
                stages = stages,
                actions = actions,
                days = days,
                dayTemplates = dayTemplates,
                categories = categories,
                subcategories = subcategories,
                actionCategories = actionCategories,
                actionSubcategories = actionSubcategories
            )
        }
        if (baselineRows >= 0) {
            StatBaselineStatusPanel(
                vm,
                entries,
                stages,
                actions,
                onOpenBaselineSettings = { rect ->
                    baselineSettingsAnchor = rect
                    baselineSettingsOpen = !baselineSettingsOpen
                },
                rowLimit = baselineRows
            )
        }
        if (heatReady) Spacer(Modifier.height(24.dp))
    }
    if (baselineSettingsOpen) {
        StatBaselineSettingsDialog(
            vm = vm,
            sourceBounds = baselineSettingsAnchor,
            onDismiss = { baselineSettingsOpen = false }
        )
    }
}
