package com.fitnote.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.domain.VisualPreferences
import com.fitnote.app.ui.components.GlassSurface
import com.fitnote.app.ui.components.LocalGlassBackdrop
import com.fitnote.app.ui.components.LocalVisualEffectPlan
import com.fitnote.app.ui.theme.*
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop

private val tabs = listOf("calendar" to "日历", "training" to "训练", "actions" to "动作", "stats" to "统计", "profile" to "我的")

@Composable
fun FitNoteRoot(vm: FitNoteViewModel, dark: Boolean, systemVisualState: SystemVisualState) {
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route.orEmpty()
    val backdrop = rememberLayerBackdrop()
    val colors = MaterialTheme.colorScheme
    val snackbar = remember { SnackbarHostState() }
    val pending by vm.pendingImport.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val visualEffects = remember(settings, systemVisualState) {
        VisualPreferences.resolve(settings, systemVisualState)
    }
    val immersive = route.startsWith("workout/") || route.startsWith("template/") || route.startsWith("action-history/")
    LaunchedEffect(Unit) { vm.message.collect { snackbar.showSnackbar(it) } }
    LaunchedEffect(vm) {
        while (true) { kotlinx.coroutines.delay(30_000); vm.tick() }
    }
    CompositionLocalProvider(
        LocalGlassBackdrop provides backdrop,
        LocalVisualEffectPlan provides visualEffects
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
                        TextButton(onClick = { nav.navigate("profile") { launchSingleTop = true } }) { Text("离线本地数据") }
                    }
                }
            }
            if (busy) LinearProgressIndicator(Modifier.fillMaxWidth())
            Box(Modifier.weight(1f).fillMaxWidth()) {
                NavHost(navController = nav, startDestination = "home", modifier = Modifier.fillMaxSize()) {
                    composable("home") { HomeScreen(vm, nav) }
                    composable("calendar") { CalendarScreen(vm, nav) }
                    composable("training") { TrainingHubScreen(vm, nav) }
                    composable("actions") { ActionsScreen(vm, nav) }
                    composable("stats") { StatsScreen(vm, nav) }
                    composable("profile") { ProfileScreen(vm, nav) }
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
                GlassSurface(backdrop, Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp).height(66.dp)
                    .testTag("glass-bottom-bar")
                    .semantics { stateDescription = visualEffects.statusLabel },
                    shape = RoundedCornerShape(33.dp), tint = colors.surface.copy(alpha = if (dark) .48f else .72f),
                    liquid = visualEffects.useBackdrop,
                    fallbackTint = colors.surface.copy(alpha = if (visualEffects.useOpaqueFallback) .98f else if (dark) .72f else .84f)) {
                    Row(Modifier.fillMaxSize().padding(horizontal = 5.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                        tabs.forEach { (target, label) ->
                            val selected = route == target
                            Box(Modifier.weight(1f).height(48.dp).testTag("tab-$target").background(if (selected) colors.primary.copy(alpha = .15f) else Color.Transparent, RoundedCornerShape(24.dp))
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
    if (pending != null) ImportDialog(vm)
    }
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
private fun ImportDialog(vm: FitNoteViewModel) {
    val p by vm.pendingImport.collectAsStateWithLifecycle()
    val value = p ?: return
    AlertDialog(onDismissRequest = vm::cancelImport, title = { Text("确认导入这份备份？") }, text = {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("文件日期键 ${value.summary.rawDayKeys} · 有效日 ${value.summary.days}")
            Text("当前动作 ${value.summary.actions} · 模板 ${value.summary.templates}")
            Text("组记录 ${value.summary.entries} · 阶段 ${value.summary.stages} · 历史归档动作 ${value.summary.archivedActions}")
            if (value.summary.ignoredEmptyDays > 0) {
                Text("忽略 ${value.summary.ignoredEmptyDays} 个只有废弃字段或没有训练事实的日期；它们不计入有效日。", color = MaterialTheme.colorScheme.primary)
            }
            if (value.summary.ignoredLegacyFields.isNotEmpty()) Text("已下线的旧字段不会恢复：${value.summary.ignoredLegacyFields.joinToString().take(120)}")
            Text("覆盖会一次替换本机训练及其兼容资料；合并按日期覆盖同一天，保留文件外日期，并合并分类。训练偏好、计划与统计基线有值时以文件为准。")
        }
    }, confirmButton = {
        Row {
            TextButton(onClick = { vm.confirmImport(false) }) { Text("合并") }
            Button(onClick = { vm.confirmImport(true) }) { Text("覆盖恢复") }
        }
    }, dismissButton = { TextButton(onClick = vm::cancelImport) { Text("取消") } })
}
