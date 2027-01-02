package com.fitnote.app.ui

import kotlin.math.abs
import com.fitnote.app.ui.components.FitDarkPalette
import com.fitnote.app.ui.components.GlassAlertV4
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.rememberContainerSource
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState as AccountSessionState
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.ui.components.rememberFitHaptics
import com.fitnote.app.ui.components.RollingNumberText
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassV3Dialog
import com.fitnote.app.ui.components.GlassV3DialogStyles
import com.fitnote.app.ui.components.GlassV4Dialog
import com.fitnote.app.ui.components.GlassV4DialogStyles
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.LocalGlassV3Dialog
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.LiquidGlassGlyphButton
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.demoMochiGuideAnchor
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LocalWorkoutShare
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.ShareContainer
import com.fitnote.app.ui.components.ShareReturnTarget
import com.fitnote.app.ui.components.ShareOrigin
import com.fitnote.app.ui.components.ShareSource
import com.fitnote.app.ui.components.ReplayStaggerOnTabEnter
import com.fitnote.app.ui.components.ResetScrollOnTabEnter
import com.fitnote.app.ui.components.StaggerEnterGate
import com.fitnote.app.ui.components.StaggerEnterItem
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.runtime.mutableIntStateOf

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.window.DialogProperties
import android.graphics.BitmapFactory
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.currentBackStackEntryAsState
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.backup.AutoBackupState
import com.fitnote.app.data.*
import com.fitnote.app.domain.AnnualDay
import com.fitnote.app.domain.AnnualDayKind
import com.fitnote.app.domain.AnnualMonth
import com.fitnote.app.domain.AnnualOverviewCalculator
import com.fitnote.app.domain.BodyProfileRules
import com.fitnote.app.domain.CalendarDayColor
import com.fitnote.app.domain.CalendarTrainingOverviewCalculator
import com.fitnote.app.domain.PlanDayResolution
import com.fitnote.app.domain.SessionState
import com.fitnote.app.domain.TrainingPlanRules
import com.fitnote.app.domain.WeekVolumeSummary
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlinx.coroutines.flow.collect

fun stateLabel(state: SessionState): String = when (state) {
    SessionState.TODO -> "待训练"; SessionState.ACTIVE -> "训练中"; SessionState.COMPLETED -> "已完成"; SessionState.REST -> "休息日"
}

/** Shared entry rule: a day with a template snapshot (or free-training records) opens the workout
 *  directly; an empty day opens the template picker first. */
private fun calendarDayEntryAction(
    date: String,
    day: DayEntity?,
    snapshots: List<DayTemplateEntity>,
    entries: List<EntryEntity>,
    onOpenWorkout: () -> Unit,
    onChooseTemplate: () -> Unit
) {
    if (day?.isRestDay == true) return
    val hasSnapshot = snapshots.any { it.date == date && !it.isAerobic }
    val hasRecords = entries.any { it.date == date && !it.isPlaceholder }
    if (hasSnapshot || hasRecords) onOpenWorkout() else onChooseTemplate()
}

private const val CALENDAR_YEAR_MIN = 1970
private const val CALENDAR_YEAR_MAX = 2100
private val CALENDAR_PAGE_COUNT = (CALENDAR_YEAR_MAX - CALENDAR_YEAR_MIN + 1) * 12

private fun monthIndexOf(month: YearMonth): Int =
    ((month.year - CALENDAR_YEAR_MIN) * 12 + (month.monthValue - 1)).coerceIn(0, CALENDAR_PAGE_COUNT - 1)

private fun monthAt(index: Int): YearMonth =
    YearMonth.of(CALENDAR_YEAR_MIN + index / 12, index % 12 + 1)

/** Set on the calendar back-stack entry when the yearly page sends the user back to a month. */
internal const val CALENDAR_TARGET_MONTH_KEY = "calendar_target_month"

@Composable
fun CalendarScreen(vm: FitNoteViewModel, nav: NavController, header: @Composable () -> Unit = {}) {
    val days by vm.days.collectAsStateWithLifecycle()
    val snapshots by vm.dayTemplates.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val templates by vm.templates.collectAsStateWithLifecycle()
    val anniversaries by vm.anniversaries.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val dayActions by vm.dayActions.collectAsStateWithLifecycle()
    val todayDate = LocalDate.now()
    val today = todayDate.toString()
    val initialMonth = remember { YearMonth.from(todayDate) }
    val pagerState = rememberPagerState(initialPage = monthIndexOf(initialMonth), pageCount = { CALENDAR_PAGE_COUNT })
    val scope = rememberCoroutineScope()
    val fitHaptics = rememberFitHaptics()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val targetMonthFlow = backStackEntry?.savedStateHandle?.getStateFlow<String?>(CALENDAR_TARGET_MONTH_KEY, null)
    val targetMonth = targetMonthFlow?.collectAsStateWithLifecycle()?.value
    LaunchedEffect(targetMonth) {
        val parsed = targetMonth?.let { runCatching { YearMonth.parse(it) }.getOrNull() }
        if (parsed != null) {
            pagerState.scrollToPage(monthIndexOf(parsed))
            backStackEntry?.savedStateHandle?.remove<String>(CALENDAR_TARGET_MONTH_KEY)
        }
    }
    var managedDate by remember { mutableStateOf<String?>(null) }
    var pendingDeleteTrainingDate by remember { mutableStateOf<String?>(null) }
    var pickerDate by remember { mutableStateOf<String?>(null) }
    var showQuickWeight by remember { mutableStateOf(false) }
    var showAddAnniversary by remember { mutableStateOf(false) }
    // V2 弹窗起点：右上角圆形加号按钮（或空态「点击添加纪念日」卡片）。
    var addAnniversaryAnchor by remember { mutableStateOf(Rect.Zero) }
    var addAnniversaryAnchorHole by remember { mutableStateOf(true) }
    var addAnniversaryButtonBounds by remember { mutableStateOf(Rect.Zero) }
    var emptyAnniversaryPanelBounds by remember { mutableStateOf(Rect.Zero) }
    val anniversaryBubbleHost = LocalGlassV3Dialog.current
    // 只有从加号按钮发起时才在 V2 飞行期间隐藏原按钮（原位留透明点击区）；从空态卡片发起不隐藏按钮。
    var addAnniversaryFromButton by remember { mutableStateOf(true) }
    val addButtonHidden = addAnniversaryFromButton &&
        (showAddAnniversary || (anniversaryBubbleHost?.isActive == true && !anniversaryBubbleHost.landed))
    var editingAnniversary by remember {
        mutableStateOf<com.fitnote.app.data.AnniversaryEntity?>(null)
    }
    var editingAnniversaryAnchor by remember { mutableStateOf(Rect.Zero) }
    var pendingDeleteAnniversary by remember {
        mutableStateOf<com.fitnote.app.data.AnniversaryEntity?>(null)
    }
    val weights by vm.weights.collectAsStateWithLifecycle()
    val sheetHost = LocalGlassSheetHost.current
    // 顶部标签互切统一走 FitNoteRoot 的蒙层过渡，不再直接 nav.navigate
    val switchTopLevel = LocalTopLevelSwitch.current
    val month = monthAt(pagerState.currentPage)
    // 训练概览（练习容量）与今日分化计划都放到后台线程并用跨页缓存：切回日历时首帧不再在主线程
    // 全量扫描 entries/stages；缓存命中时同帧直接出结果，数据变化时旧值保留到新值算完再替换。
    val trainingOverview = rememberBackgroundResult(
        "calendar-training-overview", entries, stages, actions, days, snapshots, todayDate
    ) {
        CalendarTrainingOverviewCalculator.calculate(
            entries = entries,
            stages = stages,
            actions = actions,
            days = days,
            dayTemplates = snapshots,
            referenceDate = todayDate
        )
    }

    val todayDay = days.firstOrNull { it.date == today }
    val todaySnapshot = snapshots.firstOrNull { it.date == today && !it.isAerobic }
    // 组间休息计时也是状态源：计时中即使静默也不会把今天判成已完成。
    val restTimer by vm.timer.collectAsStateWithLifecycle()
    // 之前每次重组都同步跑一遍「全部 stages 分组 + 全部 entries 过滤」；这里按实际依赖记住结果。
    val todayResolution = remember(today, todayDay, entries, stages, dayActions, restTimer, settings.idleMinutes) {
        vm.resolve(today, todayDay)
    }
    val todayVolume = trainingOverview?.dailyVolumeKg?.get(today)
    val plan by vm.plan.collectAsStateWithLifecycle()
    val planSlots by vm.planSlots.collectAsStateWithLifecycle()
    val todayPlan = rememberBackgroundResult(
        "calendar-today-plan", plan, planSlots, templates, snapshots, days, todayDate
    ) {
        TrainingPlanRules.resolveDay(
            plan = plan,
            slots = planSlots,
            templates = templates,
            dayTemplates = snapshots,
            days = days,
            date = todayDate
        )
    }
    val todayPlanTraining = todayPlan as? PlanDayResolution.Training
    val todayPlanRest = todayPlan is PlanDayResolution.Rest
    val openTemplatePicker = { date: String -> pickerDate = date }
    val openWorkout = { date: String -> nav.navigate("workout/$date") }
    // —— 日历→训练页共享元素转场：记下来源文字（位置/字号/颜色）后照常导航；没有来源时退回普通进入。 ——
    val workoutShare = LocalWorkoutShare.current
    val openWorkoutWithFlight: (String, ShareSource, ShareReturnTarget, ShareOrigin) -> Unit = { date, _, _, _ ->
        // 日历→训练页已统一接入容器变换：起飞画面由被点击元素的 ContainerSource 承担，不再走旧的飞行文字会话。
        nav.navigate("workout/$date")
    }
    // 日历格模板名小字的当前屏幕位置（布局阶段写入，点击时读取；不参与界面观察，不需要快照状态）。
    val dayLabelSources = remember { mutableMapOf<String, ShareSource>() }
    // 日历格容器外框/圆角/填充（容器变换起点，同样布局阶段写入、点击时读取）。
    val dayContainerSources = remember { mutableMapOf<String, ShareContainer>() }

    LaunchedEffect(pickerDate, sheetHost) {
        val date = pickerDate
        if (date != null && sheetHost != null) {
            sheetHost.show(onDismissRequest = { pickerDate = null }, mode = com.fitnote.app.ui.components.SheetHeightMode.Detent) {
                TemplatePickerSheetContent(
                    templates = templates.filter { it.deletedAt == null }.sortedBy { it.position },
                    templateActions = vm.templateActions.collectAsStateWithLifecycle().value,
                    workoutDate = date,
                    onPick = { template ->
                        vm.applyTemplate(date, template.id)
                        pickerDate = null
                        sheetHost.hideImmediately()
                        openWorkout(date)
                    },
                    onPickWithSource = { template, source ->
                        vm.applyTemplate(date, template.id)
                        pickerDate = null
                        sheetHost.hideImmediately()
                        // Sheet 选完后 Sheet 会收起：返回时改飞到日历里显示出的模板名（今天落胶囊，其他日期落日期格小字）。
                        openWorkoutWithFlight(
                            date,
                            source,
                            if (date == today) ShareReturnTarget.TODAY_PILL else ShareReturnTarget.DATE_LABEL,
                            ShareOrigin.SHEET
                        )
                    },
                    onOpenSquare = {
                        pickerDate = null
                        sheetHost.hide()
                        switchTopLevel("templates")
                    }
                )
            }
        } else if (sheetHost != null) {
            sheetHost.hide()
        }
    }

    val colors = MaterialTheme.colorScheme
    val pageDark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val chromeState = rememberTopChromeState()
    val chromeHeight = chromeState.chromeHeight()
    val bottomInset = LocalBottomContentInset.current
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val pageScroll = rememberScrollState()
    ResetScrollOnTabEnter(pageScroll)
    // 纪念日卡片错峰入场：页面常驻保活后，首次进入由闸门初始打开状态播放；
    // 从其他顶部页切回、本页再次成为切页目标时重新打开闸门并递增纪元，已组合的卡片同步从头重播错峰入场。
    // 日期只解析一次（之前 sortedBy 的比较器里每次比较都重新 parse 两个日期并重算 ChronoUnit）。
    val upcomingAnniversaries = remember(anniversaries, todayDate) {
        anniversaries
            .map { a ->
                a to (runCatching { LocalDate.parse(a.date) }.getOrNull() ?: todayDate)
            }
            .sortedBy { (_, date) -> kotlin.math.abs(ChronoUnit.DAYS.between(todayDate, date)) }
            .map { it.first }
    }
    val anniversaryEnterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(anniversaryEnterGate)
    val hasAnniversaries = upcomingAnniversaries.isNotEmpty()
    LaunchedEffect(anniversaryEnterGate, hasAnniversaries) {
        if (!hasAnniversaries) return@LaunchedEffect
        // 纪元变化在协程里观察，避免页面组合期读状态导致整页重组。
        snapshotFlow { anniversaryEnterGate.epoch }.collect {
            withFrameNanos { }
            anniversaryEnterGate.close()
        }
    }
    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(pageScroll, overscrollEffect = pageOverscrollEffect)
                    .padding(top = chromeHeight + 10.dp, bottom = bottomInset)
            ) {
        val rows = remember(month) { (month.atDay(1).dayOfWeek.value % 7 + month.lengthOfMonth() + 6) / 7 }
        MonthWeekdayHeader()
        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("calendar-month-pager")
                .demoMochiGuideAnchor("guide-calendar")
                .height(64.dp * rows + 8.dp * (rows - 1) + 8.dp)
        ) { page ->
            val pageMonth = monthAt(page)
            MonthGrid(
                month = pageMonth,
                days = days,
                snapshots = snapshots,
                templates = templates,
                dailyVolumeKg = trainingOverview?.dailyVolumeKg.orEmpty(),
                onPick = { date ->
                    val dayContainer = dayContainerSources[date]
                    val daySource = dayLabelSources[date]?.takeIf { it.text.isNotBlank() }?.let { src ->
                        if (src.container == null && dayContainer != null) src.copy(container = dayContainer) else src
                    }
                    calendarDayEntryAction(
                        date = date,
                        day = days.firstOrNull { it.date == date },
                        snapshots = snapshots,
                        entries = entries,
                        onOpenWorkout = {
                            // 只有当天模板名在格子里真的显示出来（非休息日/非仅记录）才做共享元素飞行
                            val hasTemplate = snapshots.any { it.date == date && !it.isAerobic }
                            if (hasTemplate && daySource != null) openWorkoutWithFlight(date, daySource, ShareReturnTarget.SOURCE, ShareOrigin.DATE_CELL)
                            else openWorkout(date)
                        },
                        onChooseTemplate = { openTemplatePicker(date) }
                    )
                },
                onManage = { date ->
                    val hasStrengthTemplate = snapshots.any { it.date == date && !it.isAerobic }
                    val hasTrainingRecords = entries.any { it.date == date && !it.isPlaceholder }
                    // 已选训练模板 / 已有训练记录的日期：长按删除当天训练记录；
                    // 空白（或休息 / 有氧）日期才进入日期类型管理。
                    if (hasStrengthTemplate || hasTrainingRecords) {
                        pendingDeleteTrainingDate = date
                    } else {
                        managedDate = date
                    }
                },
                onLabelBounds = { date, source ->
                    dayLabelSources[date] = source
                    workoutShare?.reportCalendarLabelSource(date, source)
                },
                onCellBounds = { date, container ->
                    dayContainerSources[date] = container
                    workoutShare?.reportCalendarCellContainer(date, container)
                }
            )
        }
            // Today quick-training pill + optional quick weight-record shortcut (weight switch requires training button)
            if (settings.showTodayEntry) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val planSource = rememberContainerSource(
                        "profile-plan",
                        ContainerSourceShape.Rounded(29.dp),
                        MaterialTheme.colorScheme.background
                    )
                    val todayWorkoutSource = rememberContainerSource(
                        "workout/$today",
                        ContainerSourceShape.Rounded(29.dp),
                        MaterialTheme.colorScheme.background
                    )
                    TodayTrainingButton(
                        modifier = Modifier
                            .weight(1f)
                            .containerSource(planSource)
                            .containerSource(todayWorkoutSource)
                            .testTag("today-training-button")
                            .demoMochiGuideAnchor("guide-today"),
                        state = todayResolution.state,
                        templateName = todaySnapshot?.name,
                        planTemplateName = todayPlanTraining?.templateName,
                        planIsRest = todayPlanRest,
                        volumeKg = todayVolume,
                        isRest = todayDay?.isRestDay == true,
                        onClick = { _ ->
                            val hasRecords = entries.any { it.date == today && !it.isPlaceholder }
                            if (todayDay?.isRestDay == true) {
                                // 休息日不进入训练。
                            } else if (todaySnapshot != null || hasRecords) {
                                todayWorkoutSource.record()
                                openWorkout(today)
                            } else if (todayPlanTraining != null) {
                                // 已绑定分化计划：直接按计划模板开练，不再让用户手动选一次。
                                val planTemplateId = todayPlanTraining.templateId
                                scope.launch {
                                    vm.applyTemplate(today, planTemplateId).join()
                                    todayWorkoutSource.record()
                                    openWorkout(today)
                                }
                            } else {
                                openTemplatePicker(today)
                            }
                        },
                        onLongClick = {
                            planSource.record()
                            nav.navigate("profile-plan") { launchSingleTop = true }
                        }
                    )
                    if (settings.showQuickWeightEntry) {
                        Box(
                            Modifier
                                .size(56.dp)
                                .fitLiquidGlassSurface(
                                    shape = CircleShape,
                                    blurRadius = 4.dp,
                                    refractionHeight = 14.dp,
                                    refractionAmount = 22.dp,
                                    shadowRadius = 10.dp,
                                    shadowOffsetY = 2.dp
                                )
                                .clip(CircleShape)
                                .clickable { showQuickWeight = true }
                                .testTag("today-body-shortcut")
                                .semantics { contentDescription = "快捷记录体重" },
                            contentAlignment = Alignment.Center
                        ) {
                            androidx.compose.material3.Icon(
                                painter = painterResource(com.fitnote.app.R.drawable.ic_body),
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                    }
                }
            }
            // Anniversaries below the calendar
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (upcomingAnniversaries.isEmpty()) {
                    Panel(
                        Modifier
                            .fillMaxWidth()
                            .onGloballyPositioned { emptyAnniversaryPanelBounds = it.boundsInWindow() }
                            .clickable {
                                addAnniversaryAnchor = emptyAnniversaryPanelBounds
                                addAnniversaryFromButton = false
                                addAnniversaryAnchorHole = false
                                showAddAnniversary = true
                            }
                    ) {
                        Text("还没有纪念日", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("点击添加纪念日。", color = MaterialTheme.colorScheme.primary)
                    }
                } else {
                    upcomingAnniversaries.forEachIndexed { index, a ->
                        val daysSince = runCatching { ChronoUnit.DAYS.between(LocalDate.parse(a.date), todayDate).toInt() }.getOrDefault(0)
                        val trailing = when {
                            daysSince > 0 -> "$daysSince 天"
                            daysSince < 0 -> "还有 ${-daysSince} 天"
                            else -> "就是今天"
                        }
                        val playEnter = remember(anniversaryEnterGate, a.id) {
                            anniversaryEnterGate.takeForComposition()
                        }
                        StaggerEnterItem(
                            play = playEnter,
                            staggerIndex = index,
                            enterGate = anniversaryEnterGate
                        ) {
                            var cardBounds by remember(a.id) { mutableStateOf(Rect.Zero) }
                            Panel(
                                Modifier
                                    .fillMaxWidth()
                                    .onGloballyPositioned { cardBounds = it.boundsInWindow() }
                                    .testTag("calendar-anniversary-${a.id}")
                                    .combinedClickable(
                                        onClick = {
                                            editingAnniversaryAnchor = cardBounds
                                            editingAnniversary = if (editingAnniversary?.id == a.id) null else a
                                        },
                                        onLongClick = { pendingDeleteAnniversary = a }
                                    )
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(Modifier.size(8.dp).background(MaterialTheme.colorScheme.primary, CircleShape))
                                    Spacer(Modifier.width(12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(a.title, fontWeight = FontWeight.SemiBold, style = MaterialTheme.typography.titleMedium)
                                        Text("纪念日 | ${a.date.replace('-', '.')}", color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                                    }
                                    Text(trailing, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    Text(
                        "点击纪念日可编辑，长按纪念日可删除。",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Spacer(Modifier.height(16.dp))
            }
            }
        }
        ProgressiveBlurFade(
            backdrop = combined,
            tint = colors.background,
            tintIntensity = if (pageDark) 0.72f else 0.55f,
            fromTop = true,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .height(chromeHeight + 24.dp)
        )
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState) {
                header()
                Row(
                    Modifier.fillMaxWidth().padding(start = 20.dp, end = 12.dp, top = 2.dp, bottom = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val titleStyle = MaterialTheme.typography.displaySmall
                    // 定稿层级（大标 + 中月）：FitNote 品牌名为主标（30sp Bold），
                    // 月份降为 20sp Medium「2026年12月」。但它是年度总览入口，改用主题蓝 + 尾部 › 箭头，
                    // 沿用「蓝色文字/按钮样式 = 可点」的既有语法；字号字重不变，仍不抢品牌主标题。
                    // 行高由 displaySmall 的 42sp lineHeight 撑出，和右侧 42dp 玻璃圆钮同高，热区足够。
                    val monthInk = MaterialTheme.colorScheme.primary
                    val yearSource = rememberContainerSource(
                        "year/${month.year}",
                        ContainerSourceShape.Rounded(10.dp),
                        colors.background
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .testTag("calendar-month-title")
                            .containerSource(yearSource)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClickLabel = "查看年度总览") {
                                fitHaptics.selection()
                                yearSource.record()
                                nav.navigate("year/${month.year}") { launchSingleTop = true }
                            }
                    ) {
                        Row(modifier = Modifier.testTag("calendar-year-entry")) {
                            RollingNumberText(
                                value = "${month.year}",
                                style = titleStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
                                color = monthInk,
                            )
                        }
                        Text(
                            "年",
                            style = titleStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
                            color = monthInk,
                        )
                        RollingNumberText(
                            value = month.monthValue.toString(),
                            style = titleStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
                            color = monthInk,
                        )
                        Text(
                            "月",
                            style = titleStyle.copy(fontSize = 20.sp, fontWeight = FontWeight.Medium),
                            color = monthInk,
                        )
                        Spacer(Modifier.width(2.dp))
                        Icon(
                            painter = painterResource(com.fitnote.app.R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = monthInk,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.weight(1f))
                    // 只在不是本月时出现：点一下就回到今天所在月份。
                    AnimatedVisibility(
                        visible = month != YearMonth.from(todayDate),
                        enter = fadeIn() + scaleIn(initialScale = 0.85f),
                        exit = fadeOut() + scaleOut(targetScale = 0.85f)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            LiquidGlassGlyphButton(
                                glyph = "今",
                                contentDescription = "回到今天",
                                onClick = {
                                    scope.launch {
                                        pagerState.animateScrollToPage(monthIndexOf(YearMonth.from(LocalDate.now())))
                                    }
                                },
                                modifier = Modifier.testTag("calendar-back-to-today")
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                    }
                    // 月份行右侧固定「添加纪念日」圆形玻璃按钮（加号图标），替代原头像位压住视觉重量。
                    // 采用改版 V2「按钮变弹窗」：飞行期间按钮本体隐藏，原位留 42dp 透明点击区支持高频打断。
                    Box(
                        Modifier
                            .size(42.dp)
                            .onGloballyPositioned { addAnniversaryButtonBounds = it.boundsInWindow() }
                    ) {
                        if (addButtonHidden) {
                            Box(
                                Modifier
                                    .matchParentSize()
                                    .clickable(
                                        interactionSource = null,
                                        indication = null,
                                        onClickLabel = "切换弹窗"
                                    ) {
                                        if (showAddAnniversary) {
                                            showAddAnniversary = false
                                        } else {
                                            addAnniversaryAnchor = addAnniversaryButtonBounds
                                            addAnniversaryFromButton = true
                                            addAnniversaryAnchorHole = true
                                            showAddAnniversary = true
                                        }
                                    }
                            )
                        } else {
                            LiquidGlassIconButton(
                                iconRes = com.fitnote.app.R.drawable.ic_add,
                                contentDescription = "添加纪念日",
                                onClick = {
                                    addAnniversaryAnchor = addAnniversaryButtonBounds
                                    addAnniversaryFromButton = true
                                    addAnniversaryAnchorHole = true
                                    showAddAnniversary = !showAddAnniversary
                                },
                                modifier = Modifier.testTag("calendar-add-anniversary"),
                                contentColor = MaterialTheme.colorScheme.primary,
                                size = 42.dp
                            )
                        }
                    }
                }
            }
        }
    }
    managedDate?.let { date ->
        DayTypeDialog(
            vm = vm,
            date = date,
            day = days.firstOrNull { it.date == date },
            aerobic = snapshots.firstOrNull { it.date == date && it.isAerobic },
            onDismiss = { managedDate = null }
        )
    }
    pendingDeleteTrainingDate?.let { date ->
        GlassAlertV4(
            onDismissRequest = { pendingDeleteTrainingDate = null },
            modifier = Modifier.testTag("delete-day-training-dialog"),
            title = { Text("删除 ${date.replace('-', '.')} 的训练记录？") },
            text = {
                Text("将清除当天已选模板、动作安排和全部已录入的组记录，删除后该日期恢复为空白，可重新选择模板或有氧/休息。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingDeleteTrainingDate = null
                        vm.clearDayTraining(date)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm-delete-day-training")
                ) { Text("确认删除") }
            },
            dismissButton = {
                TextButton(
                    onClick = { pendingDeleteTrainingDate = null },
                    modifier = Modifier.testTag("cancel-delete-day-training")
                ) { Text("取消") }
            }
        )
    }
    if (showQuickWeight) {
        GlassDialogV4(visible = true, onDismissRequest = { showQuickWeight = false }) {
            QuickWeightDialogContent(
                vm = vm,
                weights = weights,
                today = todayDate,
                onDismiss = { showQuickWeight = false },
                onOpenBodyData = {
                    showQuickWeight = false
                    nav.navigate("profile-body")
                }
            )
        }
    }
    if (showAddAnniversary) {
        GlassV3Dialog(
            visible = true,
            sourceBounds = addAnniversaryAnchor,
            onDismissRequest = { showAddAnniversary = false },
            iconRes = if (addAnniversaryFromButton) com.fitnote.app.R.drawable.ic_add else null,
            iconTint = MaterialTheme.colorScheme.primary,
            style = GlassV3DialogStyles.Standard.copy(
                anchorCornerRadius = if (addAnniversaryFromButton) null else 24.dp,
                anchorHole = addAnniversaryAnchorHole
            ),
            content = {
                AddAnniversaryDialogContent(
                    vm = vm,
                    editing = null,
                    onDismiss = { showAddAnniversary = false }
                )
            }
        )
    }
    editingAnniversary?.let { editing ->
        GlassV4Dialog(
            visible = true,
            sourceBounds = editingAnniversaryAnchor,
            onDismissRequest = { editingAnniversary = null },
            style = GlassV4DialogStyles.Large.copy(anchorCornerRadius = 24.dp)
        ) {
            AddAnniversaryDialogContent(
                vm = vm,
                editing = editing,
                onDismiss = { editingAnniversary = null }
            )
        }
    }
    pendingDeleteAnniversary?.let { target ->
        AnniversaryDeleteConfirmDialog(
            title = target.title,
            onDismiss = { pendingDeleteAnniversary = null },
            onConfirm = {
                pendingDeleteAnniversary = null
                vm.deleteAnniversary(target.id)
            }
        )
    }
}

private class TodayTitleSourceHolder { var value: ShareSource? = null }
private class TodayContainerHolder { var value: ShareContainer? = null }

@Composable
private fun TodayTrainingButton(
    state: SessionState,
    templateName: String?,
    planTemplateName: String?,
    planIsRest: Boolean,
    volumeKg: Double?,
    isRest: Boolean,
    onClick: (ShareSource?) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminance() < 0.5f
    val density = LocalDensity.current
    val hasChosenTemplate = !templateName.isNullOrBlank()
    val planName = planTemplateName?.takeIf { it.isNotBlank() }
    val displayName = when {
        hasChosenTemplate -> templateName
        planName != null -> planName
        else -> null
    }
    // 三种状态只由 SessionState 决定，避免“上面写训练中、下面写待开始”这种前后矛盾。
    val completed = state == SessionState.COMPLETED && !isRest
    val active = state == SessionState.ACTIVE && !isRest
    // 顶部五页常驻后隐藏页仍在组合树里：只有日历真正参与绘制时才运行“训练中”的无限脉冲，
    // 避免切到别的顶部页后仍有无限动画每帧请求刷新；切回来时动画照常从头播放（外观不变）。
    val topSlide = LocalTopTabSlide.current
    val topRoute = LocalTopTabRoute.current
    val calendarPageVisible by remember(topSlide, topRoute) {
        derivedStateOf {
            topSlide == null || topRoute == null || topSlide.layerVisibleFor(topRoute) > 0f
        }
    }
    val accent: Color? = when {
        isRest -> null
        completed -> Color(0xFF2FAE82)
        else -> colors.primary
    }
    val statusText = when {
        isRest -> "休息日"
        completed -> if (volumeKg != null && volumeKg > 0) "已完成 · ${formatNumber(volumeKg / 1000.0)} t" else "已完成"
        active -> "训练中"
        displayName != null -> if (hasChosenTemplate) "待开始 · 点击开始训练" else "待开始 · 分化计划"
        planIsRest -> "分化计划 · 今日休息"
        else -> "待开始 · 点击选择模板"
    }
    val titleText = when {
        isRest -> "今日休息"
        displayName != null -> displayName
        planIsRest -> "今日计划休息"
        else -> "选择模板开始训练"
    }
    val onTint = if (accent != null) Color.White else colors.onSurface
    val subTint = onTint.copy(alpha = .84f)
    // 共享元素转场来源：胶囊里显示的模板名文字的位置/字号/颜色（只有确实显示了模板名才记录）。
    val shareState = LocalWorkoutShare.current
    val titleStyle = MaterialTheme.typography.titleMedium
    val titleSourceHolder = remember { TodayTitleSourceHolder() }
    val titleSourceText = displayName?.takeIf { !isRest && !planIsRest }
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.965f else 1f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
        label = "todayTrainingPressScale"
    )
    val shape = RoundedCornerShape(29.dp)
    // 容器变换起点只需要胶囊外框与圆角；展开表面画根环境底（与目的页同底图），不携带胶囊/格子的颜色，避免色块闪烁。
    val containerHolder = remember { TodayContainerHolder() }
    Row(
        modifier
            .height(58.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            // 液态玻璃：vibrancy → 模糊 → 透镜折射 + 高光描边，主色用 Hue 混合叠出蓝玻璃质感。
            .fitLiquidGlassSurface(
                shape = shape,
                blurRadius = 5.dp,
                refractionHeight = 20.dp,
                refractionAmount = 34.dp,
                depthEffect = true,
                chromaticAberration = accent != null,
                tint = accent,
                surfaceColor = if (dark) FitDarkPalette.ButtonSurface.copy(FitDarkPalette.ButtonSurfaceAlpha) else Color(0xFFFAFAFA).copy(alpha = 0.44f),
                shadowRadius = 14.dp,
                shadowOffsetY = 4.dp,
                fallbackColor = accent ?: colors.surfaceVariant
            )
            .clip(shape)
            .onGloballyPositioned { coords ->
                val container = ShareContainer(
                    bounds = coords.boundsInRoot(),
                    cornerPx = with(density) { 29.dp.toPx() }
                )
                containerHolder.value = container
                shareState?.reportCalendarPillContainer(container)
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onLongClickLabel = "编辑分化计划",
                onLongClick = onLongClick,
                onClick = {
                    val source = titleSourceHolder.value?.takeIf { titleSourceText != null }
                    // 容器变换起点：附上胶囊外框/圆角/填充；没有标题源时不建立会话（与原逻辑一致）。
                    val container = containerHolder.value
                    onClick(if (source != null && container != null && source.container == null) source.copy(container = container) else source)
                }
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(32.dp).background(onTint.copy(alpha = if (accent != null) .22f else .10f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            if (completed) {
                androidx.compose.material3.Icon(
                    painter = painterResource(com.fitnote.app.R.drawable.ic_check),
                    contentDescription = null,
                    tint = onTint,
                    modifier = Modifier.size(18.dp)
                )
            } else if (active) {
                if (!calendarPageVisible) {
                    // 页面被切走/被沉浸页遮住：暂停无限脉冲，只保留静态圆点（此时不会被绘制）。
                    Box(Modifier.size(10.dp).background(onTint.copy(alpha = .9f), CircleShape))
                } else {
                // 进行中：小圆点呼吸 + 外圈扩散脉冲，保持当前蓝色玻璃底不变。
                val pulse = rememberInfiniteTransition(label = "todayTrainingActivePulse")
                val ringScale by pulse.animateFloat(
                    initialValue = 0.8f,
                    targetValue = 2.1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "todayTrainingRingScale"
                )
                val ringAlpha by pulse.animateFloat(
                    initialValue = 0.7f,
                    targetValue = 0f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 1500, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Restart
                    ),
                    label = "todayTrainingRingAlpha"
                )
                val dotPulse by pulse.animateFloat(
                    initialValue = 0.72f,
                    targetValue = 1f,
                    animationSpec = infiniteRepeatable(
                        animation = tween(durationMillis = 750, easing = FastOutSlowInEasing),
                        repeatMode = RepeatMode.Reverse
                    ),
                    label = "todayTrainingDotPulse"
                )
                Box(
                    Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            scaleX = ringScale
                            scaleY = ringScale
                            alpha = ringAlpha
                        }
                        .border(1.5.dp, onTint, CircleShape)
                )
                Box(
                    Modifier
                        .size(10.dp)
                        .graphicsLayer { alpha = dotPulse }
                        .background(onTint, CircleShape)
                )
                }
            } else {
                Box(Modifier.size(10.dp).background(onTint.copy(alpha = .9f), CircleShape))
            }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                statusText,
                color = subTint,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1
            )
            Text(
                titleText,
                // 飞行标题正占用胶囊位置时隐藏原文字（布局占位保留），避免飞行标题和胶囊原文叠成两个名字。
                color = if (shareState?.session?.hidesTodayPillTitle() == true) Color.Transparent else onTint,
                fontWeight = FontWeight.Bold,
                style = titleStyle,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.onGloballyPositioned { coords ->
                    val src = titleSourceText?.let { text ->
                        ShareSource(
                            text = text,
                            bounds = coords.boundsInRoot(),
                            fontSizePx = with(density) { titleStyle.fontSize.toPx() },
                            color = onTint
                        )
                    }
                    titleSourceHolder.value = src
                    shareState?.reportCalendarPillSource(src)
                }
            )
        }
        Text("›", color = onTint.copy(alpha = .85f), style = MaterialTheme.typography.titleLarge)
    }
}

@Composable
private fun MonthWeekdayHeader() {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 8.dp)
    ) {
        listOf("日", "一", "二", "三", "四", "五", "六").forEach {
            Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** 深色模式日历格纯色底：保留模板色相，亮度压到适合深色背景的档位、饱和度略提，避免半透明叠黑发灰发脏。 */
private fun darkCalendarCellTone(template: Color): Color {
    val r = template.red
    val g = template.green
    val b = template.blue
    val max = maxOf(r, g, b)
    val min = minOf(r, g, b)
    val l = (max + min) / 2f
    val d = max - min
    val s = if (d == 0f) 0f else d / (1f - abs(2f * l - 1f)).coerceAtLeast(0.0001f)
    val h = when {
        d == 0f -> 0f
        max == r -> 60f * (((g - b) / d) % 6f)
        max == g -> 60f * (((b - r) / d) + 2f)
        else -> 60f * (((r - g) / d) + 4f)
    }.let { if (it < 0f) it + 360f else it }
    return Color.hsl(
        hue = h,
        saturation = (s * 1.1f + 0.06f).coerceIn(0.30f, 0.60f),
        lightness = 0.31f
    )
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    days: List<DayEntity>,
    snapshots: List<DayTemplateEntity>,
    templates: List<TemplateEntity>,
    dailyVolumeKg: Map<String, Double>,
    onPick: (String) -> Unit,
    onManage: (String) -> Unit,
    onLabelBounds: (String, ShareSource) -> Unit = { _, _ -> },
    onCellBounds: (String, ShareContainer) -> Unit = { _, _ -> }
) {
    val labelFontPx = with(LocalDensity.current) { 9.sp.toPx() }
    val cellCornerPx = with(LocalDensity.current) { 15.dp.toPx() }
    val shareState = LocalWorkoutShare.current
    val map = days.associateBy { it.date }
    val snapMap = snapshots.groupBy { it.date }
    val firstOffset = month.atDay(1).dayOfWeek.value % 7 // Sunday-first, like the system calendar
    val total = firstOffset + month.lengthOfMonth()
    val rows = (total + 6) / 7
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        repeat(rows) { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(7) { col ->
                    val cell = row * 7 + col
                    val dayNumber = cell - firstOffset + 1
                    if (dayNumber in 1..month.lengthOfMonth()) {
                        val date = month.atDay(dayNumber)
                        val fact = map[date.toString()]
                        val dateSnapshots = snapMap[date.toString()].orEmpty()
                        val aerobic = dateSnapshots.firstOrNull { it.isAerobic }
                        val strength = dateSnapshots.firstOrNull { !it.isAerobic }
                        val isRest = fact?.isRestDay == true
                        val volume = dailyVolumeKg[date.toString()]?.takeUnless { isRest }
                        val volumeText = volume?.let { "${formatNumber(it)}kg" }
                        val resolvedColorHex = CalendarDayColor.resolve(fact, dateSnapshots, templates)
                        val color = when {
                            isRest -> colorFromHex(fact.color, MaterialTheme.colorScheme.tertiary)
                            resolvedColorHex.isNotBlank() -> colorFromHex(resolvedColorHex)
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        val orderedSnapshots = dateSnapshots.sortedWith(
                            compareBy<DayTemplateEntity> { it.position }.thenBy { it.id }
                        )
                        val templateName = orderedSnapshots.lastOrNull()?.name.orEmpty()
                        val label = when {
                            isRest -> "休"
                            else -> templateName
                        }
                        val description = when {
                            isRest -> listOf(
                                "休息日",
                                fact.restReason
                            ).filter { it.isNotBlank() }.joinToString(" ")
                            strength != null && aerobic != null -> "力量和有氧训练" +
                                (volume?.let { " 容量 ${formatNumber(it)} kg" } ?: "")
                            strength != null -> "力量训练 ${strength.name}" +
                                (volume?.let { " 容量 ${formatNumber(it)} kg" } ?: "")
                            volume != null -> "力量训练 容量 ${formatNumber(volume)} kg"
                            aerobic != null -> "有氧训练 ${aerobic.name} ${formatNumber(aerobic.aerobicMinutes ?: 0.0)} 分钟"
                            fact != null -> "有记录"
                            else -> "没有记录"
                        }
                        val hasFacts = fact != null || dateSnapshots.isNotEmpty()
                        val isToday = date == LocalDate.now()
                        // 深色模式用不透明的深色调：保留模板色相，压低亮度并略提饱和度，
                        // 避免半透明叠在纯黑底上把粉彩模板色压成发灰发脏的暗色；浅色模式保持原来的半透明叠色。
                        val dayDark = MaterialTheme.colorScheme.background.luminance() < 0.5f
                        val cellFill = when {
                            !hasFacts -> Color.Transparent
                            dayDark -> darkCalendarCellTone(color)
                            else -> color.copy(alpha = .50f)
                        }
                        val cellWorkoutSource = rememberContainerSource(
                            "workout/$date",
                            ContainerSourceShape.Rounded(15.dp),
                            cellFill
                        )
                        Surface(
                            Modifier.weight(1f).height(64.dp)
                                .containerSource(cellWorkoutSource)
                                .testTag("calendar-day-$date")
                                .semantics { contentDescription = "$date $description" + if (isToday) " 今天" else "" }
                                .combinedClickable(
                                    onClick = {
                                        cellWorkoutSource.record()
                                        onPick(date.toString())
                                    },
                                    onLongClick = { onManage(date.toString()) }
                                )
                                .onGloballyPositioned { coords ->
                                    if (!isRest && templateName.isNotBlank()) {
                                        onCellBounds(
                                            date.toString(),
                                            ShareContainer(
                                                bounds = coords.boundsInRoot(),
                                                cornerPx = cellCornerPx
                                            )
                                        )
                                    }
                                },
                            shape = RoundedCornerShape(15.dp),
                            color = cellFill,
                            tonalElevation = if (isToday) 4.dp else 0.dp,
                            border = if (isToday) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null
                        ) {
                            Column(
                                Modifier.fillMaxSize().padding(horizontal = 2.dp, vertical = 3.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                if (volumeText != null) {
                                    Text(
                                        volumeText.removeSuffix("kg"),
                                        modifier = Modifier.testTag("calendar-volume-${date}"),
                                        fontSize = 8.sp,
                                        lineHeight = 10.sp,
                                        maxLines = 1,
                                        color = MaterialTheme.colorScheme.onSurface.copy(alpha = .82f)
                                    )
                                }
                                Text(
                                    dayNumber.toString(),
                                    fontSize = if (hasFacts) 17.sp else 15.sp,
                                    lineHeight = if (hasFacts) 19.sp else 17.sp,
                                    fontWeight = if (hasFacts || isToday) FontWeight.Bold else FontWeight.Normal,
                                    color = when {
                                        isToday && !hasFacts -> MaterialTheme.colorScheme.primary
                                        hasFacts -> MaterialTheme.colorScheme.onSurface
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                                if (label.isNotBlank()) {
                                    val labelColor = if (isRest) MaterialTheme.colorScheme.onSurfaceVariant
                                    else MaterialTheme.colorScheme.onSurface.copy(alpha = .9f)
                                    // 飞行标题正占用这个日期格的小字位置时隐藏原文（布局占位保留），避免原地还留着一个名字。
                                    val hideLabel = !isRest && templateName.isNotBlank() &&
                                        shareState?.session?.hidesDayLabel(date.toString()) == true
                                    Text(
                                        label,
                                        modifier = Modifier.fillMaxWidth().onGloballyPositioned { coords ->
                                            if (!isRest && templateName.isNotBlank()) {
                                                onLabelBounds(
                                                    date.toString(),
                                                    ShareSource(
                                                        text = templateName,
                                                        bounds = coords.boundsInRoot(),
                                                        fontSizePx = labelFontPx,
                                                        color = labelColor
                                                    )
                                                )
                                            }
                                        },
                                        fontSize = 9.sp,
                                        lineHeight = 10.sp,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        textAlign = TextAlign.Center,
                                        color = if (hideLabel) Color.Transparent else labelColor
                                    )
                                }
                                if (strength != null && aerobic != null) {
                                    val aerobicHex = CalendarDayColor.resolveTemplate(aerobic, templates)
                                    Box(Modifier.size(4.dp).background(colorFromHex(aerobicHex, MaterialTheme.colorScheme.primary), CircleShape))
                                }
                            }
                        }
                    } else Spacer(Modifier.weight(1f).height(64.dp))
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "日期格下方为当天选中的模板名；“休”表示休息日；长按已选模板的日期可删除当天训练记录，长按空白日期可设置休息或有氧。",
            Modifier.padding(horizontal = 4.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
private fun DayTypeDialog(
    vm: FitNoteViewModel,
    date: String,
    day: DayEntity?,
    aerobic: DayTemplateEntity?,
    onDismiss: () -> Unit
) {
    val opensAsAerobic = day?.isRestDay != true && aerobic != null
    var mode by remember(date) { mutableStateOf(if (opensAsAerobic) "aerobic" else "rest") }
    var restReason by remember(date) { mutableStateOf(day?.restReason.orEmpty()) }
    var aerobicName by remember(date) { mutableStateOf(aerobic?.name.orEmpty()) }
    var minutes by remember(date) { mutableStateOf(aerobic?.aerobicMinutes?.let { formatNumber(it) }.orEmpty()) }
    var color by remember(date) {
        mutableStateOf(
            if (opensAsAerobic) {
                aerobic.color
            } else {
                day?.takeIf { it.isRestDay }?.color?.takeIf { it.isNotBlank() } ?: "#F59E42"
            }
        )
    }
    var error by remember(date) { mutableStateOf<String?>(null) }
    val colors = listOf("#378BFF", "#18B68C", "#F59E42", "#E56388", "#8B6CE8", "#5CA8A8")
    val hasType = day?.isRestDay == true || aerobic != null
    val closeWith = { result: DayTypeResult ->
        if (result is DayTypeResult.Saved) onDismiss()
        if (result is DayTypeResult.Rejected) error = result.message
    }

    GlassDialogV4(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(18.dp)
                .testTag("day-type-dialog"),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    Text("管理日期类型", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(date, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("day-type-close"))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassFilterChip(
                    selected = mode == "rest",
                    onClick = {
                        mode = "rest"
                        color = day?.takeIf { it.isRestDay }?.color?.takeIf { it.isNotBlank() } ?: "#F59E42"
                        error = null
                    },
                    label = "休息日",
                    modifier = Modifier.testTag("day-type-choose-rest")
                )
                LiquidGlassFilterChip(
                    selected = mode == "aerobic",
                    onClick = {
                        mode = "aerobic"
                        color = aerobic?.color ?: "#378BFF"
                        error = null
                    },
                    label = "有氧",
                    modifier = Modifier.testTag("day-type-choose-aerobic")
                )
            }
                if (mode == "rest") {
                    OutlinedTextField(
                        value = restReason,
                        onValueChange = {
                            restReason = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("day-type-rest-reason"),
                        label = { Text("休息理由") },
                        singleLine = true
                    )
                    Text("休息日不会计入力量容量、有效组或力量基线。", style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(
                        value = aerobicName,
                        onValueChange = {
                            aerobicName = it
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("day-type-aerobic-name"),
                        label = { Text("有氧名称") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = minutes,
                        onValueChange = {
                            minutes = it.take(8)
                            error = null
                        },
                        modifier = Modifier.fillMaxWidth().testTag("day-type-aerobic-minutes"),
                        label = { Text("时长（分钟）") },
                        singleLine = true
                    )
                }
                Text("颜色", fontWeight = FontWeight.SemiBold)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    colors.forEach { option ->
                        Box(
                            Modifier.size(34.dp)
                                .background(colorFromHex(option), CircleShape)
                                .selectable(
                                    selected = color.equals(option, ignoreCase = true),
                                    onClick = {
                                        color = option
                                        error = null
                                    },
                                    role = Role.RadioButton
                                )
                                .testTag("day-type-color-${option.removePrefix("#")}")
                                .semantics { contentDescription = "日期颜色 $option" },
                            contentAlignment = Alignment.Center
                        ) {
                            if (color.equals(option, ignoreCase = true)) Text("✓", color = Color.White)
                        }
                    }
                }
                error?.let {
                    Text(it, modifier = Modifier.testTag("day-type-error"), color = MaterialTheme.colorScheme.error)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    LiquidGlassButton(
                        text = if (mode == "rest") "保存休息日" else "保存有氧",
                        onClick = {
                            if (mode == "rest") {
                                vm.saveRestDay(date, restReason, color, closeWith)
                            } else {
                                val value = minutes.trim().replace(',', '.').toDoubleOrNull()
                                if (value == null) {
                                    error = "请输入有效的有氧时长"
                                } else {
                                    vm.saveAerobicDay(date, aerobicName, value, color, closeWith)
                                }
                            }
                        },
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.testTag(if (mode == "rest") "day-type-save-rest" else "day-type-save-aerobic")
                    )
                    LiquidGlassButton(
                        text = "取消日期类型",
                        onClick = { vm.clearDayType(date, closeWith) },
                        enabled = hasType,
                        modifier = Modifier.testTag("day-type-clear")
                    )
                }
        }
    }
}
private fun calendarWeightText(value: Double): String =
    java.math.BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()

private fun parseAnniversaryInput(raw: String): LocalDate? {
    val cleaned = raw.trim()
        .replace('年', '-')
        .replace('月', '-')
        .replace("日", "")
        .replace('.', '-')
        .replace('/', '-')
    val parts = cleaned.split('-').map { it.trim() }.filter { it.isNotEmpty() }
    if (parts.size != 3) return null
    val year = parts[0].toIntOrNull() ?: return null
    val month = parts[1].toIntOrNull() ?: return null
    val day = parts[2].toIntOrNull() ?: return null
    return runCatching { LocalDate.of(year, month, day) }.getOrNull()
}

@Composable
private fun QuickWeightDialogContent(
    vm: FitNoteViewModel,
    weights: List<WeightRecordEntity>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onOpenBodyData: () -> Unit
) {
    val todayKey = today.toString()
    val todayRecord = weights.firstOrNull { it.date == todayKey }
    var value by remember(todayKey) {
        mutableStateOf(todayRecord?.weightKg?.let(::calendarWeightText).orEmpty())
    }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("quick-weight-dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f)) {
                Text("快捷记录体重", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    todayRecord?.let { "今日已记录 ${calendarWeightText(it.weightKg)} kg" } ?: "今天尚未记录体重",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("quick-weight-today")
                )
            }
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("quick-weight-close"))
        }
        OutlinedTextField(
            value = value,
            onValueChange = {
                value = it
                error = null
            },
            modifier = Modifier.fillMaxWidth().testTag("quick-weight-value"),
            label = { Text("今日体重 kg") },
            singleLine = true
        )
        if (error != null) {
            Text(
                error!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("quick-weight-error")
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            LiquidGlassButton(
                text = if (todayRecord != null) "覆盖今日记录" else "记录体重",
                onClick = {
                    val parsed = value.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() } ?: Double.NaN
                    val errors = BodyProfileRules.validateWeight(todayKey, parsed, today)
                    error = errors.firstOrNull()?.message
                    if (errors.isEmpty()) {
                        vm.recordWeight(todayKey, parsed)
                        onDismiss()
                    }
                },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("quick-weight-save")
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "记录后同步到身体数据页；再次记录会覆盖今天的体重。",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.weight(1f)
            )
            TextButton(
                onClick = onOpenBodyData,
                modifier = Modifier.testTag("quick-weight-open-body")
            ) { Text("身体数据 ›", style = MaterialTheme.typography.bodySmall) }
        }
    }
}

@Composable
private fun AddAnniversaryDialogContent(
    vm: FitNoteViewModel,
    editing: com.fitnote.app.data.AnniversaryEntity?,
    onDismiss: () -> Unit
) {
    val key = editing?.id
    var title by remember(key) { mutableStateOf(editing?.title.orEmpty()) }
    var dateText by remember(key) { mutableStateOf(editing?.date ?: LocalDate.now().toString()) }
    var error by remember(key) { mutableStateOf<String?>(null) }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag(if (editing != null) "edit-anniversary-dialog" else "add-anniversary-dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                if (editing != null) "编辑纪念日" else "添加纪念日",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("add-anniversary-close"))
        }
        OutlinedTextField(
            value = title,
            onValueChange = {
                title = it
                error = null
            },
            modifier = Modifier.fillMaxWidth().testTag("add-anniversary-title"),
            label = { Text("纪念日标题") },
            placeholder = { Text("例如：第一次进健身房") },
            singleLine = true
        )
        OutlinedTextField(
            value = dateText,
            onValueChange = {
                dateText = it
                error = null
            },
            modifier = Modifier.fillMaxWidth().testTag("add-anniversary-date"),
            label = { Text("日期（含年份）") },
            placeholder = { Text("2024-10-10") },
            singleLine = true
        )
        if (error != null) {
            Text(
                error!!,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("add-anniversary-error")
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            LiquidGlassButton(
                text = "取消",
                onClick = onDismiss,
                modifier = Modifier.weight(1f)
            )
            LiquidGlassButton(
                text = if (editing != null) "保存修改" else "保存纪念日",
                onClick = {
                    val trimmed = title.trim()
                    val parsed = parseAnniversaryInput(dateText)
                    error = when {
                        trimmed.isEmpty() -> "请填写纪念日标题"
                        parsed == null -> "请输入有效日期，例如 2024-10-10"
                        else -> null
                    }
                    if (error == null && parsed != null) {
                        vm.saveAnniversary(editing?.id, trimmed, parsed.toString(), true)
                        onDismiss()
                    }
                },
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f).testTag("add-anniversary-save")
            )
        }
        Text(
            if (editing != null) {
                "修改会同步到日历首页；长按日历上的纪念日可删除。"
            } else {
                "保存后会直接显示在日历首页；点击可再次编辑，长按可删除。"
            },
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall
        )
    }
}

@Composable
internal fun AnniversaryDeleteConfirmDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    GlassDialogV4(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().testTag("delete-anniversary-dialog").padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text("删除纪念日？", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(
                "“$title”将从日历首页移除，删除后无法恢复。",
                color = colors.onSurfaceVariant
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidGlassButton(
                    text = "取消",
                    onClick = onDismiss,
                    modifier = Modifier.weight(1f).testTag("cancel-delete-anniversary")
                )
                LiquidGlassButton(
                    text = "删除",
                    onClick = onConfirm,
                    tint = colors.error,
                    modifier = Modifier.weight(1f).testTag("confirm-delete-anniversary")
                )
            }
        }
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
    val clipboard = LocalClipboardManager.current
    var showTextImport by remember(date) { mutableStateOf(false) }
    val day = days.firstOrNull { it.date == date }
    val snaps = snapshots.filter { it.date == date }
    val aerobic = snaps.firstOrNull { it.isAerobic }
    val hasStrength = snaps.any { !it.isAerobic }
    val detailSubtitle = when {
        day?.isRestDay == true -> "休息日"
        hasStrength && aerobic != null -> "力量和有氧训练"
        aerobic != null -> "有氧训练"
        else -> day?.let { stateLabel(vm.resolve(date, it).state) } ?: "无记录"
    }
    val hasCopyableFacts = entries.any { entry ->
        entry.date == date && !entry.isPlaceholder &&
            stages.any { it.entryId == entry.id && it.reps > 0 && it.weightKg.isFinite() }
    }
    if (showTextImport) {
        TrainingTextImportDialog(vm = vm, date = date, onDismiss = { showTextImport = false })
    }
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState(), overscrollEffect = pageOverscrollEffect).padding(bottom = LocalBottomContentInset.current).testTag("day-detail")) {
        ScreenTitle(date, detailSubtitle, action = { TextButton(onClick = { nav.navigate("workout/$date") }) { Text("录入 / 编辑") } })
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = {
                        vm.copyTrainingText(date) { text ->
                            if (text != null) clipboard.setText(AnnotatedString(text))
                        }
                    },
                    enabled = hasCopyableFacts,
                    modifier = Modifier.weight(1f).testTag("training-text-copy")
                ) { Text("复制训练文本") }
                Button(
                    onClick = { showTextImport = true },
                    modifier = Modifier.weight(1f).testTag("training-text-open-import")
                ) { Text("导入文本") }
            }
            if (day?.isRestDay == true) Panel {
                Text(
                    "主动休息日",
                    modifier = Modifier.testTag("day-type-rest-detail"),
                    fontWeight = FontWeight.Bold
                )
                if (day.restReason.isNotBlank()) Text(
                    "休息理由：${day.restReason}",
                    modifier = Modifier.testTag("day-type-rest-reason")
                )
                if (day.color.isNotBlank()) Text(
                    "颜色：${day.color}",
                    modifier = Modifier.testTag("day-type-rest-color"),
                    style = MaterialTheme.typography.bodySmall
                )
                Text("不计入训练容量。")
            }
            if (day == null && snaps.isEmpty()) EmptyHint("这一天没有训练或休息记录。")
            snaps.forEach { snap ->
                Panel(Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.size(12.dp).background(colorFromHex(snap.color), CircleShape)); Spacer(Modifier.width(8.dp))
                        Text(snap.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    }
                    if (snap.isAerobic) Text(
                        "有氧 · ${formatNumber(snap.aerobicMinutes ?: 0.0)} 分钟",
                        modifier = Modifier.testTag("day-type-aerobic-detail"),
                        color = MaterialTheme.colorScheme.primary
                    )
                    val allPlans = dayActions
                        .filter { it.date == date && it.templateId == snap.id }
                        .sortedBy { it.position }
                    val planned = allPlans.filter { it.included }
                    if (!snap.isAerobic && planned.isEmpty()) {
                        Text("当天当前没有计划动作", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    planned.forEach { plan ->
                        val action = actions.firstOrNull { it.id == plan.actionId }
                        val actionEntries = entries.filter { it.date == date && it.actionId == plan.actionId && !it.isPlaceholder }
                        Text(
                            action?.name ?: "已归档动作",
                            modifier = Modifier.testTag("day-plan-${plan.actionId}"),
                            fontWeight = FontWeight.SemiBold
                        )
                        if (actionEntries.isEmpty()) Text("尚未完成有效组（计划 ${plan.targetSets} 组）", color = MaterialTheme.colorScheme.onSurfaceVariant)
                        DayRecordLines(actionEntries, stages)
                    }
                    val removedHistory = allPlans.filterNot { it.included }.mapNotNull { plan ->
                        val actionEntries = entries.filter {
                            it.date == date && it.actionId == plan.actionId && !it.isPlaceholder
                        }
                        actionEntries.takeIf { it.isNotEmpty() }?.let { plan.actionId to actionEntries }
                    }
                    if (removedHistory.isNotEmpty()) {
                        Text("已移除动作的历史记录", fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        removedHistory.forEach { (actionId, actionEntries) ->
                            val action = actions.firstOrNull { it.id == actionId }
                            Text(
                                "${action?.name ?: "已归档动作"}（已移除，仅保留历史）",
                                modifier = Modifier.testTag("day-removed-history-$actionId"),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            DayRecordLines(actionEntries, stages)
                        }
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
        }
    }
}

@Composable
private fun DayRecordLines(entries: List<EntryEntity>, stages: List<StageEntity>) {
    entries.forEachIndexed { index, entry ->
        val entryStages = stages.filter { it.entryId == entry.id }
        val type = runCatching { com.fitnote.app.domain.SetType.valueOf(entry.type) }
            .getOrDefault(com.fitnote.app.domain.SetType.NORMAL)
        Text(
            "第 ${index + 1} 组 · ${type.label} · " +
                entryStages.joinToString(" / ") { "${it.reps}次 × ${formatNumber(it.weightKg)}kg" }
        )
    }
}



