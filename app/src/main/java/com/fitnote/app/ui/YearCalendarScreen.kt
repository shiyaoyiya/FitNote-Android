package com.fitnote.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.AnnualDay
import com.fitnote.app.domain.AnnualDayKind
import com.fitnote.app.domain.AnnualMonth
import com.fitnote.app.domain.AnnualOverviewCalculator
import com.fitnote.app.domain.CalendarDayColor
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * 独立的年度总览页面：全屏二级页（不显示主顶栏、头像和底栏），
 * 从月历年份标题进入；点某个月份返回月历并定位到该月。
 */
@Composable
fun YearCalendarScreen(vm: FitNoteViewModel, nav: NavController, initialYear: Int) {
    val days by vm.days.collectAsStateWithLifecycle()
    val snapshots by vm.dayTemplates.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val clampedInitial = initialYear.coerceIn(1, 9998)
    val pagerState = rememberPagerState(initialPage = clampedInitial - 1, pageCount = { 9998 })
    val year = pagerState.currentPage + 1
    val containerBack = com.fitnote.app.ui.components.LocalContainerTransformBack.current
    // 首帧只组合当前年份这一页：容器变换的目的页会在进场第一帧一起组合并绘制，
    // 若首帧就按 beyondViewportPageCount = 1 把前后相邻两年也算上（每页约 370 个日期格，共 ~1100 个），
    // 这一帧要跑约四分之一秒，进页动画只能等它跑完才开始，表现为点「2026年12月」后要等一下才跳。
    // 展开落定后再打开相邻年预组合，左右滑年依然跟手。
    val containerState = com.fitnote.app.ui.components.LocalContainerTransitionState.current
    var beyondPages by remember { mutableStateOf(0) }
    LaunchedEffect(Unit) {
        val handle = containerState?.activeHandle
        if (handle != null) {
            snapshotFlow { handle.progress.value }.first { it >= 0.999f }
        }
        beyondPages = 1
    }
    val requestBack: () -> Unit = {
        if (containerBack != null) containerBack() else nav.popBackStack()
    }
    val scope = rememberCoroutineScope()
    val pickMonth: (Int) -> Unit = { picked ->
        val target = YearMonth.of(year, picked)
        nav.previousBackStackEntry?.savedStateHandle?.set(CALENDAR_TARGET_MONTH_KEY, target.toString())
        requestBack()
    }
    val chromeState = rememberTopChromeState()
    val chromeHeight = chromeState.chromeHeight()
    val pageBackdrop = rememberLayerBackdrop()
    val combined = LocalSurfaceBackdrop.current?.let { rememberCombinedBackdrop(it, pageBackdrop) } ?: pageBackdrop
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(pageBackdrop)) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize().testTag("annual-year-pager"),
                beyondViewportPageCount = beyondPages
            ) { page ->
                val pageYear = page + 1
                val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
                Column(
                    Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
                        .padding(top = chromeHeight + 8.dp, bottom = 16.dp)
                ) {
                    AnnualOverview(
                        year = pageYear,
                        days = days,
                        snapshots = snapshots,
                        entries = entries,
                        stages = stages,
                        actions = actions,
                        templates = templates,
                        onPickMonth = pickMonth,
                        onSelectYear = page + 1 == year
                    )
                }
            }
        }

        // 顶部整块（返回 + 年度总览 + 上一年/下一年）都是悬浮渐变玻璃，月份卡片从下面滚过。
        ProgressiveBlurFade(
            backdrop = combined,
            tint = colors.background,
            tintIntensity = if (dark) 0.78f else 0.58f,
            fromTop = true,
            modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(chromeHeight + 26.dp)
        )

        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassBackButton(
                        onClick = requestBack,
                        modifier = Modifier.testTag("year-back"),
                        contentDescription = "返回月历"
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        "年度总览",
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.testTag("annual-page-title")
                    )
                }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(enabled = year > 1, onClick = {
                        scope.launch { pagerState.animateScrollToPage((pagerState.currentPage - 1).coerceAtLeast(0)) }
                    }) { Text("上一年") }
                    Text("$year 年", fontWeight = FontWeight.Bold, modifier = Modifier.testTag("annual-year-label"))
                    TextButton(enabled = year < 9998, onClick = {
                        scope.launch { pagerState.animateScrollToPage((pagerState.currentPage + 1).coerceAtMost(9997)) }
                    }) { Text("下一年") }
                }
            }
        }
    }
}

@Composable
private fun AnnualOverview(
    year: Int,
    days: List<DayEntity>,
    snapshots: List<DayTemplateEntity>,
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    actions: List<ActionEntity>,
    templates: List<TemplateEntity>,
    onPickMonth: (Int) -> Unit,
    onSelectYear: Boolean = true
) {
    val today = remember { LocalDate.now() }
    val overview = remember(year, days, snapshots, entries, stages, actions, templates, today) {
        AnnualOverviewCalculator.calculate(year, days, snapshots, entries, stages, actions, templates, today)
    }
    // 12 个月 × 每格约 30 个日期格若逐格组合（每页近 900 个节点），真机单页首帧要 ~200ms，
    // 会把容器变换的第一帧拖住，表现为点「2026年12月」后要等一下才开始跳。
    // 月历主体改为每张月卡只画一个 Canvas：数字布局量一次复用，格子颜色/形状在绘制阶段画。
    val textMeasurer = rememberTextMeasurer()
    val digitLayouts = remember(textMeasurer) {
        val style = TextStyle(fontSize = 7.sp, lineHeight = 7.sp, fontWeight = FontWeight.Normal)
        (1..31).associateWith { day ->
            textMeasurer.measure(
                text = day.toString(),
                style = style,
                maxLines = 1,
                softWrap = false
            )
        }
    }
    val todayBoldLayout = remember(textMeasurer, today) {
        textMeasurer.measure(
            text = today.dayOfMonth.toString(),
            style = TextStyle(fontSize = 7.sp, lineHeight = 7.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            softWrap = false
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("annual-overview")
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.height(2.dp))
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                "全年共训练 ${overview.totalTrainingDays} 天",
                modifier = Modifier.weight(1f).testTag("annual-training-total"),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                AnnualHeadlineStat(
                    label = "出勤率",
                    value = overview.attendanceRate?.let {
                        String.format(Locale.ROOT, "%.1f%%", it * 100f)
                    } ?: "—",
                    modifier = Modifier.testTag("annual-attendance-rate")
                )
                AnnualHeadlineStat(
                    label = "月均训练",
                    value = overview.monthlyAverageTrainingDays?.let {
                        String.format(Locale.ROOT, "%.1f 天", it)
                    } ?: "—",
                    modifier = Modifier.testTag("annual-monthly-average")
                )
            }
        }
        val bothNote = if (overview.daysWithBoth > 0) "，其中 ${overview.daysWithBoth} 天同时有力量和氧" else ""
        Text(
            "力量 ${overview.strengthDays} 天 · 有氧 ${overview.aerobicDays} 天 · 休息 ${overview.restDays} 天$bothNote",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        repeat(4) { overviewRow ->
            Row(
                Modifier.fillMaxWidth().testTag("annual-overview-row-$overviewRow"),
                horizontalArrangement = Arrangement.spacedBy(7.dp)
            ) {
                repeat(3) { column ->
                    val month = overview.months[overviewRow * 3 + column]
                    AnnualMonthCard(
                        month = month,
                        today = today,
                        digitLayouts = digitLayouts,
                        todayBoldLayout = todayBoldLayout,
                        modifier = Modifier.weight(1f),
                        onClick = { if (onSelectYear) onPickMonth(month.month) else onPickMonth(month.month) }
                    )
                }
            }
        }
        AnnualLegend()
        Text(
            if (overview.totalTrainingDays == 0 && overview.restDays == 0) {
                "$year 年没有训练或休息记录；空白日期不表示训练。"
            } else {
                "实心圆角格为力量训练，圆形格为有氧，空心格为休息日（含自定义休息日，以及今天及以前没有记录的日子）；颜色保留当天模板或休息色。未来日期空白不代表训练，而是尚未到来。"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Text(
            "左右滑动可切换相邻年份；也可用上方按钮。点月份可回到该月查看每日训练。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
        Spacer(Modifier.height(24.dp))
    }
}

/** 年度总览标题右侧的小统计：上方说明文字、下方加粗数值。 */
@Composable
private fun AnnualHeadlineStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier,
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(1.dp)
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

/** 一个日期格在绘制阶段需要的全部颜色与状态（组合阶段算一次，Canvas 每帧只画不算）。 */
private data class AnnualDayPaint(
    val number: Int,
    val kind: AnnualDayKind,
    val fill: Color?,
    val restColor: Color,
    val dotColor: Color,
    val textColor: Color,
    val isToday: Boolean
)

@Composable
private fun AnnualMonthCard(
    month: AnnualMonth,
    today: LocalDate,
    digitLayouts: Map<Int, TextLayoutResult>,
    todayBoldLayout: TextLayoutResult,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val days = month.cells.filterNotNull()
    val strength = days.count { it.kind == AnnualDayKind.STRENGTH || it.kind == AnnualDayKind.STRENGTH_AND_AEROBIC }
    val aerobic = days.count { it.kind == AnnualDayKind.AEROBIC || it.kind == AnnualDayKind.STRENGTH_AND_AEROBIC }
    val rest = days.count { it.kind == AnnualDayKind.REST }
    val description = "${month.month}月，力量 $strength 天，有氧 $aerobic 天，休息 $rest 天，点击查看该月"
    val scheme = MaterialTheme.colorScheme
    val defaultStrength = colorFromHex(CalendarDayColor.DEFAULT_STRENGTH)
    val defaultAerobic = colorFromHex(CalendarDayColor.DEFAULT_AEROBIC)
    val cells = remember(month, today, scheme) {
        month.cells.map { day ->
            if (day == null) {
                null
            } else {
                val isToday = day.date == today
                val aerobicColor = day.secondaryColorHex.takeIf { it.isNotBlank() }
                    ?.let { colorFromHex(it, defaultAerobic) } ?: defaultAerobic
                val fill = when (day.kind) {
                    AnnualDayKind.STRENGTH, AnnualDayKind.STRENGTH_AND_AEROBIC ->
                        day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, defaultStrength) } ?: defaultStrength
                    AnnualDayKind.AEROBIC ->
                        day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, defaultAerobic) } ?: defaultAerobic
                    AnnualDayKind.REST, AnnualDayKind.EMPTY -> null
                }
                val restColor = day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, scheme.tertiary) }
                    ?: scheme.tertiary
                val textColor = when (day.kind) {
                    AnnualDayKind.STRENGTH, AnnualDayKind.AEROBIC, AnnualDayKind.STRENGTH_AND_AEROBIC ->
                        if ((fill ?: defaultStrength).luminance() > .52f) Color(0xFF172033) else Color.White
                    AnnualDayKind.REST -> scheme.onSurface
                    AnnualDayKind.EMPTY ->
                        if (isToday) scheme.primary else scheme.onSurfaceVariant.copy(alpha = .55f)
                }
                AnnualDayPaint(
                    number = day.date.dayOfMonth,
                    kind = day.kind,
                    fill = fill,
                    restColor = restColor,
                    dotColor = aerobicColor,
                    textColor = textColor,
                    isToday = isToday
                )
            }
        }
    }
    val todayBorder = scheme.primary
    Surface(
        modifier = modifier
            .testTag("annual-month-${month.month}")
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) Color(0xFF222225) else Color.White,
        tonalElevation = 0.dp
    ) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
            Text(
                "${month.month}月",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(start = 2.dp, bottom = 2.dp)
            )
            Row(Modifier.fillMaxWidth()) {
                listOf("日", "一", "二", "三", "四", "五", "六").forEach { weekday ->
                    Text(
                        weekday,
                        Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        fontSize = 7.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
            val weeks = (cells.size + 6) / 7
            Canvas(Modifier.fillMaxWidth().height(18.dp * weeks)) {
                val cellW = size.width / 7f
                val pad = 1.dp.toPx()
                val rowH = 18.dp.toPx()
                val boxH = 16.dp.toPx()
                val radius3 = CornerRadius(3.dp.toPx(), 3.dp.toPx())
                val stroke1 = 1.dp.toPx()
                val strokeToday = 1.5.dp.toPx()
                val dotRadius = 1.5.dp.toPx()
                cells.forEachIndexed { index, cell ->
                    if (cell == null) return@forEachIndexed
                    val col = index % 7
                    val row = index / 7
                    val left = col * cellW + pad
                    val top = row * rowH + pad
                    val width = cellW - pad * 2f
                    val center = Offset(left + width / 2f, top + boxH / 2f)
                    val shapeRadius = if (cell.kind == AnnualDayKind.AEROBIC) {
                        CornerRadius(minOf(width, boxH) / 2f, minOf(width, boxH) / 2f)
                    } else {
                        radius3
                    }
                    when (cell.kind) {
                        AnnualDayKind.STRENGTH, AnnualDayKind.STRENGTH_AND_AEROBIC, AnnualDayKind.AEROBIC ->
                            drawRoundRect(
                                color = cell.fill ?: defaultStrength,
                                topLeft = Offset(left, top),
                                size = Size(width, boxH),
                                cornerRadius = shapeRadius
                            )
                        AnnualDayKind.REST -> {
                            drawRoundRect(
                                color = cell.restColor.copy(alpha = .12f),
                                topLeft = Offset(left, top),
                                size = Size(width, boxH),
                                cornerRadius = radius3
                            )
                            drawRoundRect(
                                color = cell.restColor,
                                topLeft = Offset(left + stroke1 / 2f, top + stroke1 / 2f),
                                size = Size(width - stroke1, boxH - stroke1),
                                cornerRadius = radius3,
                                style = Stroke(width = stroke1)
                            )
                        }
                        AnnualDayKind.EMPTY -> Unit
                    }
                    if (cell.isToday) {
                        drawRoundRect(
                            color = todayBorder,
                            topLeft = Offset(left + strokeToday / 2f, top + strokeToday / 2f),
                            size = Size(width - strokeToday, boxH - strokeToday),
                            cornerRadius = shapeRadius,
                            style = Stroke(width = strokeToday)
                        )
                    }
                    if (cell.kind == AnnualDayKind.STRENGTH_AND_AEROBIC) {
                        drawCircle(
                            color = cell.dotColor,
                            radius = dotRadius,
                            center = Offset(left + width - dotRadius, top + dotRadius)
                        )
                    }
                    val layout = if (cell.isToday) todayBoldLayout else digitLayouts.getValue(cell.number)
                    drawText(
                        textLayoutResult = layout,
                        color = cell.textColor,
                        topLeft = Offset(
                            center.x - layout.size.width / 2f,
                            center.y - layout.size.height / 2f
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun AnnualLegend() {
    val strengthColor = MaterialTheme.colorScheme.primary
    val restColor = MaterialTheme.colorScheme.tertiary
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(strengthColor, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text("力量", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                Spacer(Modifier.width(4.dp))
                Text("有氧", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).border(1.dp, restColor, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text("休息", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).border(1.5.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text("今天", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(2.dp)))
                Spacer(Modifier.width(4.dp))
                Text("未来", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}