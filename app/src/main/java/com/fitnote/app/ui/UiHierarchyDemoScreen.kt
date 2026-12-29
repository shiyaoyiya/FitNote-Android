package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.fitFlatCardSurface
import kotlinx.coroutines.delay

/**
 * 独立的「UI 调试」层级方案演示页（仅调试包「更多 → 调试 → UI 调试」可见）。
 *
 * 第二轮审核范围（按用户反馈收敛）：
 * - 弹窗：最新原版可读性已达标，保持原样不改，本页不再做弹窗 Demo；
 * - 底栏：保持原样不改；
 * - 色彩语义与字阶、模板/计划广场卡片、训练中页（保留原版信息量仅微调颜色/字号/输入框）、日历标题层级（大标+中月）。
 *
 * 隔离约定：本文件内所有 Demo 组件均为独立方法名（UiDemo 前缀），不修改任何业务页面与原有弹窗类。
 */
@Composable
fun UiHierarchyDemoScreen(onBack: () -> Unit) {
    var category by rememberSaveable { mutableIntStateOf(0) }
    val categories = listOf("全部", "色彩卡片", "训练中", "日历")

    val contentScrollState = rememberScrollState()
    LaunchedEffect(category) { contentScrollState.scrollTo(0) }

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .testTag("ui-hierarchy-demo-root")
    ) {
        ProfileBackHeader("UI 调试", onBack)
        GlassSegmentedTabs(
            options = categories,
            selectedIndex = category,
            onSelect = { category = it },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp),
            testTagPrefix = "ui-hierarchy-category"
        )
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(contentScrollState)
                .padding(horizontal = 16.dp)
                .padding(bottom = 40.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            if (category == 0) UiDemoIntroBanner()

            if (category == 0 || category == 1) {
                UiDemoTokenAndTypeSection()
                UiDemoSquareCardSection()
            }
            if (category == 0 || category == 2) {
                UiDemoWorkoutHierarchySection()
            }
            if (category == 0 || category == 3) {
                UiDemoCalendarSection()
            }
        }
    }
}

// ───────────────────────── 通用小工具（全部独立命名） ─────────────────────────

private val UiDemoCtaBlue = Color(0xFF0A84FF)

@Composable
private fun uiDemoIsDark(): Boolean = MaterialTheme.colorScheme.background.luminance() < 0.5f

@Composable
private fun uiDemoSoftBg(): Color = if (uiDemoIsDark()) Color(0xFF2A2A2C) else Color(0xFFF1F2F6)

@Composable
private fun uiDemoInkPrimary(): Color = MaterialTheme.colorScheme.onSurface

@Composable
private fun uiDemoInkSecondary(): Color = if (uiDemoIsDark()) Color(0xFFA7B0BD) else Color(0xFF63666C)

@Composable
private fun uiDemoInkTertiary(): Color = if (uiDemoIsDark()) Color(0xFF808896) else Color(0xFF92959B)

@Composable
private fun UiDemoFlatCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Column(
        modifier
            .fitFlatCardSurface(shape = RoundedCornerShape(24.dp), shadowElevation = 8.dp)
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = { content() }
    )
}

@Composable
private fun UiDemoSectionHeader(index: String, title: String, desc: String) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.size(24.dp).clip(RoundedCornerShape(8.dp)).background(UiDemoCtaBlue),
                contentAlignment = Alignment.Center
            ) {
                Text(index, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
            Text(title, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = uiDemoInkPrimary())
        }
        Text(desc, fontSize = 13.sp, lineHeight = 19.sp, color = uiDemoInkSecondary())
    }
}

@Composable
private fun UiDemoSegmentSwitch(
    options: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier
            .clip(RoundedCornerShape(13.dp))
            .background(uiDemoSoftBg())
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        options.forEachIndexed { idx, label ->
            val active = idx == selected
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .then(
                        if (active) Modifier.shadow(2.dp, RoundedCornerShape(10.dp)).background(if (uiDemoIsDark()) Color(0xFF1C1C1C) else Color.White)
                        else Modifier
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onSelect(idx) }
                    .padding(horizontal = 6.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    label,
                    fontSize = 12.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal,
                    color = if (active) MaterialTheme.colorScheme.primary else uiDemoInkSecondary(),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun UiDemoToggleRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable { onCheckedChange(!checked) }.padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, fontSize = 13.sp, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Box(
            Modifier.width(38.dp).height(22.dp).clip(CircleShape)
                .background(if (checked) UiDemoCtaBlue else uiDemoInkTertiary().copy(alpha = 0.35f))
                .padding(2.dp),
            contentAlignment = if (checked) Alignment.CenterEnd else Alignment.CenterStart
        ) {
            Box(Modifier.size(18.dp).clip(CircleShape).background(Color.White))
        }
    }
}

@Composable
private fun UiDemoIntroBanner() {
    UiDemoFlatCard {
        Text("审核用独立沙盒（第二轮）· 不影响任何正式页面", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = uiDemoInkPrimary())
        Text(
            "按上一轮反馈收敛：弹窗（最新原版可读性 OK）与底栏保持原样不改，已从本页移除。\n" +
                "本轮只审：①色彩语义与广场卡片 ②训练中页（保留每组记录，只微调颜色/字号/输入框）③日历标题（大标+中月）。\n" +
                "每个区块顶部切「原版对照 / 新方案」，看完告诉我选哪个，定稿后一次性落地。",
            fontSize = 13.sp,
            lineHeight = 20.sp,
            color = uiDemoInkSecondary()
        )
    }
}

// ───────────────────────── 1. 蓝色语义与 6 档字阶 ─────────────────────────

@Composable
private fun UiDemoTokenAndTypeSection() {
    var mode by rememberSaveable { mutableIntStateOf(1) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UiDemoSectionHeader(
            "1",
            "蓝色语义 & 6 档字阶",
            "蓝色只留给主行动和当前选中态；数据、组数、标签去蓝。补齐 12 / 13 / 15 / 17 / 22 / 32 六档。"
        )
        UiDemoSegmentSwitch(listOf("原版对照", "新方案（推荐）"), mode, { mode = it }, Modifier.testTag("ui-demo-token-switch"))
        UiDemoFlatCard {
            // 用模板广场卡做色彩语义示例（不再混入首页纪念日的天数）
            if (mode == 0) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(Color(0xFFE57368)))
                    Spacer(Modifier.width(10.dp))
                    Text("背+后束+三头", fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
                    Text("官方", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(UiDemoCtaBlue).padding(horizontal = 14.dp, vertical = 6.dp))
                }
                Text("一套非常完整的适合二分化或者三分化的训练计划", fontSize = 16.sp, color = uiDemoInkTertiary())
                Text("作者：Lucien · 9 个动作 · 目标 24 组", fontSize = 15.sp, color = uiDemoInkPrimary())
                Text("标签：背 · 肩 · 手臂", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
                Text("浏览 29 · 下载 0", fontSize = 15.sp, color = uiDemoInkTertiary())
                Text("↑ 标签、浏览下载都是灰/蓝重叠；整卡行数多、层级不清。", fontSize = 12.sp, color = uiDemoInkTertiary())
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(9.dp).clip(CircleShape).background(Color(0xFFE57368)))
                    Spacer(Modifier.width(8.dp))
                    Text("背+后束+三头", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
                    Text("官方", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(horizontal = 6.dp, vertical = 2.dp))
                }
                Text("一套非常完整的适合二分化或者三分化的训练计划", fontSize = 14.sp, color = uiDemoInkSecondary(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Lucien · 9 个动作 · 24 组", fontSize = 13.sp, color = uiDemoInkSecondary())
                    Text("浏览 29 · 下载 0", fontSize = 12.sp, color = uiDemoInkTertiary())
                }
                Text("↑ 去掉了标签行和蓝色文字；标题 17sp、正文 15sp、说明 13sp、辅助 12sp，浏览下载降为小灰字。", fontSize = 12.sp, color = uiDemoInkSecondary())
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(uiDemoInkTertiary().copy(alpha = 0.2f)))
            Text("补齐后的 6 档字阶标尺（替代业务里散写的 14/15/18/20sp）", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary())
            val scales = listOf(
                Triple("32sp", 32, "页面大数字/月份"),
                Triple("22sp", 22, "区块/关键指标"),
                Triple("17sp", 17, "卡片标题 SemiBold"),
                Triple("15sp", 15, "正文/输入/按钮"),
                Triple("13sp", 13, "次级说明/元信息"),
                Triple("12sp", 12, "辅助标签/刻度")
            )
            scales.forEach { (label, spVal, usage) ->
                val sample = when (spVal) {
                    32 -> "层级 Aa"
                    22 -> "层级示例 Aa"
                    17 -> "FitNote 卡片标题"
                    15 -> "正文与按钮文字示例"
                    13 -> "次级说明与元信息文字"
                    else -> "辅助标签与小字示例"
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(label, fontSize = 12.sp, color = uiDemoInkTertiary(), modifier = Modifier.width(38.dp))
                    Text(sample, fontSize = spVal.sp, fontWeight = if (spVal >= 17) FontWeight.SemiBold else FontWeight.Normal, color = uiDemoInkPrimary(), maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    Text(usage, fontSize = 11.sp, color = uiDemoInkSecondary(), maxLines = 1)
                }
            }
        }
    }
}

// ───────────────────────── 2. 广场卡片与计划卡层级 ─────────────────────────

@Composable
private fun UiDemoSquareCardSection() {
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var showTags by rememberSaveable { mutableStateOf(false) }
    var showStats by rememberSaveable { mutableStateOf(true) }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UiDemoSectionHeader(
            "2",
            "模板 / 计划广场卡片",
            "从 6 行压到 3 行：标题+徽标一行、描述一行、元信息一行。新方案默认不显示标签行（更紧凑），可开关对比。"
        )
        UiDemoSegmentSwitch(listOf("原版对照", "新方案（推荐）"), mode, { mode = it }, Modifier.testTag("ui-demo-square-switch"))
        if (mode == 1) {
            UiDemoFlatCard {
                UiDemoToggleRow("卡片上保留「标签」一行", showTags, { showTags = it })
                UiDemoToggleRow("底部保留浏览/下载小灰字", showStats, { showStats = it })
            }
        }

        UiDemoTemplateSquareCard(title = "背+后束+三头", color = Color(0xFFE57368), desc = "一套非常完整的适合二分化或者三分化的训练计划", meta = "Lucien · 9 个动作 · 目标 24 组", tags = "背 · 肩 · 手臂", official = true, stats = "浏览 29 · 下载 0", legacy = mode == 0, showTags = showTags, showStats = showStats)
        UiDemoTemplateSquareCard(title = "腿腹", color = Color(0xFF7CCB6A), desc = "作为前两个计划的补充", meta = "Lucien · 5 个动作 · 目标 16 组", tags = "腿", official = false, stats = "浏览 5 · 下载 0", legacy = mode == 0, showTags = showTags, showStats = showStats)

        // 计划广场卡
        UiDemoFlatCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(UiDemoCtaBlue))
                Spacer(Modifier.width(9.dp))
                Text("三分化", fontSize = if (mode == 0) 20.sp else 17.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
                Text(
                    "循环 3 天",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (mode == 0) MaterialTheme.colorScheme.primary else uiDemoInkSecondary(),
                    modifier = Modifier.clip(RoundedCornerShape(10.dp)).background(if (mode == 0) MaterialTheme.colorScheme.primary.copy(alpha = 0.18f) else uiDemoSoftBg()).padding(horizontal = 9.dp, vertical = 4.dp)
                )
            }
            Text("去掉腿就是两分化", fontSize = if (mode == 0) 16.sp else 14.sp, color = uiDemoInkTertiary(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(3.dp)).height(6.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFFA8D8E0)))
                Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFFD93A2B)))
                Box(Modifier.weight(1f).fillMaxSize().background(Color(0xFF8B7FA6)))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Lucien · 22 动作 · 61 组", fontSize = 13.sp, color = uiDemoInkSecondary())
                if (showStats || mode == 0) Text("下载 1", fontSize = 12.sp, color = uiDemoInkTertiary())
            }
        }
    }
}

@Composable
private fun UiDemoTemplateSquareCard(
    title: String,
    color: Color,
    desc: String,
    meta: String,
    tags: String,
    official: Boolean,
    stats: String,
    legacy: Boolean,
    showTags: Boolean,
    showStats: Boolean
) {
    UiDemoFlatCard(Modifier.testTag("ui-demo-tpl-card-" + title.take(2))) {
        if (legacy) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(10.dp))
                Text(title, fontSize = 20.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
                if (official) {
                    Text("官方", fontSize = 13.sp, fontWeight = FontWeight.Medium, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(14.dp)).background(UiDemoCtaBlue).padding(horizontal = 14.dp, vertical = 6.dp))
                    Spacer(Modifier.width(8.dp))
                }
                Icon(painterResource(R.drawable.ic_more_vertical), contentDescription = null, tint = uiDemoInkSecondary(), modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.height(4.dp))
            Text(desc, fontSize = 16.sp, color = uiDemoInkTertiary())
            Text(meta.replace("Lucien · ", "作者：Lucien · "), fontSize = 15.sp, color = uiDemoInkPrimary())
            Text("标签：$tags", fontSize = 15.sp, color = MaterialTheme.colorScheme.primary)
            Text(stats, fontSize = 15.sp, color = uiDemoInkTertiary())
        } else {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(9.dp).clip(CircleShape).background(color))
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
                if (official) {
                    Text("官方", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.primary, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.10f)).padding(horizontal = 6.dp, vertical = 2.dp))
                    Spacer(Modifier.width(10.dp))
                }
                Icon(painterResource(R.drawable.ic_more_vertical), contentDescription = null, tint = uiDemoInkTertiary(), modifier = Modifier.size(18.dp))
            }
            Text(desc, fontSize = 14.sp, color = uiDemoInkSecondary(), maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (showTags) {
                Text(tags, fontSize = 12.sp, color = uiDemoInkSecondary())
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text(meta, fontSize = 13.sp, color = uiDemoInkSecondary())
                if (showStats) Text(stats, fontSize = 12.sp, color = uiDemoInkTertiary())
            }
        }
    }
}

// ───────────────────────── 3. 训练中页（原版结构不变，只微调颜色/字号/输入框） ─────────────────────────

@Composable
private fun UiDemoWorkoutHierarchySection() {
    var mode by rememberSaveable { mutableIntStateOf(1) }
    var weight by rememberSaveable { mutableStateOf("55") }
    var reps by rememberSaveable { mutableStateOf("10") }
    // 已记录的组（原版与新方案共用同一份数据；点 ✓ 追加一组，最多 3 组）
    var loggedSets by rememberSaveable { mutableIntStateOf(2) }
    var weightConfirmed by rememberSaveable { mutableStateOf("55") }
    var repsConfirmed by rememberSaveable { mutableStateOf("10") }
    var extraWeight by rememberSaveable { mutableStateOf("55") }
    var extraReps by rememberSaveable { mutableStateOf("10") }
    val restTotal = 90
    var restRunning by rememberSaveable { mutableStateOf(false) }
    var restRemaining by rememberSaveable { mutableIntStateOf(restTotal) }
    LaunchedEffect(restRunning) {
        if (restRunning) {
            while (restRemaining > 0) {
                delay(1000)
                restRemaining -= 1
            }
            restRunning = false
            restRemaining = restTotal
        }
    }
    val restSec = restTotal.toString()

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UiDemoSectionHeader(
            "3",
            "训练中页：保留全部每组记录，只微调颜色 / 字号 / 输入框",
            "结构和信息量完全照原版（组间休息 + 开始休息/重新计时/展开计时/停止按钮、每组的记录行、上次气泡、输入框、已记录/容量、结束训练）。新方案只把组标签和数字从蓝色改为深墨、输入框改中性灰底描边大字、结束训练按钮降为次级。"
        )
        UiDemoSegmentSwitch(listOf("原版对照", "新方案（微调）"), mode, { mode = it }, Modifier.testTag("ui-demo-workout-switch"))

        val legacy = mode == 0

        // 1) 组间休息卡（保留原版的 开始休息 / 重新计时 / 停止 / 展开计时 全部入口）
        UiDemoFlatCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    if (legacy) {
                        Text("组间休息", fontSize = 18.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary())
                        if (restRunning) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    "%02d:%02d".format(restRemaining / 60, restRemaining % 60),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.testTag("ui-demo-rest-timer")
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("展开计时", fontSize = 14.sp, color = MaterialTheme.colorScheme.primary)
                            }
                        } else {
                            Text("$restSec 秒 · 可随时开始", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary())
                        }
                    } else {
                        if (restRunning) {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("组间休息", fontSize = 13.sp, color = uiDemoInkSecondary())
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    "%02d:%02d".format(restRemaining / 60, restRemaining % 60),
                                    fontSize = 22.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = UiDemoCtaBlue,
                                    modifier = Modifier.testTag("ui-demo-rest-timer")
                                )
                                Spacer(Modifier.width(10.dp))
                                Text("展开计时", fontSize = 13.sp, color = uiDemoInkSecondary(), modifier = Modifier.padding(bottom = 2.dp))
                            }
                        } else {
                            Row(verticalAlignment = Alignment.Bottom) {
                                Text("组间休息", fontSize = 13.sp, color = uiDemoInkSecondary())
                                Spacer(Modifier.width(10.dp))
                                Text(restSec, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = uiDemoInkPrimary())
                                Text(" 秒 · 可随时开始", fontSize = 13.sp, color = uiDemoInkSecondary(), modifier = Modifier.padding(bottom = 2.dp))
                            }
                        }
                    }
                }
                if (restRunning) {
                    Box(
                        Modifier
                            .height(if (legacy) 44.dp else 40.dp)
                            .clip(RoundedCornerShape(if (legacy) 22.dp else 20.dp))
                            .background(uiDemoSoftBg())
                            .clickable {
                                restRunning = false
                                restRemaining = restTotal
                            }
                            .padding(horizontal = 14.dp)
                            .testTag("ui-demo-rest-stop"),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("停止", fontSize = if (legacy) 15.sp else 14.sp, fontWeight = FontWeight.Medium, color = uiDemoInkPrimary())
                    }
                }
                Box(
                    Modifier
                        .height(if (legacy) 44.dp else 40.dp)
                        .clip(RoundedCornerShape(if (legacy) 22.dp else 20.dp))
                        .background(if (legacy) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f) else UiDemoCtaBlue)
                        .clickable {
                            restRemaining = restTotal
                            restRunning = true
                        }
                        .padding(horizontal = 16.dp)
                        .testTag("ui-demo-rest-start"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (restRunning) "重新计时" else "开始休息",
                        fontSize = if (legacy) 15.sp else 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (legacy) MaterialTheme.colorScheme.primary else Color.White
                    )
                }
            }
            if (!restRunning) {
                if (legacy) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("休息时长", fontSize = 14.sp, color = uiDemoInkTertiary())
                        Text("$restSec 秒", fontSize = 14.sp, color = uiDemoInkPrimary())
                    }
                }
                Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(uiDemoInkTertiary().copy(alpha = if (legacy) 0.3f else 0.22f))) {
                    Box(Modifier.fillMaxWidth(0.18f).height(5.dp).background(UiDemoCtaBlue))
                }
            }
        }

        // 2) 动作卡（含每组记录列表）
        UiDemoFlatCard(Modifier.testTag("ui-demo-workout-action-card")) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("Bench", fontSize = if (legacy) 19.sp else 20.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary(), modifier = Modifier.weight(1f))
                Text("收起", fontSize = if (legacy) 15.sp else 13.sp, color = if (legacy) MaterialTheme.colorScheme.primary else uiDemoInkSecondary())
            }

            // 每组记录行：完全保留原版信息（第X组： / 重量×次数 / 与上次对比）
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                (1..loggedSets).forEachIndexed { idx, seq ->
                    val w = if (seq <= 2) weightConfirmed else extraWeight
                    val r = if (seq <= 2) repsConfirmed else extraReps
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .background(uiDemoSoftBg().copy(alpha = if (legacy) 0.65f else 0.7f))
                            .padding(horizontal = 12.dp, vertical = 9.dp)
                            .testTag("ui-demo-workout-set-row-$seq"),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "第${when (seq) { 1 -> "一"; 2 -> "二"; else -> "三" }}组：",
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (legacy) MaterialTheme.colorScheme.primary else uiDemoInkPrimary()
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${w}kg × ${r}次",
                            fontSize = if (legacy) 14.sp else 15.sp,
                            fontWeight = if (legacy) FontWeight.Normal else FontWeight.Medium,
                            color = if (legacy) uiDemoInkPrimary() else uiDemoInkPrimary(),
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            if (seq == 1) "与上次持平" else "↑ 较上次 +0kg",
                            fontSize = 12.sp,
                            fontWeight = if (seq == 1) FontWeight.Normal else FontWeight.SemiBold,
                            color = if (seq == 1) uiDemoInkTertiary() else Color(0xFF2FA86A)
                        )
                    }
                }
            }

            // 上次参考气泡
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "上次第${loggedSets + 1}组 10×55kg",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (legacy) MaterialTheme.colorScheme.onPrimaryContainer else uiDemoInkSecondary(),
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(if (legacy) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.62f) else uiDemoSoftBg())
                        .padding(horizontal = 12.dp, vertical = 5.dp)
                )
            }

            // 输入行：重量 / 次数 / 蓝色 ✓
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                UiDemoSetValueField(
                    value = weight,
                    onValueChange = { weight = it.filter { c -> c.isDigit() || c == '.' } },
                    placeholder = "重量",
                    legacy = legacy,
                    modifier = Modifier.weight(1f).testTag("ui-demo-workout-weight")
                )
                UiDemoSetValueField(
                    value = reps,
                    onValueChange = { reps = it.filter { c -> c.isDigit() } },
                    placeholder = "次数",
                    legacy = legacy,
                    modifier = Modifier.weight(1f).testTag("ui-demo-workout-reps")
                )
                Box(
                    Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(UiDemoCtaBlue)
                        .clickable {
                            if (loggedSets < 3) {
                                extraWeight = weight.ifBlank { "55" }
                                extraReps = reps.ifBlank { "10" }
                                loggedSets += 1
                            }
                        }
                        .testTag("ui-demo-workout-log-set"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(painterResource(R.drawable.ic_check), contentDescription = "记录本组", tint = Color.White, modifier = Modifier.size(24.dp))
                }
            }

            // 已记录 / 总容量
            val totalWeight = (1..loggedSets).sumOf { seq ->
                val w = if (seq <= 2) weightConfirmed.toIntOrNull() ?: 55 else extraWeight.toIntOrNull() ?: 55
                val r = if (seq <= 2) repsConfirmed.toIntOrNull() ?: 10 else extraReps.toIntOrNull() ?: 10
                w * r
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "已记录 $loggedSets/3 组",
                    fontSize = if (legacy) 14.sp else 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (legacy) MaterialTheme.colorScheme.primary else uiDemoInkPrimary()
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    "总容量 $totalWeight kg",
                    fontSize = 13.sp,
                    color = uiDemoInkSecondary()
                )
            }
        }

        // 3) 结束训练卡
        UiDemoFlatCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("训练进行中", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary())
                    if (legacy) {
                        Text("可手动结束；最后一张动作卡片收起（手动或自动）后自动标记完成，组间休息计时中也保持训练中。", fontSize = 14.sp, lineHeight = 20.sp, color = uiDemoInkTertiary())
                    } else {
                        Text("收起最后一张动作卡后自动完成", fontSize = 12.sp, color = uiDemoInkSecondary())
                    }
                }
                Spacer(Modifier.width(10.dp))
                if (legacy) {
                    Box(Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).background(UiDemoCtaBlue).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text("结束训练", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    }
                } else {
                    Box(Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(uiDemoSoftBg()).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text("结束训练", color = uiDemoInkPrimary(), fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        }
    }
}

@Composable
private fun UiDemoSetValueField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    legacy: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (legacy) MaterialTheme.colorScheme.primary.copy(alpha = 0.09f) else uiDemoSoftBg()
    val shape = RoundedCornerShape(if (legacy) 12.dp else 14.dp)
    Box(
        modifier
            .height(if (legacy) 48.dp else 52.dp)
            .clip(shape)
            .background(bg)
            .then(
                if (legacy) Modifier else Modifier.border(
                    1.dp,
                    if (uiDemoIsDark()) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f),
                    shape
                )
            )
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        if (value.isEmpty()) {
            Text(
                placeholder,
                fontSize = if (legacy) 16.sp else 17.sp,
                color = uiDemoInkTertiary(),
                textAlign = TextAlign.Center
            )
        }
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = TextStyle(
                textAlign = TextAlign.Center,
                fontSize = if (legacy) 16.sp else 20.sp,
                fontWeight = if (legacy) FontWeight.Medium else FontWeight.Bold,
                color = uiDemoInkPrimary()
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

// ───────────────────────── 4. 日历标题层级（大标 + 中月） ─────────────────────────

@Composable
private fun UiDemoCalendarSection() {
    var headerMode by rememberSaveable { mutableIntStateOf(1) } // 0 原版双大标, 1 大标+中月（推荐）
    var compactVolume by rememberSaveable { mutableStateOf(true) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        UiDemoSectionHeader(
            "4",
            "首页日历标题：大标 + 中月",
            "FitNote 主标与「2026年12月」拉开主次，月份不再和品牌名同级抢视线；日历部位色、扁平/深色调、纪念日布局规则均保持不动。"
        )
        UiDemoSegmentSwitch(listOf("原版双大标", "大标+中月（推荐）"), headerMode, { headerMode = it }, Modifier.testTag("ui-demo-calendar-header-switch"))
        UiDemoFlatCard {
            UiDemoToggleRow("容量显示紧凑格式（7.9t 替代 7877.5）", compactVolume, { compactVolume = it })
        }

        UiDemoFlatCard {
            if (headerMode == 0) {
                Text("FitNote", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = uiDemoInkPrimary())
                Text("2026/12", fontSize = 34.sp, fontWeight = FontWeight.Normal, color = uiDemoInkPrimary())
            } else {
                Text("FitNote", fontSize = 30.sp, fontWeight = FontWeight.Bold, color = uiDemoInkPrimary())
                Text("2026年12月", fontSize = 20.sp, fontWeight = FontWeight.Medium, color = uiDemoInkSecondary())
            }

            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                listOf("日", "一", "二", "三", "四", "五", "六").forEach {
                    Text(it, Modifier.weight(1f), fontSize = 12.sp, color = uiDemoInkTertiary(), textAlign = TextAlign.Center)
                }
            }

            // 模拟 2026-12（1 号为周二，前面空 2 格，与真实月历一致）
            val trained = mapOf(
                2 to Triple(7877.5, "胸+中束", 0),
                3 to Triple(18121.0, "背+后束", 1),
                6 to Triple(6250.0, "胸+中束", 0),
                7 to Triple(19102.5, "背+后束", 1),
                8 to Triple(11740.0, "腿腹", 2),
                9 to Triple(8137.5, "胸+中束", 0),
                10 to Triple(16590.0, "背+后束", 1),
                14 to Triple(7874.0, "胸+中束", 0),
                15 to Triple(14893.0, "背+后束", 1),
                17 to Triple(8533.5, "胸+中束", 0),
                18 to Triple(16840.0, "背+后束", 1),
                21 to Triple(8163.0, "胸+中束", 0),
                22 to Triple(16675.0, "背+后束", 1),
                24 to Triple(8701.0, "胸+中束", 0),
                27 to Triple(16675.0, "背+后束", 1)
            )
            val grid: List<Int> = listOf(0, 0) + (1..31).toList() + listOf(0)
            grid.chunked(7).forEach { week ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    week.forEach { day ->
                        if (day == 0) {
                            Box(Modifier.weight(1f).height(56.dp))
                        } else {
                            UiDemoCalendarDayCell(day, trained[day], day == 29, compactVolume, Modifier.weight(1f))
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
            }

            // 今日训练入口
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(UiDemoCtaBlue).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text("待开始 · 分化计划", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                    Text("腿腹", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
                }
                Icon(painterResource(R.drawable.ic_chevron_right), contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
            }

            // 纪念日卡：天数去蓝、降一级字重
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(uiDemoInkTertiary()))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("第一次杠铃深蹲100kg", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = uiDemoInkPrimary())
                    Text("纪念日  |  2025.06.18", fontSize = 12.sp, color = uiDemoInkTertiary())
                }
                Text("558", fontSize = 20.sp, fontWeight = FontWeight.Bold, color = uiDemoInkPrimary())
                Text(" 天", fontSize = 12.sp, color = uiDemoInkSecondary(), modifier = Modifier.padding(top = 8.dp))
            }
        }
    }
}

@Composable
private fun UiDemoCalendarDayCell(
    day: Int,
    trained: Triple<Double, String, Int>?,
    isToday: Boolean,
    compactVolume: Boolean,
    modifier: Modifier = Modifier
) {
    val dark = uiDemoIsDark()
    if (isToday) {
        Box(modifier.height(56.dp).clip(RoundedCornerShape(14.dp)).border(2.dp, MaterialTheme.colorScheme.primary, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
            Text("$day", fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
        }
        return
    }
    if (trained == null) {
        Box(modifier.height(56.dp), contentAlignment = Alignment.Center) {
            Text("$day", fontSize = 15.sp, color = uiDemoInkTertiary())
        }
        return
    }
    val (volume, title, type) = trained
    val colors = listOf(Color(0xFFAEDDE2), Color(0xFFF0A49E), Color(0xFFD5C6F5))
    val inkOnPastel = Color(0xFF1F2A2E)
    val base = colors[type % 3]
    val bg = if (dark) lerpColor(Color(0xFF1C1C1C), base, 0.45f) else base
    val fg = if (dark) Color(0xFFF2F5FA) else inkOnPastel
    Box(modifier.height(56.dp).clip(RoundedCornerShape(14.dp)).background(bg).padding(horizontal = 2.dp, vertical = 1.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                if (compactVolume) "${String.format("%.1f", volume / 1000.0)}t" else String.format("%.0f", volume),
                fontSize = if (compactVolume) 10.sp else 9.sp,
                lineHeight = 12.sp,
                color = if (dark) fg.copy(alpha = 0.78f) else fg.copy(alpha = 0.72f),
                maxLines = 1
            )
            Text("$day", fontSize = 16.sp, lineHeight = 18.sp, fontWeight = FontWeight.SemiBold, color = fg)
            Text(title, fontSize = 9.sp, lineHeight = 11.sp, color = if (dark) fg.copy(alpha = 0.85f) else fg, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun lerpColor(start: Color, end: Color, fraction: Float): Color = Color(
    red = start.red + (end.red - start.red) * fraction,
    green = start.green + (end.green - start.green) * fraction,
    blue = start.blue + (end.blue - start.blue) * fraction,
    alpha = 1f
)