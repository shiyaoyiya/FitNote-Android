package com.fitnote.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.domain.TrainingRules
import java.time.LocalDate

@Composable
fun ProfileScreen(vm: FitNoteViewModel, nav: NavController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val records by vm.backupRecords.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var exportWarning by remember { mutableStateOf(false) }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importPreview) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportTo(it) } }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("我的", "备份、身体数据与训练偏好")
        Panel(Modifier.fillMaxWidth()) {
            Text("使用说明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("不联网也能阅读有效组、容量、训练状态、统计、备份与账号离线边界。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { nav.navigate("guide") }) { Text("查看新手指引") }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("模板广场", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "登录前后都可按名称、动作或标签发现公开模板并查看详情；浏览失败不会改动本地模板。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { nav.navigate("template-square") { launchSingleTop = true } },
                modifier = Modifier.testTag("template-square-entry")
            ) { Text("浏览模板广场") }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("兼容备份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("版本 1.0 明文 JSON。导入先预览，覆盖或合并都只在一个事务中提交。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.weight(1f)) { Text("导入备份") }
                OutlinedButton(onClick = { exportWarning = true }, Modifier.weight(1f)) { Text("导出明文 JSON") }
            }
            Text("自动恢复点 ${records.count { it.success }} / 7 · 最近：${records.firstOrNull()?.let { java.text.DateFormat.getDateTimeInstance().format(it.generatedAt) } ?: "尚无"}", style = MaterialTheme.typography.bodySmall)
            if (records.any { !it.success }) TextButton(onClick = { vm.retryBackup(records.first { !it.success }.sessionKey) }) { Text("重试失败的自动备份") }
        }
        SettingsPanel(settings, vm)
        BodyDataPanel(vm, profile, weights)
        PlanPanel(vm, templates, nav)
        AnniversaryPanel(vm, anniversaries)
        Spacer(Modifier.height(28.dp))
    }
    if (exportWarning) AlertDialog(onDismissRequest = { exportWarning = false }, title = { Text("导出包含个人数据的明文文件") }, text = { Text("兼容备份包含训练、身体资料与体重记录，不加密。请只保存到你信任的位置，并在分享前谨慎检查。") },
        confirmButton = { Button(onClick = { exportWarning = false; exportLauncher.launch("fitnote-backup-${LocalDate.now()}.json") }) { Text("继续导出") } },
        dismissButton = { TextButton(onClick = { exportWarning = false }) { Text("取消") } })
}

@Composable
private fun SettingsPanel(settings: ThemeSettings, vm: FitNoteViewModel) {
    Panel(Modifier.fillMaxWidth()) {
        Text("外观与录入", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("主题", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (v, label) ->
                FilterChip(settings.themeMode == v, { vm.updateSettings { it.copy(themeMode = v) } }, label = { Text(label) })
            }
        }
        Text("默认组间休息", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(45, 60, 90, 120, 180).forEach { seconds -> FilterChip(settings.defaultRestSeconds == seconds, { vm.updateSettings { it.copy(defaultRestSeconds = seconds) } }, label = { Text("$seconds 秒") }) }
        }
        Text("输入顺序", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(settings.entryOrder == "weightFirst", { vm.updateSettings { it.copy(entryOrder = "weightFirst") } }, label = { Text("重量 → 次数") })
            FilterChip(settings.entryOrder == "repsFirst", { vm.updateSettings { it.copy(entryOrder = "repsFirst") } }, label = { Text("次数 → 重量") })
        }
        SwitchRow("自动带入上一组输入", settings.autoFill) { v -> vm.updateSettings { it.copy(autoFill = v) } }
        SwitchRow("首页显示今日训练入口", settings.showTodayEntry) { v -> vm.updateSettings { it.copy(showTodayEntry = v) } }
        SwitchRow("减少动态效果时自动降低玻璃", settings.glassAutoDegrade) { v -> vm.updateSettings { it.copy(glassAutoDegrade = v) } }
        SwitchRow("气泡填充", settings.bubbleFill) { v -> vm.updateSettings { it.copy(bubbleFill = v) } }
        SwitchRow("液态玻璃", settings.liquidGlassEnabled) { v -> vm.updateSettings { it.copy(liquidGlassEnabled = v) } }
        Text("静默结束阈值", fontWeight = FontWeight.SemiBold)
        Text("超过该时间没有新录入会自动完成，默认 15 分钟。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrainingRules.ALLOWED_IDLE_MINUTES.forEach { minutes ->
                FilterChip(settings.idleMinutes == minutes, {
                    vm.updateSettings { it.copy(idleMinutes = minutes) }
                }, label = { Text("$minutes 分钟") }, modifier = Modifier.testTag("idle-minutes-$minutes"))
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); Switch(checked, onChange) }
}

@Composable
private fun PlanPanel(vm: FitNoteViewModel, templates: List<com.fitnote.app.data.TemplateEntity>, nav: NavController) {
    TrainingPlanEditorPanel(vm, templates, nav)
}

@Composable
private fun AnniversaryPanel(vm: FitNoteViewModel, anniversaries: List<com.fitnote.app.data.AnniversaryEntity>) {
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var show by remember { mutableStateOf(true) }
    Panel(Modifier.fillMaxWidth()) {
        Text("纪念日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        anniversaries.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(a.title, fontWeight = FontWeight.SemiBold); Text("${a.date} · ${if (a.showOnHome) "首页展示" else "仅此处保存"}", style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { vm.saveAnniversary(a.id, a.title, a.date, !a.showOnHome) }) { Text(if (a.showOnHome) "隐藏" else "展示") }
                TextButton(onClick = { vm.deleteAnniversary(a.id) }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            }
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("标题") }, singleLine = true)
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(date, { date = it }, Modifier.weight(1f), label = { Text("日期（含年份）") }, singleLine = true)
            Checkbox(show, { show = it }); Text("首页展示")
        }
        Button(onClick = { vm.saveAnniversary(null, title, date, show); title = "" }, Modifier.fillMaxWidth()) { Text("保存纪念日") }
    }
}
