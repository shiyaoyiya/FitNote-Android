package com.fitnote.app.ui

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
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
import com.fitnote.app.platform.createBackupShareIntent
import kotlinx.coroutines.delay
import java.time.LocalDate

private enum class BackupExportAction { FILE, INCREMENTAL, COPY, SHARE, DIRECTORY }

enum class ProfileSection { BACKUP, BODY, ANNIVERSARIES }

@Composable
fun ProfileScreen(vm: FitNoteViewModel, nav: NavController, initialSection: ProfileSection? = null) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val profile by vm.profile.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val records by vm.backupRecords.collectAsStateWithLifecycle()
    val directory by vm.backupDirectory.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var exportAction by remember { mutableStateOf<BackupExportAction?>(null) }
    var backupText by remember { mutableStateOf("") }
    var pendingTrainingCsvName by remember { mutableStateOf<String?>(null) }
    val backupRequester = remember { BringIntoViewRequester() }
    val bodyRequester = remember { BringIntoViewRequester() }
    val anniversaryRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(initialSection) {
        val requester = when (initialSection) {
            ProfileSection.BACKUP -> backupRequester
            ProfileSection.BODY -> bodyRequester
            ProfileSection.ANNIVERSARIES -> anniversaryRequester
            null -> null
        }
        if (requester != null) {
            delay(150)
            requester.bringIntoView()
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importPreview) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportTo(it) } }
    val incrementalExportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.exportTo(it, "incremental") }
    }
    val directoryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(vm::selectBackupDirectory) }
    val trainingCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportTrainingCsv(it) }
    }

    fun performExportAction(action: BackupExportAction) {
        when (action) {
            BackupExportAction.FILE -> exportLauncher.launch("fitnote-backup-${LocalDate.now()}.json")
            BackupExportAction.INCREMENTAL -> incrementalExportLauncher.launch("fitnote-incremental-${LocalDate.now()}.json")
            BackupExportAction.COPY -> vm.copyBackupToClipboard { result ->
                result.onSuccess { vm.reportMessage("完整备份 JSON 已复制到剪贴板") }
            }
            BackupExportAction.SHARE -> vm.prepareShareBackup { result ->
                result.onSuccess { uri ->
                    runCatching {
                        context.startActivity(Intent.createChooser(createBackupShareIntent(uri), "分享 FitNote 完整备份"))
                    }.onFailure { vm.reportMessage("无法打开系统分享：${it.message ?: "没有可用应用"}") }
                }
            }
            BackupExportAction.DIRECTORY -> vm.saveBackupToDirectory()
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        ScreenTitle("我的", "备份、身体数据与训练偏好")
        Panel(Modifier.fillMaxWidth()) {
            Text("使用说明", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("不联网也能阅读有效组、容量、训练状态、统计、备份与账号离线边界。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = { nav.navigate("guide") }) { Text("查看新手指引") }
        }
        Panel(Modifier.fillMaxWidth()) {
            Text("站内通知", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "查看模板审核、反馈回复、系统公告和云端备份下载消息；未登录时不会读取账号收件箱。",
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Button(
                onClick = { nav.navigate("notifications") { launchSingleTop = true } },
                modifier = Modifier.testTag("notification-inbox-entry")
            ) { Text("打开通知收件箱") }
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
        Panel(
            Modifier
                .fillMaxWidth()
                .bringIntoViewRequester(backupRequester)
                .testTag("profile-backup-section")
        ) {
            Text("兼容备份", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("版本 1.0 明文 JSON。导入先预览，覆盖或合并都只在一个事务中提交。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) }, Modifier.weight(1f)) { Text("导入备份") }
                OutlinedButton(onClick = { exportAction = BackupExportAction.FILE }, Modifier.weight(1f)) { Text("导出明文 JSON") }
            }
            OutlinedButton(
                onClick = { exportAction = BackupExportAction.INCREMENTAL },
                modifier = Modifier.fillMaxWidth().testTag("backup-export-incremental")
            ) { Text("导出增量备份") }
            Text("自动恢复点 ${records.count { it.success }} / 7 · 最近：${records.firstOrNull()?.let { java.text.DateFormat.getDateTimeInstance().format(it.generatedAt) } ?: "尚无"}", style = MaterialTheme.typography.bodySmall)
            if (records.any { !it.success }) TextButton(onClick = { vm.retryBackup(records.first { !it.success }.sessionKey) }) { Text("重试失败的自动备份") }
        }
        BackupDirectoryPanel(
            state = directory,
            busy = busy,
            onChooseDirectory = { directoryLauncher.launch(directory.treeUri?.let(Uri::parse)) },
            onRescan = vm::scanBackupDirectory,
            onSaveToDirectory = { exportAction = BackupExportAction.DIRECTORY },
            onPreview = vm::previewDirectoryBackup
        )
        BackupTextExchangePanel(
            text = backupText,
            busy = busy,
            onTextChange = { backupText = it },
            onCopy = { exportAction = BackupExportAction.COPY },
            onShare = { exportAction = BackupExportAction.SHARE },
            onPaste = {
                vm.pasteBackupFromClipboard { result ->
                    result.onSuccess { pasted ->
                        if (pasted == null) vm.reportMessage("剪贴板中没有可用文本")
                        else backupText = pasted
                    }
                }
            },
            onPreview = { vm.previewBackupText(backupText) }
        )
        TrainingExportPanel(
            busy = busy,
            onExportCsv = {
                vm.prepareTrainingCsvExport { fileName -> pendingTrainingCsvName = fileName }
            }
        )
        SettingsPanel(settings, vm)
        BodyDataPanel(
            vm,
            profile,
            weights,
            Modifier.bringIntoViewRequester(bodyRequester).testTag("profile-body-section")
        )
        PlanPanel(vm, templates, nav)
        AnniversaryPanel(
            vm,
            anniversaries,
            Modifier.bringIntoViewRequester(anniversaryRequester).testTag("profile-anniversary-section")
        )
        Spacer(Modifier.height(28.dp))
    }
    exportAction?.let { action ->
        val title = when (action) {
            BackupExportAction.FILE -> "导出包含个人数据的明文文件"
            BackupExportAction.INCREMENTAL -> "导出上次成功备份后的增量"
            BackupExportAction.COPY -> "复制包含个人数据的明文备份"
            BackupExportAction.SHARE -> "分享包含个人数据的明文备份"
            BackupExportAction.DIRECTORY -> "把明文备份保存到所选目录"
        }
        val detail = when (action) {
            BackupExportAction.FILE -> "兼容备份包含训练、身体资料与体重记录，不加密。请只保存到你信任的位置，并在分享前谨慎检查。"
            BackupExportAction.INCREMENTAL -> "增量备份只包含上次成功备份后新增或变更的日期，并记录基线时间与指纹。需要先完成一次完整备份；导入时始终按日期合并，同一天由文件覆盖，文件外日期保留。"
            BackupExportAction.COPY -> "完整备份 JSON 将明文写入系统剪贴板；较大备份会暂存为应用缓存文件并以内容 URI 提供读取。其他应用可能读取，请只粘贴到可信位置。"
            BackupExportAction.SHARE -> "应用会生成与文件导出相同的完整备份 JSON，并交给 Android 系统分享；文件不加密，请在发送前确认接收方。"
            BackupExportAction.DIRECTORY -> "完整备份 JSON 将明文写入当前所选目录。请确认该目录的访问权限和同步范围符合你的隐私要求。"
        }
        val confirm = when (action) {
            BackupExportAction.FILE -> "继续导出"
            BackupExportAction.INCREMENTAL -> "选择保存位置"
            BackupExportAction.COPY -> "复制明文 JSON"
            BackupExportAction.SHARE -> "继续分享"
            BackupExportAction.DIRECTORY -> "保存到目录"
        }
        AlertDialog(
            onDismissRequest = { exportAction = null },
            title = { Text(title) },
            text = { Text(detail) },
            confirmButton = {
                Button(onClick = {
                    exportAction = null
                    performExportAction(action)
                }) { Text(confirm) }
            },
            dismissButton = { TextButton(onClick = { exportAction = null }) { Text("取消") } }
        )
    }
    pendingTrainingCsvName?.let { fileName ->
        AlertDialog(
            onDismissRequest = { pendingTrainingCsvName = null },
            title = { Text("导出个人训练 CSV") },
            text = {
                Text(
                    "将最近 90 天的训练事实导出为明文 CSV（$fileName）。文件包含模板、动作、组数、容量和次数，可能涉及个人训练信息，请保存到你信任的位置。"
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingTrainingCsvName = null
                    trainingCsvLauncher.launch(fileName)
                }) { Text("选择保存位置") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTrainingCsvName = null }) { Text("取消") }
            }
        )
    }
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
private fun AnniversaryPanel(
    vm: FitNoteViewModel,
    anniversaries: List<com.fitnote.app.data.AnniversaryEntity>,
    modifier: Modifier = Modifier
) {
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var show by remember { mutableStateOf(true) }
    Panel(modifier.fillMaxWidth()) {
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
