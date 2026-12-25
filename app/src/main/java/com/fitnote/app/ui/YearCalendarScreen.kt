package com.fitnote.app.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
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
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate
import java.time.YearMonth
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
    val scope = rememberCoroutineScope()
    val pickMonth: (Int) -> Unit = { picked ->
        val target = YearMonth.of(year, picked)
        nav.previousBackStackEntry?.savedStateHandle?.set(CALENDAR_TARGET_MONTH_KEY, target.toString())
        nav.popBackStack()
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
                beyondViewportPageCount = 1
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
                    Box(
                        Modifier
                            .size(44.dp)
                            .clip(CircleShape)
                            .clickable { nav.popBackStack() }
                            .testTag("year-back"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "返回月历",
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(24.dp)
                        )
                    }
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
    val overview = remember(year, days, snapshots, entries, stages, actions, templates) {
        AnnualOverviewCalculator.calculate(year, days, snapshots, entries, stages, actions, templates)
    }
    val today = remember { LocalDate.now() }
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("annual-overview")
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Spacer(Modifier.height(2.dp))
        Text(
            "全年共训练 ${overview.totalTrainingDays} 天",
            modifier = Modifier.testTag("annual-training-total"),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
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
                "实心圆角格为力量训练，圆形格为有氧，空心格为休息日；颜色保留当天模板或休息色。空白不代表训练。"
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

@Composable
private fun AnnualMonthCard(
    month: AnnualMonth,
    today: LocalDate,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val days = month.cells.filterNotNull()
    val strength = days.count { it.kind == AnnualDayKind.STRENGTH || it.kind == AnnualDayKind.STRENGTH_AND_AEROBIC }
    val aerobic = days.count { it.kind == AnnualDayKind.AEROBIC || it.kind == AnnualDayKind.STRENGTH_AND_AEROBIC }
    val rest = days.count { it.kind == AnnualDayKind.REST }
    val description = "${month.month}月，力量 $strength 天，有氧 $aerobic 天，休息 $rest 天，点击查看该月"
    Surface(
        modifier = modifier
            .testTag("annual-month-${month.month}")
            .semantics { contentDescription = description }
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .42f),
        tonalElevation = 1.dp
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
            month.cells.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth()) {
                    week.forEach { day ->
                        AnnualDayCell(
                            day = day,
                            today = today,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnualDayCell(day: AnnualDay?, today: LocalDate, modifier: Modifier = Modifier) {
    if (day == null) {
        Box(modifier.height(16.dp))
        return
    }
    val isToday = day.date == today
    val scheme = MaterialTheme.colorScheme
    val defaultStrength = colorFromHex(CalendarDayColor.DEFAULT_STRENGTH)
    val defaultAerobic = colorFromHex(CalendarDayColor.DEFAULT_AEROBIC)
    val aerobicColor = day.secondaryColorHex.takeIf { it.isNotBlank() }
        ?.let { colorFromHex(it, defaultAerobic) } ?: defaultAerobic
    val fill = when (day.kind) {
        AnnualDayKind.STRENGTH, AnnualDayKind.STRENGTH_AND_AEROBIC ->
            day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, defaultStrength) } ?: defaultStrength
        AnnualDayKind.AEROBIC ->
            day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, defaultAerobic) } ?: defaultAerobic
        AnnualDayKind.REST, AnnualDayKind.EMPTY -> null
    }
    val shape = if (day.kind == AnnualDayKind.AEROBIC) CircleShape else RoundedCornerShape(3.dp)
    val restColor = day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, scheme.tertiary) }
        ?: scheme.tertiary
    val textColor = when (day.kind) {
        AnnualDayKind.STRENGTH, AnnualDayKind.AEROBIC, AnnualDayKind.STRENGTH_AND_AEROBIC ->
            if ((fill ?: defaultStrength).luminance() > .52f) Color(0xFF172033) else Color.White
        AnnualDayKind.REST -> scheme.onSurface
        AnnualDayKind.EMPTY -> scheme.onSurfaceVariant.copy(alpha = .55f)
    }
    Box(
        modifier = modifier
            .padding(1.dp)
            .height(16.dp)
            .then(
                when (day.kind) {
                    AnnualDayKind.REST -> Modifier
                        .background(restColor.copy(alpha = .12f), RoundedCornerShape(3.dp))
                        .border(1.dp, restColor, RoundedCornerShape(3.dp))
                    AnnualDayKind.EMPTY -> Modifier
                    else -> Modifier.clip(shape).background(fill ?: defaultStrength)
                }
            )
            .then(
                if (isToday) Modifier.border(1.5.dp, MaterialTheme.colorScheme.primary, shape) else Modifier
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(
            day.date.dayOfMonth.toString(),
            fontSize = 7.sp,
            lineHeight = 7.sp,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Normal,
            color = if (isToday && day.kind == AnnualDayKind.EMPTY) MaterialTheme.colorScheme.primary else textColor,
            maxLines = 1
        )
        if (day.kind == AnnualDayKind.STRENGTH_AND_AEROBIC) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .size(3.dp)
                    .background(aerobicColor, CircleShape)
            )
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
                Text("无记录", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}