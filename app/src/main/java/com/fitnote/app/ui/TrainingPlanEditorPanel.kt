package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules
import com.fitnote.app.planexchange.PlanExchangeDialog
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.rememberContainerSource
import com.fitnote.app.ui.components.FitIconDropdown
import com.fitnote.app.ui.components.FitListSection
import com.fitnote.app.ui.components.FitMenuItem
import com.fitnote.app.ui.components.FitSegmentedControl
import com.fitnote.app.ui.components.FitToastBus
import com.fitnote.app.ui.components.GlassAlertV4
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.fitGlassCardSurface
import kotlinx.coroutines.delay
import com.fitnote.app.ui.components.FitListRow

private val WEEKDAY_LABELS = listOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

/** 自动保存前的抖动窗口：步进器长按连发、连续操作只落一次库、只弹一次撤销提示。 */
private const val AUTO_SAVE_DEBOUNCE_MS = 320L
private const val PLAN_AUTOSAVE_TOAST_TAG = "plan-autosave"

/**
 * 分化计划页的编辑草稿：模式 + 循环长度 + 当前模式的「第几天 → 模板」映射。
 * 每次改动先在本地草稿上即时生效，抖动结束后自动写入数据库并弹「撤销」提示。
 */
private data class PlanDraft(
    val mode: String,
    val cycleLength: Int,
    val slots: Map<Int, String>
)

/** 从槽位表里取某一模式下已启用且模板仍可用的「天 → 模板」映射。 */
private fun slotsForMode(
    slots: List<PlanSlotEntity>,
    mode: String,
    activeIds: Set<String>
): Map<Int, String> =
    slots.asSequence()
        .filter { TrainingPlanRules.normalizeMode(it.mode) == mode && it.enabled }
        .mapNotNull { slot -> slot.templateId?.takeIf { it in activeIds }?.let { slot.dayIndex to it } }
        .toMap()

@Composable
internal fun TrainingPlanEditorPanel(
    vm: FitNoteViewModel,
    templates: List<TemplateEntity>,
    nav: NavController
) {
    val savedPlan by vm.plan.collectAsStateWithLifecycle()
    val savedSlots by vm.planSlots.collectAsStateWithLifecycle()
    val hasBackup by vm.hasImportBackup.collectAsStateWithLifecycle()
    // 导出计划文本时在正文里展示每天模板的动作与目标组数（只用于人读展示，不参与导入匹配）。
    val allActions by vm.actions.collectAsStateWithLifecycle()
    val allTemplateActions by vm.templateActions.collectAsStateWithLifecycle()
    // 每次进入分化计划页都重新核对导入前备份是否存在。
    LaunchedEffect(Unit) { vm.refreshImportBackup() }
    var showTextExchange by remember { mutableStateOf(false) }
    var menuExpanded by remember { mutableStateOf(false) }
    var pickerIndex by remember { mutableStateOf<Int?>(null) }
    var pickerAnchor by remember { mutableStateOf(Rect.Zero) }
    val pickerRowBounds = remember { mutableStateMapOf<Int, Rect>() }
    // 按天数循环里删除「有训练安排的那天」前的二次确认目标。
    var pendingDeleteIndex by remember { mutableStateOf<Int?>(null) }
    val active = remember(templates) {
        templates.filter { it.deletedAt == null }.sortedWith(
            compareBy<TemplateEntity> { it.position }.thenBy { it.id }
        )
    }
    val activeIds = remember(active) { active.mapTo(mutableSetOf()) { it.id } }

    fun draftFromDb(): PlanDraft {
        val m = TrainingPlanRules.normalizeMode(savedPlan?.mode.orEmpty())
        return PlanDraft(
            m,
            TrainingPlanRules.planLength("cycle", savedPlan?.cycleLength ?: 3),
            slotsForMode(savedSlots, m, activeIds)
        )
    }

    val initial = remember { draftFromDb() }
    var mode by remember { mutableStateOf(initial.mode) }
    var cycleLength by remember { mutableIntStateOf(initial.cycleLength) }
    val cycleSlots = remember {
        mutableStateMapOf<Int, String>().apply { putAll(slotsForMode(savedSlots, "cycle", activeIds)) }
    }
    val weeklySlots = remember {
        mutableStateMapOf<Int, String>().apply { putAll(slotsForMode(savedSlots, "weekly", activeIds)) }
    }
    // 最近一次已落库（或已知的库内版本）的草稿；撤销就回到它。
    var committed by remember { mutableStateOf(initial) }

    val activeSlots = if (mode == "cycle") cycleSlots else weeklySlots
    val count = TrainingPlanRules.planLength(mode, cycleLength)
    val draft = PlanDraft(mode, cycleLength, activeSlots.filterKeys { it in 0 until count })

    fun persist(d: PlanDraft) {
        vm.savePlan(d.mode, d.cycleLength, d.slots.toList(), announce = false)
    }

    fun applyToLocal(d: PlanDraft) {
        mode = d.mode
        cycleLength = d.cycleLength
        if (d.mode == "cycle") {
            cycleSlots.clear()
            cycleSlots.putAll(d.slots)
        } else {
            weeklySlots.clear()
            weeklySlots.putAll(d.slots)
        }
    }

    fun undoTo(target: PlanDraft) {
        applyToLocal(target)
        committed = target
        persist(target)
        FitToastBus.show("已撤销")
    }

    fun commitNow() {
        val d = draft
        if (d == committed) return
        val prev = committed
        committed = d
        persist(d)
        FitToastBus.showUndo("分化计划已保存", tag = PLAN_AUTOSAVE_TOAST_TAG) { undoTo(prev) }
    }

    // 数据库里的计划被外部改写（导入计划文本、恢复导入前备份）时，本地草稿跟随刷新。
    val dbMode = TrainingPlanRules.normalizeMode(savedPlan?.mode.orEmpty())
    val dbCycleLength = TrainingPlanRules.planLength("cycle", savedPlan?.cycleLength ?: 3)
    val dbCycleSlots = remember(savedSlots, activeIds) { slotsForMode(savedSlots, "cycle", activeIds) }
    val dbWeeklySlots = remember(savedSlots, activeIds) { slotsForMode(savedSlots, "weekly", activeIds) }
    val dbDraft = PlanDraft(dbMode, dbCycleLength, if (dbMode == "cycle") dbCycleSlots else dbWeeklySlots)
    LaunchedEffect(dbDraft) {
        if (dbDraft == committed) return@LaunchedEffect
        cycleSlots.clear()
        cycleSlots.putAll(dbCycleSlots)
        weeklySlots.clear()
        weeklySlots.putAll(dbWeeklySlots)
        mode = dbDraft.mode
        cycleLength = dbDraft.cycleLength
        committed = dbDraft
    }

    // 自动保存：草稿变化后等抖动窗口结束再落库。
    LaunchedEffect(draft) {
        if (draft == committed) return@LaunchedEffect
        delay(AUTO_SAVE_DEBOUNCE_MS)
        commitNow()
    }

    // 没等到抖动结束就离开页面时，把最后一份草稿补写进库，避免改动丢失。
    val latestDraft by rememberUpdatedState(draft)
    val latestCommitted by rememberUpdatedState(committed)
    DisposableEffect(Unit) {
        onDispose {
            if (latestDraft != latestCommitted) {
                vm.savePlan(
                    latestDraft.mode,
                    latestDraft.cycleLength,
                    latestDraft.slots.toList(),
                    announce = false
                )
            }
        }
    }

    fun useMode(next: String) {
        if (next == mode) return
        // 切模式前先把上一批未落盘的改动写入，避免被切换吞掉。
        commitNow()
        mode = next
    }

    /**
     * 步进调整循环长度（±1）。缩短时如果被裁掉的最后一天已经安排了训练模板，直接拦住：
     * 必须先把那天设为休息日，才能缩短循环长度。
     */
    fun stepLength(delta: Int) {
        val target = (count + delta).coerceIn(1, TrainingPlanRules.MAX_CYCLE_DAYS)
        if (target == count) return
        if (target < count) {
            val blocked = (target until count).firstOrNull { cycleSlots[it] != null }
            if (blocked != null) {
                FitToastBus.show("第 ${blocked + 1} 天已安排训练，先把它设为休息日才能缩短循环长度")
                return
            }
        }
        cycleLength = target
    }

    fun removeCycleDay(index: Int) {
        if (mode != "cycle" || count <= 1) return
        for (position in index until count - 1) {
            val next = cycleSlots[position + 1]
            if (next == null) cycleSlots.remove(position) else cycleSlots[position] = next
        }
        cycleSlots.remove(count - 1)
        cycleLength = count - 1
    }

    fun dayLabel(index: Int): String =
        if (mode == "weekly") WEEKDAY_LABELS.getOrElse(index) { "周 ${index + 1}" } else "第 ${index + 1} 天"

    fun storedSlot(index: Int): PlanSlotEntity? = savedSlots.firstOrNull {
        TrainingPlanRules.normalizeMode(it.mode) == mode && it.dayIndex == index
    }

    val menuItems = buildList {
        add(FitMenuItem("exchange", "复制 / 导入计划文本"))
        add(FitMenuItem("share", "分享当前计划"))
        if (hasBackup) add(FitMenuItem("restoreImport", "恢复导入前的计划", divider = true))
    }
    val planShareSource = rememberContainerSource("plan-sharing", ContainerSourceShape.Circle)
    val createTemplateSource = rememberContainerSource("template/_new", ContainerSourceShape.Capsule)

    // 整张面板随页面滚动：用扁平纯色卡片底（浅 #FFFFFF / 深 #1C1C1C），不采样背景做实时模糊/折射。
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("training-plan-panel")
            .fitGlassCardSurface(RoundedCornerShape(28.dp))
            .padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "分化计划",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            FitIconDropdown(
                expanded = menuExpanded,
                onExpandedChange = { menuExpanded = it },
                items = menuItems,
                onItemClick = { index ->
                    menuExpanded = false
                    when (menuItems.getOrNull(index)?.key) {
                        "exchange" -> showTextExchange = true
                        "share" -> {
                            planShareSource.record()
                            nav.navigate("plan-sharing?autoPublish=true")
                        }
                        "restoreImport" -> vm.restoreImportedPlan()
                    }
                },
                iconRes = R.drawable.ic_more_vertical,
                modifier = Modifier.containerSource(planShareSource).testTag("plan-more-menu"),
                contentDescription = "更多计划操作"
            )
        }
        Text("设置循环或按周计划，首页会依据最近训练记录推断当前建议。", color = MaterialTheme.colorScheme.onSurfaceVariant)
        savedPlan?.let {
            Text(
                if (it.enabled) "原版分化计划：已启用" else "原版分化计划：已停用，内容仍保留",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
        }
        FitSegmentedControl(
            selectedIndex = if (mode == "weekly") 1 else 0,
            onSelect = { useMode(if (it == 1) "weekly" else "cycle") },
            items = listOf("按天数", "按周"),
            modifier = Modifier.fillMaxWidth().testTag("plan-mode-segmented")
        )
        if (mode == "cycle") {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "循环长度",
                    Modifier.weight(1f),
                    fontWeight = FontWeight.SemiBold
                )
                // 普通圆形 − / + 按钮，天数居中显示。
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    RoundStepButton(
                        plus = false,
                        enabled = cycleLength > 1,
                        onClick = { stepLength(-1) },
                        description = "缩短循环长度",
                        modifier = Modifier.testTag("plan-cycle-minus")
                    )
                    Text(
                        "$cycleLength 天",
                        Modifier.widthIn(min = 52.dp).testTag("plan-cycle-value"),
                        textAlign = TextAlign.Center,
                        fontWeight = FontWeight.SemiBold
                    )
                    RoundStepButton(
                        plus = true,
                        enabled = cycleLength < TrainingPlanRules.MAX_CYCLE_DAYS,
                        onClick = { stepLength(1) },
                        description = "增加循环长度",
                        modifier = Modifier.testTag("plan-cycle-plus")
                    )
                }
            }
        }
        if (active.isEmpty()) {
            Text("当前没有可用模板；可先保存休息计划，或创建模板后安排训练。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            LiquidGlassButton(
                text = "去创建模板",
                onClick = {
                    createTemplateSource.record()
                    nav.navigate("template/_new")
                },
                tint = MaterialTheme.colorScheme.primary,
                compact = true,
                modifier = Modifier.containerSource(createTemplateSource)
            )
        }
        // 每天压成一行：点开后再选模板 / 设休息 / 删除此日，二级操作不再常驻页面。
        // 列表不加底色，只保留行间分隔线，像导航列表一样贴在卡片上。
        FitListSection(
            modifier = Modifier.fillMaxWidth().testTag("plan-day-list")
        ) {
            repeat(count) { index ->
                val current = activeSlots[index]?.let { id -> active.firstOrNull { it.id == id } }
                val stored = storedSlot(index)
                val missing = current == null && stored?.enabled == true &&
                    (stored.templateId == null || stored.templateId !in activeIds)
                FitListRow(
                    title = dayLabel(index),
                    value = when {
                        current != null -> current.name
                        missing -> "原模板不可用"
                        else -> "休息日"
                    },
                    leading = {
                        if (current != null) {
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .background(colorFromHex(current.color, MaterialTheme.colorScheme.primary))
                            )
                        } else {
                            // 休息 / 缺模板也占一个空心圆，保证各行标题左对齐。
                            Box(
                                Modifier
                                    .size(16.dp)
                                    .clip(CircleShape)
                                    .border(
                                        1.5.dp,
                                        if (missing) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                                        else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f),
                                        CircleShape
                                    )
                            )
                        }
                    },
                    chevron = true,
                    destructive = missing,
                    showTopDivider = index > 0,
                    roundTop = index == 0,
                    roundBottom = index == count - 1,
                    onClick = {
                        pickerAnchor = pickerRowBounds[index] ?: Rect.Zero
                        pickerIndex = if (pickerIndex == index) null else index
                    },
                    modifier = Modifier
                        .onGloballyPositioned { pickerRowBounds[index] = it.boundsInWindow() }
                        .testTag("plan-day-$index")
                )
            }
        }
        Text(
            "点某一天可更换模板、设为休息或删除；改动会自动保存。",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }

    pickerIndex?.let { index ->
        val current = activeSlots[index]?.let { id -> active.firstOrNull { it.id == id } }
        val stored = storedSlot(index)
        val missing = current == null && stored?.enabled == true &&
            (stored.templateId == null || stored.templateId !in activeIds)
        val canDelete = mode == "cycle" && count > 1
        GlassV4Dialog(
            visible = true,
            sourceBounds = pickerAnchor,
            onDismissRequest = { pickerIndex = null },
            style = GlassV4DialogStyles.Large.copy(anchorCornerRadius = 0.dp)
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
                    .testTag("plan-template-picker"),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // 标题行：标题 + 右上角 × 关闭；点某一项立即生效并关闭。
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        dayLabel(index),
                        Modifier.weight(1f),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                    DialogCloseIcon(onClick = { pickerIndex = null }, modifier = Modifier.testTag("plan-template-picker-close"))
                }
                if (missing) {
                    Text(
                        "原模板“${stored.templateName.ifBlank { "已缺失" }}”不可用；请选择训练模板或设为休息。",
                        modifier = Modifier.testTag("plan-day-$index-missing"),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                FitListSection(
                    modifier = Modifier.fillMaxWidth().testTag("plan-template-picker-list")
                ) {
                    FitListRow(
                        title = "休息日",
                        subtitle = if (mode == "weekly") "按周计划本日休息" else "本日为休息，不计入力量训练容量",
                        leading = {
                            Box(
                                Modifier
                                    .size(18.dp)
                                    .clip(CircleShape)
                                    .border(1.5.dp, MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.32f), CircleShape)
                            )
                        },
                        checked = current == null && !missing,
                        roundTop = true,
                        roundBottom = active.isEmpty(),
                        onClick = {
                            activeSlots.remove(index)
                            pickerIndex = null
                        },
                        modifier = Modifier.testTag("plan-day-$index-rest-option")
                    )
                    active.forEachIndexed { tIndex, template ->
                        FitListRow(
                            title = template.name,
                            leading = {
                                Box(
                                    Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(colorFromHex(template.color, MaterialTheme.colorScheme.primary))
                                )
                            },
                            checked = current?.id == template.id,
                            showTopDivider = true,
                            roundBottom = tIndex == active.lastIndex,
                            onClick = {
                                activeSlots[index] = template.id
                                pickerIndex = null
                            },
                            modifier = Modifier.testTag("plan-template-option-${template.id}")
                        )
                    }
                }
                if (canDelete) {
                    FitListSection(
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        FitListRow(
                            title = "删除此日",
                            destructive = true,
                            roundTop = true,
                            roundBottom = true,
                            onClick = {
                                // 带计划（已有模板或原模板不可用）的那天删除前要二次确认；纯休息日直接删。
                                if (current != null || missing) {
                                    pendingDeleteIndex = index
                                } else {
                                    removeCycleDay(index)
                                }
                                pickerIndex = null
                            },
                            modifier = Modifier.testTag("plan-day-$index-remove")
                        )
                    }
                }
            }
        }
    }
    // 删除有训练安排的那一天：二次确认（纯休息日不走这里）。
    pendingDeleteIndex?.let { index ->
        val targetName = activeSlots[index]?.let { id -> active.firstOrNull { it.id == id }?.name }
        val storedName = storedSlot(index)?.templateName?.ifBlank { null } ?: "已缺失"
        val nextCount = (count - 1).coerceAtLeast(1)
        GlassAlertV4(
            onDismissRequest = { pendingDeleteIndex = null },
            modifier = Modifier.testTag("plan-delete-day-dialog"),
            title = { Text("删除${dayLabel(index)}？") },
            text = {
                Text(
                    buildString {
                        if (targetName != null) {
                            append("${dayLabel(index)}已安排「$targetName」训练")
                        } else {
                            append("${dayLabel(index)}的原模板“$storedName”不可用")
                        }
                        append("，删除后后面几天会依次前移，循环长度变为 $nextCount 天。")
                    }
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteIndex = null
                        removeCycleDay(index)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("plan-delete-day-confirm")
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteIndex = null },
                    modifier = Modifier.testTag("plan-delete-day-cancel")
                ) { Text("取消") }
            }
        )
    }
    if (showTextExchange) {
        PlanExchangeDialog(
            plan = savedPlan,
            slots = savedSlots,
            templates = templates,
            actions = allActions,
            templateActions = allTemplateActions,
            onDismiss = { showTextExchange = false },
            onConfirm = { importedMode, importedLength, importedSlots ->
                vm.savePlan(importedMode, importedLength, importedSlots)
                showTextExchange = false
            }
        )
    }
}

/** 普通圆形 − / + 步进按钮：纯色圆底 + 居中线条图标，不用液态玻璃和 Mochi 胶囊按钮。 */
@Composable
private fun RoundStepButton(
    plus: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    description: String,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val glyph = if (enabled) colors.onSurface else colors.onSurface.copy(alpha = 0.3f)
    Box(
        modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(if (enabled) colors.surfaceVariant else colors.surfaceVariant.copy(alpha = 0.5f))
            .semantics {
                contentDescription = description
                role = Role.Button
            }
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(14.dp)) {
            val stroke = 2.dp.toPx()
            drawLine(
                glyph,
                Offset(0f, size.height / 2f),
                Offset(size.width, size.height / 2f),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            if (plus) {
                drawLine(
                    glyph,
                    Offset(size.width / 2f, 0f),
                    Offset(size.width / 2f, size.height),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round
                )
            }
        }
    }
}