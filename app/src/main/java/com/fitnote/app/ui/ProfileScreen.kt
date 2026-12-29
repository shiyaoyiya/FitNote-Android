package com.fitnote.app.ui

import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.domain.ActionRecordMode
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.domain.TrainingRestRules
import com.fitnote.app.domain.TrainingRules
import com.fitnote.app.domain.resolvedRecordMode
import com.fitnote.app.ui.components.LocalBottomContentInset
import androidx.compose.ui.semantics.Role
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalContainerTransformBack
import kotlinx.coroutines.delay
import java.time.LocalDate
import kotlin.math.roundToInt

/** 二级页面统一顶部：左侧返回箭头 + 居中标题（不显示底栏与主顶栏）。 */
@Composable
internal fun ProfileBackHeader(title: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(52.dp).padding(horizontal = 6.dp)) {
        GlassBackButton(
            onClick = onBack,
            modifier = Modifier.align(Alignment.CenterStart).testTag("secondary-back")
        )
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
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val back: () -> Unit = LocalContainerTransformBack.current ?: { nav.popBackStack() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("身体数据", back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            BodyDataPanel(vm, profile, weights, Modifier.fillMaxWidth().testTag("profile-body-section"))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun AnniversariesScreen(vm: FitNoteViewModel, nav: NavController) {
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val back: () -> Unit = LocalContainerTransformBack.current ?: { nav.popBackStack() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("纪念日", back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            AnniversaryPanel(vm, anniversaries, Modifier.fillMaxWidth().testTag("profile-anniversary-section"))
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun TrainingPlanScreen(vm: FitNoteViewModel, nav: NavController) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val back: () -> Unit = LocalContainerTransformBack.current ?: { nav.popBackStack() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("分化计划", back)
        Column(Modifier.padding(horizontal = 16.dp)) {
            TrainingPlanEditorPanel(vm, templates, nav)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
fun SettingsScreen(vm: FitNoteViewModel, nav: NavController) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val back: () -> Unit = LocalContainerTransformBack.current ?: { nav.popBackStack() }
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(bottom = LocalBottomContentInset.current)
    ) {
        ProfileBackHeader("训练偏好与设置", back)
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SettingsPanel(settings, vm)
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
internal fun SettingsPanel(settings: ThemeSettings, vm: FitNoteViewModel) {
    val context = LocalContext.current
    val actions by vm.actions.collectAsStateWithLifecycle()
    val sideSplitCount = actions.count { it.deletedAt == null && it.resolvedRecordMode() == ActionRecordMode.SIDE_SPLIT }
    // 离开设置页时停掉仍在播放的试听音效。
    DisposableEffect(Unit) { onDispose { com.fitnote.app.platform.RestAlertSoundPlayer.stop() } }
    val colors = MaterialTheme.colorScheme
    val themeSwitcher = LocalThemeModeSwitcher.current
    SettingsSection("外观", Modifier.testTag("settings-section-appearance")) {
        Text("主题", fontWeight = FontWeight.SemiBold)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("system" to "跟随系统", "light" to "浅色", "dark" to "深色").forEach { (v, label) ->
                var tapOrigin by remember { mutableStateOf(Offset.Zero) }
                Box(Modifier.onTapOrigin { tapOrigin = it }) {
                    LiquidGlassFilterChip(settings.themeMode == v, {
                        val switcher = themeSwitcher
                        if (switcher != null) {
                            switcher.requestThemeMode(v, tapOrigin)
                        } else {
                            vm.updateSettings { it.copy(themeMode = v) }
                        }
                    }, label = label, role = Role.RadioButton)
                }
            }
        }
    }
    SettingsSection("组间休息", Modifier.testTag("settings-section-rest")) {
        SwitchRow("输入数据并确认后自动唤起计时器", settings.autoStartRest) { v ->
            vm.updateSettings { it.copy(autoStartRest = v) }
        }
        Text("休息时长", fontWeight = FontWeight.SemiBold)
        Text(
            "默认休息时长用于手动开始休息；其余按动作所属部位自动选择。全部使用滑杆调整，步进 5 秒。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        RestSliderPreference(
            label = "默认休息时长",
            seconds = settings.defaultRestSeconds,
            tagPrefix = "rest-default",
            range = 15..300
        ) { seconds -> vm.updateSettings { it.copy(defaultRestSeconds = seconds) } }
        RestSliderPreference(
            label = "胸 / 背 / 腿",
            seconds = settings.chestBackLegRestSeconds,
            tagPrefix = "rest-chest-back-leg",
            range = 15..300
        ) { seconds -> vm.updateSettings { it.copy(chestBackLegRestSeconds = seconds) } }
        RestSliderPreference(
            label = "肩 / 手臂",
            seconds = settings.shoulderArmRestSeconds,
            tagPrefix = "rest-shoulder-arm",
            range = 15..300
        ) { seconds -> vm.updateSettings { it.copy(shoulderArmRestSeconds = seconds) } }
        RestSliderPreference(
            label = "腹部",
            seconds = settings.absRestSeconds,
            tagPrefix = "rest-abs",
            range = 15..300
        ) { seconds -> vm.updateSettings { it.copy(absRestSeconds = seconds) } }
    }
    SettingsSection("休息结束提示音", Modifier.testTag("settings-section-timer-sound")) {
        Text(
            "到点按媒体音量播放（戴耳机听歌时也能听到），不暂停正在播放的音乐；仍会震动提醒。关掉系统静音也不影响媒体音量播放。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        val currentSound = com.fitnote.app.domain.TimerSound.fromKey(settings.timerSound)
        com.fitnote.app.domain.TimerSound.entries.forEach { sound ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LiquidGlassFilterChip(
                    selected = currentSound == sound,
                    onClick = { vm.updateSettings { it.copy(timerSound = sound.key) } },
                    label = sound.label,
                    role = Role.RadioButton,
                    modifier = Modifier.testTag("timer-sound-${sound.key}")
                )
                Spacer(Modifier.weight(1f))
                if (sound == com.fitnote.app.domain.TimerSound.VIBRATE_ONLY) {
                    Text("只震动、不响", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                } else {
                    TextButton(
                        onClick = { com.fitnote.app.platform.RestAlertSoundPlayer.play(context, sound) },
                        modifier = Modifier.testTag("timer-sound-preview-${sound.key}")
                    ) { Text("试听") }
                }
            }
        }
    }
    SettingsSection("单边休息", Modifier.testTag("settings-section-unilateral")) {
        Text(
            "仅对动作库里设为「单侧间歇」的动作生效：训练时该动作左右各记一组，换侧按这里设定的时长休息；单侧计重和常规动作照常使用常规组间休息。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        RestSliderPreference(
            label = "单边休息时长",
            seconds = settings.sideRestSeconds,
            tagPrefix = "rest-side",
            range = 15..120
        ) { seconds -> vm.updateSettings { it.copy(sideRestSeconds = seconds) } }
        Text(
            "当前有 $sideSplitCount 个「单侧间歇」动作",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.testTag("settings-side-split-count")
        )
    }
    SettingsSection("输入与填充", Modifier.testTag("settings-section-input")) {
        Text("输入顺序", fontWeight = FontWeight.SemiBold)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            LiquidGlassFilterChip(settings.entryOrder == "weightFirst", { vm.updateSettings { it.copy(entryOrder = "weightFirst") } }, label = "重量 → 次数", role = Role.RadioButton)
            LiquidGlassFilterChip(settings.entryOrder == "repsFirst", { vm.updateSettings { it.copy(entryOrder = "repsFirst") } }, label = "次数 → 重量", role = Role.RadioButton)
        }
        SwitchRow("自动带入上一组输入", settings.autoFill) { v ->
            vm.updateSettings { it.copy(autoFill = v, bubbleFill = if (v) false else it.bubbleFill) }
        }
        Text(
            "开启后，进入动作卡片就自动填入该动作上次训练对应组数的重量与次数，点确认即可；确认一组后立刻填好下一组，上次没有对应组时留空。开启时会自动关闭气泡填充。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        SwitchRow("气泡填充", settings.bubbleFill && !settings.autoFill) { v ->
            vm.updateSettings { it.copy(bubbleFill = v, autoFill = if (v) false else it.autoFill) }
        }
        Text(
            "开启后在训练页显示「上次第 N 组」快捷气泡，点一下即可填入。开启时会自动关闭自动带入；输入框气泡底与底栏气泡滑块固定为气泡样式，不受此开关影响。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
    }
    SettingsSection("静默结束阈值", Modifier.testTag("settings-section-idle")) {
        Text("自由训练（未绑定计划动作）超过该时间没有新录入会自动完成，默认 15 分钟；计划动作未练满时不会自动完成。", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TrainingRules.ALLOWED_IDLE_MINUTES.forEach { minutes ->
                LiquidGlassFilterChip(settings.idleMinutes == minutes, {
                    vm.updateSettings { it.copy(idleMinutes = minutes) }
                }, label = "$minutes 分钟", role = Role.RadioButton, modifier = Modifier.testTag("idle-minutes-$minutes"))
            }
        }
    }
}

/** 设置页分区：每个分组一张独立的玻璃卡片，避免所有选项堆在同一块玻璃板上。 */
@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Panel(modifier.fillMaxWidth()) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        content()
    }
}

/** 休息时长滑杆偏好（15 秒步进 5 秒，停手约 0.4 秒后保存）。 */
@Composable
private fun RestSliderPreference(
    label: String,
    seconds: Int,
    tagPrefix: String,
    range: IntRange = 15..300,
    enabled: Boolean = true,
    onChange: (Int) -> Unit
) {
    var draft by remember(seconds) { mutableStateOf(seconds.toFloat()) }
    LaunchedEffect(seconds) { draft = seconds.toFloat() }
    val snapped = ((draft / 5f).roundToInt() * 5).coerceIn(range)
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                label,
                Modifier.weight(1f),
                fontWeight = FontWeight.Medium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
            )
            Text(
                TrainingRestRules.formatMinutes(snapped),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary.copy(alpha = if (enabled) 1f else 0.45f),
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.testTag("$tagPrefix-value")
            )
        }
        Box(Modifier.alpha(if (enabled) 1f else 0.4f)) {
            com.fitnote.app.ui.components.LiquidGlassSlider(
                value = draft.coerceIn(range.first.toFloat(), range.last.toFloat()),
                onValueChange = { if (enabled) draft = it },
                valueRange = range.first.toFloat()..range.last.toFloat(),
                modifier = Modifier.fillMaxWidth().testTag("$tagPrefix-slider"),
                stepSize = 5f
            )
            if (!enabled) {
                // 关闭单边休息时滑杆置灰且不可拖动。
                Box(
                    Modifier.matchParentSize().pointerInput(Unit) {
                        awaitPointerEventScope {
                            while (true) {
                                awaitPointerEvent().changes.forEach { it.consume() }
                            }
                        }
                    }
                )
            }
        }
        LaunchedEffect(draft, enabled) {
            if (!enabled) return@LaunchedEffect
            delay(400)
            val next = ((draft / 5f).roundToInt() * 5).coerceIn(range)
            if (next != seconds) onChange(next)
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
