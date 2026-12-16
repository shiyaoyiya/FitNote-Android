package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.AnnualDay
import com.fitnote.app.domain.AnnualDayKind
import com.fitnote.app.domain.AnnualMonth
import com.fitnote.app.domain.AnnualOverviewCalculator
import com.fitnote.app.domain.CalendarTrainingOverviewCalculator
import com.fitnote.app.domain.SessionState
import com.fitnote.app.domain.WeekVolumeSummary
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

@Composable
fun HomeScreen(vm: FitNoteViewModel, nav: NavController) {
    val days by vm.days.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val backup by vm.backupRecords.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    val todayDate = LocalDate.now()
    val today = todayDate.toString()
    val day = days.firstOrNull { it.date == today }
    val resolution = vm.resolve(today, day)
    val suggestedIndex = vm.suggestedTemplateIndex()
    val suggested = suggestedIndex?.let { templates.getOrNull(it) }
    val recommendation = rememberTrainingRecommendation(vm, entries, stages, actions, todayDate)
    val suggestionTemplate = suggested
        ?: recommendation.recommendedTemplateId?.let { id -> templates.firstOrNull { it.id == id && it.deletedAt == null } }
    val suggestionTitle = suggestionTemplate?.name ?: "暂无推荐"
    val suggestionReason = if (suggested != null) {
        "分化计划安排了今天的训练，可按该模板开始。"
    } else {
        recommendation.reason
    }
    val todayEntries = entries.count { it.date == today && !it.isPlaceholder }
    val startToday = {
        if (day == null && suggested != null) vm.applyTemplate(today, suggested.id)
        nav.navigate("workout/$today")
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("今天", today)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (settings.showTodayEntry) {
                Panel(Modifier.fillMaxWidth().testTag("home-today-training").clickable { startToday() }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("今日训练", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                        TextButton(
                            onClick = { vm.updateSettings { it.copy(showTodayEntry = false) } },
                            modifier = Modifier.testTag("home-hide-today")
                        ) { Text("关闭显示") }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(day?.let { d ->
                                if (d.isRestDay) listOf("休息日", d.restReason).filter { it.isNotBlank() }.joinToString(" · ")
                                else vm.dayTemplates.value.firstOrNull { it.date == d.date }?.let { snap ->
                                    if (snap.isAerobic) "${snap.name} · ${formatNumber(snap.aerobicMinutes ?: 0.0)} 分钟" else snap.name
                                } ?: "自由训练"
                            } ?: suggested?.name ?: "选择一个模板开始",
                                style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                            Text("${stateLabel(resolution.state)} · 已记录 $todayEntries 组", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        FilledTonalButton(onClick = startToday) { Text(if (day == null) "开始" else "继续") }
                    }
                }
            }
            HomeQuickWeightCard(
                vm,
                weights,
                todayDate,
                onOpenBody = { nav.navigate("profile-body") }
            )
            Panel(Modifier.fillMaxWidth().testTag("home-today-suggestion").clickable { nav.navigate("stats-suggestions") }) {
                Text("今日建议", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                Text(suggestionTitle, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                Text(suggestionReason, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text("由本机训练事实计算，不需要网络。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (suggestionTemplate != null) {
                    OutlinedButton(
                        onClick = { nav.navigate("template-preview/${suggestionTemplate.id}") },
                        modifier = Modifier.testTag("home-suggestion-template")
                    ) { Text("查看推荐模板") }
                } else {
                    OutlinedButton(
                        onClick = { nav.navigate("training-templates") },
                        modifier = Modifier.testTag("home-suggestion-manage-templates")
                    ) { Text("管理训练模板") }
                }
            }
            val upcoming = anniversaries.filter { it.showOnHome }.sortedBy { kotlin.math.abs(ChronoUnit.DAYS.between(todayDate, runCatching { LocalDate.parse(it.date) }.getOrNull() ?: todayDate)) }
            Text("纪念日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            if (upcoming.isEmpty()) {
                Panel(Modifier.fillMaxWidth().clickable { nav.navigate("profile") }) {
                    Text("还没有显示在首页的纪念日", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("到“我的”添加或显示纪念日。", color = MaterialTheme.colorScheme.primary)
                }
            } else {
                upcoming.forEach { a ->
                    val d = runCatching { ChronoUnit.DAYS.between(todayDate, LocalDate.parse(a.date)).toInt() }.getOrDefault(0)
                    Panel(Modifier.fillMaxWidth().testTag("home-anniversary-${a.id}").clickable { nav.navigate("profile-anniversaries") }) {
                        Row { Text(a.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text(if (d > 0) "还有 $d 天" else if (d < 0) "已过 ${-d} 天" else "就是今天") }
                    }
                }
            }
            Text("常用入口", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { nav.navigate("training-templates") },
                    modifier = Modifier.weight(1f).testTag("home-shortcut-templates")
                ) { Text("模板管理") }
                FilledTonalButton(
                    onClick = { nav.navigate("profile-backup") },
                    modifier = Modifier.weight(1f).testTag("home-shortcut-backup")
                ) { Text("备份恢复") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = { nav.navigate("stats") },
                    modifier = Modifier.weight(1f).testTag("home-shortcut-stats")
                ) { Text("统计概览") }
                FilledTonalButton(
                    onClick = { nav.navigate("actions") },
                    modifier = Modifier.weight(1f).testTag("home-shortcut-actions")
                ) { Text("动作管理") }
            }
            val failed = backup.firstOrNull { !it.success }
            if (failed != null) {
                Panel(Modifier.fillMaxWidth()) {
                    Text("自动备份失败：${failed.error ?: "未知错误"}")
                    Button(onClick = { vm.retryBackup(failed.sessionKey) }) { Text("重试备份") }
                }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
}

fun stateLabel(state: SessionState): String = when (state) {
    SessionState.TODO -> "待训练"; SessionState.ACTIVE -> "训练中"; SessionState.COMPLETED -> "已完成"; SessionState.REST -> "休息日"
}

@Composable
fun CalendarScreen(vm: FitNoteViewModel, nav: NavController) {
    val days by vm.days.collectAsStateWithLifecycle()
    val snapshots by vm.dayTemplates.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    var yearMode by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var year by remember { mutableIntStateOf(LocalDate.now().year) }
    var managedDate by remember { mutableStateOf<String?>(null) }
    val trainingOverview = remember(entries, stages, actions, days, snapshots) {
        CalendarTrainingOverviewCalculator.calculate(
            entries = entries,
            stages = stages,
            actions = actions,
            days = days,
            dayTemplates = snapshots,
            referenceDate = LocalDate.now()
        )
    }
    val moveYear: (Int) -> Unit = { delta -> year = (year + delta).coerceIn(1, 9998) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("训练日历", if (yearMode) "$year 年" else "${month.year} 年 ${month.monthValue} 月", action = {
            FilterChip(selected = yearMode, onClick = {
                if (yearMode) {
                    month = YearMonth.of(year, month.monthValue)
                    yearMode = false
                } else {
                    year = month.year
                    yearMode = true
                }
            }, label = { Text(if (yearMode) "月历" else "全年") })
        })
        if (yearMode) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(enabled = year > 1, onClick = { moveYear(-1) }) { Text("上一年") }
                Text("$year 年", fontWeight = FontWeight.Bold, modifier = Modifier.testTag("annual-year-label"))
                TextButton(enabled = year < 9998, onClick = { moveYear(1) }) { Text("下一年") }
            }
            AnnualOverview(
                year = year,
                days = days,
                snapshots = snapshots,
                entries = entries,
                stages = stages,
                actions = actions,
                onPickMonth = { month = YearMonth.of(year, it); yearMode = false },
                onChangeYear = moveYear
            )
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { month = month.minusMonths(1) }) { Text("上月") }
                TextButton(onClick = { month = YearMonth.now() }) { Text("回到本月") }
                TextButton(onClick = { month = month.plusMonths(1) }) { Text("下月") }
            }
            WeekVolumeCard(trainingOverview.currentWeek)
            val swipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
            Box(
                Modifier
                    .fillMaxWidth()
                    .testTag("calendar-month-pager")
                    .pointerInput(month, swipeThreshold) {
                        var horizontalDrag = 0f
                        detectHorizontalDragGestures(
                            onDragStart = { horizontalDrag = 0f },
                            onDragCancel = { horizontalDrag = 0f },
                            onHorizontalDrag = { _, dragAmount -> horizontalDrag += dragAmount },
                            onDragEnd = {
                                when {
                                    horizontalDrag <= -swipeThreshold -> month = month.plusMonths(1)
                                    horizontalDrag >= swipeThreshold -> month = month.minusMonths(1)
                                }
                                horizontalDrag = 0f
                            }
                        )
                    }
            ) {
                MonthGrid(
                    month = month,
                    days = days,
                    snapshots = snapshots,
                    dailyVolumeKg = trainingOverview.dailyVolumeKg,
                    onPick = { date -> nav.navigate("day/$date") },
                    onManage = { date -> managedDate = date }
                )
            }
        }
    }
    managedDate?.let { date ->
        DayTypeDialog(
            vm = vm,
            date = date,
            day = days.firstOrNull { it.date == date },
            aerobic = snapshots.firstOrNull { it.date == date && it.isAerobic },
            onDismiss = { managedDate = null }
        )
    }
}

@Composable
private fun WeekVolumeCard(summary: WeekVolumeSummary) {
    val differenceColor = when {
        summary.differenceKg > 0 -> MaterialTheme.colorScheme.primary
        summary.differenceKg < 0 -> MaterialTheme.colorScheme.error
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val signedDifference = when {
        summary.differenceKg > 0 -> "+${formatNumber(summary.differenceKg)} kg"
        else -> "${formatNumber(summary.differenceKg)} kg"
    }
    val percent = summary.percentChange?.let { value ->
        val signed = if (value > 0) "+${formatNumber(value)}%" else "${formatNumber(value)}%"
        "（$signed）"
    }.orEmpty()
    Panel(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .testTag("weekly-volume-card")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("本周容量", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                Text(
                    "${formatNumber(summary.currentWeekKg)} kg",
                    modifier = Modifier.testTag("weekly-current-volume"),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    "上周 ${formatNumber(summary.previousWeekKg)} kg",
                    modifier = Modifier.testTag("weekly-previous-volume"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    "较上周 $signedDifference$percent",
                    modifier = Modifier.testTag("weekly-volume-change"),
                    color = differenceColor,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
        Text(
            "${summary.start} 至 ${summary.endExclusive.minusDays(1)}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    days: List<DayEntity>,
    snapshots: List<DayTemplateEntity>,
    dailyVolumeKg: Map<String, Double>,
    onPick: (String) -> Unit,
    onManage: (String) -> Unit
) {
    val map = days.associateBy { it.date }
    val snapMap = snapshots.groupBy { it.date }
    val firstOffset = month.atDay(1).dayOfWeek.value - 1
    val total = firstOffset + month.lengthOfMonth()
    val rows = (total + 6) / 7
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth()) { listOf("一", "二", "三", "四", "五", "六", "日").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant) } }
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { col ->
                    val cell = row * 7 + col
                    val dayNumber = cell - firstOffset + 1
                    if (dayNumber in 1..month.lengthOfMonth()) {
                        val date = month.atDay(dayNumber)
                        val fact = map[date.toString()]
                        val dateSnapshots = snapMap[date.toString()].orEmpty()
                        val aerobic = dateSnapshots.firstOrNull { it.isAerobic }
                        val strength = dateSnapshots.firstOrNull { !it.isAerobic }
                        val isRest = fact?.isRestDay == true
                        val volume = dailyVolumeKg[date.toString()]?.takeUnless { isRest }
                        val volumeText = volume?.let { "${formatNumber(it)}kg" }
                        val color = when {
                            isRest -> colorFromHex(fact.color, MaterialTheme.colorScheme.tertiary)
                            strength != null -> colorFromHex(strength.color)
                            aerobic != null -> colorFromHex(aerobic.color)
                            fact != null -> colorFromHex(fact.color)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val label = when {
                            isRest -> "休"
                            strength != null && aerobic != null -> "力+有"
                            strength != null -> strength.name.take(3)
                            aerobic != null -> "有·${aerobic.name.take(2)}"
                            else -> ""
                        }
                        val description = when {
                            isRest -> listOf(
                                "休息日",
                                fact.restReason
                            ).filter { it.isNotBlank() }.joinToString(" ")
                            strength != null && aerobic != null -> "力量和有氧训练" +
                                (volume?.let { " 容量 ${formatNumber(it)} kg" } ?: "")
                            strength != null -> "力量训练 ${strength.name}" +
                                (volume?.let { " 容量 ${formatNumber(it)} kg" } ?: "")
                            volume != null -> "力量训练 容量 ${formatNumber(volume)} kg"
                            aerobic != null -> "有氧训练 ${aerobic.name} ${formatNumber(aerobic.aerobicMinutes ?: 0.0)} 分钟"
                            fact != null -> "有记录"
                            else -> "没有记录"
                        }
                        Surface(
                            Modifier.weight(1f).height(64.dp)
                                .testTag("calendar-day-$date")
                                .semantics { contentDescription = "$date $description" }
                                .combinedClickable(
                                    onClick = { onPick(date.toString()) },
                                    onLongClick = { onManage(date.toString()) }
                                ),
                            shape = RoundedCornerShape(15.dp),
                            color = color.copy(alpha = if (fact != null || dateSnapshots.isNotEmpty()) .30f else .62f),
                            tonalElevation = if (date == LocalDate.now()) 4.dp else 0.dp
                        ) {
                            Column(Modifier.padding(horizontal = 3.dp, vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        dayNumber.toString(),
                                        fontSize = 13.sp,
                                        fontWeight = if (date == LocalDate.now()) FontWeight.Bold else FontWeight.Normal
                                    )
                                    Spacer(Modifier.weight(1f))
                                    if (strength != null && aerobic != null) {
                                        Box(
                                            Modifier.size(5.dp).background(
                                                colorFromHex(aerobic.color, MaterialTheme.colorScheme.primary),
                                                CircleShape
                                            )
                                        )
                                    }
                                }
                                if (label.isNotBlank()) {
                                    Text(
                                        label,
                                        fontSize = 9.sp,
                                        maxLines = 1,
                                        color = if (isRest) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                if (volumeText != null) {
                                    Text(
                                        volumeText,
                                        modifier = Modifier.testTag("calendar-volume-${date}"),
                                        fontSize = 8.sp,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    } else Spacer(Modifier.weight(1f).height(64.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "“休”表示休息日，“有”表示有氧，“力+有”表示力量和有氧同日；长按日期可设置休息或有氧，二者都不计入力量容量或有效组。",
            Modifier.padding(horizontal = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun DayTypeDialog(
    vm: FitNoteViewModel,
    date: String,
    day: DayEntity?,
    aerobic: DayTemplateEntity?,
    onDismiss: () -> Unit
) {
    val opensAsAerobic = day?.isRestDay != true && aerobic != null
    var mode by remember(date) { mutableStateOf(if (opensAsAerobic) "aerobic" else "rest") }
    var restReason by remember(date) { mutableStateOf(day?.restReason.orEmpty()) }
    var aerobicName by remember(date) { mutableStateOf(aerobic?.name.orEmpty()) }
    var minutes by remember(date) { mutableStateOf(aerobic?.aerobicMinutes?.let { formatNumber(it) }.orEmpty()) }
    var color by remember(date) {
        mutableStateOf(
            if (opensAsAerobic) {
                aerobic.color
            } else {
                day?.takeIf { it.isRestDay }?.color?.takeIf { it.isNotBlank() } ?: "#F59E42"
            }
        )
    }
    var error by remember(date) { mutableStateOf<String?>(null) }
    val colors = listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8")
    val hasType = day?.isRestDay == true || aerobic != null
    val closeWith = { result: DayTypeResult ->
        if (result is DayTypeResult.Saved) onDismiss()
        if (result is DayTypeResult.Rejected) error = result.message
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            modifier = Modifier.fillMaxWidth().testTag("day-type-dialog"),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 6.dp
        ) {
            Column(
                Modifier.padding(18.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("管理日期类型", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(date, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    TextButton(onClick = onDismiss) { Text("关闭") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = mode == "rest",
                        onClick = {
                            mode = "rest"
                            color = day?.takeIf { it.isRestDay }?.color?.takeIf { it.isNotBlank() } ?: "#F59E42"
                            error = null
                        },
                        label = { Text("休息日") },
                        modifier = Modifier.testTag("day-type-choose-rest")
                    )
                    FilterChip(
                        selected = mode == "aerobic",
                        onClick = {
                            mode = "aerobic"
                            color = aerobic?.color ?: "#378BFF"
                            error = null
                        },
                        label = { Text("有氧") },
                        modifier = Modifier.testTag("day-type-choose-aerobic")
                    )
                }
                if (mode == "rest") {
                    OutlinedTextField(
                        value = restReason,
                        onValueChange = {
                            restReason = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("day-type-rest-reason"),
                        label = { Text("休息理由") },
                        singleLine = true
                    )
                    Text("休息日不会计入力量容量、有效组或力量基线。", style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(
                        value = aerobicName,
                        onValueChange = {
                            aerobicName = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("day-type-aerobic-name"),
                        label = { Text("有氧名称") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = {
                            minutes = it.take(8)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("day-type-aerobic-minutes"),
                        label = { Text("时长（分钟）") },
                        singleLine = true
                    )
                }
                Text("颜色", fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    colors.forEach { option ->
                        Box(
                            Modifier.size(34.dp)
                                .background(colorFromHex(option), CircleShape)
                                .selectable(
                                    selected = color.equals(option, ignoreCase = true),
                                    onClick = {
                                        color = option
                                        error = null
                                    },
                                    role = Role.RadioButton
                                )
                                .testTag("day-type-color-${option.removePrefix("#")}")
                                .semantics { contentDescription = "日期颜色 $option" },
                            contentAlignment = Alignment.Center
                        ) {
                            if (color.equals(option, ignoreCase = true)) Text("✓", color = Color.White)
                        }
                    }
                }
                error?.let {
                    Text(it, modifier = Modifier.testTag("day-type-error"), color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            if (mode == "rest") {
                                vm.saveRestDay(date, restReason, color, closeWith)
                            } else {
                                val value = minutes.trim().replace(',', '.').toDoubleOrNull()
                                if (value == null) {
                                    error = "请输入有效的有氧时长"
                                } else {
                                    vm.saveAerobicDay(date, aerobicName, value, color, closeWith)
                                }
                            }
                        },
                        modifier = Modifier.testTag(if (mode == "rest") "day-type-save-rest" else "day-type-save-aerobic")
                    ) {
                        Text(if (mode == "rest") "保存休息日" else "保存有氧")
                    }
                    OutlinedButton(
                        onClick = { vm.clearDayType(date, closeWith) },
                        enabled = hasType,
                        modifier = Modifier.testTag("day-type-clear")
                    ) {
                        Text("取消日期类型")
                    }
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
    onPickMonth: (Int) -> Unit,
    onChangeYear: (Int) -> Unit
) {
    val overview = remember(year, days, snapshots, entries, stages, actions) {
        AnnualOverviewCalculator.calculate(year, days, snapshots, entries, stages, actions)
    }
    val swipeThreshold = with(LocalDensity.current) { 72.dp.toPx() }
    Column(
        Modifier
            .fillMaxSize()
            .testTag("annual-overview")
            .pointerInput(year, swipeThreshold) {
                var horizontalDrag = 0f
                detectHorizontalDragGestures(
                    onDragStart = { horizontalDrag = 0f },
                    onHorizontalDrag = { _, dragAmount -> horizontalDrag += dragAmount },
                    onDragCancel = { horizontalDrag = 0f },
                    onDragEnd = {
                        if (abs(horizontalDrag) >= swipeThreshold) {
                            // A left swipe advances to the next year; a right swipe visits earlier years.
                            onChangeYear(if (horizontalDrag < 0f) 1 else -1)
                        }
                        horizontalDrag = 0f
                    }
                )
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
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
                        modifier = Modifier.weight(1f),
                        onClick = { onPickMonth(month.month) }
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
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AnnualDayCell(day: AnnualDay?, modifier: Modifier = Modifier) {
    if (day == null) {
        Box(modifier.height(16.dp))
        return
    }
    val scheme = MaterialTheme.colorScheme
    val aerobicColor = day.secondaryColorHex.takeIf { it.isNotBlank() }
        ?.let { colorFromHex(it, scheme.primary) } ?: scheme.primary
    val fill = when (day.kind) {
        AnnualDayKind.STRENGTH, AnnualDayKind.STRENGTH_AND_AEROBIC ->
            day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, scheme.primary) } ?: scheme.primary
        AnnualDayKind.AEROBIC ->
            day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, scheme.primary) } ?: scheme.primary
        AnnualDayKind.REST, AnnualDayKind.EMPTY -> null
    }
    val shape = if (day.kind == AnnualDayKind.AEROBIC) CircleShape else RoundedCornerShape(3.dp)
    val restColor = day.colorHex.takeIf { it.isNotBlank() }?.let { colorFromHex(it, scheme.tertiary) }
        ?: scheme.tertiary
    val textColor = when (day.kind) {
        AnnualDayKind.STRENGTH, AnnualDayKind.AEROBIC, AnnualDayKind.STRENGTH_AND_AEROBIC ->
            if ((fill ?: scheme.primary).luminance() > .52f) Color(0xFF172033) else Color.White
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
                    else -> Modifier.clip(shape).background(fill ?: scheme.primary)
                }
            ),
        contentAlignment = Alignment.Center
    ) {
        Text(day.date.dayOfMonth.toString(), fontSize = 7.sp, lineHeight = 7.sp, color = textColor, maxLines = 1)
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
    Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
        }
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(10.dp).background(strengthColor, RoundedCornerShape(2.dp)),
                    contentAlignment = Alignment.TopEnd
                ) {
                    Box(Modifier.size(3.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                }
                Spacer(Modifier.width(4.dp))
                Text("力量和氧同日", style = MaterialTheme.typography.labelSmall)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("无记录", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
fun DayDetailScreen(vm: FitNoteViewModel, nav: NavController, date: String) {
    val days by vm.days.collectAsStateWithLifecycle()
    val snapshots by vm.dayTemplates.collectAsStateWithLifecycle()
    val dayActions by vm.dayActions.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var showTextImport by remember(date) { mutableStateOf(false) }
    val day = days.firstOrNull { it.date == date }
    val snaps = snapshots.filter { it.date == date }
    val aerobic = snaps.firstOrNull { it.isAerobic }
    val hasStrength = snaps.any { !it.isAerobic }
    val detailSubtitle = when {
        day?.isRestDay == true -> "休息日"
        hasStrength && aerobic != null -> "力量和有氧训练"
        aerobic != null -> "有氧训练"
        else -> day?.let { stateLabel(vm.resolve(date, it).state) } ?: "无记录"
    }
    val hasCopyableFacts = entries.any { entry ->
        entry.date == date && !entry.isPlaceholder &&
            stages.any { it.entryId == entry.id && it.reps > 0 && it.weightKg.isFinite() }
    }
    if (showTextImport) {
        TrainingTextImportDialog(vm = vm, date = date, onDismiss = { showTextImport = false })
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).testTag("day-detail")) {
        ScreenTitle(date, detailSubtitle, action = { TextButton(onClick = { nav.navigate("workout/$date") }) { Text("录入 / 编辑") } })
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        vm.copyTrainingText(date) { text ->
                            if (text != null) clipboard.setText(AnnotatedString(text))
                        }
                    },
                    enabled = hasCopyableFacts,
                    modifier = Modifier.weight(1f).testTag("training-text-copy")
                ) { Text("复制训练文本") }
                Button(
                    onClick = { showTextImport = true },
                    modifier = Modifier.weight(1f).testTag("training-text-open-import")
                ) { Text("导入文本") }
            }
            if (day?.isRestDay == true) Panel {
                Text(
                    "主动休息日",
                    modifier = Modifier.testTag("day-type-rest-detail"),
                    fontWeight = FontWeight.Bold
                )
                if (day.restReason.isNotBlank()) Text(
                    "休息理由：${day.restReason}",
                    modifier = Modifier.testTag("day-type-rest-reason")
                )
                if (day.color.isNotBlank()) Text(
                    "颜色：${day.color}",
                    modifier = Modifier.testTag("day-type-rest-color"),
                    style = MaterialTheme.typography.bodySmall
                )
                Text("不计入训练容量。")
            }
            if (day == null && snaps.isEmpty()) EmptyHint("这一天没有训练或休息记录。")
            snaps.forEach { snap ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(colorFromHex(snap.color), CircleShape)); Spacer(Modifier.width(8.dp))
                        Text(snap.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    if (snap.isAerobic) Text(
                        "有氧 · ${formatNumber(snap.aerobicMinutes ?: 0.0)} 分钟",
                        modifier = Modifier.testTag("day-type-aerobic-detail"),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val allPlans = dayActions
                        .filter { it.date == date && it.templateId == snap.id }
                        .sortedBy { it.position }
                    val planned = allPlans.filter { it.included }
                    if (!snap.isAerobic && planned.isEmpty()) {
                        Text("当天当前没有计划动作", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    planned.forEach { plan ->
                        val action = actions.firstOrNull { it.id == plan.actionId }
                        val actionEntries = entries.filter { it.date == date && it.actionId == plan.actionId && !it.isPlaceholder }
                        Text(
                            action?.name ?: "已归档动作",
                            modifier = Modifier.testTag("day-plan-${plan.actionId}"),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (actionEntries.isEmpty()) Text("尚未完成有效组（计划 ${plan.targetSets} 组）", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        DayRecordLines(actionEntries, stages)
                    }
                    val removedHistory = allPlans.filterNot { it.included }.mapNotNull { plan ->
                        val actionEntries = entries.filter {
                            it.date == date && it.actionId == plan.actionId && !it.isPlaceholder
                        }
                        actionEntries.takeIf { it.isNotEmpty() }?.let { plan.actionId to actionEntries }
                    }
                    if (removedHistory.isNotEmpty()) {
                        Text("已移除动作的历史记录", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        removedHistory.forEach { (actionId, actionEntries) ->
                            val action = actions.firstOrNull { it.id == actionId }
                            Text(
                                "${action?.name ?: "已归档动作"}（已移除，仅保留历史）",
                                modifier = Modifier.testTag("day-removed-history-$actionId"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DayRecordLines(actionEntries, stages)
                        }
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun DayRecordLines(entries: List<EntryEntity>, stages: List<StageEntity>) {
    entries.forEachIndexed { index, entry ->
        val entryStages = stages.filter { it.entryId == entry.id }
        val type = runCatching { com.fitnote.app.domain.SetType.valueOf(entry.type) }
            .getOrDefault(com.fitnote.app.domain.SetType.NORMAL)
        Text(
            "第 ${index + 1} 组 · ${type.label} · " +
                entryStages.joinToString(" / ") { "${it.reps}次 × ${formatNumber(it.weightKg)}kg" }
        )
    }
}
