package com.fitnote.app.ui

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountConnectionScreen
import com.fitnote.app.account.AccountViewModel
import com.fitnote.app.account.SessionState
import com.fitnote.app.announcements.AnnouncementScreen
import com.fitnote.app.community.TemplateSharingRoute
import com.fitnote.app.feedback.FeedbackRoute
import com.fitnote.app.feedback.FeedbackViewModel
import com.fitnote.app.notifications.NotificationInboxRoute
import com.fitnote.app.notifications.NotificationTarget
import com.fitnote.app.notifications.NotificationViewModel
import com.fitnote.app.reminders.ReminderViewModel
import com.fitnote.app.reminders.TrainingReminderScreen
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.domain.VisualPreferences
import com.fitnote.app.ui.components.GlassDialogHost
import com.fitnote.app.ui.components.GlassSheetHost
import com.fitnote.app.ui.components.GlassTabBarInset
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalGlassDialogHost
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.LiquidBottomBar
import com.fitnote.app.ui.components.LiquidTab
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.rememberGlassDialogHostState
import com.fitnote.app.ui.components.rememberGlassSheetHostState
import com.fitnote.app.ui.theme.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val tabs = listOf(
    "calendar" to "日历",
    "templates" to "模板",
    "actions" to "动作",
    "stats" to "统计",
    "profile" to "备份"
)
private val topLevelRoutes = tabs.mapTo(mutableSetOf()) { it.first }

/**
 * 沉浸页里自己做顶部悬浮玻璃栏的那几个：根布局不再替它们加状态栏内边距，
 * 让模糊层可以从屏幕最顶端开始画；其余沉浸页仍由根布局统一内缩。
 */
private val selfManagedTopChromeRoutes = setOf(
    "year/{year}",
    "workout/{date}",
    "template/{id}",
    "template-sharing?focus={focus}&label={label}"
)

private fun NavDestination.isTopLevelRoute(): Boolean = route in topLevelRoutes

/** Top bar title per bottom tab; calendar keeps the FitNote brand name. */
private val tabHeaderTitles = mapOf(
    "calendar" to "FitNote",
    "templates" to "模板中心",
    "actions" to "动作库",
    "stats" to "训练统计",
    "profile" to "数据备份"
)

@Composable
fun FitNoteRoot(
    vm: FitNoteViewModel,
    dark: Boolean,
    systemReduceMotion: Boolean,
    systemReduceTransparency: Boolean = false,
    systemHighContrast: Boolean = false,
    pendingWorkoutDate: String? = null,
    onWorkoutNavigated: () -> Unit = {}
) {
    val nav = rememberNavController()
    LaunchedEffect(pendingWorkoutDate, nav) {
        val date = pendingWorkoutDate?.takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) }
        if (date != null) {
            nav.navigate("workout/$date") { launchSingleTop = true }
            onWorkoutNavigated()
        }
    }
    val accountVm: AccountViewModel = viewModel()
    val accountState by accountVm.state.collectAsStateWithLifecycle()
    val feedbackVm: FeedbackViewModel = viewModel()
    val notificationVm: NotificationViewModel = viewModel()
    val reminderVm: ReminderViewModel = viewModel()
    val feedbackIdentity = (accountState.session as? SessionState.Authenticated)
        ?.session
        ?.let { "${it.serverUrl}|${it.user.id ?: it.user.username}" }
    LaunchedEffect(feedbackIdentity) {
        feedbackVm.onIdentityChanged(feedbackIdentity)
    }
    LaunchedEffect(accountState.serverUrl, accountState.session, notificationVm) {
        notificationVm.bindAccount(accountState.serverUrl, accountState.session) { expected, reason ->
            accountVm.invalidateCloudSession(expected, reason)
        }
    }
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val backdrop = rememberLayerBackdrop()
    val ambientBackdrop = rememberLayerBackdrop()
    val sheetHost = rememberGlassSheetHostState()
    val dialogHost = rememberGlassDialogHostState()
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val visualPlan = VisualPreferences.resolve(
        settings,
        SystemVisualState(
            reduceMotion = systemReduceMotion,
            reduceTransparency = systemReduceTransparency,
            highContrast = systemHighContrast
        )
    )
    // Top-level tabs keep the floating glass bar and the FitNote header; every secondary page
    // (workout, template detail, account, announcements, feedback, reminders, ...) is full-screen.
    val immersive = route.isNotEmpty() && route !in topLevelRoutes
    // 顶部恢复原版：左侧 FitNote + 右侧公告 / 反馈 / 提醒 / 账号与连接，文字改为矢量图标。
    // The actions tab receives this as a slot and draws it inside its own translucent chrome so
    // the action list can scroll underneath a progressive blur; the other tabs draw it in flow.
    val topHeader: @Composable () -> Unit = {
        Row(
            Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 8.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                tabHeaderTitles[route] ?: "FitNote",
                color = colors.onBackground,
                style = MaterialTheme.typography.headlineMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.clickable {
                    nav.navigate("calendar") {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true; restoreState = true
                    }
                }
            )
            Spacer(Modifier.weight(1f))
            HeaderIconButton(R.drawable.ic_announcement, "公告", "header-announcements") {
                nav.navigate("announcements") { launchSingleTop = true }
            }
            HeaderIconButton(R.drawable.ic_feedback, "反馈", "header-feedback") {
                nav.navigate("feedback") { launchSingleTop = true }
            }
            HeaderIconButton(R.drawable.ic_reminder, "提醒", "header-reminders") {
                nav.navigate("reminders") { launchSingleTop = true }
            }
            HeaderIconButton(R.drawable.ic_link, "账号与连接", "header-account") {
                nav.navigate("account") { launchSingleTop = true }
            }
        }
    }
    LaunchedEffect(Unit) { vm.message.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm) {
        while (true) { kotlinx.coroutines.delay(30_000); vm.tick() }
    }
    CompositionLocalProvider(
        LocalVisualEffects provides visualPlan,
        LocalGlassBackdrop provides backdrop,
        LocalSurfaceBackdrop provides ambientBackdrop,
        LocalGlassSheetHost provides sheetHost,
        LocalGlassDialogHost provides dialogHost,
        LocalBottomContentInset provides if (immersive) 0.dp else GlassTabBarInset
    ) {
    Box(Modifier.fillMaxSize()) {
        // The whole page layer (ambient background + header + current screen) is recorded as the
        // backdrop, so the floating glass tab bar above it refracts live page content.
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
            AmbientBackground(dark, Modifier.fillMaxSize().layerBackdrop(ambientBackdrop))
            Column(
                Modifier
                    .fillMaxSize()
                    .then(
                        if (immersive) {
                            if (route in selfManagedTopChromeRoutes) Modifier.navigationBarsPadding()
                            else Modifier.statusBarsPadding().navigationBarsPadding()
                        } else Modifier
                    )
            ) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    NavHost(
                        navController = nav,
                        startDestination = "calendar",
                        modifier = Modifier.fillMaxSize(),
                        // Switching between the tabbed shell and a full-screen page changes the
                        // outer chrome in the same frame; cross-fading here would briefly show the
                        // outgoing tab page stripped of its header and bottom bar.
                        enterTransition = {
                            if (initialState.destination.isTopLevelRoute() != targetState.destination.isTopLevelRoute()) {
                                EnterTransition.None
                            } else {
                                fadeIn(animationSpec = tween(220))
                            }
                        },
                        exitTransition = {
                            if (initialState.destination.isTopLevelRoute() != targetState.destination.isTopLevelRoute()) {
                                ExitTransition.None
                            } else {
                                fadeOut(animationSpec = tween(160))
                            }
                        },
                        popEnterTransition = {
                            if (initialState.destination.isTopLevelRoute() != targetState.destination.isTopLevelRoute()) {
                                EnterTransition.None
                            } else {
                                fadeIn(animationSpec = tween(220))
                            }
                        },
                        popExitTransition = {
                            if (initialState.destination.isTopLevelRoute() != targetState.destination.isTopLevelRoute()) {
                                ExitTransition.None
                            } else {
                                fadeOut(animationSpec = tween(160))
                            }
                        }
                    ) {
                    composable("calendar") { CalendarScreen(vm, nav, accountState, dark, header = topHeader) }
                    composable(
                        "year/{year}",
                        arguments = listOf(navArgument("year") { type = NavType.IntType })
                    ) { back ->
                        YearCalendarScreen(
                            vm = vm,
                            nav = nav,
                            initialYear = back.arguments?.getInt("year") ?: java.time.LocalDate.now().year
                        )
                    }
                    composable("templates") { TemplateCenterScreen(vm, nav, accountState, header = topHeader) }
                    composable("actions") { ActionsScreen(vm, nav, header = topHeader) }
                    composable("stats") { StatsScreen(vm, nav, header = topHeader) }
                    composable("profile") { BackupScreen(vm, nav, accountVm, accountState, header = topHeader) }
                    composable("profile-backup") { BackupScreen(vm, nav, accountVm, accountState, header = topHeader) }
                    composable("profile-body") { BodyDataScreen(vm, nav) }
                    composable("profile-anniversaries") { AnniversariesScreen(vm, nav) }
                    composable("profile-plan") { TrainingPlanScreen(vm, nav) }
                    composable("profile-settings") { SettingsScreen(vm, nav) }
                    composable(
                        "account?backupId={backupId}&backupLabel={backupLabel}",
                        arguments = listOf(
                            navArgument("backupId") { type = NavType.LongType; defaultValue = -1L },
                            navArgument("backupLabel") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { back ->
                        AccountConnectionScreen(
                            accountVm,
                            onBack = { nav.popBackStack() },
                            focusCloudBackupId = back.arguments?.getLong("backupId")?.takeIf { it > 0L },
                            focusCloudBackupLabel = back.arguments?.getString("backupLabel").orEmpty()
                        )
                    }
                    composable(
                        "announcements?focus={focus}",
                        arguments = listOf(
                            navArgument("focus") { type = NavType.LongType; defaultValue = -1L }
                        )
                    ) { back ->
                        AnnouncementScreen(
                            onBack = { nav.popBackStack() },
                            initialDetailId = back.arguments?.getLong("focus")?.takeIf { it > 0L }
                        )
                    }
                    composable("notifications") {
                        NotificationInboxRoute(
                            session = accountState.session,
                            vm = notificationVm,
                            onBack = { nav.popBackStack() },
                            onLogin = { nav.navigate("account") { launchSingleTop = true } },
                            onNavigate = { target ->
                                when (target) {
                                    is NotificationTarget.TemplateShare -> nav.navigate(
                                        "template-sharing?focus=${target.recordId}" +
                                            "&label=${android.net.Uri.encode(target.label.orEmpty())}"
                                    ) { launchSingleTop = true }
                                    is NotificationTarget.Feedback -> nav.navigate(
                                        "feedback?focus=${target.feedbackId}"
                                    ) { launchSingleTop = true }
                                    is NotificationTarget.Announcement -> nav.navigate(
                                        "announcements?focus=${target.announcementId}"
                                    ) { launchSingleTop = true }
                                    is NotificationTarget.CloudBackup -> nav.navigate(
                                        "account?backupId=${target.backupId}" +
                                            "&backupLabel=${android.net.Uri.encode(target.label.orEmpty())}"
                                    ) { launchSingleTop = true }
                                    NotificationTarget.InboxFallback -> Unit
                                }
                            }
                        )
                    }
                    composable(
                        "template-sharing?focus={focus}&label={label}",
                        arguments = listOf(
                            navArgument("focus") { type = NavType.LongType; defaultValue = -1L },
                            navArgument("label") { type = NavType.StringType; defaultValue = "" }
                        )
                    ) { back ->
                        TemplateSharingRoute(
                            accountState = accountState,
                            onBack = { nav.popBackStack() },
                            onLogin = { nav.navigate("account") { launchSingleTop = true } },
                            initialFocusId = back.arguments?.getLong("focus")?.takeIf { it > 0L },
                            initialFocusLabel = back.arguments?.getString("label").orEmpty()
                        )
                    }
                    composable(
                        "feedback?focus={focus}",
                        arguments = listOf(
                            navArgument("focus") { type = NavType.LongType; defaultValue = -1L }
                        )
                    ) { back ->
                        FeedbackRoute(
                            accountState = accountState.session,
                            vm = feedbackVm,
                            onBack = { nav.popBackStack() },
                            onLogin = { nav.navigate("account") { launchSingleTop = true } },
                            initialFocusId = back.arguments?.getLong("focus")?.takeIf { it > 0L }
                        )
                    }
                    composable("reminders") {
                        TrainingReminderScreen(reminderVm, vm, onBack = { nav.popBackStack() })
                    }
                    composable("guide") { HelpGuideScreen(onBack = { nav.popBackStack() }) }
                    composable("day/{date}") { back -> DayDetailScreen(vm, nav, back.arguments?.getString("date").orEmpty()) }
                    composable("workout/{date}") { back -> WorkoutScreen(vm, nav, back.arguments?.getString("date").orEmpty()) }
                    composable("template/{id}") { back -> TemplateDetailScreen(vm, nav, back.arguments?.getString("id").orEmpty()) }
                    composable("action-history/{actionId}") { back ->
                        ActionHistoryScreen(
                            actionId = back.arguments?.getString("actionId").orEmpty(),
                            onBack = { nav.popBackStack() }
                        )
                    }
                }
            }
        }
        }
        if (!immersive) {
            // Progressive blur (tutorial shader) fades scrolling content into the background
            // behind the floating glass tab bar. Sibling of the recorded layer, so no self-draw.
            ProgressiveBlurFade(
                backdrop = backdrop,
                tint = colors.background,
                tintIntensity = if (dark) 0.72f else 0.55f,
                modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(132.dp)
            )
            val selectedTabIndex = tabs.indexOfFirst { (target, _) -> route == target }.coerceAtLeast(0)
            LiquidBottomBar(
                backdrop = backdrop,
                tabs = tabs.map { (target, label) -> LiquidTab(target, label) },
                selectedIndex = selectedTabIndex,
                onSelect = { index ->
                    nav.navigate(tabs[index].first) {
                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                        launchSingleTop = true; restoreState = true
                    }
                },
                modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding()
                    .padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 33.dp).height(64.dp),
                pillEnabled = visualPlan.useBubbleFill,
                useBackdrop = visualPlan.useBackdrop,
                fallbackTint = colors.surface.copy(alpha = .97f),
                dark = dark
            )
        }
        GlassDialogHost(dialogHost)
        GlassSheetHost(sheetHost)
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = if (immersive) 16.dp else 92.dp))
    }
    }
    if (pending != null) ImportDialog(vm, busy)
}

@Composable
private fun HeaderIconButton(iconRes: Int, label: String, testTag: String, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(40.dp).testTag(testTag)
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = label,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(24.dp)
        )
    }
}

@Composable
private fun AmbientBackground(dark: Boolean, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val primary = if (dark) DarkAmbientBlue else LightAmbientBlue
    val secondary = if (dark) DarkAmbientCyan else LightAmbientCyan
    val accent = if (dark) Color(0xFF3A2166) else Color(0xFFD9D4FF)
    Canvas(modifier.background(background)) {
        val w = size.width
        val h = size.height
        drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = .80f), Color.Transparent), center = Offset(w * .12f, h * .16f), radius = w * .72f),
            radius = w * .72f, center = Offset(w * .12f, h * .16f))
        drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha = .62f), Color.Transparent), center = Offset(w * .95f, h * .74f), radius = w * .82f),
            radius = w * .82f, center = Offset(w * .95f, h * .74f))
        drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = if (dark) .55f else .50f), Color.Transparent), center = Offset(w * .30f, h * .92f), radius = w * .60f),
            radius = w * .60f, center = Offset(w * .30f, h * .92f))
        // Subtle dot grid: barely visible on its own, but gives the glass lens high-frequency detail to refract.
        val dotColor = if (dark) Color.White.copy(alpha = .075f) else Color(0xFF1B2A4A).copy(alpha = .065f)
        val spacing = 22.dp.toPx()
        val dotRadius = 1.05.dp.toPx()
        var y = spacing * .5f
        var row = 0
        while (y < h) {
            var x = spacing * if (row % 2 == 0) .5f else 1f
            while (x < w) {
                drawCircle(dotColor, dotRadius, Offset(x, y))
                x += spacing
            }
            y += spacing * .866f
            row++
        }
    }
}

@Composable
private fun ImportDialog(vm: FitNoteViewModel, busy: Boolean) {
    val p by vm.pendingImport.collectAsStateWithLifecycle()
    val value = p ?: return
    AlertDialog(onDismissRequest = { if (!busy) vm.cancelImport() }, title = { Text("确认导入这份备份？") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("文件日期键 ${value.summary.rawDayKeys} · 有效日 ${value.summary.days}")
            Text("当前动作 ${value.summary.actions} · 模板 ${value.summary.templates}")
            Text("组记录 ${value.summary.entries} · 阶段 ${value.summary.stages} · 历史归档动作 ${value.summary.archivedActions}")
            if (value.summary.ignoredEmptyDays > 0) {
                Text("忽略 ${value.summary.ignoredEmptyDays} 个只有废弃字段或没有训练事实的日期；它们不计入有效日。", color = MaterialTheme.colorScheme.primary)
            }
            if (value.summary.ignoredLegacyFields.isNotEmpty()) Text("已下线的旧字段不会恢复：${value.summary.ignoredLegacyFields.joinToString().take(120)}")
            Text(
                if (value.summary.isFull) {
                    "覆盖会一次替换本机训练及其兼容资料；合并按日期覆盖同一天，保留文件外日期，并合并分类。训练偏好、计划与统计基线有值时以文件为准。"
                } else {
                    "这是增量备份：导入始终按日期合并，同一天由文件事实覆盖，文件外日期保留；不会用文件外的空白删除本机日期。"
                }
            )
        }
    }, confirmButton = {
        Row {
            TextButton(onClick = { vm.confirmImport(false) }, enabled = !busy) {
                Text(if (value.summary.isFull) "合并" else "合并增量")
            }
            if (value.summary.isFull) {
                Button(onClick = { vm.confirmImport(true) }, enabled = !busy) { Text("覆盖恢复") }
            }
        }
    }, dismissButton = { TextButton(onClick = vm::cancelImport, enabled = !busy) { Text("取消") } })
}