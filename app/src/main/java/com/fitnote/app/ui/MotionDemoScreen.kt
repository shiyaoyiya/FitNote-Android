package com.fitnote.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.AnimatedCardEnter
import com.fitnote.app.ui.components.BlurReplacement
import com.fitnote.app.ui.components.FitToastBus
import com.fitnote.app.ui.components.LongPressConfirmButton
import com.fitnote.app.ui.components.AnimatedSetRow
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialog
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.StaggerRevealItem
import com.fitnote.app.ui.components.rememberFinishEmphasis
import com.fitnote.app.ui.components.rememberStaggerReveal
import com.fitnote.app.ui.components.rememberTickPulse
import kotlinx.coroutines.delay

/**
 * 动效演示页（仅调试包设置页入口可见）。
 *
 * 顶部用液态玻璃分段控件切换「浮层 / 训练页」两组，每个效果配一个重播按钮：
 * - 浮层组直接走真实的 GlassDialog / GlassSheet 宿主，核对真实玻璃采样下的进出场；
 * - 训练页组用本地假数据复刻组行入场、卡片展开 / 折叠、休息倒计时圆盘、页内计时脉冲、
 *   新动作卡插入，全部复用正式代码里的同一组组件与 Motion token。
 */
@Composable
fun MotionDemoScreen(onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    val motionOn = LocalMotionEnabled.current
    var section by rememberSaveable { mutableIntStateOf(0) }

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 28.dp)
    ) {
        ProfileBackHeader("动效演示", onBack)
        Column(
            Modifier.padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            GlassSegmentedTabs(
                options = listOf("浮层", "训练页"),
                selectedIndex = section,
                onSelect = { section = it },
                modifier = Modifier.fillMaxWidth(),
                testTagPrefix = "motion-demo-tab"
            )
            if (!motionOn) {
                Panel(Modifier.fillMaxWidth()) {
                    Text(
                        "系统已关闭动画（Animator duration scale = 0）：以下动效都会直接落到终态，只保留状态变化。",
                        color = colors.primary,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
            if (section == 0) {
                FloatingLayerDemos()
            } else {
                TrainingMotionDemos()
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

@Composable
private fun DemoCard(
    title: String,
    description: String,
    tag: String,
    action: @Composable () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Panel(Modifier.fillMaxWidth().testTag(tag)) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(description, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
        action()
    }
}

@Composable
private fun FloatingLayerDemos() {
    val colors = MaterialTheme.colorScheme
    val sheetHost = LocalGlassSheetHost.current
    var dialogOpen by remember { mutableStateOf(false) }
    var sheetOpen by remember { mutableStateOf(false) }

    LaunchedEffect(sheetOpen, sheetHost) {
        if (sheetHost == null) return@LaunchedEffect
        if (sheetOpen) {
            sheetHost.show(onDismissRequest = { sheetOpen = false }) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            "液态玻璃弹层",
                            Modifier.weight(1f),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                        DialogCloseIcon(
                            onClick = { sheetOpen = false },
                            modifier = Modifier.testTag("motion-demo-close-sheet")
                        )
                    }
                    Text(
                        "自下而上弹簧滑入；退场 120ms 下滑并淡出。点遮罩、返回键或右上角 × 关闭。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        } else {
            sheetHost.hide()
        }
    }

    DemoCard(
        title = "玻璃弹窗（Dialog）",
        description = "遮罩淡入 · 卡片淡入并上浮 12dp（只做位移与淡入，不缩放，阴影不抖）；退场 120ms 淡出回落。",
        tag = "motion-demo-dialog"
    ) {
        LiquidGlassButton(
            text = "播放弹窗",
            onClick = { dialogOpen = true },
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-play-dialog"),
            tint = colors.primary
        )
    }

    DemoCard(
        title = "玻璃弹层（Sheet）",
        description = "遮罩淡入 · 面板自屏幕底边滑入（不回弹弹簧）；退场 120ms 下滑并淡出。",
        tag = "motion-demo-sheet"
    ) {
        LiquidGlassButton(
            text = "播放弹层",
            onClick = { sheetOpen = true },
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-play-sheet"),
            tint = colors.primary
        )
    }

    if (dialogOpen) {
        GlassDialog(visible = true, onDismissRequest = { dialogOpen = false }, maxWidth = 304.dp) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 22.dp)
                    .testTag("motion-demo-dialog-card"),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "液态玻璃弹窗",
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    DialogCloseIcon(
                        onClick = { dialogOpen = false },
                        modifier = Modifier.testTag("motion-demo-close-dialog")
                    )
                }
                Text(
                    "遮罩淡入 · 卡片淡入并轻微上浮；退场 120ms 淡出回落。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun TrainingMotionDemos() {
    val colors = MaterialTheme.colorScheme
    val motionOn = LocalMotionEnabled.current

    // ---------- 1. 完成一组：新行展开滑入 + 短暂高亮 ----------
    val rows = remember { mutableStateListOf<Pair<Int, String>>() }
    var rowSeq by rememberSaveable { mutableIntStateOf(0) }
    val rowIds = rows.map { it.first }
    val previousRowIds = remember { mutableStateOf<List<Int>?>(null) }
    val freshRowIds = previousRowIds.value?.let { prev -> (rowIds - prev).toSet() }.orEmpty()
    SideEffect { if (previousRowIds.value != rowIds) previousRowIds.value = rowIds }

    DemoCard(
        title = "完成一组",
        description = "新记录的组行从 0 高度展开 + 10dp 上移淡入，随后短暂高亮主色再回落。",
        tag = "motion-demo-set-row"
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            rows.forEach { (seq, summary) ->
                AnimatedSetRow(
                    animateIn = seq in freshRowIds,
                    highlightColor = colors.primary
                ) {
                    Surface(
                        color = colors.surfaceVariant.copy(alpha = .65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("第${seq}组：", fontWeight = FontWeight.Bold, color = colors.primary)
                            Text(summary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
            LiquidGlassButton(
                text = "记录一组",
                onClick = {
                    rowSeq += 1
                    rows.add(rowSeq to "20 kg × 8")
                },
                modifier = Modifier.fillMaxWidth().testTag("motion-demo-add-row"),
                tint = colors.primary
            )
            if (rows.isNotEmpty()) {
                TextButton(
                    onClick = { rows.clear(); rowSeq = 0 },
                    modifier = Modifier.testTag("motion-demo-reset-rows")
                ) { Text("重置") }
            }
        }
    }

    // ---------- 2. 卡片展开 / 折叠（组数据逐行铺开 / 逐行收起） ----------
    var cardExpanded by rememberSaveable { mutableStateOf(true) }
    val demoSetRows = listOf("第1组：" to "20 kg × 8", "第2组：" to "20 kg × 8", "第3组：" to "20 kg × 8", "第4组：" to "20 kg × 8")
    val expandItemCount = demoSetRows.size + 1
    val stagger = rememberStaggerReveal(visible = cardExpanded, itemCount = expandItemCount)
    val setRow: @Composable (String, String) -> Unit = { label, summary ->
        Surface(
            color = colors.surfaceVariant.copy(alpha = .65f),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(label, fontWeight = FontWeight.Bold, color = colors.primary)
                Text(summary, style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
    val collapsedSummary: @Composable () -> Unit = {
        Text(
            "已记录 4/4 组 · 总容量 640 kg",
            color = colors.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
    val expandedBody: @Composable () -> Unit = {
        Column(verticalArrangement = Arrangement.Top) {
            demoSetRows.forEachIndexed { index, (label, summary) ->
                StaggerRevealItem(stagger, index, expandItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
                    setRow(label, summary)
                }
            }
            StaggerRevealItem(stagger, demoSetRows.size, expandItemCount, Modifier.fillMaxWidth()) {
                Text(
                    "已记录 4/4 组 · 总容量 640 kg",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }
    }
    Panel(Modifier.fillMaxWidth().testTag("motion-demo-expand")) {
        Text("动作卡片展开 / 折叠", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "展开时从第 1 组起逐行往下铺开；收起时最后一组先卷起，逐行往上收。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("卧推（演示卡片）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            TextButton(
                onClick = { cardExpanded = !cardExpanded },
                modifier = Modifier.testTag("motion-demo-toggle-expand")
            ) { Text(if (cardExpanded) "收起" else "展开") }
        }
        if (motionOn) {
            AnimatedVisibility(
                visible = !cardExpanded,
                enter = fadeIn(Motion.tweenBase()),
                exit = fadeOut(Motion.tweenFast())
            ) { collapsedSummary() }
            if (stagger.rendered) expandedBody()
        } else if (cardExpanded) {
            expandedBody()
        } else {
            collapsedSummary()
        }
    }

    // ---------- 3. 休息倒计时圆盘 + 页内计时 ----------
    var restRemaining by rememberSaveable { mutableIntStateOf(8) }
    var restRunning by remember { mutableStateOf(false) }
    var restFinished by remember { mutableStateOf(false) }
    LaunchedEffect(restRunning) {
        if (restRunning) {
            while (restRemaining > 0) {
                delay(1000)
                restRemaining -= 1
            }
            restRunning = false
            restFinished = true
        }
    }
    val replay = {
        restRemaining = 8
        restFinished = false
        restRunning = true
    }
    val miniPulse by rememberTickPulse(beat = restRemaining, active = restRunning && restRemaining in 1..5)
    val miniFinish by rememberFinishEmphasis(restFinished)
    Panel(Modifier.fillMaxWidth().testTag("motion-demo-rest")) {
        Text("休息倒计时（8 秒演示）", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "圆环按剩余秒数每秒线性补间，弧线连续走；最后 5 秒数字每秒脉冲；结束时文字放大并扩散一圈主色涟漪。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        RestCountdownDial(
            remainingSeconds = restRemaining,
            totalSeconds = 8,
            finished = restFinished,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                "页内计时",
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.graphicsLayer {
                    val s = 1f + 0.08f * miniFinish
                    scaleX = s
                    scaleY = s
                }
            )
            Text(
                "%02d:%02d".format(restRemaining / 60, restRemaining % 60),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = colors.primary,
                modifier = Modifier.graphicsLayer {
                    scaleX = miniPulse
                    scaleY = miniPulse
                }
            )
        }
        LiquidGlassButton(
            text = if (restRunning) "重新播放" else "播放倒计时",
            onClick = replay,
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-replay-rest"),
            tint = colors.primary
        )
    }

    // ---------- 4. 新动作卡插入 ----------
    val cards = remember { mutableStateListOf<Pair<Int, String>>() }
    var cardSeq by rememberSaveable { mutableIntStateOf(0) }
    val cardIds = cards.map { it.first }
    val previousCardIds = remember { mutableStateOf<List<Int>?>(null) }
    val freshCardIds = previousCardIds.value?.let { prev -> (cardIds - prev).toSet() }.orEmpty()
    SideEffect { if (previousCardIds.value != cardIds) previousCardIds.value = cardIds }
    val cardNames = listOf("深蹲", "硬拉", "划船", "推举")
    DemoCard(
        title = "新动作卡插入",
        description = "添加动作后，新动作卡片淡入 + 16dp 上移（轻微回弹弹簧）；删除不做退出过渡。",
        tag = "motion-demo-card-insert"
    ) {
        cards.forEach { (seq, name) ->
            AnimatedCardEnter(animateIn = seq in freshCardIds) {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        Text("演示卡片 #$seq", style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                    Text("已记录 0/4 组", style = MaterialTheme.typography.bodySmall, color = colors.primary, fontWeight = FontWeight.Bold)
                }
            }
        }
        LiquidGlassButton(
            text = "添加动作卡",
            onClick = {
                cardSeq += 1
                cards.add(cardSeq to cardNames[(cardSeq - 1) % cardNames.size])
            },
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-add-card"),
            tint = colors.primary
        )
        if (cards.isNotEmpty()) {
            TextButton(
                onClick = { cards.clear(); cardSeq = 0 },
                modifier = Modifier.testTag("motion-demo-reset-cards")
            ) { Text("重置") }
        }
    }
    // ---------- 5. 提示条 / 长按确认 / 模糊过渡（测试入口） ----------
    DemoCard(
        title = "提示条 · 长按确认 · 内容模糊过渡",
        description = "提示条：底部玻璃胶囊弹出，可撤销；长按确认：按住 1.2 秒填满才触发，松手提前回退；模糊过渡：文字切换瞬间先模糊再变清晰。",
        tag = "motion-demo-misc"
    ) {
        var blurValue by remember { mutableStateOf("方案 A") }
        LiquidGlassButton(
            text = "弹一条可撤销提示",
            onClick = { FitToastBus.showUndo("已删除演示项", onUndo = { }) },
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-toast"),
            tint = colors.primary
        )
        LongPressConfirmButton(
            text = "长按 1.2 秒确认",
            onConfirm = { FitToastBus.show("长按确认成功") },
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-longpress")
        )
        BlurReplacement(
            target = blurValue,
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp).testTag("motion-demo-blur")
        ) { value ->
            Text(
                "当前内容：$value",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.padding(vertical = 8.dp)
            )
        }
        LiquidGlassButton(
            text = "切换内容（模糊过渡）",
            onClick = { blurValue = if (blurValue == "方案 A") "方案 B" else "方案 A" },
            modifier = Modifier.fillMaxWidth().testTag("motion-demo-blur-toggle"),
            tint = colors.primary
        )
    }
}

