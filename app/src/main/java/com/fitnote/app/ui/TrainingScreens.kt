package com.fitnote.app.ui

import com.fitnote.app.ui.components.GlassAlertV4
import com.fitnote.app.ui.components.AnimatedCardEnter
import com.fitnote.app.ui.components.AnimatedSetRow
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.MochiDropdownSelector
import com.fitnote.app.ui.components.GlassDropdownOption
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassV4StandaloneDialog
import com.fitnote.app.ui.components.LocalContainerTransformBack
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.SheetHeightMode
import com.fitnote.app.ui.components.LocalMotionEnabled
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.LocalWorkoutShare
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassSlider
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.ShareStaggerItem
import com.fitnote.app.ui.components.SwipeDragReorderColumn
import com.fitnote.app.ui.components.StaggerRevealItem
import com.fitnote.app.ui.components.rememberDragReorderState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.components.rememberFinishEmphasis
import com.fitnote.app.ui.components.rememberFitHaptics
import com.fitnote.app.ui.components.rememberStaggerReveal
import com.fitnote.app.ui.components.rememberTickPulse
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.TopChromeFade
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.rememberTopChromeState
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.layout.onSizeChanged

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.ui.components.fitInkSecondary
import com.fitnote.app.ui.components.fitInkTertiary
import com.fitnote.app.ui.components.fitSoftFill
import com.fitnote.app.ui.components.fitUiDark
import androidx.compose.ui.zIndex
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.data.*
import com.fitnote.app.domain.*
import com.kyant.backdrop.drawPlainBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.runtimeShaderEffect
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.LocalDate
import kotlin.math.abs
import kotlin.math.roundToInt


@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutScreen(vm: FitNoteViewModel, nav: NavController, date: String) {
    val days by vm.days.collectAsStateWithLifecycle()
    val snapshots by vm.dayTemplates.collectAsStateWithLifecycle()
    val dayActions by vm.dayActions.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val actionCategories by vm.actionCategories.collectAsStateWithLifecycle()
    val draft by vm.dao.observeDraft(date).collectAsState(initial = null)
    val scroll = rememberScrollState()
    val day = days.firstOrNull { it.date == date }
    val snapshot = snapshots.firstOrNull { it.date == date && !it.isAerobic }
    val today = LocalDate.now().toString()
    val resolution = vm.resolve(date, day)
    val entryIdsWithStages = remember(stages) { stages.mapTo(mutableSetOf()) { it.entryId } }
    val validSets = entries.count { entry ->
        entry.date == date && !entry.isPlaceholder && entry.id in entryIdsWithStages
    }
    var complexActionId by remember { mutableStateOf<String?>(null) }
    var complexSeed by remember { mutableStateOf<List<Pair<String, String>>?>(null) }
    var complexMode by remember { mutableStateOf<BodyweightMode?>(null) }
    var complexSwitchable by remember { mutableStateOf(false) }
    var complexSide by remember { mutableStateOf<SetSide?>(null) }
    var editingEntryId by remember { mutableStateOf<String?>(null) }
    val cardStateStore = remember { WorkoutCardStateStore(vm.getApplication<android.app.Application>()) }
    // 训练页列内算出的“下一组提醒”顺序与有效目标组数（无目标动作沿用上次组数），供组编辑器保存后启动休息使用。
    var restTargets by remember(date) { mutableStateOf(emptyList<String>() to emptyMap<String, Int>()) }
    var restOpenAsFinished by remember { mutableStateOf(false) }
    var restOverlayOpen by remember { mutableStateOf(false) }
    // 悬浮窗点按后的一次性提示：不依赖生命周期恢复时机，收集到就立刻展开倒计时弹窗。
    LaunchedEffect(Unit) {
        com.fitnote.app.platform.RestCountdownPrompt.pending.collect { pending ->
            if (pending) {
                // 通知栏“休息结束”点进来时计时已停止，直接以结束态弹出；运行中点按则照常显示剩余时间。
                restOpenAsFinished = vm.timer.value?.running != true
                restOverlayOpen = true
                com.fitnote.app.platform.RestCountdownPrompt.consume()
            }
        }
    }
    var confirmFinish by remember(date) { mutableStateOf(false) }
    var dayActionEditorOpen by remember(date) { mutableStateOf(false) }
    var pendingDayActionRemoval by remember(date) { mutableStateOf<Pair<String, Int>?>(null) }
    val sheetHost = LocalGlassSheetHost.current
    LaunchedEffect(draft?.scrollOffset) { draft?.scrollOffset?.let { if (it > 0) scroll.scrollTo(it) } }
    val colors = MaterialTheme.colorScheme
    val pageDark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val topChrome = rememberTopChromeState()
    val topBarHeight = topChrome.chromeHeight()
    val workoutOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    // —— 日历→训练页共享元素 + 错峰入场 ——
    // 只有从日历带共享元素导航进来时才会认领到会话；普通入口（通知栏、恢复会话等）为 null，页面保持原样。
    val shareHost = LocalWorkoutShare.current
    val sharedClaim = remember(date) { shareHost?.claimForWorkout(date) }
    val activeShare = shareHost?.session?.takeIf { it === sharedClaim }
    val shareScope = rememberCoroutineScope()
    // 训练页被 NavHost 真正移除时通知会话：FitNoteRoot 等这个信号才清理会话，
    // 否则退场占位动画期间会话先被清掉会让隐藏中的训练页整页露出来闪一帧。
    DisposableEffect(Unit) { onDispose { sharedClaim?.markScreenDisposed() } }
    SideEffect { sharedClaim?.anchorReady = snapshot != null }
    // 模板写入超时/失败兜底：会话结束、回退到正常的「选择今天要用的模板」状态。
    LaunchedEffect(sharedClaim, snapshot) {
        val s = sharedClaim ?: return@LaunchedEffect
        if (snapshot == null) {
            delay(1800)
            if (snapshot == null) shareHost?.abort(s)
        }
    }
    val containerBack = LocalContainerTransformBack.current
    val handleWorkoutBack: () -> Unit = {
        val s = activeShare
        if (containerBack != null) {
            // 日历→训练页走统一容器变换：返回按钮与系统预测性返回共用同一条收回来源元素的路径。
            containerBack()
        } else if (s != null && !s.reversedDone && !s.reversing) {
            shareHost?.startReverse(s, shareScope) { nav.popBackStack() }
        } else if (s == null) {
            nav.popBackStack()
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
        if (snapshot == null) {
            // 共享元素入场但当天模板快照还在异步写入：先留空（顶栏标题用会话携带的模板名），写好后内容再错峰出现。
            if (activeShare == null) Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState(), overscrollEffect = workoutOverscrollEffect)
                    .padding(top = topBarHeight + 12.dp)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("选择今天要用的模板", fontWeight = FontWeight.SemiBold)
                templates.filter { it.deletedAt == null }.forEach { tpl ->
                    Panel(Modifier.fillMaxWidth().clickable { vm.applyTemplate(date, tpl.id) }) { Text(tpl.name, fontWeight = FontWeight.Bold); Text("点击应用；之后可返回日历查看", style = MaterialTheme.typography.bodySmall) }
                }
                if (templates.none { it.deletedAt == null }) EmptyHint("没有可用模板。请先导入备份或创建模板。")
            }
        } else Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(scroll, overscrollEffect = workoutOverscrollEffect)
                .padding(horizontal = 14.dp)
                .padding(top = topBarHeight + 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val snapshotActions = dayActions.filter { it.date == date && it.templateId == snapshot.id }
            val controlledActionIds = snapshotActions.mapTo(mutableSetOf()) { it.actionId }
            val planned = snapshotActions.filter { it.included }.sortedBy { it.position }
            val extra = entries.filter {
                it.date == date && it.actionId !in controlledActionIds
            }.map { it.actionId }.distinct()
            val cardItems = planned.map { it.actionId to it.targetSets } + extra.map { it to 0 }
            val cardActionIds = cardItems.map { it.first }
            // 新动作卡入场：和上一帧对比，只给本次新出现的动作卡播一次淡入 + 上移。
            val previousCardIds = remember(date) { mutableStateOf<Set<String>?>(null) }
            val currentCardIds = cardActionIds.toSet()
            val freshCardActionIds = previousCardIds.value?.let { prev -> currentCardIds - prev }.orEmpty()
            SideEffect { if (previousCardIds.value != currentCardIds) previousCardIds.value = currentCardIds }
            // 所有动作卡共用一次历史事实扫描；逐卡各算一次会把全量组记录反复排序。
            // 这一大段主线程计算会拖慢训练页首帧（点击后先空白一下才出页面），先给空结果让首帧立刻画出来，
            // 再在后台线程算好后更新卡片里的历史提示。
            var comparisons by remember(cardActionIds, date, entries, stages, actions, days, snapshots) {
                mutableStateOf<Map<String, TrainingCardComparison>>(emptyMap())
            }
            LaunchedEffect(cardActionIds, date, entries, stages, actions, days, snapshots) {
                if (cardActionIds.isEmpty()) {
                    comparisons = emptyMap()
                } else {
                    val computed = withContext(Dispatchers.Default) {
                        TrainingCardComparisonRules.calculateAll(
                            trainingDate = date,
                            entries = entries,
                            stages = stages,
                            actions = cardActionIds.map { id -> actions.firstOrNull { it.id == id } },
                            days = days,
                            dayTemplates = snapshots
                        )
                    }
                    // 共享元素入场：等错峰入场播完再回填历史提示数据。否则卡片刚浮现时整列重组一次，
                    // 会卡住入场动画，出现「只有顶栏、下面空着」的停顿。
                    val claim = sharedClaim
                    if (claim != null) {
                        withTimeoutOrNull(1200) { snapshotFlow { claim.contentStarted }.first { it } }
                        delay(700)
                    }
                    comparisons = computed
                }
            }
            // 当天动作顺序（模板内动作按顺序，外加没有配置到模板的补录动作）。
            val orderedActionIds = cardItems.map { it.first }
            // 有效目标组数：模板/当天动作自带目标就用它；手动加入当天或旧导入数据没有目标（0）时，
            // 优先沿用该动作上次有效训练的组数，没有历史就按新增模板动作的默认 3 组，
            // 进度分母、自动收起和“下一组”提醒共用同一口径。
            val effectiveTargets = cardItems.associate { (id, rawTarget) ->
                id to effectiveGoalSets(rawTarget, comparisons[id]?.latestSets?.size ?: 0)
            }
            val doneCountsByAction = remember(entries, date, entryIdsWithStages) {
                entries
                    .filter { it.date == date && !it.isPlaceholder && it.id in entryIdsWithStages }
                    .groupBy { it.actionId }
                    .mapValues { (_, list) -> TrainingRules.recordedSetCount(list.map { it.side }) }
            }
            // 组编辑器保存后启动休息也要拿到同一份顺序与目标，先把它们同步到外层状态。
            val currentRestTargets = orderedActionIds to effectiveTargets
            SideEffect { if (restTargets != currentRestTargets) restTargets = currentRestTargets }
            // 手动点“开始休息 / 重新计时 / 再来一组”时也要带上“下一组”的动作名（与录完一组自动开始休息一致），
            // 取当天按顺序第一个还没练满目标组数的动作；都练满了就取最后一个动作。
            val nextActionLabel = remember(planned, extra, entries, actions, date, entryIdsWithStages, comparisons, effectiveTargets) {
                val validByAction = entries
                    .filter { it.date == date && !it.isPlaceholder && it.id in entryIdsWithStages }
                    .groupBy { it.actionId }
                val doneByAction = doneCountsByAction
                val nextId = planned.firstOrNull {
                    (doneByAction[it.actionId] ?: 0) < (effectiveTargets[it.actionId] ?: it.targetSets)
                }?.actionId
                    ?: extra.firstOrNull { (doneByAction[it] ?: 0) == 0 }
                    ?: planned.lastOrNull()?.actionId
                    ?: extra.firstOrNull()
                nextId?.let { id ->
                    val action = actions.firstOrNull { it.id == id }
                    val name = action?.name?.trim()?.takeIf { it.isNotEmpty() } ?: return@remember null
                    if (action.resolvedRecordMode() == ActionRecordMode.SIDE_SPLIT) {
                        "$name · ${nextSideFor(validByAction[id].orEmpty()).label}"
                    } else {
                        name
                    }
                }
            }
            ShareStaggerItem(staggerIndex = 1) {
                RestTimerPanel(
                    vm = vm,
                    date = date,
                    nextActionLabel = nextActionLabel,
                    overlayOpen = restOverlayOpen,
                    onOverlayOpenChange = { restOverlayOpen = it },
                    openAsFinished = restOpenAsFinished,
                    onOpenAsFinishedConsumed = { restOpenAsFinished = false }
                )
            }
            cardItems.forEachIndexed { cardIndex, (actionId, target) ->
                val action = actions.firstOrNull { it.id == actionId }
                val actionEntries = entries.filter { it.date == date && it.actionId == actionId }.sortedBy { it.position }
                val matchingDraft = draft?.takeIf { it.selectedActionId == actionId }
                val comparison = remember(actionId, date, comparisons) {
                    comparisons[actionId] ?: TrainingCardComparison(
                        actionId = actionId,
                        trainingDate = date,
                        latestDate = null,
                        latestSets = emptyList(),
                        sets = emptyList()
                    )
                }
                ShareStaggerItem(staggerIndex = 2 + cardIndex) {
                AnimatedCardEnter(animateIn = actionId in freshCardActionIds) {
                ActionEntryCard(
                    action = action, actionId = actionId, target = target, entries = actionEntries, stages = stages,
                    comparison = comparison,
                    initialWeight = matchingDraft?.weightInput.orEmpty(),
                    initialReps = matchingDraft?.repsInput.orEmpty(),
                    settings = settings,
                    date = date,
                    cardState = cardStateStore,
                    // 当天训练页当前顺序里的最后一张动作卡：它收起（手动或自动）即视为今天的训练结束。
                    isLastCard = date == today && cardIndex == cardItems.lastIndex,
                    onLastCardCollapsed = { vm.finishTrainingOnLastCardCollapsed(date) },
                    onHistory = { nav.navigate("action-history/${Uri.encode(actionId)}") },
                    onAdd = { w, r, inputMode, side ->
                        val reps = r.toIntOrNull()?.takeIf { it > 0 }
                        val weightValue = if (inputMode == BodyweightMode.BODYWEIGHT) 0.0 else (w.toDoubleOrNull() ?: 0.0)
                        if (reps == null) {
                            false
                        } else {
                            val switchable = isSwitchableMode(action?.bodyweightMode)
                            vm.saveEntry(
                                date, actionId, SetType.NORMAL, listOf(reps to weightValue),
                                side = side?.key,
                                mode = if (switchable) inputMode.name else null
                            )
                            vm.clearDraft(date)
                            startRestAfterSet(
                                vm, date, actionId, effectiveTargets[actionId] ?: target, side,
                                orderedActionIds, effectiveTargets
                            ) { restOverlayOpen = true }
                            true
                        }
                    },
                    onComplex = { seedStages, inputMode, side ->
                        complexSeed = seedStages
                        complexMode = inputMode
                        complexSwitchable = isSwitchableMode(action?.bodyweightMode)
                        complexSide = side
                        complexActionId = actionId
                        editingEntryId = null
                    },
                    onEdit = { entry, placeholderSide ->
                        complexSeed = null
                        complexMode = null
                        complexSwitchable = false
                        complexSide = if (entry.isPlaceholder) placeholderSide else null
                        complexActionId = actionId
                        editingEntryId = entry.id
                    },
                    onDelete = { entry -> vm.deleteEntry(entry.id) },
                    onDraft = { w, r -> vm.saveDraft(date, snapshot.id, scroll.value, w, r, actionId) }
                )
                }
                }
            }
            if (date == today && validSets > 0 && resolution.state in setOf(SessionState.ACTIVE, SessionState.COMPLETED)) {
                ShareStaggerItem(staggerIndex = 2 + cardItems.size) {
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(if (resolution.state == SessionState.ACTIVE) "训练进行中" else "本次训练已完成", fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Text(
                                if (resolution.state == SessionState.ACTIVE) "点「结束训练」手动完成，或收起最后一张动作卡片自动完成。"
                                else "继续录入、修改或删除有效组会重新进入训练中。",
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = fitInkSecondary()
                            )
                        }
                        // 白底带阴影的蓝字按钮（与原版 LiquidGlassButton 风格一致）：不抢主行动，但明确可点。
                        LiquidGlassButton(
                            text = if (resolution.state == SessionState.ACTIVE) "结束训练" else "已结束",
                            onClick = { confirmFinish = true },
                            enabled = resolution.state == SessionState.ACTIVE,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.testTag("finish-training")
                        )
                    }
                }
                }
            }
            Spacer(Modifier.height(80.dp))
        }
        }
        ShareStaggerItem(staggerIndex = 0, modifier = Modifier.align(Alignment.TopCenter), instant = true) {
            TopChromeFade(
                state = topChrome,
                backdrop = combined,
                tintIntensity = if (pageDark) 0.74f else 0.62f,
                modifier = Modifier,
                extraHeight = 26.dp
            )
        }
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            ShareStaggerItem(staggerIndex = 0, modifier = Modifier.align(Alignment.TopCenter), instant = true) {
            TopChrome(
                state = topChrome,
                modifier = Modifier.testTag("workout-top-bar")
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GlassBackButton(onClick = handleWorkoutBack, modifier = Modifier.testTag("workout-back"))
                    Column(Modifier.weight(1f).padding(horizontal = 8.dp)) {
                        val titleStyle = MaterialTheme.typography.titleLarge
                        val titleModifier = if (activeShare != null) {
                            Modifier
                                .onGloballyPositioned { coords ->
                                    activeShare.reportTarget(
                                        coords.boundsInRoot(),
                                        with(density) { titleStyle.fontSize.toPx() }
                                    )
                                }
                                .graphicsLayer { alpha = if (activeShare.titleLanded) 1f else 0f }
                        } else Modifier
                        Text(
                            snapshot?.name ?: activeShare?.titleText ?: "安排训练",
                            style = titleStyle,
                            fontWeight = FontWeight.Bold,
                            modifier = titleModifier
                        )
                        Text("$date · ${stateLabel(resolution.state)}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (snapshot != null) {
                        LiquidGlassButton(
                            text = "调整动作",
                            onClick = { dayActionEditorOpen = true },
                            compact = true,
                            modifier = Modifier.testTag("adjust-day-actions")
                        )
                    }
                }
            }
            }
        }
    }
    // sheetHost 保存的是注册那一刻的 lambda；用 rememberUpdatedState 让已打开的弹窗始终读到
    // 最新的 Room 数据，避免“排序已落库但弹窗还渲染旧列表”的回弹问题。
    val latestDayActions by rememberUpdatedState(dayActions)
    val latestEntries by rememberUpdatedState(entries)
    val latestActions by rememberUpdatedState(actions)
    val latestStages by rememberUpdatedState(stages)
    val latestSettings by rememberUpdatedState(settings)
    val daySheetOpen = dayActionEditorOpen && snapshot != null
    LaunchedEffect(daySheetOpen, snapshot?.id, sheetHost) {
        val snap = snapshot
        if (daySheetOpen && snap != null && sheetHost != null) {
            // 训练页「调整动作」：打开即一步弹到最高档，列表内部滚动。
            sheetHost.show(
                onDismissRequest = { if (pendingDayActionRemoval == null) dayActionEditorOpen = false },
                mode = SheetHeightMode.Full
            ) {
                DayActionEditorSheet(
                    date = date,
                    snapshotId = snap.id,
                    dayActions = latestDayActions,
                    entries = latestEntries,
                    actions = latestActions,
                    onDismiss = { if (pendingDayActionRemoval == null) dayActionEditorOpen = false },
                    onAdd = { actionId -> vm.addDayAction(date, actionId) },
                    onReorder = { orderedIds, onResult ->
                        vm.reorderDayActions(date, orderedIds, onResult)
                    },
                    onRemove = { actionId ->
                        vm.removeDayAction(date, actionId) { result ->
                            if (result is DayActionChangeResult.NeedsConfirmation) {
                                pendingDayActionRemoval = actionId to result.validSetCount
                            }
                        }
                    }
                )
            }
        } else if (sheetHost != null && complexActionId == null) {
            sheetHost.hide()
        }
    }
    val editingSheetOpen = complexActionId != null
    LaunchedEffect(editingSheetOpen, editingEntryId, sheetHost, complexMode, complexSwitchable, complexSide) {
        val actionId = complexActionId
        if (actionId != null && sheetHost != null) {
            val action = latestActions.firstOrNull { it.id == actionId }
            val libraryMode = action?.bodyweightMode?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() }
                ?: BodyweightMode.EXTERNAL
            val editing = latestEntries.firstOrNull { it.id == editingEntryId }
            val editingPlaceholder = editing?.isPlaceholder == true
            // 编辑已有记录用该记录自己的模式；新建/把占位组转为正式组用卡片当前选的模式。
            val sheetMode = if (editing != null && !editingPlaceholder) {
                TrainingRules.entryMode(editing.mode, action?.bodyweightMode)
            } else {
                complexMode ?: libraryMode
            }
            val sheetSwitchable = isSwitchableMode(action?.bodyweightMode)
            // 只在主输入框确有内容时带入已填的那一项，另一项保持空白；不再写死 8 次 / 20 kg。
            // 复合组气泡会把历史记录的全部阶段一起带入编辑器。
            val seeded = complexSeed?.let { rawStages ->
                val mapped = rawStages.map { (r, w) ->
                    r to if (sheetMode == BodyweightMode.BODYWEIGHT) "" else w
                }.filter { (r, w) -> r.isNotBlank() || w.isNotBlank() }
                mapped.ifEmpty { null }
            }
            val initialStages = when {
                editingPlaceholder -> listOf("" to "")
                editing != null -> latestStages
                    .filter { it.entryId == editing.id }
                    .sortedBy { it.position }
                    .map {
                        it.reps.toString() to if (sheetMode == BodyweightMode.BODYWEIGHT) "" else formatNumber(abs(it.weightKg))
                    }
                else -> seeded ?: listOf("" to "")
            }
            // 组记录编辑（复合组/单组）：沿用原来的两档抽屉（默认半屏，可拖到内容高度），仅背景改为不透明。
            sheetHost.show(
                onDismissRequest = {
                    complexActionId = null; editingEntryId = null; complexSeed = null
                    complexMode = null; complexSwitchable = false; complexSide = null
                },
                mode = SheetHeightMode.Detent
            ) {
                SetEditorSheet(
                    actionName = action?.name ?: "动作",
                    mode = sheetMode,
                    entryOrder = latestSettings.entryOrder,
                    initialIsPlaceholder = editingPlaceholder,
                    initialStages = initialStages,
                    onSave = { values ->
                        val input = values.map { (r, w) ->
                            (r.toIntOrNull() ?: 0) to if (sheetMode == BodyweightMode.BODYWEIGHT) 0.0
                            else (w.toDoubleOrNull() ?: Double.NaN)
                        }
                        val type = if (sheetMode == BodyweightMode.BODYWEIGHT) SetType.NORMAL
                        else TrainingRules.classifySetType(input.map { it.second })
                        val isNewSet = editing == null || editingPlaceholder
                        val savedSide = if (editing != null && !editingPlaceholder) null else complexSide
                        val savedModeParam = when {
                            editing != null && !editingPlaceholder -> editing.mode
                            sheetSwitchable -> sheetMode.name
                            else -> null
                        }
                        if (editingPlaceholder) {
                            vm.convertPlaceholder(requireNotNull(editing).id, type, input, side = savedSide?.key, mode = savedModeParam)
                        } else {
                            vm.saveEntry(date, actionId, type, input, editing?.id, side = savedSide?.key, mode = savedModeParam)
                        }
                        vm.clearDraft(date)
                        // 只有新增一组（含占位组转正）才自动开始休息；修改已有记录不动正在跑的计时。
                        if (isNewSet) {
                            val target = latestDayActions.firstOrNull {
                                it.date == date && it.actionId == actionId && it.included
                            }?.targetSets ?: 0
                            val restOrder = restTargets.first
                            val restTargetMap = restTargets.second
                            startRestAfterSet(
                                vm, date, actionId, restTargetMap[actionId] ?: target, savedSide,
                                restOrder, restTargetMap
                            ) { restOverlayOpen = true }
                        }
                        complexSeed = null; complexActionId = null; editingEntryId = null
                        complexMode = null; complexSwitchable = false; complexSide = null
                    }
                )
            }
        } else if (sheetHost != null && !dayActionEditorOpen) {
            sheetHost.hide()
        }
    }
    pendingDayActionRemoval?.let { (actionId, validSetCount) ->
        val actionName = actions.firstOrNull { it.id == actionId }?.name ?: "该动作"
        GlassAlertV4(
            onDismissRequest = { pendingDayActionRemoval = null },
            modifier = Modifier.testTag("day-action-remove-dialog"),
            title = { Text("从当天移除“$actionName”？") },
            text = {
                Text(
                    "该动作已有 $validSetCount 组有效记录。移除只会调整当天动作顺序，已记录的组仍会保留在历史、比较和统计中；以后重新加入时会继续使用同一动作。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        vm.removeDayAction(date, actionId, confirmed = true) {
                            pendingDayActionRemoval = null
                        }
                    },
                    modifier = Modifier.testTag("confirm-remove-day-action")
                ) { Text("移除动作，保留记录") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDayActionRemoval = null },
                    modifier = Modifier.testTag("cancel-remove-day-action")
                ) { Text("取消") }
            }
        )
    }
    if (confirmFinish) {
        GlassAlertV4(
            onDismissRequest = { confirmFinish = false },
            title = { Text("结束今天的训练？") },
            text = { Text("结束后训练状态立即变为“已完成”；再录入、修改或删除有效组会重新进入训练中。") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmFinish = false
                        vm.finishTraining(date)
                    },
                    modifier = Modifier.testTag("confirm-finish-training")
                ) { Text("确认结束") }
            },
            dismissButton = { TextButton(onClick = { confirmFinish = false }) { Text("取消") } }
        )
    }
    }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayActionEditorSheet(
    date: String,
    snapshotId: String,
    dayActions: List<DayActionEntity>,
    entries: List<EntryEntity>,
    actions: List<ActionEntity>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onReorder: (List<String>, (DayActionChangeResult) -> Unit) -> Unit,
    onRemove: (String) -> Unit
) {
    val rows = dayActions.filter { it.date == date && it.templateId == snapshotId }
    val controlledIds = rows.mapTo(mutableSetOf()) { it.actionId }
    val activeIds = rows.filter { it.included }.sortedBy { it.position }.map { it.actionId } +
        entries.asSequence()
            .filter { it.date == date && it.actionId !in controlledIds }
            .map { it.actionId }
            .distinct()
            .toList()
    val density = LocalDensity.current
    val spacingPx = with(density) { 10.dp.toPx() }
    // 与模板排序共用同一套绝对定位拖拽列：松手后卡片落回新槽位，其他卡片弹性让位；
    // 事实列表 activeIds 是唯一顺序来源，落库被拒绝时用 sync 回滚。
    val dragState = rememberDragReorderState(
        keys = activeIds,
        spacingPx = spacingPx,
        fallbackItemHeightPx = with(density) { 56.dp.toPx() }
    )
    val latestActiveIds by rememberUpdatedState(activeIds)
    val scroll = rememberScrollState()
    var viewport by remember { mutableStateOf<androidx.compose.ui.layout.LayoutCoordinates?>(null) }
    var searchQuery by remember(date, snapshotId) { mutableStateOf("") }
    val byId = actions.associateBy { it.id }
    val addable = actions.filter {
        it.deletedAt == null && !it.archived && it.id !in activeIds
    }
    val query = searchQuery.trim()
    val filteredAddable = if (query.isEmpty()) addable else addable.filter { it.name.contains(query, ignoreCase = true) }
    val orderedIds = dragState.order.toList()

    Column(
        Modifier
            .fillMaxWidth()
            .fillMaxHeight()
            .onGloballyPositioned { viewport = it }
            .verticalScroll(scroll)
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp)
            .testTag("day-action-editor"),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Column(Modifier.weight(1f)) {
                    Text("调整当天动作", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Text("只改变 $date；模板定义和其他日期不变。", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                // 右上角 × 关闭弹层（沿用原「完成」按钮的 testTag）。
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("day-action-close"))
            }
            Text("长按动作卡片或左侧手柄拖动排序；点右侧 × 移除动作。移除动作不会删除已记录的组。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (orderedIds.isEmpty()) {
                Text("当天当前没有动作，请从下方动作库加入。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            SwipeDragReorderColumn(
                keys = activeIds,
                state = dragState,
                onDragFinished = { newOrder ->
                    if (newOrder != latestActiveIds) {
                        onReorder(newOrder) { result ->
                            if (result is DayActionChangeResult.Rejected) dragState.sync(latestActiveIds)
                        }
                    }
                },
                onDeleteClick = { actionId -> onRemove(actionId) },
                modifier = Modifier.fillMaxWidth(),
                spacing = 10.dp,
                cornerRadius = 18.dp,
                actionWidth = 88.dp,
                actionLabel = "移除",
                // 调整动作抽屉里取消左滑移除，只保留右侧 × 移除与长按拖动排序。
                swipeEnabled = false,
                fallbackItemHeight = 56.dp,
                scrollState = scroll,
                viewportCoordinates = viewport,
                itemModifier = { actionId -> Modifier.fillMaxWidth().testTag("day-action-row-$actionId") },
                actionModifier = { actionId -> Modifier.testTag("day-action-swipe-remove-$actionId") }
            ) { actionId ->
                val index = orderedIds.indexOf(actionId)
                val actionName = byId[actionId]?.name ?: "已删除动作（历史保留）"
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .58f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 6.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier
                                .size(44.dp)
                                .testTag("day-action-drag-$actionId")
                                .semantics { contentDescription = "长按拖动排序 $actionName" },
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_drag_handle),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Text("${(index + 1).coerceAtLeast(1)}", Modifier.padding(horizontal = 6.dp), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                        Text(actionName, Modifier.weight(1f), fontWeight = FontWeight.SemiBold)
                        IconButton(
                            onClick = { onRemove(actionId) },
                            modifier = Modifier.size(40.dp).testTag("day-action-remove-$actionId")
                        ) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_close),
                                contentDescription = "移除 $actionName",
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }
            }
            HorizontalDivider()
            Text("加入动作库中的其他动作", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                modifier = Modifier.fillMaxWidth().testTag("day-action-search"),
                placeholder = { Text("搜索动作") },
                leadingIcon = {
                    Icon(
                        painter = painterResource(com.fitnote.app.R.drawable.ic_search),
                        contentDescription = null,
                        modifier = Modifier.size(20.dp)
                    )
                },
                trailingIcon = if (searchQuery.isNotEmpty()) {
                    {
                        IconButton(
                            onClick = { searchQuery = "" },
                            modifier = Modifier.testTag("day-action-search-clear")
                        ) {
                            Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_close),
                                contentDescription = "清空搜索",
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                } else null,
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
            if (addable.isEmpty()) {
                Text("动作库中的可用动作都已加入当天。", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else if (filteredAddable.isEmpty()) {
                Text("没有找到匹配“$query”的动作。", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.testTag("day-action-search-empty"))
            }
            filteredAddable.forEach { action ->
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(action.name, Modifier.weight(1f))
                    OutlinedButton(
                        onClick = { onAdd(action.id) },
                        modifier = Modifier.testTag("day-action-add-${action.id}")
                    ) { Text("加入当天") }
                }
            }
    }
}

@Composable
private fun RestTimerPanel(
    vm: FitNoteViewModel,
    date: String,
    nextActionLabel: String?,
    overlayOpen: Boolean,
    onOverlayOpenChange: (Boolean) -> Unit,
    openAsFinished: Boolean = false,
    onOpenAsFinishedConsumed: () -> Unit = {}
) {
    val timer by vm.timer.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // 状态栏倒计时通知既需要通知权限，也需要“休息计时”渠道没被关掉，两处任一不满足都提示去开启。
    var granted by remember { mutableStateOf(com.fitnote.app.platform.TimerScheduler.notificationsVisible(context)) }
    // 小米 HyperOS 没开「自启动」或「省电策略」不是「无限制」时，息屏后系统会冻结应用并缓存闹钟，到点不响铃、不震动。
    var alertState by remember {
        mutableStateOf(com.fitnote.app.platform.RestAlertPermissions.lockScreenAlertState(context))
    }
    val openAppInfoSettings: () -> Unit = {
        com.fitnote.app.platform.RestAlertPermissions.openAppInfo(context)
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        granted = com.fitnote.app.platform.TimerScheduler.notificationsVisible(context)
    }
    val openNotificationSettings: () -> Unit = {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            )
        }
        Unit
    }
    // 从系统通知设置 / 应用信息页返回或系统弹窗关闭后重新读取真实状态。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                granted = com.fitnote.app.platform.TimerScheduler.notificationsVisible(context)
                alertState = com.fitnote.app.platform.RestAlertPermissions.lockScreenAlertState(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val now by produceState(System.currentTimeMillis(), timer?.endAt) {
        while (true) { value = System.currentTimeMillis(); delay(1000) }
    }
    val running = timer?.running == true
    // 保存一组后自动开始休息、“再来一组”等入口不走“开始休息”按钮，这里统一在计时开始且缺权限时补一次申请；
    // 否则前台服务照跑，但状态栏不会出现倒计时通知。
    LaunchedEffect(running) {
        if (running && !granted &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            permission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }
    val remaining = if (running) (((timer?.endAt ?: 0) - now).coerceAtLeast(0) / 1000).toInt() else 0
    var restDraft by remember(settings.defaultRestSeconds) {
        // 加载旧的非 5 倍数时先归到最近档位显示。
        mutableStateOf(((settings.defaultRestSeconds + 2) / 5 * 5).coerceIn(15, 300).toFloat())
    }
    var wasRunning by remember { mutableStateOf(false) }
    var restFinished by rememberSaveable { mutableStateOf(false) }
    var lastDuration by remember { mutableIntStateOf(settings.defaultRestSeconds) }
    var lastRemaining by remember { mutableIntStateOf(0) }
    var lastEndAt by remember { mutableStateOf(0L) }
    LaunchedEffect(running, remaining) {
        if (running) {
            wasRunning = true
            lastDuration = timer?.durationSeconds ?: lastDuration
            lastEndAt = timer?.endAt ?: lastEndAt
            lastRemaining = remaining
            if (restFinished && remaining > 0) restFinished = false
            if (remaining <= 0) {
                // 提醒（响铃、震动、通知）统一由后台服务/广播在到点时触发一次；
                // 界面这里只切到“休息结束”状态，不再重复响铃或抢先销毁计时服务。
                restFinished = true
            }
        } else if (wasRunning) {
            wasRunning = false
            val endedNaturally = lastRemaining <= 0 ||
                (lastEndAt > 0 && System.currentTimeMillis() >= lastEndAt - 50)
            if (endedNaturally) {
                restFinished = true
            } else {
                restFinished = false
                onOverlayOpenChange(false)
            }
        }
    }
    LaunchedEffect(overlayOpen, openAsFinished) {
        if (overlayOpen && openAsFinished) {
            restFinished = true
            onOpenAsFinishedConsumed()
        }
    }
    // 页内计时文本与弹窗圆环共用同一套节拍：最后 5 秒每秒脉冲一次，休息结束时标题柔和放大强调。
    val miniPulse by rememberTickPulse(beat = remaining, active = running && remaining in 1..5)
    val miniFinish by rememberFinishEmphasis(restFinished && !running)
    Panel(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                if (running) {
                    // 左侧两行小字（组间休息 / 展开计时），右侧大号倒计时高度与两行文字总高对齐；
                    // 点时间或点「展开计时」都打开休息倒计时弹窗。
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column {
                            Text(
                                "组间休息",
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                color = fitInkSecondary(),
                                maxLines = 1,
                                modifier = Modifier.graphicsLayer {
                                    val s = 1f + 0.06f * miniFinish
                                    scaleX = s
                                    scaleY = s
                                }
                            )
                            Text(
                                "展开计时",
                                fontSize = 13.sp,
                                lineHeight = 16.sp,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                modifier = Modifier
                                    .clickable(role = Role.Button) { onOverlayOpenChange(true) }
                                    .testTag("rest-timer-reopen")
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "%02d:%02d".format(remaining / 60, remaining % 60),
                            fontSize = 36.sp,
                            lineHeight = 34.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier
                                .graphicsLayer {
                                    scaleX = miniPulse
                                    scaleY = miniPulse
                                }
                                .clickable(role = Role.Button) { onOverlayOpenChange(true) }
                                .testTag("rest-timer-mini")
                        )
                    }
                } else {
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            "组间休息",
                            fontSize = 13.sp,
                            color = fitInkSecondary(),
                            modifier = Modifier
                                .padding(bottom = 3.dp)
                                .graphicsLayer {
                                    val s = 1f + 0.08f * miniFinish
                                    scaleX = s
                                    scaleY = s
                                }
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${restDraft.roundToInt()}",
                            fontSize = 22.sp,
                            lineHeight = 26.sp,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            " 秒 · 可随时开始",
                            fontSize = 13.sp,
                            color = fitInkSecondary(),
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                    }
                }
            }
            if (running) Box(
                Modifier
                    .height(40.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(fitSoftFill())
                    .clickable(role = Role.Button) {
                        restFinished = false
                        wasRunning = false
                        onOverlayOpenChange(false)
                        vm.stopRest()
                    }
                    .padding(horizontal = 14.dp)
                    .testTag("rest-timer-stop"),
                contentAlignment = Alignment.Center
            ) {
                Text("停止", fontSize = 14.sp, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
            }
            LiquidGlassButton(
                text = if (running) "重新计时" else "开始休息",
                onClick = {
                    restFinished = false
                    val seconds = restDraft.roundToInt().coerceIn(15, 300)
                    vm.updateSettings { it.copy(defaultRestSeconds = seconds) }
                    vm.startRest(seconds, nextActionLabel, date)
                    onOverlayOpenChange(true)
                },
                tint = MaterialTheme.colorScheme.primary
            )
        }
        if (!running) Column(Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("休息时长", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
                Text("${restDraft.roundToInt()} 秒", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold)
            }
            LiquidGlassSlider(
                value = restDraft,
                onValueChange = { restDraft = it },
                valueRange = 15f..300f,
                modifier = Modifier.fillMaxWidth().testTag("rest-duration-slider"),
                stepSize = 5f
            )
            LaunchedEffect(restDraft) {
                delay(400)
                val seconds = restDraft.roundToInt().coerceIn(15, 300)
                if (seconds != settings.defaultRestSeconds) {
                    vm.updateSettings { it.copy(defaultRestSeconds = seconds) }
                }
            }
        }
        if (!granted) Column(Modifier.fillMaxWidth()) {
            Text(
                "通知未开启：计时照常运行，但状态栏不会显示倒计时通知。",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall
            )
            TextButton(
                onClick = openNotificationSettings,
                modifier = Modifier.testTag("rest-open-notification-settings")
            ) { Text("去开启通知") }
        }
        if (alertState.blocked) Column(Modifier.fillMaxWidth()) {
            val reason = buildList {
                if (alertState.autoStartBlocked) add("系统「自启动」未开启")
                if (alertState.batteryRestricted) add("系统「省电策略」未设为「无限制」")
            }.joinToString("，且")
            Text(
                "锁屏提醒受限：$reason，息屏后会被系统冻结，到点不会响铃和震动。请在应用信息页开启「自启动」并把「省电策略」设为「无限制」。",
                color = MaterialTheme.colorScheme.primary,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("rest-autostart-warning")
            )
            TextButton(
                onClick = openAppInfoSettings,
                modifier = Modifier.testTag("rest-open-app-info-settings")
            ) { Text("去设置") }
        }
    }
    if (overlayOpen && (running || restFinished)) {
        val dialogLabel = timer?.label?.takeIf {
            it.isNotBlank() && it != com.fitnote.app.platform.TimerScheduler.DEFAULT_LABEL
        } ?: nextActionLabel
        RestCountdownDialog(
            remainingSeconds = if (running) remaining else 0,
            totalSeconds = (timer?.durationSeconds ?: lastDuration).coerceAtLeast(1),
            finished = restFinished,
            label = dialogLabel,
            notificationsGranted = granted,
            onOpenNotificationSettings = openNotificationSettings,
            onMinus10 = { vm.adjustRest(-10) },
            onPlus10 = { vm.adjustRest(10) },
            onAgain = {
                restFinished = false
                // 沿用本次休息记住的“下一组”动作名；没有则回退到当前下一个待练动作。
                val againLabel = timer?.label?.takeIf { it.isNotBlank() && it != com.fitnote.app.platform.TimerScheduler.DEFAULT_LABEL }
                    ?: nextActionLabel
                vm.startRest(lastDuration, againLabel, date)
            },
            onFinish = {
                restFinished = false
                vm.stopRest()
                onOverlayOpenChange(false)
            },
            onDismiss = {
                restFinished = false
                onOverlayOpenChange(false)
            }
        )
    }
}

@Composable
private fun RestCountdownDialog(
    remainingSeconds: Int,
    totalSeconds: Int,
    finished: Boolean,
    label: String?,
    notificationsGranted: Boolean,
    onOpenNotificationSettings: () -> Unit,
    onMinus10: () -> Unit,
    onPlus10: () -> Unit,
    onAgain: () -> Unit,
    onFinish: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dialogContent: @Composable () -> Unit = {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 22.dp)
                .testTag("rest-countdown-dialog"),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 标题居中 + 右上角 × 关闭弹窗（只收起弹窗，不影响正在进行的休息计时）。
            Box(Modifier.fillMaxWidth()) {
                Text(
                    if (finished) "休息结束" else "组间休息",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.align(Alignment.Center)
                )
                DialogCloseIcon(
                    onClick = onDismiss,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .testTag("rest-countdown-close")
                )
            }
            if (!label.isNullOrBlank()) {
                Text(
                    "下一组：$label",
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.primary,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("rest-countdown-label")
                )
            }
            RestCountdownDial(remainingSeconds, totalSeconds, finished)
            if (finished) {
                // 结束态的“关闭”由右上角 ×（或点遮罩/返回键）负责，这里只保留“再来一组”。
                Button(
                    onClick = onAgain,
                    modifier = Modifier.fillMaxWidth().testTag("rest-again"),
                    contentPadding = PaddingValues(vertical = 8.dp)
                ) { Text("再来一组") }
            } else {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = onMinus10,
                        modifier = Modifier.weight(1f).testTag("rest-minus-10"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("-10s") }
                    OutlinedButton(
                        onClick = onPlus10,
                        modifier = Modifier.weight(1f).testTag("rest-plus-10"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("+10s") }
                    // 文案写明会直接结束本次休息，避免被当成“关掉弹窗”。
                    Button(
                        onClick = onFinish,
                        modifier = Modifier.weight(1f).testTag("rest-finish"),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) { Text("结束休息") }
                }
            }
            if (!notificationsGranted) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "状态栏不会显示倒计时通知",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(
                        onClick = onOpenNotificationSettings,
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp),
                        modifier = Modifier.testTag("rest-dialog-open-notification-settings")
                    ) { Text("开启通知", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold) }
                }
            }
        }
    }
    if (LocalGlassV4StandaloneDialog.current != null) {
        GlassDialogV4(
            visible = true,
            onDismissRequest = onDismiss,
            style = GlassV4DialogStyles.Large.copy(maxWidth = 304.dp)
        ) { dialogContent() }
    } else {
        Dialog(onDismissRequest = onDismiss) {
            Surface(
                shape = RoundedCornerShape(30.dp),
                color = colors.surface,
                tonalElevation = 6.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.width(304.dp)
            ) { dialogContent() }
        }
    }
}

/**
 * 组间休息倒计时圆盘（倒计时弹窗与动效演示页共用）。
 * - 圆环进度按剩余秒数每秒线性补间，弧线连续走而不是一秒跳一格；
 * - 最后 5 秒数字每秒脉冲一次；
 * - 休息结束时文字放大并向外扩散一圈主色涟漪。
 */
@Composable
internal fun RestCountdownDial(
    remainingSeconds: Int,
    totalSeconds: Int,
    finished: Boolean,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotionEnabled.current
    val targetFraction = if (finished) 0f else (remainingSeconds.toFloat() / totalSeconds.coerceAtLeast(1)).coerceIn(0f, 1f)
    val fraction by animateFloatAsState(
        targetValue = targetFraction,
        animationSpec = if (motion) Motion.tweenTimerTick() else snap(),
        label = "rest-dial-fraction"
    )
    val pulse by rememberTickPulse(beat = remainingSeconds, active = !finished && remainingSeconds in 1..5)
    val finish by rememberFinishEmphasis(finished)
    Box(modifier.size(240.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 11.dp.toPx()
            val inset = stroke / 2
            val diameter = size.minDimension - stroke
            val radius = diameter / 2
            val center = Offset(size.width / 2, size.height / 2)
            drawCircle(
                color = colors.primary.copy(alpha = 0.07f),
                radius = (radius - stroke).coerceAtLeast(0f),
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(colors.primary.copy(alpha = 0.10f), Color.Transparent),
                    center = center,
                    radius = radius
                ),
                radius = radius,
                center = center
            )
            drawArc(
                color = colors.outlineVariant.copy(alpha = .55f),
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(inset, inset),
                size = Size(diameter, diameter),
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (fraction > 0f) {
                drawArc(
                    color = colors.primary,
                    startAngle = -90f,
                    sweepAngle = 360f * fraction,
                    useCenter = false,
                    topLeft = Offset(inset, inset),
                    size = Size(diameter, diameter),
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }
            // 结束强调：一圈主色涟漪从圆环向外扩散并淡出。
            val f = finish
            if (f > 0f && f < 1f) {
                drawCircle(
                    color = colors.primary.copy(alpha = 0.45f * (1f - f)),
                    radius = radius + 12.dp.toPx() * f,
                    center = center,
                    style = Stroke(width = 3.dp.toPx())
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "%02d:%02d".format(remainingSeconds / 60, remainingSeconds % 60),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = if (finished) colors.primary else colors.onSurface,
                modifier = Modifier
                    .graphicsLayer {
                        val s = pulse * (1f + 0.06f * finish)
                        scaleX = s
                        scaleY = s
                    }
                    .testTag("rest-countdown-time")
            )
            Text(
                if (finished) "休息结束" else "剩余时间",
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
                modifier = Modifier.testTag("rest-countdown-status")
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ActionEntryCard(
    action: ActionEntity?, actionId: String, target: Int, entries: List<EntryEntity>, stages: List<StageEntity>,
    comparison: TrainingCardComparison,
    initialWeight: String, initialReps: String, settings: ThemeSettings,
    date: String,
    cardState: WorkoutCardStateStore,
    isLastCard: Boolean,
    onLastCardCollapsed: () -> Unit,
    onHistory: () -> Unit,
    onAdd: (String, String, BodyweightMode, SetSide?) -> Boolean,
    onComplex: (List<Pair<String, String>>, BodyweightMode, SetSide?) -> Unit,
    onEdit: (EntryEntity, SetSide?) -> Unit,
    onDelete: (EntryEntity) -> Unit, onDraft: (String, String) -> Unit
) {
    val libraryMode = action?.bodyweightMode?.let { raw -> runCatching { BodyweightMode.valueOf(raw) }.getOrNull() } ?: BodyweightMode.EXTERNAL
    // 只有动作库标成自重/辅助/负重自重的动作才在输入框与确认按钮之间显示三选一下拉。
    val switchable = isSwitchableMode(libraryMode)
    var selectedModeRaw by remember(actionId, date) {
        mutableStateOf(
            cardState.modeOverride(date, actionId)?.takeIf { isSwitchableMode(it) } ?: libraryMode
        )
    }
    val activeMode = if (switchable) selectedModeRaw else libraryMode
    val isBodyweight = activeMode == BodyweightMode.BODYWEIGHT
    val weightPlaceholder = when (activeMode) {
        BodyweightMode.ASSISTED -> "辅助重量"
        BodyweightMode.WEIGHTED -> "附加重量"
        else -> "重量"
    }
    var weight by remember(actionId) { mutableStateOf(if (isBodyweight) "" else initialWeight) }
    var reps by remember(actionId) { mutableStateOf(initialReps) }
    var touched by remember(actionId) { mutableStateOf(false) }
    var historyBounds by remember(actionId) { mutableStateOf<androidx.compose.ui.geometry.Rect?>(null) }
    val historyCardLayer = rememberGraphicsLayer()
    val historyCornerPx = with(androidx.compose.ui.platform.LocalDensity.current) { 20.dp.toPx() }
    val historyCardColor = MaterialTheme.colorScheme.surface
    var filledKey by remember(actionId) { mutableStateOf<String?>(null) }
    var pendingDelete by remember { mutableStateOf<EntryEntity?>(null) }
    // 折叠状态按「训练日期 + 动作」持久化：返回日历或切到其他页面再回来仍保持折叠/展开。
    var expanded by remember(actionId, date) { mutableStateOf(!cardState.isCollapsed(date, actionId)) }
    val weightFocus = remember { FocusRequester() }
    val repsFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current

    val validEntries = entries.filter { !it.isPlaceholder }
    // 是否走左右分侧流程只由动作自己的记录方式决定（分侧训练），与全局设置无关。
    val recordMode = action.resolvedRecordMode()
    val sideFlow = recordMode == ActionRecordMode.SIDE_SPLIT
    val leftCount = validEntries.count { TrainingRules.normalizeSide(it.side) == SetSide.LEFT.key }
    val rightCount = validEntries.count { TrainingRules.normalizeSide(it.side) == SetSide.RIGHT.key }
    val effectiveCount = TrainingRules.recordedSetCount(validEntries.map { it.side })
    // 没有模板目标组数（手动加入当天 / 旧导入数据 targetSets = 0）时，沿用上次同动作的有效组数，
    // 没有历史就按默认 3 组：避免进度分母拿“已记录组数”凑成 N/N 却永远等不到自动收起。
    val goalSets = effectiveGoalSets(target, comparison.latestSets.size)
    // 当前侧别由当天左右记录数自动推算（右多→下一次左侧，相等→右侧），也可手动点选，保存一组后回到自动推算。
    val derivedSide = if (rightCount > leftCount) SetSide.LEFT else SetSide.RIGHT
    var sideManualRaw by remember(actionId, date) {
        mutableStateOf(cardState.sideOverride(date, actionId)?.key)
    }
    val currentSide = if (sideFlow) SetSide.fromKey(sideManualRaw) ?: derivedSide else null
    val currentSideOrdinal = when (currentSide) {
        SetSide.LEFT -> leftCount + 1
        SetSide.RIGHT -> rightCount + 1
        null -> 0
    }
    val progressText = when {
        sideFlow -> "已记录 $effectiveCount/${goalSets.coerceAtLeast(effectiveCount)} 组（右 $rightCount · 左 $leftCount）"
        goalSets > 0 -> "已记录 $effectiveCount/${goalSets.coerceAtLeast(effectiveCount)} 组"
        else -> "已记录 $effectiveCount 组"
    }
    // 达到目标组数后自动收起：每张卡每天只在首次达到时触发一次，之后完全听用户手动操作。
    LaunchedEffect(effectiveCount, goalSets, date, actionId) {
        if (goalSets > 0 && effectiveCount >= goalSets && !cardState.isAutoCollapsed(date, actionId)) {
            cardState.markAutoCollapsed(date, actionId)
            cardState.setCollapsed(date, actionId, true)
            expanded = false
            // 最后一张卡练满自动收起＝今天训练结束；前面卡片没完成的组数也不再阻挡。
            if (isLastCard) onLastCardCollapsed()
        }
    }

    val entryModes = validEntries.associate { entry -> entry.id to TrainingRules.entryMode(entry.mode, libraryMode.name) }
    val entrySides = validEntries.associate { entry -> entry.id to TrainingRules.normalizeSide(entry.side) }
    if (touched) LaunchedEffect(weight, reps) { onDraft(if (isBodyweight) "" else weight, reps) }
    // 自动带入：常规记录取该动作最近一次有有效组的训练日里同一序号的组；
    // 单边休息开启后按“同侧同序号”取（这次做右侧第 2 组就带入上次右侧第 2 组）。
    val autoFillSet = if (sideFlow && currentSide != null) {
        comparison.latestSets.firstOrNull { it.side == currentSide.key && it.sideOrdinal == currentSideOrdinal }
    } else {
        comparison.latestSets.getOrNull(effectiveCount)
    }
    val autoFillStage = autoFillSet?.stages?.firstOrNull()
    val autoFillWeight = if (isBodyweight) "" else autoFillStage?.let { formatNumber(abs(it.weightKg)) }.orEmpty()
    val autoFillReps = autoFillStage?.reps?.toString().orEmpty()
    val fillKey = "$effectiveCount:${activeMode.name}:${currentSide?.key.orEmpty()}"
    LaunchedEffect(settings.autoFill, fillKey, autoFillWeight, autoFillReps, activeMode) {
        if (!settings.autoFill) return@LaunchedEffect
        if (filledKey == fillKey) return@LaunchedEffect
        if (touched) return@LaunchedEffect
        // First composition with a real draft: the user's own unconfirmed input wins.
        if (filledKey == null && (initialWeight.isNotEmpty() || initialReps.isNotEmpty())) {
            filledKey = fillKey
            return@LaunchedEffect
        }
        weight = autoFillWeight
        reps = autoFillReps
        touched = false
        filledKey = fillKey
    }
    val entryVolumes = validEntries.associate { entry ->
        val ss = stages.filter { it.entryId == entry.id }.sortedBy { it.position }
        val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
        val entryMode = entryModes.getValue(entry.id)
        val side = entrySides.getValue(entry.id)
        val domain = Entry(entry.id, entry.actionId, type, false, ss.map { Stage(it.id, it.position, it.reps, it.weightKg) }, side = side, mode = entryMode)
        entry.id to TrainingRules.entryTotal(domain, libraryMode, recordMode.doublesWholeEntryVolume)
    }
    val actionTotalVolume = entryVolumes.values.sum()
    val totalReps = validEntries.sumOf { entry -> stages.filter { it.entryId == entry.id }.sumOf { it.reps.coerceAtLeast(0) } }
    val assistEntries = validEntries.filter { entryModes[it.id] == BodyweightMode.ASSISTED }
    val assistReps = assistEntries.sumOf { entry -> stages.filter { it.entryId == entry.id }.sumOf { it.reps.coerceAtLeast(0) } }
    val assistVolume = assistEntries.sumOf { entry ->
        stages.filter { it.entryId == entry.id }.sumOf { abs(it.weightKg) * it.reps.coerceAtLeast(0) }
    }
    val averageAssist = if (assistReps > 0) assistVolume / assistReps else 0.0
    val bodyweightReps = validEntries.filter { entryModes[it.id] == BodyweightMode.BODYWEIGHT }
        .sumOf { entry -> stages.filter { it.entryId == entry.id }.sumOf { it.reps.coerceAtLeast(0) } }
    val distinctModes = entryModes.values.distinct()
    val volumeText = if (distinctModes.size <= 1) {
        when (distinctModes.firstOrNull() ?: activeMode) {
            BodyweightMode.BODYWEIGHT -> "总次数 $totalReps 次"
            BodyweightMode.ASSISTED ->
                if (totalReps > 0) "总次数 $totalReps 次 · 平均辅助 ${formatNumber(TrainingRules.roundWeight(averageAssist))} kg"
                else "总次数 0 次"
            BodyweightMode.WEIGHTED -> "附加容量 ${formatNumber(actionTotalVolume)} kg"
            BodyweightMode.EXTERNAL -> "总容量 ${formatNumber(actionTotalVolume)} kg"
        }
    } else {
        val hasLoad = distinctModes.any { it == BodyweightMode.EXTERNAL || it == BodyweightMode.WEIGHTED }
        val hasAssist = distinctModes.contains(BodyweightMode.ASSISTED)
        val hasBodyweight = distinctModes.contains(BodyweightMode.BODYWEIGHT)
        buildList {
            if (hasLoad) add("总容量 ${formatNumber(actionTotalVolume)} kg")
            if (hasAssist) {
                add(
                    if (assistReps > 0) "辅助 $assistReps 次 · 平均辅助 ${formatNumber(TrainingRules.roundWeight(averageAssist))} kg"
                    else "辅助 0 次"
                )
            }
            if (hasBodyweight) add("自重 $bodyweightReps 次")
        }.joinToString(" · ")
    }
    val selectedModeLabel = when (activeMode) {
        BodyweightMode.BODYWEIGHT -> "自重"
        BodyweightMode.WEIGHTED -> "负重"
        BodyweightMode.ASSISTED -> "辅助"
        BodyweightMode.EXTERNAL -> "负重"
    }
    val fitHaptics = rememberFitHaptics()
    val submitSet = {
        val saved = onAdd(if (isBodyweight) "" else weight, reps, activeMode, currentSide)
        if (saved) {
            fitHaptics.confirm()
            touched = false
            if (sideFlow) {
                sideManualRaw = null
                cardState.setSideOverride(date, actionId, null)
            }
            if (!settings.autoFill) {
                weight = ""
                reps = ""
            }
            // 回车/确认提交后主动收起键盘并释放输入框焦点，避免键盘挡住后面的动作卡片和计时面板。
            focusManager.clearFocus(force = true)
            keyboardController?.hide()
        }
        saved
    }
    // 新记录的组行入场：和上一帧的 entry id 集合对比，只给本次新出现的行播一次入场动画。
    val currentEntryIds = entries.mapTo(LinkedHashSet()) { it.id }
    val previousEntryIds = remember(actionId, date) { mutableStateOf<Set<String>?>(null) }
    val freshEntryIds = previousEntryIds.value?.let { prev -> currentEntryIds - prev }.orEmpty()
    SideEffect { if (previousEntryIds.value != currentEntryIds) previousEntryIds.value = currentEntryIds }
    Panel(
        Modifier
            .fillMaxWidth()
            .testTag("workout-action-card-$actionId")
            .onGloballyPositioned { historyBounds = it.boundsInRoot() }
            .drawWithContent {
                historyCardLayer.record { this@drawWithContent.drawContent() }
                drawLayer(historyCardLayer)
            }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                action?.name ?: "已删除动作（历史保留）",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .clickable {
                        com.fitnote.app.ui.components.ContainerSourceRegistry.record(
                            "action-history/$actionId",
                            historyBounds,
                            historyCornerPx,
                            historyCardColor,
                            historyCardLayer
                        )
                        onHistory()
                    }
                    .testTag("workout-action-history-$actionId")
            )
            // 记录方式胶囊：只有单侧间歇显示「单侧间歇」，常规和单侧计重都不显示。
            if (recordMode.capsule.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.primary.copy(alpha = .14f)
                ) {
                    Text(
                        recordMode.capsule,
                        modifier = Modifier
                            .padding(horizontal = 8.dp, vertical = 3.dp)
                            .testTag("workout-action-record-mode-$actionId"),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Spacer(Modifier.width(4.dp))
            }
            TextButton(
                onClick = {
                    val next = !expanded
                    expanded = next
                    cardState.setCollapsed(date, actionId, !next)
                    // 最后一张动作卡手动收起＝今天训练结束（前面卡片剩多少组都不管）。
                    if (!next && isLastCard) onLastCardCollapsed()
                },
                modifier = Modifier.testTag("workout-action-toggle-$actionId")
            ) {
                com.fitnote.app.ui.components.BlurReplacement(target = expanded) { isExpanded ->
                    Text(
                        if (isExpanded) "收起" else "展开",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        color = fitInkSecondary()
                    )
                }
            }
        }
        // 气泡填充只控制这条“上次第 N 组”快捷气泡；自动带入开启时两者互斥，不显示气泡。
        val bubbleSet = if (sideFlow && currentSide != null) {
            comparison.latestSets.firstOrNull { it.side == currentSide.key && it.sideOrdinal == currentSideOrdinal }
        } else {
            comparison.latestSets.getOrNull(effectiveCount)
        }
        val showSideRow = sideFlow && currentSide != null
        val showBubble = settings.bubbleFill && !settings.autoFill && bubbleSet != null
        // 展开体里的条目数：单侧行（可选）+ 每组一行 + 上次气泡（可选）+ 输入行 + 进度行 + 历史摘要。
        val bodyItemCount = (if (showSideRow) 1 else 0) + entries.size + (if (showBubble) 1 else 0) + 3
        val stagger = rememberStaggerReveal(visible = expanded, itemCount = bodyItemCount)
        val collapsedSummary: @Composable () -> Unit = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    progressText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("workout-action-total-volume-$actionId")
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    volumeText,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("workout-action-volume-$actionId")
                )
            }
        }
        val expandedBody: @Composable () -> Unit = {
            Column(verticalArrangement = Arrangement.Top) {
            var itemIndex = 0
            if (showSideRow && currentSide != null) {
                StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
                Row(
                    Modifier.fillMaxWidth().padding(top = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        "第${chineseNumber(currentSideOrdinal)}组 · 当前${currentSide.label}",
                        modifier = Modifier.weight(1f).testTag("workout-current-side-$actionId"),
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.bodyMedium
                    )
                    listOf(SetSide.RIGHT, SetSide.LEFT).forEach { side ->
                        LiquidGlassFilterChip(
                            selected = currentSide == side,
                            onClick = {
                                sideManualRaw = side.key
                                cardState.setSideOverride(date, actionId, side)
                            },
                            label = side.label,
                            role = Role.RadioButton,
                            modifier = Modifier.testTag("workout-side-${side.key}-$actionId")
                        )
                    }
                }
                }
            }
            var effectiveIndex = 0
            var placeholderIndex = 0
            val sideIndexes = mutableMapOf<String, Int>()
            entries.forEach { entry ->
                if (entry.isPlaceholder) {
                    placeholderIndex++
                    StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
                    AnimatedSetRow(
                        animateIn = entry.id in freshEntryIds,
                        highlightColor = MaterialTheme.colorScheme.primary
                    ) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = .45f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("placeholder-row-$actionId-$placeholderIndex")
                            .combinedClickable(
                                onClick = { onEdit(entry, currentSide) },
                                onLongClick = { pendingDelete = entry }
                            )
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "占位组",
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.testTag("placeholder-label-$actionId-$placeholderIndex")
                                )
                                Text(
                                    "尚未完成 · 不计入有效组、容量、训练进度或活跃时间",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    }
                    }
                } else {
                    effectiveIndex++
                    val ss = stages.filter { it.entryId == entry.id }.sortedBy { it.position }
                    val type = runCatching { SetType.valueOf(entry.type) }.getOrDefault(SetType.NORMAL)
                    val entryMode = entryModes.getValue(entry.id)
                    val side = entrySides[entry.id]
                    val rowLabel = if (side != null) {
                        val n = (sideIndexes[side] ?: 0) + 1
                        sideIndexes[side] = n
                        "第${chineseNumber(n)}组${SetSide.labelOf(side)}"
                    } else {
                        "第${chineseNumber(effectiveIndex)}组"
                    }
                    val setComparison = comparison.sets.firstOrNull { it.entryId == entry.id }
                    val stageSummary = ss.joinToString(" + ") { stageSummaryText(it.reps, it.weightKg, entryMode) }
                    val recordSummary = if (type == SetType.NORMAL) stageSummary else "${type.label} · $stageSummary"
                    val deltaText = comparisonDeltaText(setComparison, entryMode)
                    StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
                    AnimatedSetRow(
                        animateIn = entry.id in freshEntryIds,
                        highlightColor = MaterialTheme.colorScheme.primary
                    ) {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = .65f),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .combinedClickable(
                                onClick = { onEdit(entry, null) },
                                onLongClick = { pendingDelete = entry }
                            )
                    ) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "$rowLabel：",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.testTag("workout-set-label-$actionId-$effectiveIndex")
                            )
                            Spacer(Modifier.width(10.dp))
                            Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    recordSummary,
                                    fontSize = 15.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.weight(1f, fill = false).testTag("workout-set-summary-$actionId-$effectiveIndex")
                                )
                                if (deltaText != null) {
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        deltaText,
                                        color = comparisonColor(setComparison?.outcome),
                                        fontWeight = if (setComparison?.outcome == SetComparisonOutcome.IMPROVED ||
                                            setComparison?.outcome == SetComparisonOutcome.REGRESSED
                                        ) FontWeight.SemiBold else FontWeight.Normal,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.testTag("workout-comparison-$actionId-$effectiveIndex")
                                    )
                                }
                            }
                        }
                    }
                    }
                    }
                }
            }
            if (showBubble && bubbleSet != null) {
                val bubbleNumber = bubbleSet.side?.let { bubbleSet.sideOrdinal } ?: (effectiveCount + 1)
                val bubbleSideLabel = SetSide.labelOf(bubbleSet.side)
                val bubbleStages = bubbleSet.stages
                StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = fitSoftFill(),
                        modifier = Modifier
                            .testTag("history-bubble-$actionId")
                            .clickable {
                                if (bubbleStages.size > 1) {
                                    // 复合组（多个阶段）：单组输入框只能装一段，直接把上次全部阶段带入组编辑器。
                                    onComplex(
                                        bubbleStages.map { stage ->
                                            stage.reps.toString() to if (isBodyweight) "" else formatNumber(abs(stage.weightKg))
                                        },
                                        activeMode,
                                        currentSide
                                    )
                                } else {
                                    val bubbleStage = bubbleStages.firstOrNull()
                                    if (bubbleStage != null) {
                                        weight = if (isBodyweight) "" else formatNumber(abs(bubbleStage.weightKg))
                                        reps = bubbleStage.reps.toString()
                                        touched = true
                                    }
                                }
                            }
                    ) {
                        Text(
                            "上次第${bubbleNumber}组$bubbleSideLabel ${historicalSetText(bubbleSet, bubbleSet.mode)}",
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                            fontSize = 12.sp,
                            color = fitInkSecondary(),
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                }
            }
            StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
            Row(
                Modifier.fillMaxWidth().padding(top = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val firstIsWeight = settings.entryOrder != "repsFirst"
                if (isBodyweight) {
                    // 自重：只有次数一个输入框，回车/完成直接提交本组。
                    SetValueField(
                        value = reps,
                        onValueChange = { reps = it; touched = true },
                        placeholder = "次数",
                        unit = "次",
                        modifier = Modifier.weight(1f),
                        focusRequester = repsFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }, onNext = { submitSet() }),
                        testTag = "reps-$actionId",
                        filled = true
                    )
                } else if (firstIsWeight) {
                    SetValueField(
                        value = weight,
                        onValueChange = { weight = it; touched = true },
                        placeholder = weightPlaceholder,
                        unit = "kg",
                        modifier = Modifier.weight(1f),
                        focusRequester = weightFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }, onDone = { submitSet() }),
                        testTag = "weight-$actionId",
                        filled = true
                    )
                    SetValueField(
                        value = reps,
                        onValueChange = { reps = it; touched = true },
                        placeholder = "次数",
                        unit = "次",
                        modifier = Modifier.weight(1f),
                        focusRequester = repsFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { submitSet() }, onNext = { weightFocus.requestFocus() }),
                        testTag = "reps-$actionId",
                        filled = true
                    )
                } else {
                    SetValueField(
                        value = reps,
                        onValueChange = { reps = it; touched = true },
                        placeholder = "次数",
                        unit = "次",
                        modifier = Modifier.weight(1f),
                        focusRequester = repsFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                        keyboardActions = KeyboardActions(onNext = { weightFocus.requestFocus() }, onDone = { submitSet() }),
                        testTag = "reps-$actionId",
                        filled = true
                    )
                    SetValueField(
                        value = weight,
                        onValueChange = { weight = it; touched = true },
                        placeholder = weightPlaceholder,
                        unit = "kg",
                        modifier = Modifier.weight(1f),
                        focusRequester = weightFocus,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onNext = { repsFocus.requestFocus() }, onDone = { submitSet() }),
                        testTag = "weight-$actionId",
                        filled = true
                    )
                }
                // 自重类动作：下拉选择器放在输入框与确认按钮之间，逐组切换 自重 / 负重 / 辅助。
                if (switchable) {
                    MochiDropdownSelector(
                        label = "",
                        selectedLabel = selectedModeLabel,
                        selectedValue = activeMode.name,
                        options = listOf(
                            GlassDropdownOption(BodyweightMode.BODYWEIGHT.name, "自重", "mode-option-$actionId-BODYWEIGHT"),
                            GlassDropdownOption(BodyweightMode.WEIGHTED.name, "负重", "mode-option-$actionId-WEIGHTED"),
                            GlassDropdownOption(BodyweightMode.ASSISTED.name, "辅助", "mode-option-$actionId-ASSISTED")
                        ),
                        onSelect = { raw ->
                            val next = runCatching { BodyweightMode.valueOf(raw) }.getOrNull()
                            if (next != null) {
                                selectedModeRaw = next
                                cardState.setModeOverride(date, actionId, next)
                            }
                        },
                        modifier = Modifier.width(82.dp).testTag("mode-dropdown-$actionId"),
                        minMenuWidth = 120.dp
                    )
                }
                Button(
                    onClick = { submitSet() },
                    modifier = Modifier.size(48.dp).testTag("confirm-$actionId"),
                    shape = CircleShape,
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Icon(
                        painter = painterResource(com.fitnote.app.R.drawable.ic_check),
                        contentDescription = "确认本组",
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
            }
            StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth(), bottomGap = 10.dp) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                com.fitnote.app.ui.components.RollingNumberText(
                    value = progressText,
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 15.sp),
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.testTag("workout-action-progress-$actionId")
                )
                Spacer(Modifier.width(10.dp))
                com.fitnote.app.ui.components.RollingNumberText(
                    value = volumeText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("workout-action-volume-$actionId")
                )
                Spacer(Modifier.weight(1f))
                if (!isBodyweight) {
                    // 与下方 48dp 确认按钮同宽并右对齐，文字中心线与蓝色 ✓ 圆钮中轴对齐。
                    TextButton(
                        onClick = { onComplex(listOf(reps to weight), activeMode, currentSide) },
                        modifier = Modifier.width(48.dp).testTag("complex-$actionId"),
                        contentPadding = PaddingValues(0.dp)
                    ) {
                        Text(
                            "复合组",
                            fontSize = 12.sp,
                            maxLines = 1,
                            softWrap = false,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
            }
            StaggerRevealItem(stagger, itemIndex++, bodyItemCount, Modifier.fillMaxWidth()) {
            LatestTrainingSummary(actionId, comparison)
            }
            }
        }
        // 展开 / 折叠：组数据逐行铺开 / 逐行收起（StaggerRevealItem）；摘要行与展开体互斥淡入淡出。
        // 关闭动效时直接切分支，不做逐行过程。
        val motion = LocalMotionEnabled.current
        if (motion) {
            AnimatedVisibility(
                visible = !expanded,
                enter = fadeIn(Motion.tweenBase()),
                exit = fadeOut(Motion.tweenFast())
            ) { collapsedSummary() }
            if (stagger.rendered) expandedBody()
        } else if (expanded) {
            expandedBody()
        } else {
            collapsedSummary()
        }
    }
    pendingDelete?.let { entry ->
        GlassAlertV4(
            onDismissRequest = { pendingDelete = null },
            modifier = Modifier.testTag("set-delete-dialog-$actionId"),
            title = { Text(if (entry.isPlaceholder) "删除这个占位组？" else "删除这组记录？") },
            text = {
                Text(
                    if (entry.isPlaceholder) "删除占位组不会影响训练进度和统计。"
                    else "删除后本组记录、容量与变化会自动重新计算，且无法恢复。"
                )
            },
            confirmButton = {
                Button(
                    onClick = { pendingDelete = null; onDelete(entry) },
                    modifier = Modifier.testTag("confirm-delete-set-$actionId")
                ) { Text("删除") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDelete = null },
                    modifier = Modifier.testTag("cancel-delete-set-$actionId")
                ) { Text("取消") }
            }
        )
    }
}

@Composable
private fun SetValueField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    unit: String,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester,
    keyboardOptions: KeyboardOptions,
    keyboardActions: KeyboardActions,
    testTag: String,
    filled: Boolean
) {
    val interaction = remember { MutableInteractionSource() }
    val focused by interaction.collectIsFocusedAsState()
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    // 定稿微调：训练记录输入框改为中性灰底 + 1dp 细描边 + 20sp Bold 大字，聚焦时描边转主题蓝。
    val neutralBorder = if (fitUiDark()) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.08f)
    val container = when {
        filled -> fitSoftFill()
        focused -> colors.surface
        else -> Color.Transparent
    }
    val borderColor = when {
        focused -> colors.primary
        filled -> neutralBorder
        else -> colors.outlineVariant.copy(alpha = .7f)
    }
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(if (filled) 52.dp else 48.dp).focusRequester(focusRequester).testTag(testTag),
        singleLine = true,
        textStyle = if (filled) {
            MaterialTheme.typography.titleMedium.copy(
                fontSize = 20.sp,
                color = colors.onSurface,
                fontWeight = FontWeight.Bold
            )
        } else {
            MaterialTheme.typography.titleMedium.copy(color = colors.onSurface, fontWeight = FontWeight.SemiBold)
        },
        cursorBrush = SolidColor(colors.primary),
        keyboardOptions = keyboardOptions,
        keyboardActions = keyboardActions,
        interactionSource = interaction,
        decorationBox = { innerTextField ->
            Row(
                Modifier
                    .fillMaxSize()
                    .background(container, shape)
                    .border(if (focused) 1.5.dp else 1.dp, borderColor, shape)
                    .padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            placeholder,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = if (filled) 17.sp else MaterialTheme.typography.bodyMedium.fontSize
                            ),
                            color = if (filled) fitInkTertiary() else colors.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                    innerTextField()
                }
                if (value.isNotEmpty()) {
                    Spacer(Modifier.width(4.dp))
                    Text(
                        unit,
                        style = MaterialTheme.typography.labelMedium,
                        color = colors.onSurfaceVariant,
                        maxLines = 1
                    )
                }
            }
        }
    )
}

@Composable
private fun LatestTrainingSummary(
    actionId: String,
    comparison: TrainingCardComparison
) {
    Column(
        Modifier.fillMaxWidth().testTag("workout-latest-$actionId"),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            if (comparison.latestDate == null) "最近一次有效训练：暂无有效历史"
            else "最近一次有效训练：${comparison.latestDate}",
            color = fitInkSecondary(),
            fontWeight = FontWeight.Medium,
            fontSize = 12.sp,
            style = MaterialTheme.typography.bodySmall
        )
        comparison.latestSets.forEachIndexed { index, set ->
            val number = if (set.side != null) set.sideOrdinal else index + 1
            val sideLabel = SetSide.labelOf(set.side)
            Text(
                "上次第${number}组$sideLabel：${historicalSetText(set, set.mode)}",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("workout-last-set-$actionId-${index + 1}")
            )
        }
    }
}

/** 单阶段展示文本：常规 9×60kg；自重 15次；辅助 15次(-10kg)；负重自重 15次(+10kg)；重量为 0 时只显示次数。 */
private fun stageSummaryText(reps: Int, weightKg: Double, mode: BodyweightMode): String {
    val w = formatNumber(abs(weightKg))
    return when (mode) {
        BodyweightMode.BODYWEIGHT -> "${reps}次"
        BodyweightMode.ASSISTED -> if (abs(weightKg) > 0) "${reps}次(-${w}kg)" else "${reps}次"
        BodyweightMode.WEIGHTED -> if (abs(weightKg) > 0) "${reps}次(+${w}kg)" else "${reps}次"
        BodyweightMode.EXTERNAL -> if (weightKg > 0) "${reps}×${formatNumber(weightKg)}kg" else "${reps}次"
    }
}

private fun historicalSetText(set: HistoricalTrainingSet, mode: BodyweightMode): String {
    val stages = set.stages.joinToString(" + ") { stage -> stageSummaryText(stage.reps, stage.weightKg, mode) }
    return stages + if (set.type != SetType.NORMAL) " · ${set.type.label}" else ""
}

private fun comparisonDeltaText(comparison: TrainingSetComparison?, mode: BodyweightMode = BodyweightMode.EXTERNAL): String? {
    if (comparison == null) return null
    val unit = when (comparison.unit) {
        ComparisonUnit.LOAD_KG -> "kg"
        ComparisonUnit.REPS -> "次"
    }
    return when (comparison.outcome) {
        SetComparisonOutcome.NO_HISTORY, SetComparisonOutcome.NO_CORRESPONDING_SET -> null
        SetComparisonOutcome.UNCHANGED -> "±0$unit"
        SetComparisonOutcome.IMPROVED, SetComparisonOutcome.REGRESSED -> {
            val previous = comparison.previousAmount ?: return null
            val rawDelta = TrainingRules.roundWeight(comparison.currentAmount - previous)
            // 辅助组容量以负数计算（-辅助重量×次数），进度改善时负数变小；展示按“辅助量”方向翻转，
            // 这样辅助减少会显示为 -Xkg（绿色），与主界面比较颜色一致。
            val delta = if (mode == BodyweightMode.ASSISTED) -rawDelta else rawDelta
            when {
                delta > 0 -> "+${formatNumber(abs(delta))}$unit"
                delta < 0 -> "-${formatNumber(abs(delta))}$unit"
                else -> "±0$unit"
            }
        }
    }
}

@Composable
private fun comparisonColor(outcome: SetComparisonOutcome?): Color = when (outcome) {
    SetComparisonOutcome.IMPROVED -> MaterialTheme.colorScheme.primary
    SetComparisonOutcome.REGRESSED -> MaterialTheme.colorScheme.error
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SetEditorSheet(
    actionName: String,
    mode: BodyweightMode,
    entryOrder: String,
    initialIsPlaceholder: Boolean,
    initialStages: List<Pair<String, String>>,
    onSave: (List<Pair<String, String>>) -> Unit
) {
    val showWeight = mode != BodyweightMode.BODYWEIGHT
    val weightLabel = when (mode) {
        BodyweightMode.ASSISTED -> "辅助重量 kg"
        BodyweightMode.WEIGHTED -> "附加重量 kg"
        else -> "重量 kg"
    }
    val weightFirst = entryOrder != "repsFirst"
    var rows by remember { mutableStateOf(initialStages.ifEmpty { listOf("" to "") }) }
    var error by remember { mutableStateOf<String?>(null) }
    val focusManager = LocalFocusManager.current
    val requesters = remember { mutableMapOf<String, FocusRequester>() }
    fun requester(key: String): FocusRequester = requesters.getOrPut(key) { FocusRequester() }
    fun fieldKey(index: Int, kind: String): String = "$kind-$index"
    // 与主卡片一致：录入顺序设置决定焦点链；自重模式只有一个（次数）输入框。
    val fieldOrder = buildList {
        rows.indices.forEach { index ->
            if (!showWeight) add(index to "reps")
            else if (weightFirst) { add(index to "weight"); add(index to "reps") }
            else { add(index to "reps"); add(index to "weight") }
        }
    }
    val lastField = fieldOrder.lastOrNull()
    fun isLast(index: Int, kind: String): Boolean = lastField == (index to kind)
    fun nextField(index: Int, kind: String): FocusRequester? {
        val next = fieldOrder.getOrNull(fieldOrder.indexOf(index to kind) + 1) ?: return null
        return requesters[fieldKey(next.first, next.second)]
    }
    val allFilled = rows.all { (reps, weight) ->
        reps.isNotBlank() && (!showWeight || weight.isNotBlank())
    }
    val detectedType = if (showWeight && allFilled) {
        TrainingRules.classifySetType(rows.map { it.second.toDoubleOrNull() ?: 0.0 })
    } else null
    fun submit() {
        val valid = rows.isNotEmpty() && rows.all { (reps, weight) ->
            (reps.toIntOrNull() ?: 0) > 0 &&
                (!showWeight || (weight.toDoubleOrNull() ?: Double.NaN).let { it.isFinite() && it >= 0 })
        }
        if (!valid) {
            error = if (showWeight) "请至少填写一个有效阶段；次数需为正整数，重量需为有效数字。"
            else "请至少填写一个有效阶段；次数需为正整数。"
        } else {
            error = null
            focusManager.clearFocus()
            onSave(rows)
        }
    }
    @Composable
    fun RowScope.RepsField(index: Int, value: String) {
        OutlinedTextField(
            value,
            { newValue ->
                rows = rows.toMutableList().also { list -> list[index] = newValue to list[index].second }
                error = null
            },
            Modifier.weight(1f).focusRequester(requester(fieldKey(index, "reps"))).testTag("stage-reps-$index"),
            label = { Text("次数") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Number,
                imeAction = if (isLast(index, "reps")) ImeAction.Done else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { nextField(index, "reps")?.requestFocus() },
                onDone = { submit() }
            )
        )
    }
    @Composable
    fun RowScope.WeightField(index: Int, value: String) {
        OutlinedTextField(
            value,
            { newValue ->
                rows = rows.toMutableList().also { list -> list[index] = list[index].first to newValue }
                error = null
            },
            Modifier.weight(1f).focusRequester(requester(fieldKey(index, "weight"))).testTag("stage-weight-$index"),
            label = { Text(weightLabel) },
            singleLine = true,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Decimal,
                imeAction = if (isLast(index, "weight")) ImeAction.Done else ImeAction.Next
            ),
            keyboardActions = KeyboardActions(
                onNext = { nextField(index, "weight")?.requestFocus() },
                onDone = { submit() }
            )
        )
    }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 640.dp)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 14.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
            Text(if (initialIsPlaceholder) "转换为正式组" else "编辑组记录", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Text(actionName, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (showWeight) "不再手动选择组类型：比第一组轻→递减组，比第一组重→递增组，与第一组相同→暂停组，有轻有重→复合组。"
                else "自重动作只记录每组次数。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall
            )
            rows.forEachIndexed { index, row ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("阶段 ${index + 1}", Modifier.width(52.dp), fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodySmall)
                    if (!showWeight) {
                        RepsField(index, row.first)
                    } else if (weightFirst) {
                        WeightField(index, row.second)
                        RepsField(index, row.first)
                    } else {
                        RepsField(index, row.first)
                        WeightField(index, row.second)
                    }
                    if (rows.size > 1) TextButton(onClick = { rows = rows.filterIndexed { i, _ -> i != index } }) { Text("删") }
                }
            }
            if (detectedType != null) {
                Text(
                    "自动识别：${detectedType.label}组",
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.SemiBold,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("set-detected-type")
                )
            }
            if (showWeight) {
                LiquidGlassButton(
                    text = "增加阶段",
                    // 新阶段原样复制上一阶段已填值（空白则新增空白行），不再写死 8 次 / 20 kg。
                    onClick = {
                        rows = rows + (rows.lastOrNull() ?: ("" to ""))
                        error = null
                    },
                    enabled = true,
                    modifier = Modifier.fillMaxWidth().testTag("add-stage")
                )
            }
            error?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.testTag("set-editor-error")
                )
            }
            LiquidGlassButton(
                text = if (initialIsPlaceholder) "转换为正式组" else "保存本组",
                onClick = { submit() },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().testTag("save-set")
            )
    }
}

@Composable
private fun WorkoutTopGlassBackground(modifier: Modifier = Modifier) {
    val backdrop = LocalSurfaceBackdrop.current ?: LocalGlassBackdrop.current
    val visual = LocalVisualEffects.current
    val surface = MaterialTheme.colorScheme.surface
    val glassAvailable = backdrop != null && !visual.useOpaqueFallback &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
    Box(modifier) {
        if (glassAvailable && backdrop != null) {
            Box(
                Modifier
                    .matchParentSize()
                    .drawPlainBackdrop(
                        backdrop = backdrop,
                        shape = { RectangleShape },
                        effects = {
                            blur(18.dp.toPx())
                            runtimeShaderEffect(
                                key = "FitNoteWorkoutTopGlass",
                                shaderString = """
uniform shader content;

uniform float2 size;
layout(color) uniform half4 tint;

half4 main(float2 coord) {
 float t = clamp(coord.y / max(size.y, 1.0), 0.0, 1.0);
 float mask = 1.0 - smoothstep(0.0, 1.0, t);
 mask = mask * mask;
 half4 blurred = content.eval(coord);
 half4 glass = mix(blurred, tint, 0.58);
 return glass * mask;
}""",
                                uniformShaderName = "content"
                            ) {
                                setFloatUniform("size", size.width, size.height)
                                setColorUniform("tint", surface)
                            }
                        }
                    )
            )
        } else {
            Box(
                Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            listOf(surface, surface.copy(alpha = 0.72f), surface.copy(alpha = 0f))
                        )
                    )
            )
        }
    }
}

private fun chineseNumber(n: Int): String {
    if (n <= 0) return n.toString()
    val units = "零一二三四五六七八九"
    return when {
        n < 10 -> units[n].toString()
        n < 20 -> "十" + if (n == 10) "" else units[n - 10].toString()
        n < 100 -> units[n / 10].toString() + "十" + if (n % 10 == 0) "" else units[n % 10].toString()
        else -> n.toString()
    }
}

/** 当天动作的有效目标组数：优先用已配置目标，其次沿用该动作上次有效组数，最后回退到默认 3 组。 */
private fun effectiveGoalSets(rawTarget: Int, latestSetsCount: Int): Int =
    if (rawTarget > 0) rawTarget else latestSetsCount.takeIf { it > 0 } ?: 3

private fun categoryTokensFor(vm: FitNoteViewModel, actionId: String): List<String> {
    val links = vm.actionCategories.value.filter { it.actionId == actionId }
    val categories = vm.categories.value.associateBy { it.id }
    return links.flatMap { link ->
        val category = categories[link.categoryId] ?: return@flatMap emptyList()
        listOf(category.id, category.name, category.name.lowercase())
    }
}

private fun isSwitchableMode(mode: BodyweightMode): Boolean =
    mode == BodyweightMode.BODYWEIGHT || mode == BodyweightMode.ASSISTED || mode == BodyweightMode.WEIGHTED

private fun isSwitchableMode(raw: String?): Boolean =
    raw?.let { runCatching { BodyweightMode.valueOf(it) }.getOrNull() }?.let(::isSwitchableMode) == true

private fun nextSideFor(actionEntries: List<EntryEntity>): SetSide {
    val left = actionEntries.count { TrainingRules.normalizeSide(it.side) == SetSide.LEFT.key }
    val right = actionEntries.count { TrainingRules.normalizeSide(it.side) == SetSide.RIGHT.key }
    return if (right > left) SetSide.LEFT else SetSide.RIGHT
}

/**
 * 保存一组后按当前设置决定启动哪种休息计时（常规 / 单边）以及“下一组”文案，并展开倒计时弹窗。
 * [orderedActionIds] / [targets] 与训练页卡片使用同一份动作顺序和有效目标组数（无模板目标时沿用上次组数）。
 */
private fun startRestAfterSet(
    vm: FitNoteViewModel,
    date: String,
    actionId: String,
    target: Int,
    savedSide: SetSide?,
    orderedActionIds: List<String>,
    targets: Map<String, Int>,
    onOpen: () -> Unit
) {
    val settings = vm.settings.value
    if (!settings.autoStartRest) return
    val action = vm.actions.value.firstOrNull { it.id == actionId }
    val actionName = action?.name?.trim().orEmpty()
    val sideFlow = action.resolvedRecordMode() == ActionRecordMode.SIDE_SPLIT && savedSide != null
    if (sideFlow && savedSide != null) {
        val stageEntryIds = vm.stages.value.mapTo(mutableSetOf()) { it.entryId }
        val before = vm.entries.value.filter {
            it.date == date && it.actionId == actionId && !it.isPlaceholder && it.id in stageEntryIds
        }
        val leftBefore = before.count { TrainingRules.normalizeSide(it.side) == SetSide.LEFT.key }
        val rightBefore = before.count { TrainingRules.normalizeSide(it.side) == SetSide.RIGHT.key }
        val leftAfter = leftBefore + if (savedSide == SetSide.LEFT) 1 else 0
        val rightAfter = rightBefore + if (savedSide == SetSide.RIGHT) 1 else 0
        val reachedTargetNow = target > 0 &&
            minOf(leftAfter, rightAfter) >= target &&
            minOf(leftBefore, rightBefore) < target
        if (reachedTargetNow) {
            // 只有最后一组的最后一边改为常规组间休息（按部位时长），之后切到下一个动作。
            val seconds = TrainingRestRules.secondsFor(categoryTokensFor(vm, actionId), settings)
            val nextLabel = nextLabelAfterFinishing(vm, date, actionId, orderedActionIds, targets)
            vm.startRest(seconds, nextLabel, date)
        } else {
            val label = listOfNotNull(actionName.takeIf { it.isNotBlank() }, savedSide.other.label).joinToString(" · ")
            vm.startRest(settings.sideRestSeconds, label, date)
        }
        onOpen()
        return
    }
    val seconds = TrainingRestRules.secondsFor(categoryTokensFor(vm, actionId), settings)
    // 这组如果刚好练满当前动作的目标，就应该提醒下一个动作，而不是继续念当前动作。
    val stageEntryIds = vm.stages.value.mapTo(mutableSetOf()) { it.entryId }
    val before = vm.entries.value.filter {
        it.date == date && it.actionId == actionId && !it.isPlaceholder && it.id in stageEntryIds
    }
    val doneAfter = TrainingRules.recordedSetCount(before.map { it.side }) + 1
    val completedNow = target > 0 && doneAfter >= target
    val label = if (completedNow) {
        nextLabelAfterFinishing(vm, date, actionId, orderedActionIds, targets)
    } else {
        actionName.takeIf { it.isNotBlank() }
    }
    vm.startRest(seconds, label, date)
    onOpen()
}

/**
 * 练满当前动作后，按当天卡片顺序找下一个还没练满目标组数的动作，带上其当前侧别。
 * vm.entries 的 Flow 回填在保存协程之后才到主线程，这里取保存前快照（当前动作已完成不再参与比较），
 * 避免把刚保存的组当成“下一组”或漏掉后面已经练一半的动作。
 */
private fun nextLabelAfterFinishing(
    vm: FitNoteViewModel,
    date: String,
    finishedActionId: String,
    orderedActionIds: List<String>,
    targets: Map<String, Int>
): String? {
    val settings = vm.settings.value
    val stageEntryIds = vm.stages.value.mapTo(mutableSetOf()) { it.entryId }
    val validByAction = vm.entries.value
        .filter { it.date == date && !it.isPlaceholder && it.id in stageEntryIds }
        .groupBy { it.actionId }
    val order = orderedActionIds.distinct()
    val currentIndex = order.indexOf(finishedActionId)
    val afterCurrent = if (currentIndex >= 0) order.drop(currentIndex + 1) else order
    val beforeCurrent = if (currentIndex > 0) order.take(currentIndex) else emptyList()
    val nextId = (afterCurrent + beforeCurrent).firstOrNull { id ->
        if (id == finishedActionId) return@firstOrNull false
        val goal = targets[id] ?: 0
        if (goal <= 0) return@firstOrNull false
        TrainingRules.recordedSetCount(validByAction[id].orEmpty().map { it.side }) < goal
    } ?: return null
    val action = vm.actions.value.firstOrNull { it.id == nextId } ?: return null
    val name = action.name.trim().takeIf { it.isNotEmpty() } ?: return null
    return if (action.resolvedRecordMode() == ActionRecordMode.SIDE_SPLIT) {
        "$name · ${nextSideFor(validByAction[nextId].orEmpty()).label}"
    } else {
        name
    }
}


