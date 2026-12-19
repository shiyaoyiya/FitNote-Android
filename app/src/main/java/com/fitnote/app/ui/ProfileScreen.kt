package com.fitnote.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.domain.TrainingRestRules
import com.fitnote.app.domain.TrainingRules
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassToggle
import java.time.LocalDate

/** 二级页面统一顶部：左侧返回箭头 + 居中标题（不显示底栏与主顶栏）。 */
@Composable
internal fun ProfileBackHeader(title: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp)) {
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .size(44.dp)
                .clip(CircleShape)
                .clickable(onClick = onBack)
                .testTag("secondary-back"),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = "返回",
                tint = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.size(24.dp)
            )
        }
        Text(
            title,
            Modifier.align(Alignment.Center),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
fun BodyDataScreen(vm: FitNoteViewModel, nav: NavController) {
    val profile by vm.profile.collectAsStateWithLifecycle()
    val weights by vm.weights.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("身体数据") { nav.popBackStack() }
        Column(Modifier.padding(horizontal = 16.dp)) {
            BodyDataPanel(vm, profile, weights, Modifier.fillMaxWidth().testTag("profile-body-section"))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun AnniversariesScreen(vm: FitNoteViewModel, nav: NavController) {
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("纪念日") { nav.popBackStack() }
        Column(Modifier.padding(horizontal = 16.dp)) {
            AnniversaryPanel(vm, anniversaries, Modifier.fillMaxWidth().testTag("profile-anniversary-section"))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun TrainingPlanScreen(vm: FitNoteViewModel, nav: NavController) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("分化计划") { nav.popBackStack() }
        Column(Modifier.padding(horizontal = 16.dp)) {
            TrainingPlanEditorPanel(vm, templates, nav)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SettingsScreen(vm: FitNoteViewModel, nav: NavController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var pendingTrainingCsvName by remember { mutableStateOf<String?>(null) }
    val trainingCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportTrainingCsv(it) }
    }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("训练偏好与导出") { nav.popBackStack() }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsPanel(settings, vm)
            TrainingExportPanel(
                busy = busy,
                onExportCsv = {
                    vm.prepareTrainingCsvExport { fileName -> pendingTrainingCsvName = fileName }
                }
            )
            Spacer(Modifier.height(24.dp))
        }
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
internal fun SettingsPanel(settings: ThemeSettings, vm: FitNoteViewModel) {
    Panel(Modifier.fillMaxWidth()) {
        Text("外观与录入", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text("主题", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (v, label) ->
                FilterChip(settings.themeMode == v, { vm.updateSettings { it.copy(themeMode = v) } }, label = { Text(label) })
            }
        }
        Text("组间休息", fontWeight = FontWeight.SemiBold)
        SwitchRow("输入数据并确认后自动唤起计时器", settings.autoStartRest) { v ->
            vm.updateSettings { it.copy(autoStartRest = v) }
        }
        Text("默认休息时长", fontWeight = FontWeight.SemiBold)
        Text("按动作所属部位自动选择，可在此调整。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        RestPreferenceGroup(
            label = "胸 / 背 / 腿",
            seconds = settings.chestBackLegRestSeconds,
            tagPrefix = "rest-chest-back-leg"
        ) { seconds -> vm.updateSettings { it.copy(chestBackLegRestSeconds = seconds) } }
        RestPreferenceGroup(
            label = "肩 / 手臂",
            seconds = settings.shoulderArmRestSeconds,
            tagPrefix = "rest-shoulder-arm"
        ) { seconds -> vm.updateSettings { it.copy(shoulderArmRestSeconds = seconds) } }
        RestPreferenceGroup(
            label = "腹部",
            seconds = settings.absRestSeconds,
            tagPrefix = "rest-abs"
        ) { seconds -> vm.updateSettings { it.copy(absRestSeconds = seconds) } }
        Text("输入顺序", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(settings.entryOrder == "weightFirst", { vm.updateSettings { it.copy(entryOrder = "weightFirst") } }, label = { Text("重量 → 次数") })
            FilterChip(settings.entryOrder == "repsFirst", { vm.updateSettings { it.copy(entryOrder = "repsFirst") } }, label = { Text("次数 → 重量") })
        }
        SwitchRow("自动带入上一组输入", settings.autoFill) { v -> vm.updateSettings { it.copy(autoFill = v) } }
        SwitchRow("气泡填充", settings.bubbleFill) { v -> vm.updateSettings { it.copy(bubbleFill = v) } }
        Text("静默结束阈值", fontWeight = FontWeight.SemiBold)
        Text("自由训练（未绑定计划动作）超过该时间没有新录入会自动完成，默认 15 分钟；计划动作未练满时不会自动完成。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun RestPreferenceGroup(
    label: String,
    seconds: Int,
    tagPrefix: String,
    onChange: (Int) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, Modifier.weight(1f), fontWeight = FontWeight.Medium)
            Text(
                TrainingRestRules.formatMinutes(seconds),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("$tagPrefix-value")
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TrainingRestRules.GROUP_CHOICES_SECONDS.forEach { choice ->
                FilterChip(
                    selected = seconds == choice,
                    onClick = { onChange(choice) },
                    label = { Text(TrainingRestRules.formatMinutes(choice)) },
                    modifier = Modifier.testTag("$tagPrefix-$choice")
                )
            }
        }
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) { Text(label, Modifier.weight(1f)); LiquidGlassToggle(checked, onChange) }
}

@Composable
internal fun AnniversaryPanel(
    vm: FitNoteViewModel,
    anniversaries: List<com.fitnote.app.data.AnniversaryEntity>,
    modifier: Modifier = Modifier
) {
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf(LocalDate.now().toString()) }
    var pendingDelete by remember {
        mutableStateOf<com.fitnote.app.data.AnniversaryEntity?>(null)
    }
    Panel(modifier) {
        Text("纪念日", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        anniversaries.forEach { a ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { Text(a.title, fontWeight = FontWeight.SemiBold); Text(a.date, style = MaterialTheme.typography.bodySmall) }
                TextButton(onClick = { pendingDelete = a }) { Text("删除", color = MaterialTheme.colorScheme.error) }
            }
        }
        OutlinedTextField(title, { title = it }, Modifier.fillMaxWidth(), label = { Text("标题") }, singleLine = true)
        OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), label = { Text("日期（含年份）") }, singleLine = true)
        LiquidGlassButton(
            text = "保存纪念日",
            onClick = { vm.saveAnniversary(null, title, date, true); title = "" },
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.fillMaxWidth()
        )
    }
    pendingDelete?.let { target ->
        AnniversaryDeleteConfirmDialog(
            title = target.title,
            onDismiss = { pendingDelete = null },
            onConfirm = {
                pendingDelete = null
                vm.deleteAnniversary(target.id)
            }
        )
    }
}