package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.account.AccountConnectionScreen
import com.fitnote.app.account.AccountViewModel
import com.fitnote.app.account.SessionState
import com.fitnote.app.announcements.AnnouncementScreen
import com.fitnote.app.community.TemplateSquareRoute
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
import com.fitnote.app.ui.components.GlassSurface
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.theme.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val tabs = listOf("calendar" to "日历", "training" to "训练", "actions" to "动作", "stats" to "统计", "profile" to "我的")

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
    val immersive = route.startsWith("workout/") || route.startsWith("template/") || route.startsWith("action-history/")
    LaunchedEffect(Unit) { vm.message.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm) {
        while (true) { kotlinx.coroutines.delay(30_000); vm.tick() }
    }
    CompositionLocalProvider(
        LocalVisualEffects provides visualPlan,
        LocalGlassBackdrop provides backdrop
    ) {
    Box(Modifier.fillMaxSize()) {
        AmbientBackground(dark, Modifier.fillMaxSize().layerBackdrop(backdrop))
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
            if (!immersive) {
                Column(Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("FitNote", color = colors.onBackground, style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold, modifier = Modifier.clickable {
                                nav.navigate("home") { popUpTo(nav.graph.findStartDestination().id) { saveState = true }; launchSingleTop = true }
                            })
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = { nav.navigate("announcements") { launchSingleTop = true } }) { Text("公告") }
                        TextButton(onClick = { nav.navigate("feedback") { launchSingleTop = true } }) { Text("反馈") }
                        TextButton(onClick = { nav.navigate("reminders") { launchSingleTop = true } }) { Text("提醒") }
                        TextButton(onClick = { nav.navigate("account") { launchSingleTop = true } }) { Text("账号与连接") }
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.weight(1f).fillMaxWidth()) {
                NavHost(navController = nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
                    composable("home") { HomeScreen(vm, nav) }
                    composable("calendar") { CalendarScreen(vm, nav) }
                    composable("training") { TrainingHubScreen(vm, nav) }
                    composable("training-templates") { TrainingHubScreen(vm, nav, initialTab = 1) }
                    composable("actions") { ActionsScreen(vm, nav) }
                    composable("stats") { StatsScreen(vm, nav) }
                    composable("stats-suggestions") { StatsScreen(vm, nav, initialTab = 3) }
                    composable("profile") { ProfileScreen(vm, nav) }
                    composable("profile-backup") { ProfileScreen(vm, nav, initialSection = ProfileSection.BACKUP) }
                    composable("profile-body") { ProfileScreen(vm, nav, initialSection = ProfileSection.BODY) }
                    composable("profile-anniversaries") { ProfileScreen(vm, nav, initialSection = ProfileSection.ANNIVERSARIES) }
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
                    composable("template-square") {
                        TemplateSquareRoute(
                            accountState = accountState,
                            onBack = { nav.popBackStack() },
                            onManageSharing = {
                                nav.navigate("template-sharing") { launchSingleTop = true }
                            },
                            onLogin = {
                                nav.navigate("account") { launchSingleTop = true }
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
                    composable("template-preview/{id}") { back -> TemplatePreviewScreen(vm, nav, back.arguments?.getString("id").orEmpty()) }
                    composable("template/{id}") { back -> TemplateEditorScreen(vm, nav, back.arguments?.getString("id").orEmpty()) }
                    composable("action-history/{actionId}") { back ->
                        ActionHistoryScreen(
                            actionId = back.arguments?.getString("actionId").orEmpty(),
                            onBack = { nav.popBackStack() }
                        )
                    }
                }
            }
            if (!immersive) {
                GlassSurface(backdrop, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(66.dp),
                    shape = RoundedCornerShape(33.dp), tint = colors.surface.copy(alpha = if (dark) .48f else .72f),
                    useBackdrop = visualPlan.useBackdrop,
                    fallbackTint = colors.surface) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        tabs.forEach { (target, label) ->
                            val selected = when (target) {
                                "training" -> route == "training" || route == "training-templates"
                                "stats" -> route == "stats" || route == "stats-suggestions"
                                "profile" -> route == "profile" || route.startsWith("profile-")
                                else -> route == target
                            }
                            val tabShape = RoundedCornerShape(24.dp)
                            val indicator = if (selected && visualPlan.useBubbleFill) {
                                Modifier.background(colors.primary.copy(alpha = .15f), tabShape)
                            } else if (selected) {
                                Modifier.border(1.dp, colors.primary, tabShape)
                            } else Modifier
                            Box(Modifier.weight(1f).height(48.dp).then(indicator)
                                .semantics {
                                    if (selected) {
                                        stateDescription = if (visualPlan.useBubbleFill) {
                                            "气泡填充已启用"
                                        } else {
                                            "气泡填充已关闭"
                                        }
                                    }
                                }
                                .clickable {
                                    nav.navigate(target) {
                                        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                        launchSingleTop = true; restoreState = true
                                    }
                                }, contentAlignment = Alignment.Center) {
                                Text(label, color = if (selected) colors.primary else colors.onSurfaceVariant, fontSize = 13.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
        SnackbarHost(snackbar, Modifier.align(Alignment.BottomCenter).padding(bottom = if (immersive) 16.dp else 86.dp))
    }
    }
    if (pending != null) ImportDialog(vm, busy)
}

@Composable
private fun AmbientBackground(dark: Boolean, modifier: Modifier = Modifier) {
    val background = MaterialTheme.colorScheme.background
    val primary = if (dark) DarkAmbientBlue else LightAmbientBlue
    val secondary = if (dark) DarkAmbientCyan else LightAmbientCyan
    Canvas(modifier.background(background)) {
        drawCircle(Brush.radialGradient(listOf(primary.copy(alpha = .6f), Color.Transparent), center = Offset(size.width * .12f, size.height * .16f), radius = size.width * .72f),
            radius = size.width * .72f, center = Offset(size.width * .12f, size.height * .16f))
        drawCircle(Brush.radialGradient(listOf(secondary.copy(alpha = .45f), Color.Transparent), center = Offset(size.width * .95f, size.height * .72f), radius = size.width * .82f),
            radius = size.width * .82f, center = Offset(size.width * .95f, size.height * .72f))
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
