package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect

internal enum class GuideArt { PICK_DAY, PICK_TEMPLATE, LOG_SET, REST, DONE }

internal data class QuickStartStep(
    val title: String,
    val body: String,
    /** 弹窗里使用的单行简化说明。 */
    val shortBody: String,
    val iconRes: Int,
    val art: GuideArt,
)

internal val quickStartSteps = listOf(
    QuickStartStep(
        title = "先准备一个模板",
        body = "点底部「模板」→ 右下角「＋」新建 → 添加动作和每组次数 → 保存；也可到「模板广场」导入现成的。",
        shortBody = "点「模板」新建，或去模板广场导入现成的",
        iconRes = R.drawable.ic_tab_template,
        art = GuideArt.PICK_TEMPLATE,
    ),
    QuickStartStep(
        title = "打开今天的训练",
        body = "回到「日历」，点「今日训练」；或者点任意日期进入当天训练页。",
        shortBody = "日历点「今日训练」，或点任意日期进入",
        iconRes = R.drawable.ic_calendar,
        art = GuideArt.PICK_DAY,
    ),
    QuickStartStep(
        title = "记录第一组",
        body = "展开动作卡片 → 填重量和次数 → 点 ✓ 或按键盘回车保存。占位组只是目标，不计入成绩。",
        shortBody = "填重量和次数，点 ✓ 或按回车保存",
        iconRes = R.drawable.ic_dumbbell,
        art = GuideArt.LOG_SET,
    ),
    QuickStartStep(
        title = "组间休息",
        body = "保存一组后会自动开始倒计时，到点按媒体音量响铃并震动。可在「我的 → 训练偏好与设置」里关闭自动开始或换提示音。",
        shortBody = "保存后自动倒计时，到点响铃并震动",
        iconRes = R.drawable.ic_timer,
        art = GuideArt.REST,
    ),
    QuickStartStep(
        title = "完成并回看",
        body = "最后一张动作卡片收起（手动或自动）会自动完成，也可以手动结束训练。回日历能看到当天记录，统计页会更新组数和部位状态。",
        shortBody = "最后一张卡收起即自动完成，也可手动结束；日历和统计可回看",
        iconRes = R.drawable.ic_tab_stats,
        art = GuideArt.DONE,
    ),
)

private data class QuickTip(
    val title: String,
    val body: String,
)

private val quickTips = listOf(
    QuickTip("补记或改日期", "日历点日期 → 录入 / 编辑；长按日期可选有氧、休息，或删除当天记录。"),
    QuickTip("排序与删组", "训练页长按动作卡片拖动排序；长按某一组删除；展开 / 收起状态会自动记住。"),
    QuickTip("自重类动作", "自重类动作可在输入框旁的下拉里逐组切换：自重 / 负重 / 辅助。"),
    QuickTip("记录方式", "动作库编辑里三选一：常规（记总重量）；单侧计重（只填一侧重量、容量×2，不分左右、不用单边休息，双手同时做或单手轮流做都选这项）；单侧间歇（左右各记一组、换侧使用单边休息，如单臂下拉）。"),
    QuickTip("模板文本交换", "模板页左下角可按「模板名 + 每行 动作名×组数」导出或导入文本，导入前会先预览。"),
    QuickTip("分化计划文本交换", "分化计划页「复制 / 导入计划文本」导出的是中文可读排版：逐天列出模板、动作与目标组数（休息日单独一行），末尾只带一行识别信息；粘贴到另一台设备解析预览后确认替换即可，旧版 JSON 文本也能导入。"),
    QuickTip("备份", "底部「备份」分本地 / 云端 / 文本；开启自动备份后每次打开软件会检查，有新增内容才自动备份；训练中顺延到训练结束。"),
    QuickTip("提醒、通知与更新", "都在右上角头像的「我的」弹层里；有未读通知时头像会出现小红点。"),
)

@Composable
fun HelpGuideScreen(onBack: () -> Unit) {
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            GlassBackButton(onClick = onBack, modifier = Modifier.testTag("help-guide-back"))
            Column(Modifier.padding(start = 12.dp)) {
                Text(
                    "5 步开始第一次训练",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    "照着点就行，配图为界面示意",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                )
            }
        }

        quickStartSteps.forEachIndexed { index, step ->
            Panel(Modifier.fillMaxWidth().testTag("guide-step-${index + 1}")) {
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .size(26.dp)
                            .background(colors.primary, CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            color = colors.onPrimary,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(step.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(2.dp))
                        Text(step.body, style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
                    }
                }
                Spacer(Modifier.height(8.dp))
                GuideIllustration(step.art, Modifier.fillMaxWidth().height(108.dp))
            }
        }

        Spacer(Modifier.height(2.dp))
        Text(
            "常用操作速查",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
        Panel(Modifier.fillMaxWidth()) {
            quickTips.forEachIndexed { index, tip ->
                if (index > 0) Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    Box(
                        Modifier
                            .padding(top = 6.dp)
                            .size(6.dp)
                            .background(colors.primary, CircleShape)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tip.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(tip.body, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                    }
                }
            }
        }

        Panel(Modifier.fillMaxWidth()) {
            Text("口径与提醒", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "只有保存的有效组才计入组数和容量；自重只记次数，辅助看总次数与平均辅助，二者都不计 kg 容量。基础代谢、每日消耗和估算 1RM 都是参考值，不是医疗建议。",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun GuideIllustration(kind: GuideArt, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier
            .clip(shape)
            .background(colors.primary.copy(alpha = 0.06f))
            .border(1.dp, colors.primary.copy(alpha = 0.14f), shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        when (kind) {
            GuideArt.PICK_DAY -> PickDayArt()
            GuideArt.PICK_TEMPLATE -> PickTemplateArt()
            GuideArt.LOG_SET -> LogSetArt()
            GuideArt.REST -> RestArt()
            GuideArt.DONE -> DoneArt()
        }
    }
}

@Composable
private fun PickDayArt() {
    val colors = MaterialTheme.colorScheme
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        Column(
            Modifier
                .width(112.dp)
                .fillMaxHeight()
                .clip(RoundedCornerShape(12.dp))
                .background(colors.surface.copy(alpha = 0.9f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("12月", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                Spacer(Modifier.weight(1f))
                Icon(
                    painterResource(R.drawable.ic_calendar),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(12.dp),
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                repeat(3) { row ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        repeat(7) { col ->
                            val highlighted = row == 1 && col == 3
                            val hasWorkout = (row == 0 && col == 5) || (row == 2 && col == 1)
                            Box(
                                Modifier
                                    .size(8.dp)
                                    .background(
                                        when {
                                            highlighted -> colors.primary
                                            hasWorkout -> colors.primary.copy(alpha = 0.35f)
                                            else -> colors.onSurface.copy(alpha = 0.12f)
                                        },
                                        CircleShape,
                                    )
                            )
                        }
                    }
                }
            }
        }
        Icon(
            painterResource(R.drawable.ic_chevron_right),
            contentDescription = null,
            tint = colors.onSurfaceVariant.copy(alpha = 0.6f),
            modifier = Modifier.padding(horizontal = 6.dp).size(20.dp),
        )
        Column(
            Modifier.weight(1f),
            horizontalAlignment = Alignment.Start,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text("点这里开始", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(colors.primary)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    painterResource(R.drawable.ic_dumbbell),
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(15.dp),
                )
                Spacer(Modifier.width(6.dp))
                Text("今日训练", color = colors.onPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelLarge)
            }
            Text("或点日期进入当天", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun PickTemplateArt() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        listOf(
            Triple("胸日", "5 个动作", false),
            Triple("背日", "6 个动作", true),
            Triple("腿日", "5 个动作", false),
        ).forEach { (name, meta, selected) ->
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (selected) colors.primary.copy(alpha = 0.14f) else colors.surface.copy(alpha = 0.9f))
                    .border(
                        if (selected) 1.5.dp else 1.dp,
                        if (selected) colors.primary else colors.onSurface.copy(alpha = 0.08f),
                        RoundedCornerShape(12.dp),
                    )
                    .padding(horizontal = 9.dp, vertical = 7.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(8.dp)
                            .background(if (selected) colors.primary else colors.primary.copy(alpha = 0.4f), CircleShape)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                    if (selected) {
                        Spacer(Modifier.weight(1f))
                        Icon(
                            painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(13.dp),
                        )
                    }
                }
                Text(meta, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Box(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) colors.primary else colors.onSurface.copy(alpha = 0.07f))
                        .padding(vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (selected) "点击应用" else "模板",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) colors.onPrimary else colors.onSurfaceVariant,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun LogSetArt() {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("卧推", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text("第 1 组", style = MaterialTheme.typography.labelSmall, color = colors.primary, fontWeight = FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            MockInput(value = "60", unit = "kg", modifier = Modifier.weight(1f))
            Text("×", color = colors.onSurfaceVariant, fontWeight = FontWeight.Bold)
            MockInput(value = "10", unit = "次", modifier = Modifier.weight(1f))
            Box(
                Modifier
                    .size(32.dp)
                    .background(colors.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = colors.onPrimary,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
        Text(
            "点 ✓ 或按回车保存 · 占位组不计入",
            style = MaterialTheme.typography.labelSmall,
            color = colors.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth(),
            textAlign = TextAlign.End,
        )
    }
}

@Composable
private fun MockInput(value: String, unit: String, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(10.dp))
            .background(colors.surface.copy(alpha = 0.95f))
            .border(1.dp, colors.onSurface.copy(alpha = 0.1f), RoundedCornerShape(10.dp))
            .padding(horizontal = 9.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.weight(1f))
        Text(unit, style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
    }
}

@Composable
private fun RestArt() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke = 5.dp.toPx()
                val inset = stroke / 2f
                val arcSize = Size(size.width - stroke, size.height - stroke)
                drawArc(
                    color = colors.onSurface.copy(alpha = 0.12f),
                    startAngle = -90f,
                    sweepAngle = 360f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
                drawArc(
                    color = colors.primary,
                    startAngle = -90f,
                    sweepAngle = 260f,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            Text("00:45", fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("组间休息", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ArtCapsule("媒体提示音")
                ArtCapsule("震动")
            }
            Text("保存后自动开始 · 到点提醒", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
        }
    }
}

@Composable
private fun ArtCapsule(text: String) {
    val colors = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelSmall,
        color = colors.primary,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(colors.primary.copy(alpha = 0.12f))
            .padding(horizontal = 8.dp, vertical = 4.dp),
    )
}

@Composable
private fun DoneArt() {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier
                .size(42.dp)
                .background(colors.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = colors.onPrimary,
                modifier = Modifier.size(24.dp),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text("训练完成", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ArtCapsule("有效组 12")
                ArtCapsule("3 个动作")
            }
        }
        Canvas(Modifier.width(76.dp).height(42.dp)) {
            val values = listOf(0.35f, 0.55f, 0.42f, 0.8f, 0.65f)
            val gap = size.width * 0.06f
            val barWidth = (size.width - gap * (values.size - 1)) / values.size
            values.forEachIndexed { index, value ->
                val barHeight = size.height * value
                drawRoundRect(
                    color = if (index == values.lastIndex) colors.primary else colors.primary.copy(alpha = 0.35f),
                    topLeft = Offset(index * (barWidth + gap), size.height - barHeight),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                )
            }
        }
    }
}