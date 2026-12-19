package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.snapshotFlow
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.drop
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.WeightRecordEntity
import com.fitnote.app.domain.BodyProfileRules
import com.fitnote.app.domain.WeightCalendarDay
import com.fitnote.app.domain.WeightDayStatus
import com.fitnote.app.domain.WeightEntryRules
import com.fitnote.app.domain.WeightPoint
import java.math.BigDecimal
import java.time.LocalDate
import java.time.YearMonth

@Composable
internal fun HomeQuickWeightCard(
    vm: FitNoteViewModel,
    weights: List<WeightRecordEntity>,
    today: LocalDate = LocalDate.now(),
    onOpenBody: (() -> Unit)? = null
) {
    val todayKey = today.toString()
    val todayRecord = weights.firstOrNull { it.date == todayKey }
    var value by remember(todayKey) { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    Panel(Modifier.fillMaxWidth().testTag("home-weight-card")) {
        Text("快捷体重", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
        Text(
            todayRecord?.let { "今日已记录 ${weightInput(it.weightKg)} kg" } ?: "今天尚未记录体重",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.testTag("home-weight-today")
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = value,
                onValueChange = {
                    value = it
                    error = null
                },
                modifier = Modifier.weight(1f).testTag("home-weight-value"),
                label = { Text("今日体重 kg") },
                singleLine = true
            )
            Button(
                onClick = {
                    val parsed = value.toDoubleOrNull()?.takeIf { it.isFinite() } ?: Double.NaN
                    val errors = BodyProfileRules.validateWeight(todayKey, parsed, today)
                    error = errors.firstOrNull()?.message
                    if (errors.isEmpty()) {
                        vm.recordWeight(todayKey, parsed)
                        value = ""
                    }
                },
                modifier = Modifier.testTag("home-record-weight")
            ) {
                Text("记录")
            }
        }
        if (error != null) {
            Text(
                error!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("home-weight-error")
            )
        } else {
            Text(
                "这里与身体页写入同一条体重事实；再次记录会覆盖今天的值。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        if (onOpenBody != null) {
            TextButton(
                onClick = onOpenBody,
                modifier = Modifier.testTag("home-open-weight")
            ) { Text("打开身体数据") }
        }
    }
}

@Composable
internal fun WeightCalendarEntry(
    vm: FitNoteViewModel,
    weights: List<WeightRecordEntity>,
    today: LocalDate = LocalDate.now()
) {
    val points = remember(weights) { weightPoints(weights) }
    var selectedDate by remember(today) { mutableStateOf(today) }
    var newWeight by remember { mutableStateOf("") }
    var weightError by remember { mutableStateOf<String?>(null) }
    val todayMonth = remember(today) { YearMonth.from(today) }
    val calendarStart = remember { YearMonth.of(1900, 1) }
    fun monthIndex(month: YearMonth): Int = ChronoUnit.MONTHS.between(calendarStart, month).toInt()
    val pagerState = rememberPagerState(
        initialPage = monthIndex(todayMonth),
        pageCount = { monthIndex(todayMonth) + 1 }
    )
    val visibleMonth = calendarStart.plusMonths(pagerState.currentPage.toLong())
    val selected = remember(selectedDate, points, today) {
        WeightEntryRules.status(selectedDate, points, today)
    }

    fun selectDate(date: LocalDate) {
        if (date.isAfter(today)) return
        selectedDate = date
        newWeight = WeightEntryRules.status(date, points, today).weightKg?.let(::weightInput).orEmpty()
        weightError = null
    }

    // 切月后尽量保留同一天号；目标月没有该日时落到月末（与系统日历一致）。
    LaunchedEffect(pagerState, today) {
        var lastSettledPage = pagerState.settledPage
        snapshotFlow { pagerState.settledPage }.drop(1).collect { page ->
            if (page != lastSettledPage) {
                lastSettledPage = page
                val month = calendarStart.plusMonths(page.toLong())
                val day = selectedDate.dayOfMonth.coerceAtMost(month.lengthOfMonth())
                selectDate(month.atDay(day))
            }
        }
    }

    Text("补录或覆盖体重", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
    Text(
        "${visibleMonth.year} 年 ${visibleMonth.monthValue} 月",
        modifier = Modifier.fillMaxWidth().testTag("body-weight-calendar-month"),
        fontWeight = FontWeight.Bold,
        textAlign = TextAlign.Center
    )
    Text(
        "已选日期：$selectedDate · " +
            if (selected.status == WeightDayStatus.RECORDED) {
                "已有 ${weightInput(selected.weightKg ?: 0.0)} kg"
            } else {
                "尚无记录"
            },
        color = if (selected.status == WeightDayStatus.RECORDED) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
        fontWeight = FontWeight.SemiBold,
        style = MaterialTheme.typography.bodyMedium,
        modifier = Modifier.testTag("body-weight-selected-date")
    )
    HorizontalPager(
        state = pagerState,
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp * 6 + 6.dp * 5 + 26.dp)
            .testTag("body-weight-calendar-pager"),
        beyondViewportPageCount = 1
    ) { page ->
        WeightEntryMonthGrid(
            month = calendarStart.plusMonths(page.toLong()),
            records = points,
            today = today,
            selectedDate = selectedDate,
            onSelect = ::selectDate,
            onDelete = { date ->
                if (WeightEntryRules.status(date, points, today).status == WeightDayStatus.RECORDED) {
                    vm.deleteWeight(date.toString())
                    if (selectedDate == date) newWeight = ""
                    weightError = null
                }
            }
        )
    }
    Text(
        "● 已有记录  ○ 尚无记录  — 未来不可选。左右滑动日历切换月份；同日再次保存会覆盖当天值，长按已有记录的日期可删除该天体重。",
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.testTag("body-weight-calendar-legend")
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        OutlinedTextField(
            newWeight,
            {
                newWeight = it
                weightError = null
            },
            Modifier.weight(1f).testTag("body-weight-value"),
            label = { Text("${selectedDate} 体重 kg") },
            singleLine = true
        )
        TextButton(
            modifier = Modifier.testTag("body-record-weight"),
            onClick = {
                val value = newWeight.toDoubleOrNull()?.takeIf { it.isFinite() } ?: Double.NaN
                val errors = BodyProfileRules.validateWeight(selectedDate.toString(), value, today)
                weightError = errors.firstOrNull()?.message
                if (errors.isEmpty()) {
                    vm.recordWeight(selectedDate.toString(), value)
                    newWeight = ""
                }
            }
        ) {
            Text(if (selected.status == WeightDayStatus.RECORDED) "覆盖" else "记录")
        }
    }
    if (weightError != null) {
        Text(
            weightError!!,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.testTag("body-weight-error")
        )
    }
    if (weights.isNotEmpty()) {
        val normalized = points.sortedBy { it.date }
        Text(
            "已有 ${normalized.size} 条体重记录，最近 ${normalized.last().date} · " +
                "${weightInput(normalized.last().weightKg)} kg",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun WeightEntryMonthGrid(
    month: YearMonth,
    records: List<WeightPoint>,
    today: LocalDate,
    selectedDate: LocalDate,
    onSelect: (LocalDate) -> Unit,
    onDelete: (LocalDate) -> Unit
) {
    val days = remember(month, records, today) {
        WeightEntryRules.daysForMonth(month, records, today)
    }
    val byDate = remember(days) { days.associateBy { it.date } }
    val firstOffset = month.atDay(1).dayOfWeek.value - 1
    val rows = (firstOffset + month.lengthOfMonth() + 6) / 7
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("一", "二", "三", "四", "五", "六", "日").forEach { label ->
                Text(
                    label,
                    Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(7) { column ->
                    val dayNumber = row * 7 + column - firstOffset + 1
                    val day = if (dayNumber in 1..month.lengthOfMonth()) {
                        byDate[month.atDay(dayNumber)]
                    } else {
                        null
                    }
                    if (day != null) {
                        WeightEntryDayCell(
                            day = day,
                            selected = day.date == selectedDate,
                            modifier = Modifier.weight(1f),
                            onClick = { onSelect(day.date) },
                            onLongClick = { onDelete(day.date) }
                        )
                    } else {
                        Spacer(Modifier.weight(1f).height(54.dp))
                    }
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun WeightEntryDayCell(
    day: WeightCalendarDay,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val statusText = when (day.status) {
        WeightDayStatus.RECORDED -> "已有记录 ${weightInput(day.weightKg ?: 0.0)} kg"
        WeightDayStatus.MISSING -> "尚无记录"
        WeightDayStatus.FUTURE -> "未来日期，不可选择"
    }
    val background = when {
        selected -> colors.primary.copy(alpha = .24f)
        day.status == WeightDayStatus.RECORDED -> colors.primaryContainer.copy(alpha = .72f)
        day.status == WeightDayStatus.FUTURE -> colors.surfaceVariant.copy(alpha = .36f)
        else -> colors.surface
    }
    val border = if (selected) colors.primary else colors.outlineVariant
    Box(
        modifier
            .height(54.dp)
            .testTag("weight-calendar-day-${day.date}")
            .semantics {
                contentDescription = "${day.date}，$statusText" +
                    (if (selected) "，已选" else "") +
                    (if (day.status == WeightDayStatus.RECORDED) "，长按可删除" else "")
                if (!day.selectable) disabled()
            }
            .clip(RoundedCornerShape(12.dp))
            .background(background)
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(12.dp))
            .combinedClickable(enabled = day.selectable, onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = 2.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                day.date.dayOfMonth.toString(),
                fontSize = 12.sp,
                fontWeight = if (selected || day.status == WeightDayStatus.RECORDED) FontWeight.Bold else FontWeight.Normal,
                color = if (day.status == WeightDayStatus.FUTURE) colors.onSurfaceVariant.copy(alpha = .58f) else colors.onSurface
            )
            Text(
                when (day.status) {
                    WeightDayStatus.RECORDED -> "●"
                    WeightDayStatus.MISSING -> "○"
                    WeightDayStatus.FUTURE -> "—"
                },
                fontSize = 10.sp,
                color = when (day.status) {
                    WeightDayStatus.RECORDED -> colors.primary
                    WeightDayStatus.FUTURE -> colors.onSurfaceVariant.copy(alpha = .55f)
                    else -> colors.onSurfaceVariant
                }
            )
        }
    }
}

private fun weightPoints(weights: List<WeightRecordEntity>): List<WeightPoint> =
    weights.mapNotNull { record ->
        runCatching { LocalDate.parse(record.date) }.getOrNull()
            ?.takeIf { record.weightKg.isFinite() }
            ?.let { WeightPoint(it, record.weightKg) }
    }

private fun weightInput(value: Double): String =
    BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
