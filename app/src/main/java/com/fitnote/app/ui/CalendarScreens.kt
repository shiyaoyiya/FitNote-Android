package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.SessionState
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

@Composable
fun HomeScreen(vm: FitNoteViewModel, nav: NavController) {
    val days by vm.days.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val backup by vm.backupRecords.collectAsStateWithLifecycle()
    val today = LocalDate.now().toString()
    val day = days.firstOrNull { it.date == today }
    val resolution = vm.resolve(today, day)
    val suggestedIndex = vm.suggestedTemplateIndex()
    val suggested = suggestedIndex?.let { templates.getOrNull(it) }
    val todayEntries = entries.count { it.date == today && !it.isPlaceholder }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle("今天", LocalDate.now().toString())
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Panel(Modifier.fillMaxWidth().clickable { nav.navigate("workout/$today") }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("今日训练", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                        Text(day?.let { d ->
                            if (d.isRestDay) listOf("休息日", d.restReason).filter { it.isNotBlank() }.joinToString(" · ")
                            else vm.dayTemplates.value.firstOrNull { it.date == d.date }?.let { snap ->
                                if (snap.isAerobic) "${snap.name} · ${formatNumber(snap.aerobicMinutes ?: 0.0)} 分钟" else snap.name
                            } ?: "自由训练"
                        } ?: suggested?.name ?: "选择一个模板开始",
                            style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        Text("${stateLabel(resolution.state)} · 已记录 $todayEntries 组", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    FilledTonalButton(onClick = { nav.navigate(if (suggestedIndex != null && day == null) "workout/$today" else "training") }) { Text(if (day == null) "开始" else "继续") }
                }
            }
            if (settings.showTodayEntry && suggested != null) {
                Panel(Modifier.fillMaxWidth().clickable { vm.applyTemplate(today, suggested.id) }) {
                    Text("分化建议", color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                    Text(suggested.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text("根据已有训练历史推断。点此应用到今天。")
                }
            }
            val upcoming = anniversaries.filter { it.showOnHome }.sortedBy { kotlin.math.abs(ChronoUnit.DAYS.between(LocalDate.now(), runCatching { LocalDate.parse(it.date) }.getOrNull() ?: LocalDate.now())) }
            if (upcoming.isNotEmpty()) {
                Text("纪念日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                upcoming.forEach { a ->
                    val d = runCatching { ChronoUnit.DAYS.between(LocalDate.now(), LocalDate.parse(a.date)).toInt() }.getOrDefault(0)
                    Panel(Modifier.fillMaxWidth()) {
                        Row { Text(a.title, Modifier.weight(1f), fontWeight = FontWeight.SemiBold); Text(if (d > 0) "还有 $d 天" else if (d < 0) "已过 ${-d} 天" else "就是今天") }
                    }
                }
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
    var yearMode by remember { mutableStateOf(false) }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var year by remember { mutableIntStateOf(LocalDate.now().year) }
    Column(Modifier.fillMaxSize()) {
        ScreenTitle("训练日历", if (yearMode) "$year 年" else "${month.year} 年 ${month.monthValue} 月", action = {
            FilterChip(selected = yearMode, onClick = { yearMode = !yearMode }, label = { Text(if (yearMode) "月历" else "全年") })
        })
        if (yearMode) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { year-- }) { Text("上一年") }
                Text("$year", fontWeight = FontWeight.Bold)
                TextButton(onClick = { year++ }) { Text("下一年") }
            }
            AnnualOverview(year, days, snapshots, onPickMonth = { month = YearMonth.of(year, it); yearMode = false })
        } else {
            Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { month = month.minusMonths(1) }) { Text("上月") }
                TextButton(onClick = { month = YearMonth.now() }) { Text("回到本月") }
                TextButton(onClick = { month = month.plusMonths(1) }) { Text("下月") }
            }
            MonthGrid(month, days, snapshots) { date -> nav.navigate("day/$date") }
        }
    }
}

@Composable
private fun MonthGrid(month: YearMonth, days: List<DayEntity>, snapshots: List<DayTemplateEntity>, onPick: (String) -> Unit) {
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
                        val snap = snapMap[date.toString()]?.firstOrNull()
                        val color = when {
                            fact?.isRestDay == true -> MaterialTheme.colorScheme.tertiary
                            snap != null -> colorFromHex(snap.color)
                            fact != null -> colorFromHex(fact.color)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Surface(Modifier.weight(1f).height(52.dp).clickable { onPick(date.toString()) }, shape = RoundedCornerShape(15.dp),
                            color = color.copy(alpha = if (fact != null) .30f else .62f), tonalElevation = if (date == LocalDate.now()) 4.dp else 0.dp) {
                            Column(Modifier.padding(5.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.SpaceBetween) {
                                Text(dayNumber.toString(), fontSize = 13.sp, fontWeight = if (date == LocalDate.now()) FontWeight.Bold else FontWeight.Normal)
                                if (fact?.isRestDay == true) Text("休", fontSize = 10.sp, color = MaterialTheme.colorScheme.tertiary)
                                else if (snap != null) Text(snap.name.take(3), fontSize = 9.sp, maxLines = 1)
                            }
                        }
                    } else Spacer(Modifier.weight(1f).height(52.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("颜色代表当天保存的模板；休息日单独标记且不计入训练容量。", Modifier.padding(horizontal = 4.dp), color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun AnnualOverview(year: Int, days: List<DayEntity>, snapshots: List<DayTemplateEntity>, onPickMonth: (Int) -> Unit) {
    val dayMap = days.associateBy { it.date }
    val snapMap = snapshots.associateBy { it.date }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (1..12).forEach { m ->
            val ym = YearMonth.of(year, m)
            Row(Modifier.fillMaxWidth().clickable { onPickMonth(m) }.padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${m}月", Modifier.width(36.dp), style = MaterialTheme.typography.labelMedium)
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    repeat(ym.lengthOfMonth()) { index ->
                        val d = ym.atDay(index + 1).toString(); val f = dayMap[d]; val s = snapMap[d]
                        val c = when { f?.isRestDay == true -> MaterialTheme.colorScheme.tertiary; s != null -> colorFromHex(s.color); f != null -> colorFromHex(f.color); else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .55f) }
                        Box(Modifier.weight(1f).height(15.dp).background(c.copy(alpha = if (f != null) .8f else .35f), RoundedCornerShape(4.dp)))
                    }
                }
            }
        }
        val legend = snapshots.filter { it.date.startsWith("$year-") }.distinctBy { it.name to it.color }
        Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            legend.take(5).forEach { s -> Row(verticalAlignment = Alignment.CenterVertically) { Box(Modifier.size(10.dp).background(colorFromHex(s.color), CircleShape)); Spacer(Modifier.width(4.dp)); Text(s.name, style = MaterialTheme.typography.labelSmall) } }
        }
        Text("只显示实际存在的训练日与休息日；空白表示没有记录。", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(24.dp))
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
    val day = days.firstOrNull { it.date == date }
    val snaps = snapshots.filter { it.date == date }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ScreenTitle(date, day?.let { stateLabel(vm.resolve(date, it).state) } ?: "无记录", action = { TextButton(onClick = { nav.navigate("workout/$date") }) { Text("录入 / 编辑") } })
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (day?.isRestDay == true) Panel {
                Text("主动休息日", fontWeight = FontWeight.Bold)
                if (day.restReason.isNotBlank()) Text("休息理由：${day.restReason}")
                if (day.color.isNotBlank()) Text("颜色：${day.color}", style = MaterialTheme.typography.bodySmall)
                Text("不计入训练容量。")
            }
            if (day == null && snaps.isEmpty()) EmptyHint("这一天没有训练或休息记录。")
            snaps.forEach { snap ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(colorFromHex(snap.color), CircleShape)); Spacer(Modifier.width(8.dp))
                        Text(snap.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    if (snap.isAerobic) Text("有氧 · ${formatNumber(snap.aerobicMinutes ?: 0.0)} 分钟", color = MaterialTheme.colorScheme.primary)
                    val planned = dayActions.filter { it.date == date && it.templateId == snap.id }.sortedBy { it.position }
                    if (!snap.isAerobic && planned.isEmpty()) Text("没有记录动作", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    planned.forEach { plan ->
                        val action = actions.firstOrNull { it.id == plan.actionId }
                        val actionEntries = entries.filter { it.date == date && it.actionId == plan.actionId && !it.isPlaceholder }
                        Text(action?.name ?: "已归档动作", fontWeight = FontWeight.SemiBold)
                        if (actionEntries.isEmpty()) Text("尚未完成有效组（计划 ${plan.targetSets} 组）", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        actionEntries.forEachIndexed { i, entry ->
                            val ss = stages.filter { it.entryId == entry.id }
                            val type = runCatching { com.fitnote.app.domain.SetType.valueOf(entry.type) }.getOrDefault(com.fitnote.app.domain.SetType.NORMAL)
                            Text("第 ${i + 1} 组 · ${type.label} · " + ss.joinToString(" / ") { "${it.reps}次 × ${formatNumber(it.weightKg)}kg" })
                        }
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}
