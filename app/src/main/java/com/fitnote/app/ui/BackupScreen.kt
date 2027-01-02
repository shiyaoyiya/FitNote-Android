package com.fitnote.app.ui

import com.fitnote.app.ui.components.FitWheelPicker
import com.fitnote.app.ui.components.FitWheelPickerGroup
import com.fitnote.app.ui.components.GlassAlertV4
import com.fitnote.app.ui.components.UnderlineTextTabs
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.runtime.*
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import com.fitnote.app.BackupDirectoryState
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.R
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.AccountViewModel
import com.fitnote.app.account.ConnectionState
import com.fitnote.app.account.SessionState as AccountSessionState
import com.fitnote.app.backup.BackupDirectoryFile
import com.fitnote.app.backup.isAutoBackupFileName
import com.fitnote.app.cloudbackup.CloudBackupPreview
import com.fitnote.app.cloudbackup.CloudBackupRecord
import com.fitnote.app.cloudbackup.CloudBackupViewModel
import com.fitnote.app.cloudbackup.CloudDeleteState
import com.fitnote.app.cloudbackup.CloudDownloadState
import com.fitnote.app.cloudbackup.CloudListState
import com.fitnote.app.cloudbackup.CloudUploadState
import com.fitnote.app.cloudbackup.formatCloudBackupEpochMillis
import com.fitnote.app.cloudbackup.formatCloudBackupSize
import com.fitnote.app.cloudbackup.formatCloudBackupTime
import com.fitnote.app.cloudbackup.isAutoBackupCloudRecord
import com.fitnote.app.cloudbackup.summaryText
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.domain.TrainingPlanRules
import com.fitnote.app.domain.resolvedRecordMode
import com.fitnote.app.platform.createBackupShareIntent
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.Motion
import com.fitnote.app.ui.components.BackupLiquidBall
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalBottomContentInset
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalGlassSheetHost
import com.fitnote.app.ui.components.SheetHeightMode
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalSurfaceBackdrop
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.ProgressiveBlurFade
import com.fitnote.app.ui.components.ReplayStaggerOnTabEnter
import com.fitnote.app.ui.components.ResetScrollOnTabEnter
import com.fitnote.app.ui.components.StaggerEnterGate
import com.fitnote.app.ui.components.StaggerEnterItem
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.TopChrome
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.chromeHeight
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.rememberTopChromeState
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LocalVisualEffects
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.LiquidGlassIconButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.LiquidGlassToggle
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberCombinedBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.collect

private val backupTimeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

private fun formatBackupDateTime(millis: Long): String =
    backupTimeFormatter.format(Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()))

private fun relativeBackupTime(millis: Long, now: Long = System.currentTimeMillis()): String {
    val diff = (now - millis).coerceAtLeast(0)
    val minutes = diff / 60_000L
    return when {
        minutes < 1 -> "刚刚"
        minutes < 60 -> "${minutes} 分钟前"
        minutes < 60 * 24 -> "${minutes / 60} 小时前"
        else -> "${diff / 86_400_000L} 天前"
    }
}

/** 底部“备份”标签页：本地备份 / 云端备份 / 文本备份。 */
@Composable
fun BackupScreen(
    vm: FitNoteViewModel,
    nav: NavController,
    accountVm: AccountViewModel,
    accountState: AccountUiState,
    header: @Composable () -> Unit = {},
    requestedTab: Int? = null,
    onRequestedTabConsumed: () -> Unit = {}
) {
    val directory by vm.backupDirectory.collectAsStateWithLifecycle()
    val localProgress by vm.localBackupProgress.collectAsStateWithLifecycle()
    val localFailed by vm.localBackupFailed.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val autoBackup by vm.autoBackupState.collectAsStateWithLifecycle()
    val autoBackupHint = autoBackupBackupPageHint(autoBackup)
    val autoCloudSuccessAt = autoBackup.cloud.successAtMillis
    // 本地 / 云端 / 文本子页签跨标签切换保留：切走再回来不会被重置回「本地备份」。
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // 从「个人资料与账号」页或通知点「云端备份」入口进来时，直接落到对应的云备份分段。
    LaunchedEffect(requestedTab) {
        if (requestedTab != null) {
            tab = requestedTab.coerceIn(0, 2)
            onRequestedTabConsumed()
        }
    }

    val colors = MaterialTheme.colorScheme
    val pageDark = colors.background.luminance() < 0.5f
    val visual = LocalVisualEffects.current
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val chromeState = rememberTopChromeState()
    val chromeHeight = chromeState.chromeHeight()

    Box(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            Box(Modifier.fillMaxSize()) {
                when (tab) {
                    0 -> LocalBackupTab(
                        topInset = chromeHeight + 12.dp,
                        directory = directory,
                        localProgress = localProgress,
                        failed = localFailed,
                        busy = busy,
                        autoBackupHint = autoBackupHint,
                        onSelectBackupDirectory = vm::selectBackupDirectory,
                        onBackupNow = { vm.saveBackupToDirectory() },
                        onRefreshDirectory = { vm.scanBackupDirectory() },
                        onLoadMore = { vm.loadMoreBackupDirectory() },
                        onRestoreFile = { file -> vm.previewDirectoryBackup(file.documentUri) },
                        onDeleteFile = { file -> vm.deleteLocalBackup(file.documentUri) }
                    )
                    1 -> CloudBackupTabRoute(
                        topInset = chromeHeight + 12.dp,
                        accountState = accountState,
                        accountVm = accountVm,
                        autoBackupHint = autoBackupHint,
                        autoCloudSuccessAt = autoCloudSuccessAt,
                        onOpenAccount = { nav.navigate("account") { launchSingleTop = true } }
                    )
                    else -> TextBackupTabRoute(
                        topInset = chromeHeight,
                        vm = vm,
                        busy = busy
                    )
                }
            }
        }

        if (visual.useOpaqueFallback) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .height(chromeHeight)
                    .background(colors.background)
            )
        } else {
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
        }
        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            TopChrome(state = chromeState, modifier = Modifier.align(Alignment.TopCenter)) {
                header()
                UnderlineTextTabs(
                    options = listOf("本地备份", "云端备份", "文本备份"),
                    selectedIndex = tab,
                    onSelect = { tab = it },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 2.dp),
                    testTagPrefix = "backup-tab",
                    barHeight = 40.dp
                )
            }
        }
    }
}

/** 云端备份子页：ViewModel、账号同步和刷新只在真正进入该子页时才创建，不占备份主页首帧。 */
@Composable
private fun CloudBackupTabRoute(
    topInset: Dp,
    accountState: AccountUiState,
    accountVm: AccountViewModel,
    autoBackupHint: String,
    autoCloudSuccessAt: Long,
    onOpenAccount: () -> Unit
) {
    val cloudVm: CloudBackupViewModel = viewModel()
    val cloudState by cloudVm.state.collectAsStateWithLifecycle()
    LaunchedEffect(accountState.serverUrl, accountState.session, cloudVm) {
        cloudVm.syncAccount(accountState.serverUrl, accountState.session) { expected, reason ->
            accountVm.revalidateCloudSession(expected, reason)
        }
    }
    // 自动备份在后台把新快照传上云端后，如果备份页正开着就刷新一次云端列表。
    LaunchedEffect(autoCloudSuccessAt) {
        if (autoCloudSuccessAt > 0L && accountState.session is AccountSessionState.Authenticated) {
            cloudVm.refresh()
        }
    }
    CloudBackupTab(
        topInset = topInset,
        accountState = accountState,
        cloudState = cloudState,
        autoBackupHint = autoBackupHint,
        onTestConnection = accountVm::checkConnection,
        onUpload = { cloudVm.upload("") },
        onRefresh = cloudVm::refresh,
        onOpenAccount = onOpenAccount,
        onRestore = cloudVm::download,
        onRequestDelete = cloudVm::requestDelete,
        onCancelRestore = { cloudVm.cancelRestore() },
        onConfirmRestore = { overwrite -> cloudVm.confirmRestore(overwrite) },
        onRetryRestore = { cloudVm.retryRestore() },
        onCancelDelete = { cloudVm.cancelDelete() },
        onConfirmDelete = { cloudVm.confirmDelete() },
        onRetryDelete = { cloudVm.retryDelete() },
        onNextPage = { cloudVm.nextPage() }
    )
}

/** 文本备份子页：数据流、文件选择器和弹层状态只在真正进入该子页时才注册。 */
@Composable
private fun TextBackupTabRoute(
    topInset: Dp,
    vm: FitNoteViewModel,
    busy: Boolean
) {
    val templates by vm.templates.collectAsStateWithLifecycle()
    val templateActions by vm.templateActions.collectAsStateWithLifecycle()
    val actions by vm.actions.collectAsStateWithLifecycle()
    val plan by vm.plan.collectAsStateWithLifecycle()
    val days by vm.days.collectAsStateWithLifecycle()
    val dayTemplates by vm.dayTemplates.collectAsStateWithLifecycle()
    val entries by vm.entries.collectAsStateWithLifecycle()
    val stages by vm.stages.collectAsStateWithLifecycle()
    // 文本备份的可选日期区间：只允许落在实际数据记录（训练日/休息日/非占位组记录）最早到最晚一天之间。
    val recordDateRange = remember(days, entries) {
        val entryDates = entries.asSequence()
            .filter { !it.isPlaceholder }
            .map { it.date }
            .toHashSet()
        val dates = buildList {
            days.forEach { day -> if (day.isRestDay || day.date in entryDates) add(day.date) }
            addAll(entryDates)
        }
        val parsed = dates.mapNotNull { runCatching { LocalDate.parse(it) }.getOrNull() }
        parsed.minOrNull() to parsed.maxOrNull()
    }
    val context = LocalContext.current
    val sheetHost = LocalGlassSheetHost.current

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importPreview) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportTo(it) } }
    val incrementalLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri -> uri?.let { vm.exportTo(it, "incremental") } }
    // 训练 CSV 导出从“训练偏好与设置”迁到这里：入口在文本备份的导出弹层里，沿用最近 90 天与确认弹窗。
    var pendingTrainingCsvName by remember { mutableStateOf<String?>(null) }
    val trainingCsvLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri?.let { vm.exportTrainingCsv(it) }
    }

    var showTextExportOptions by remember { mutableStateOf(false) }
    var showTextImportOptions by remember { mutableStateOf(false) }
    var showRangeDialog by remember { mutableStateOf(false) }
    var rangeStart by remember { mutableStateOf("") }
    var rangeEnd by remember { mutableStateOf("") }

    val copyFullBackup: () -> Unit = {
        vm.copyBackupToClipboard { result ->
            result.onSuccess { vm.reportMessage("完整备份 JSON 已复制到剪贴板") }
        }
    }
    val copyReadableBackupText: (BackupTextOptions) -> Unit = { options ->
        val text = buildReadableBackupText(
            templates = templates.filter { it.deletedAt == null }.sortedBy { it.position },
            templateActions = templateActions,
            actions = actions,
            planMode = plan?.mode ?: "cycle",
            planLength = TrainingPlanRules.planLength(plan?.mode ?: "cycle", plan?.cycleLength ?: 3),
            days = days,
            dayTemplates = dayTemplates,
            entries = entries,
            stages = stages,
            options = options
        )
        runCatching {
            context.getSystemService(ClipboardManager::class.java)
                ?.setPrimaryClip(ClipData.newPlainText("FitNote 备份文本", text))
                ?: error("系统剪贴板不可用")
        }.onSuccess {
            vm.reportMessage("备份文本已复制到剪贴板")
        }.onFailure { error ->
            vm.reportMessage("复制失败：${error.message ?: "无法访问剪贴板"}")
        }
    }
    val shareFullBackup: () -> Unit = {
        vm.prepareShareBackup { result ->
            result.onSuccess { uri ->
                runCatching {
                    context.startActivity(Intent.createChooser(createBackupShareIntent(uri), "分享 FitNote 完整备份"))
                }.onFailure { vm.reportMessage("无法打开系统分享：${it.message ?: "没有可用应用"}") }
            }
        }
    }
    val pickImportFile: () -> Unit = {
        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
    }

    LaunchedEffect(showRangeDialog, showTextExportOptions, showTextImportOptions, sheetHost) {
        val host = sheetHost ?: return@LaunchedEffect
        when {
            // 文本备份的三个弹层：固定为内容高度、禁止拖动展开（拖动会打乱日历/选项布局），背景不透明。
            showRangeDialog -> host.show(onDismissRequest = { showRangeDialog = false }, mode = SheetHeightMode.Fixed) {
                DateRangeSheetContent(
                    start = rangeStart,
                    end = rangeEnd,
                    minDate = recordDateRange.first ?: LocalDate.now(),
                    maxDate = recordDateRange.second ?: LocalDate.now(),
                    onStartChange = { rangeStart = it.take(10) },
                    onEndChange = { rangeEnd = it.take(10) },
                    onClear = {
                        rangeStart = ""
                        rangeEnd = ""
                    },
                    onCancel = { showRangeDialog = false },
                    onConfirm = { showRangeDialog = false }
                )
            }
            showTextExportOptions -> host.show(onDismissRequest = { showTextExportOptions = false }, mode = SheetHeightMode.Fixed) {
                TextExportSheetContent(
                    onSaveJson = {
                        showTextExportOptions = false
                        exportLauncher.launch("fitnote-backup-${LocalDate.now()}.json")
                    },
                    onExportIncremental = {
                        showTextExportOptions = false
                        incrementalLauncher.launch("fitnote-incremental-${LocalDate.now()}.json")
                    },
                    onCopy = {
                        showTextExportOptions = false
                        copyFullBackup()
                    },
                    onShare = {
                        showTextExportOptions = false
                        shareFullBackup()
                    },
                    onExportCsv = {
                        showTextExportOptions = false
                        vm.prepareTrainingCsvExport { fileName -> pendingTrainingCsvName = fileName }
                    },
                    onCancel = { showTextExportOptions = false }
                )
            }
            showTextImportOptions -> host.show(onDismissRequest = { showTextImportOptions = false }, mode = SheetHeightMode.Fixed) {
                TextImportSheetContent(
                    onPickFile = {
                        showTextImportOptions = false
                        pickImportFile()
                    },
                    onPaste = {
                        showTextImportOptions = false
                        vm.pasteBackupFromClipboard { result ->
                            result.onSuccess { pasted ->
                                if (pasted == null) vm.reportMessage("剪贴板中没有可用文本")
                                else vm.previewBackupText(pasted)
                            }
                        }
                    },
                    onCancel = { showTextImportOptions = false }
                )
            }
            else -> host.hide()
        }
    }

    pendingTrainingCsvName?.let { fileName ->
        GlassAlertV4(
            onDismissRequest = { pendingTrainingCsvName = null },
            modifier = Modifier.testTag("training-csv-export-dialog"),
            title = { Text("导出个人训练 CSV") },
            text = {
                Text(
                    "将最近 90 天的训练事实导出为明文 CSV（$fileName）。文件包含模板、动作、组数、容量、次数、侧别和模式，可能涉及个人训练信息，请保存到你信任的位置。"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingTrainingCsvName = null
                        trainingCsvLauncher.launch(fileName)
                    },
                    modifier = Modifier.testTag("training-csv-export")
                ) { Text("选择保存位置") }
            },
            dismissButton = {
                TextButton(onClick = { pendingTrainingCsvName = null }) { Text("取消") }
            }
        )
    }

    TextBackupTab(
        topInset = topInset,
        templates = templates.filter { it.deletedAt == null }.sortedBy { it.position },
        templateActions = templateActions,
        actions = actions,
        planMode = plan?.mode ?: "cycle",
        planLength = TrainingPlanRules.planLength(plan?.mode ?: "cycle", plan?.cycleLength ?: 3),
        rangeStart = rangeStart,
        rangeEnd = rangeEnd,
        busy = busy,
        onPickRange = { showRangeDialog = true },
        onExport = { showTextExportOptions = true },
        onImport = { showTextImportOptions = true },
        onCopyBackupText = copyReadableBackupText
    )
}

// ---------------------------------------------------------------------------
// 本地备份
// ---------------------------------------------------------------------------

@Composable
private fun LocalBackupTab(
    topInset: Dp,
    directory: BackupDirectoryState,
    localProgress: Float?,
    failed: Boolean,
    busy: Boolean,
    autoBackupHint: String,
    onSelectBackupDirectory: (Uri) -> Unit,
    onBackupNow: () -> Unit,
    onRefreshDirectory: () -> Unit,
    onLoadMore: () -> Unit,
    onRestoreFile: (BackupDirectoryFile) -> Unit,
    onDeleteFile: (BackupDirectoryFile) -> Unit
) {
    val directoryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri -> uri?.let(onSelectBackupDirectory) }
    val onChooseDirectory: () -> Unit = {
        runCatching { directoryLauncher.launch(directory.treeUri?.let { Uri.parse(it) }) }
    }
    val colors = MaterialTheme.colorScheme
    var pendingDelete by remember { mutableStateOf<BackupDirectoryFile?>(null) }
    val validFiles = remember(directory.files) {
        directory.files.filter { it.valid }.sortedByDescending { it.modifiedAt }
    }
    // 本地备份文件列表错峰入场：进入本子页后首批文件真正出现时播放一次，刷新/补读文件不重播；
    // 顶部页常驻保活后，从其他顶部页切回备份页时重新打开闸门并重播一次。
    val localEnterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(localEnterGate)
    val hasValidLocalFiles = validFiles.isNotEmpty()
    LaunchedEffect(localEnterGate, hasValidLocalFiles) {
        if (!hasValidLocalFiles) return@LaunchedEffect
        // 纪元变化在协程里观察，避免页面组合期读状态导致整页重组。
        snapshotFlow { localEnterGate.epoch }.collect {
            withFrameNanos { }
            localEnterGate.close()
        }
    }
    val latestLocalMillis = validFiles.firstOrNull()?.modifiedAt?.takeIf { it > 0L }
    val filling = localProgress != null
    val ballProgress = (localProgress ?: if (latestLocalMillis != null) 1f else 0f).coerceIn(0f, 1f)
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val pageScroll = rememberScrollState()
    ResetScrollOnTabEnter(pageScroll)
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(pageScroll, overscrollEffect = pageOverscrollEffect)
            .padding(start = 16.dp, end = 16.dp, bottom = LocalBottomContentInset.current + 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 用列表内部的留白代替外层 padding：卡片上滑时会从悬浮顶栏下面穿过去，玻璃才有内容可模糊。
        Spacer(Modifier.height(topInset))
        BackupCard(Modifier.fillMaxWidth().testTag("local-backup-card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("当前备份位置", color = colors.onSurfaceVariant, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                BadgePill("本地存储")
                Spacer(Modifier.weight(1f))
                Text(
                    "更改目录",
                    color = colors.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onChooseDirectory).testTag("backup-change-directory")
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(R.drawable.ic_folder)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        directory.displayName ?: if (directory.treeUri == null) "未选择备份目录" else "训练备份",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        latestLocalMillis?.let { "上次备份: ${formatBackupDateTime(it)}" } ?: "上次备份: 尚未备份",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            if (!directory.loading && directory.error != null) {
                Text("目录读取失败：${directory.error}", color = colors.error, style = MaterialTheme.typography.bodySmall)
            }
            if (directory.treeUri != null && !directory.loading && !directory.writable && directory.error == null) {
                Text("该目录仅授予只读权限，重新选择并允许写入后才能保存。", color = colors.error, style = MaterialTheme.typography.bodySmall)
            }
        }
        Text(
            autoBackupHint,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant.copy(alpha = .8f),
            modifier = Modifier.testTag("local-auto-backup-hint")
        )

        // 液球本身是实时 backdrop 采样（折射 + 模糊），滚到屏幕外后没必要继续参与每一帧的离屏绘制；
// 滚出约一屏后再让它退出组合，但保留等高占位，滚回来时无缝恢复，不影响布局和观感。
        val ballOffscreenPx = with(LocalDensity.current) { 520.dp.toPx() }
        val ballOnScreen by remember(ballOffscreenPx) {
            derivedStateOf { pageScroll.value < ballOffscreenPx }
        }
        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp).height(232.dp), contentAlignment = Alignment.Center) {
            if (ballOnScreen) {
                BackupLiquidBall(
                    title = when {
                        filling -> "备份中…"
                        failed -> "备份失败"
                        latestLocalMillis != null -> "已备份"
                        else -> "尚未备份"
                    },
                    subtitle = when {
                        filling -> "${(ballProgress * 100).roundToInt().coerceIn(0, 100)}%"
                        failed -> "点击重试"
                        latestLocalMillis != null -> relativeBackupTime(latestLocalMillis)
                        else -> "点击玻璃球立即备份"
                    },
                    progress = ballProgress,
                    filling = filling,
                    failed = failed && !filling,
                    onClick = { if (!busy) onBackupNow() },
                    modifier = Modifier.testTag("local-backup-ball")
                )
            }
        }

        Row(Modifier.fillMaxWidth().padding(top = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "本地备份文件",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f).testTag("local-history-title")
            )
            if (validFiles.isNotEmpty()) {
                Text(
                    "长按可删除",
                    color = colors.onSurfaceVariant,
                    fontSize = 12.sp,
                    modifier = Modifier.testTag("local-history-delete-hint")
                )
                Spacer(Modifier.width(12.dp))
            }
            Text(
                "刷新",
                color = colors.primary,
                fontSize = 13.sp,
                modifier = Modifier.clickable(enabled = !busy, onClick = onRefreshDirectory).testTag("local-history-refresh")
            )
        }

        when {
            directory.treeUri == null -> {
                Text(
                    "选择备份目录后，这里会按时间列出可恢复的本地备份。",
                    color = colors.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall
                )
            }
            directory.error != null && !directory.loading -> {
                Text("目录读取失败：${directory.error}", color = colors.error, style = MaterialTheme.typography.bodySmall)
            }
            directory.loading -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text(
                        if (validFiles.isEmpty()) "正在读取本地备份…" else "正在校验本地备份，已识别 ${validFiles.size} 份…",
                        color = colors.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall
                    )
                    if (validFiles.isNotEmpty()) {
                        LocalBackupFileList(
                            files = validFiles,
                            enabled = !busy,
                            enterGate = localEnterGate,
                            onRestore = onRestoreFile,
                            onDelete = { file -> pendingDelete = file }
                        )
                    }
                }
            }
            validFiles.isEmpty() -> {
                Text("当前目录暂无可用备份，点击上方玻璃球立即备份。", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
            else -> {
                LocalBackupFileList(
                    files = validFiles,
                    enabled = !busy,
                    enterGate = localEnterGate,
                    onRestore = onRestoreFile,
                    onDelete = { file -> pendingDelete = file }
                )
                if (directory.hasMore) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LiquidGlassButton(
                            text = if (directory.loadingMore) "正在加载…" else "加载更多",
                            onClick = onLoadMore,
                            enabled = !directory.loadingMore && !busy,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("local-history-load-more")
                        )
                    }
                }
            }
        }
    }

    val deleteTarget = pendingDelete
    if (deleteTarget != null) {
        GlassAlertV4(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除这份本地备份？") },
            text = {
                Text(
                    "将从备份目录永久删除文件“${deleteTarget.name}”，" +
                        "本机训练数据不会被改变，也不会自动重新生成这份文件。"
                )
            },
            confirmButton = {
                Button(onClick = {
                    pendingDelete = null
                    onDeleteFile(deleteTarget)
                }) { Text("确认删除") }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } }
        )
    }
}

@Composable
private fun LocalBackupFileList(
    files: List<BackupDirectoryFile>,
    enabled: Boolean,
    enterGate: StaggerEnterGate,
    onRestore: (BackupDirectoryFile) -> Unit,
    onDelete: (BackupDirectoryFile) -> Unit
) {
    Column(
        Modifier
            .fillMaxWidth()
            .testTag("local-history-window"),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        files.forEachIndexed { index, file ->
            val playEnter = remember(enterGate, file.name) { enterGate.takeForComposition() }
            StaggerEnterItem(play = playEnter, staggerIndex = index, enterGate = enterGate) {
                LocalHistoryRow(
                    file = file,
                    enabled = enabled,
                    onRestore = { onRestore(file) },
                    onDelete = { onDelete(file) }
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LocalHistoryRow(
    file: BackupDirectoryFile,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
        label = "localHistoryRowScale"
    )
    // 静止时 scale=1 不需要图层：不挂 graphicsLayer，列表滚动时每个备份条目少一个 RenderNode 合成层；
    // 按下/回弹期间才临时挂上做缩放。
    val needsScaleLayer by remember { derivedStateOf { pressed || scale != 1f } }
    BackupCard(
        Modifier
            .fillMaxWidth()
            .then(
                if (needsScaleLayer) {
                    Modifier.graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                    }
                } else Modifier
            )
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onLongClickLabel = "删除备份",
                onLongClick = onDelete,
                onClick = {}
            )
            .testTag("local-history-${file.name}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (file.modifiedAt > 0L) formatBackupDateTime(file.modifiedAt) else "时间未知",
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
            if (isAutoBackupFileName(file.name)) {
                Spacer(Modifier.width(6.dp))
                BadgePill("自动")
            }
            Spacer(Modifier.weight(1f))
            Text(
                formatCloudBackupSize(file.size),
                Modifier.width(82.dp),
                fontSize = 13.sp,
                color = colors.onSurfaceVariant,
                textAlign = TextAlign.End,
                maxLines = 1
            )
            Spacer(Modifier.width(10.dp))
            OutlinedChipButton(
                text = "恢复",
                color = colors.primary,
                enabled = enabled,
                onClick = onRestore,
                modifier = Modifier.testTag("local-history-restore-${file.name}")
            )
        }
    }
}

// ---------------------------------------------------------------------------
// 云端备份
// ---------------------------------------------------------------------------

@Composable
private fun CloudBackupTab(
    topInset: Dp,
    accountState: AccountUiState,
    cloudState: com.fitnote.app.cloudbackup.CloudBackupUiState,
    autoBackupHint: String,
    onTestConnection: () -> Unit,
    onUpload: () -> Unit,
    onRefresh: () -> Unit,
    onOpenAccount: () -> Unit,
    onRestore: (CloudBackupRecord) -> Unit,
    onRequestDelete: (CloudBackupRecord) -> Unit,
    onCancelRestore: () -> Unit,
    onConfirmRestore: (Boolean) -> Unit,
    onRetryRestore: () -> Unit,
    onCancelDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onRetryDelete: () -> Unit,
    onNextPage: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val authenticated = accountState.session as? AccountSessionState.Authenticated
    val displayName = accountState.profile?.profile?.displayName?.takeIf { it.isNotBlank() }
        ?: authenticated?.session?.user?.username?.takeIf { it.isNotBlank() }
        ?: authenticated?.session?.user?.nickname
    val listRecords = (cloudState.list as? CloudListState.Content)?.records.orEmpty()
    // 云端备份文件列表错峰入场：进入本子页后首批记录真正出现时播放一次；加载更多/刷新列表不重播；
    // 顶部页常驻保活后，从其他顶部页切回备份页时重新打开闸门并重播一次。
    val cloudEnterGate = remember { StaggerEnterGate() }
    ReplayStaggerOnTabEnter(cloudEnterGate)
    val hasCloudRecords = listRecords.isNotEmpty()
    LaunchedEffect(cloudEnterGate, hasCloudRecords) {
        if (!hasCloudRecords) return@LaunchedEffect
        // 纪元变化在协程里观察，避免页面组合期读状态导致整页重组。
        snapshotFlow { cloudEnterGate.epoch }.collect {
            withFrameNanos { }
            cloudEnterGate.close()
        }
    }
    val uploadState = cloudState.upload
    val latestMillis = (uploadState as? CloudUploadState.Success)?.completedAtMillis
        ?: listRecords.firstOrNull()?.createTimeMillis
    val uploading = uploadState as? CloudUploadState.Uploading
    val uploadFailed = uploadState is CloudUploadState.Failure && authenticated != null
    val actionsEnabled = cloudState.download !is CloudDownloadState.Downloading &&
        cloudState.download !is CloudDownloadState.Restoring &&
        cloudState.delete !is CloudDeleteState.Deleting
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val pageScroll = rememberScrollState()
    ResetScrollOnTabEnter(pageScroll)

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(pageScroll, overscrollEffect = pageOverscrollEffect)
            .padding(start = 16.dp, end = 16.dp, bottom = LocalBottomContentInset.current + 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Spacer(Modifier.height(topInset))
        BackupCard(Modifier.fillMaxWidth().testTag("cloud-backup-card")) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("备份模式", color = colors.onSurfaceVariant, fontSize = 14.sp)
                Spacer(Modifier.width(8.dp))
                BadgePill("本地服务器", iconRes = R.drawable.ic_server)
                Spacer(Modifier.weight(1f))
                Text(
                    "测试连接",
                    color = colors.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable(onClick = onTestConnection).testTag("cloud-test-connection")
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconTile(R.drawable.ic_server)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        accountState.serverUrl.ifBlank { "尚未配置服务器" },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        if (authenticated != null) "已登录: ${displayName ?: "账号用户"}" else "未登录 · 点击登录账号",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
            val connection = accountState.connection
            val statusText = when (connection) {
                ConnectionState.Idle -> null
                ConnectionState.Checking -> "正在检测连接…"
                is ConnectionState.Online -> "连接正常 · ${connection.latencyMs} ms"
                is ConnectionState.Offline -> "离线 · ${connection.reason}"
            }
            if (statusText != null) {
                Text(
                    statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (connection is ConnectionState.Offline) colors.error else colors.primary,
                    modifier = Modifier.testTag("cloud-connection-status")
                )
            }
        }
        Text(
            autoBackupHint,
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant.copy(alpha = .8f),
            modifier = Modifier.testTag("cloud-auto-backup-hint")
        )

        Box(Modifier.fillMaxWidth().padding(vertical = 4.dp), contentAlignment = Alignment.Center) {
            BackupLiquidBall(
                title = when {
                    authenticated == null -> "未登录"
                    uploading != null -> "备份中…"
                    uploadFailed -> "备份失败"
                    latestMillis != null -> "云端已备份"
                    else -> "尚未云端备份"
                },
                subtitle = when {
                    authenticated == null -> "点击登录账号"
                    uploading != null -> "${uploading.progress}%"
                    uploadFailed -> "点击重试"
                    latestMillis != null -> relativeBackupTime(latestMillis)
                    else -> "点击玻璃球立即备份"
                },
                progress = when {
                    uploading != null -> uploading.progress / 100f
                    authenticated != null && latestMillis != null -> 1f
                    else -> 0f
                },
                filling = uploading != null,
                failed = uploadFailed,
                onClick = {
                    if (authenticated == null) onOpenAccount() else if (uploading == null) onUpload()
                },
                modifier = Modifier.testTag("cloud-backup-ball")
            )
        }

        // 上传/下载/删除的即时状态
        (uploadState as? CloudUploadState.Failure)?.let {
            Text("上传失败：${it.message}", color = colors.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.testTag("cloud-upload-error"))
        }
        (cloudState.download as? CloudDownloadState.Downloading)?.let {
            Text("正在下载并校验 ${it.progress}%…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }
        (cloudState.download as? CloudDownloadState.Restoring)?.let {
            Text("正在恢复本地数据…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
        }

        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("云端备份文件", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Text(
                "最多保留 10 份，超出自动删除最旧的",
                color = colors.onSurfaceVariant.copy(alpha = .68f),
                fontSize = 11.sp,
                lineHeight = 14.sp,
                maxLines = 2,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "刷新",
                color = colors.primary,
                fontSize = 13.sp,
                modifier = Modifier.clickable(onClick = onRefresh).testTag("cloud-list-refresh")
            )
        }
        when (val list = cloudState.list) {
            CloudListState.SignedOut -> Text("登录后可查看云端备份文件", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            CloudListState.Loading -> {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    LinearProgressIndicator(Modifier.fillMaxWidth())
                    Text("正在加载云端备份…", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                }
            }
            CloudListState.Empty -> Text("云端暂无备份", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            is CloudListState.Offline -> Text("离线：${list.message}", color = colors.error, style = MaterialTheme.typography.bodySmall)
            is CloudListState.Error -> Text(list.message, color = colors.error, style = MaterialTheme.typography.bodySmall)
            is CloudListState.Content -> {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .testTag("cloud-history-window"),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                        if (list.records.isEmpty()) {
                            Text("云端暂无备份", color = colors.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
                        }
                        list.records.forEachIndexed { index, record ->
                            val playEnter = remember(cloudEnterGate, record.fileName) {
                                cloudEnterGate.takeForComposition()
                            }
                            StaggerEnterItem(play = playEnter, staggerIndex = index, enterGate = cloudEnterGate) {
                                CloudHistoryRow(
                                    record = record,
                                    enabled = actionsEnabled,
                                    onRestore = { onRestore(record) },
                                    onDelete = { onRequestDelete(record) }
                                )
                            }
                        }
                        if (list.hasNext) {
                            Text(
                                "继续向下加载…",
                                color = colors.primary,
                                fontSize = 13.sp,
                                modifier = Modifier.clickable(enabled = actionsEnabled) { onNextPage() }
                            )
                        }
                    }
                }
        }
    }

    // 恢复确认/结果
    when (val download = cloudState.download) {
        is CloudDownloadState.Preview -> {
            GlassAlertV4(
                onDismissRequest = onCancelRestore,
                title = { Text("恢复云端备份") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(download.record.fileName, fontWeight = FontWeight.SemiBold)
                        CloudPreviewSummaryText(download.preview)
                        Text(
                            if (download.preview.isFull) {
                                "覆盖会替换本机兼容资料；合并按日期采用备份中的同日事实，并保留文件外日期。"
                            } else {
                                "这是增量备份，只能按日期合并；同一天采用文件事实，文件外日期保持不变。"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                },
                confirmButton = {
                    if (download.preview.isFull) {
                        Row {
                            TextButton(onClick = { onConfirmRestore(false) }) { Text("合并恢复") }
                            Button(onClick = { onConfirmRestore(true) }) { Text("覆盖恢复") }
                        }
                    } else {
                        Button(onClick = { onConfirmRestore(false) }) { Text("合并增量") }
                    }
                },
                dismissButton = { TextButton(onClick = onCancelRestore) { Text("取消") } }
            )
        }
        is CloudDownloadState.Restored -> {
            // 纯结果提示：右上角 × 关闭（原 AlertDialog 的「知道了」文字按钮），底部不再保留按钮。
            CloudNoticeDialog(
                title = if (download.overwrite) "已覆盖恢复云端备份" else "已合并恢复云端备份",
                message = "${download.record.fileName} 已恢复；本地导出文件与自动备份未被删除。",
                onDismiss = onCancelRestore,
                testTag = "cloud-restore-result-dialog"
            )
        }
        is CloudDownloadState.Failure -> {
            if (download.preview == null) {
                CloudNoticeDialog(
                    title = "下载云端备份失败",
                    message = download.message,
                    onDismiss = onCancelRestore,
                    testTag = "cloud-download-failure-dialog",
                    retryLabel = if (download.canRetry) "重试下载" else null,
                    onRetry = if (download.canRetry) ({ onRestore(download.record) }) else null
                )
            } else {
                CloudNoticeDialog(
                    title = "恢复失败",
                    message = download.message,
                    onDismiss = onCancelRestore,
                    testTag = "cloud-restore-failure-dialog",
                    retryLabel = if (download.canRetry) "重试恢复" else null,
                    onRetry = if (download.canRetry) onRetryRestore else null
                )
            }
        }
        else -> Unit
    }
    when (val deletion = cloudState.delete) {
        is CloudDeleteState.Confirmation -> {
            GlassAlertV4(
                onDismissRequest = onCancelDelete,
                title = { Text("删除这份云端备份？") },
                text = { Text("将从账号云端永久删除“${deletion.record.fileName}”这条记录及云端文件，不会删除本机训练与本地备份。") },
                confirmButton = { Button(onClick = onConfirmDelete) { Text("确认删除") } },
                dismissButton = { TextButton(onClick = onCancelDelete) { Text("取消") } }
            )
        }
        is CloudDeleteState.Success -> {
            CloudNoticeDialog(
                title = "已删除云端备份",
                message = "已删除“${deletion.record.fileName}”，本地训练与本地备份未改变。",
                onDismiss = onCancelDelete,
                testTag = "cloud-delete-result-dialog"
            )
        }
        is CloudDeleteState.Failure -> {
            CloudNoticeDialog(
                title = "删除失败",
                message = deletion.message,
                onDismiss = onCancelDelete,
                testTag = "cloud-delete-failure-dialog",
                retryLabel = if (deletion.canRetry) "重试删除" else null,
                onRetry = if (deletion.canRetry) onRetryDelete else null
            )
        }
        else -> Unit
    }
}

/**
 * 云端备份恢复 / 删除的结果或失败提示弹窗：液态玻璃弹窗，标题在左 + 右上角 × 关闭（取代原「知道了 / 关闭」文字按钮）。
 * 只有可重试时才在底部保留「重试…」按钮；确认类弹窗（取消 / 确认删除）仍保留文字操作按钮。
 */
@Composable
private fun CloudNoticeDialog(
    title: String,
    message: String,
    onDismiss: () -> Unit,
    testTag: String,
    retryLabel: String? = null,
    onRetry: (() -> Unit)? = null
) {
    GlassDialogV4(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(20.dp).testTag(testTag),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    title,
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("$testTag-close"))
            }
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (retryLabel != null && onRetry != null) {
                LiquidGlassButton(
                    text = retryLabel,
                    onClick = onRetry,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.fillMaxWidth().testTag("$testTag-retry")
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CloudHistoryRow(
    record: CloudBackupRecord,
    enabled: Boolean,
    onRestore: () -> Unit,
    onDelete: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
        label = "cloudHistoryRowScale"
    )
    BackupCard(
        Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .combinedClickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onLongClickLabel = "删除备份",
                onLongClick = onDelete,
                onClick = {}
            )
            .testTag("cloud-history-${record.id ?: record.fileName}")
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatCloudBackupTime(record),
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold
            )
            if (isAutoBackupCloudRecord(record)) {
                Spacer(Modifier.width(6.dp))
                BadgePill("自动")
            }
            Spacer(Modifier.weight(1f))
            OutlinedChipButton(
                text = "恢复",
                color = colors.primary,
                enabled = enabled,
                onClick = onRestore,
                modifier = Modifier.testTag("cloud-history-restore-${record.id ?: record.fileName}")
            )
        }
    }
}

@Composable
private fun CloudPreviewSummaryText(preview: CloudBackupPreview) {
    val summary = preview.summary
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("版本 ${preview.version} · ${if (preview.isFull) "完整备份" else "增量备份"}", fontWeight = FontWeight.SemiBold)
        Text(
            "有效日 ${summary.days} · ${summary.actions} 个动作 · ${summary.templates} 个模板 · ${summary.entries} 条组记录",
            style = MaterialTheme.typography.bodySmall
        )
    }
}

// ---------------------------------------------------------------------------
// 文本备份
// ---------------------------------------------------------------------------

@Composable
private fun TextBackupTab(
    topInset: Dp,
    templates: List<TemplateEntity>,
    templateActions: List<TemplateActionEntity>,
    actions: List<ActionEntity>,
    planMode: String,
    planLength: Int,
    rangeStart: String,
    rangeEnd: String,
    busy: Boolean,
    onPickRange: () -> Unit,
    onExport: () -> Unit,
    onImport: () -> Unit,
    onCopyBackupText: (BackupTextOptions) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    // 只录制滚动模块卡片给本页的玻璃按钮（导入/导出/复制）采样；不能对外层页面的 combined 采样，
    // 否则按钮本身被录进外层 contentBackdrop 后会形成 backdrop 自引用，渲染树递归导致闪退。
    val ambient = LocalSurfaceBackdrop.current
    val contentBackdrop = rememberLayerBackdrop()
    val combined = if (ambient != null) rememberCombinedBackdrop(ambient, contentBackdrop) else contentBackdrop
    val pageOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val pageScroll = rememberScrollState()
    ResetScrollOnTabEnter(pageScroll)

    var templateDataOn by remember { mutableStateOf(true) }
    var planOn by remember { mutableStateOf(true) }
    var actionLibraryOn by remember { mutableStateOf(true) }
    var trainingDataOn by remember { mutableStateOf(true) }
    val selectedIds = remember { mutableStateListOf<String>() }
    val templateIds = remember(templates) { templates.map { it.id } }
    LaunchedEffect(templateIds) {
        selectedIds.retainAll(templateIds.toSet())
        templateIds.forEach { if (it !in selectedIds) selectedIds.add(it) }
    }
    val actionCountByTemplate = remember(templateActions) {
        templateActions.groupBy { it.templateId }.mapValues { it.value.size }
    }
    val rangeLabel = when {
        rangeStart.isBlank() && rangeEnd.isBlank() -> "全部日期"
        rangeEnd.isBlank() -> "$rangeStart 起"
        rangeStart.isBlank() -> "截至 $rangeEnd"
        else -> "$rangeStart ~ $rangeEnd"
    }
    val planModeLabel = if (TrainingPlanRules.normalizeMode(planMode) == "weekly") "按周" else "按天数"

    Box(Modifier.fillMaxSize()) {
        // 滚动模块列表录制成独立图层，供导出/导入/复制按钮采样做真实毛玻璃；
        // 顶部整页渐变模糊由外层 BackupScreen 统一绘制，这里不再叠第二层渐变。
        Box(Modifier.fillMaxSize().layerBackdrop(contentBackdrop)) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(pageScroll, overscrollEffect = pageOverscrollEffect)
                    .padding(horizontal = 16.dp)
                    .padding(top = topInset + 12.dp, bottom = LocalBottomContentInset.current + 74.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // 模板数据
                BackupCard(Modifier.fillMaxWidth().testTag("text-backup-templates")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_doc), null, Modifier.size(20.dp), tint = colors.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Text("模板数据", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        LiquidGlassToggle(templateDataOn, { templateDataOn = it })
                    }
                    if (templateDataOn) {
                        Row(
                            Modifier.clickable {
                                if (selectedIds.size == templateIds.size) selectedIds.clear() else {
                                    selectedIds.clear()
                                    selectedIds.addAll(templateIds)
                                }
                            },
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            FitCheckbox(checked = templateIds.isNotEmpty() && selectedIds.size == templateIds.size, onCheckedChange = null)
                            Text("全选", fontSize = 16.sp)
                        }
                        templates.forEach { template ->
                            val checked = template.id in selectedIds
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (checked) colors.primary.copy(alpha = .12f) else Color.Transparent)
                                    .clickable {
                                        if (checked) selectedIds.remove(template.id) else selectedIds.add(template.id)
                                    }
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                FitCheckbox(checked = checked, onCheckedChange = null)
                                Text(template.name, Modifier.weight(1f), fontSize = 17.sp)
                                Text(
                                    "${actionCountByTemplate[template.id] ?: 0}个动作",
                                    fontSize = 14.sp,
                                    color = colors.onSurfaceVariant.copy(alpha = .75f),
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                            }
                        }
                    }
                }

                // 分化计划
                BackupCard(Modifier.fillMaxWidth().testTag("text-backup-plan")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_calendar), null, Modifier.size(20.dp), tint = colors.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Text("分化计划", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        LiquidGlassToggle(planOn, { planOn = it })
                    }
                    if (planOn) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, colors.outlineVariant.copy(alpha = .45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("模式：$planModeLabel", Modifier.weight(1f), fontSize = 14.sp)
                            Text("${planLength}天", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 动作库
                BackupCard(Modifier.fillMaxWidth().testTag("text-backup-actions")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_dumbbell), null, Modifier.size(20.dp), tint = colors.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Text("动作库", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        LiquidGlassToggle(actionLibraryOn, { actionLibraryOn = it })
                    }
                    if (actionLibraryOn) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, colors.outlineVariant.copy(alpha = .45f), RoundedCornerShape(10.dp))
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("包含动作库（含单侧/自重等标记）", Modifier.weight(1f), fontSize = 14.sp)
                            Text("${actions.count { it.deletedAt == null }}个动作", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }

                // 训练数据
                BackupCard(Modifier.fillMaxWidth().testTag("text-backup-training")) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.ic_chart), null, Modifier.size(20.dp), tint = colors.onSurface)
                        Spacer(Modifier.width(10.dp))
                        Text("训练数据", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        LiquidGlassToggle(trainingDataOn, { trainingDataOn = it })
                    }
                    if (trainingDataOn) {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .border(1.dp, colors.outlineVariant.copy(alpha = .45f), RoundedCornerShape(10.dp))
                                .clickable(onClick = onPickRange)
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("选择日期范围", Modifier.weight(1f), fontSize = 14.sp)
                            Text(rangeLabel, fontSize = 13.sp, color = colors.onSurfaceVariant)
                            Icon(painterResource(R.drawable.ic_chevron_right), null, Modifier.size(18.dp), tint = colors.onSurfaceVariant)
                        }
                    }
                }
            }
        }

        CompositionLocalProvider(LocalSurfaceBackdrop provides combined) {
            // 与本地模板页一致的布局：左右下角各悬浮一个圆形液态玻璃按钮（左导入、右导出），
            // 使用矢量 SVG 图标；中间保留“复制备份文本”胶囊按钮。
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = LocalBottomContentInset.current + 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                LiquidGlassIconButton(
                    iconRes = R.drawable.ic_download,
                    contentDescription = "导入",
                    onClick = onImport,
                    modifier = Modifier.testTag("text-backup-import")
                )
                BackupGlassActionButton(
                    text = "复制备份文本",
                    iconRes = R.drawable.ic_doc,
                    primary = true,
                    onClick = {
                        onCopyBackupText(
                            BackupTextOptions(
                                includeTemplates = templateDataOn,
                                includePlan = planOn,
                                includeActions = actionLibraryOn,
                                includeTraining = trainingDataOn,
                                templateIds = selectedIds.toSet(),
                                rangeStart = rangeStart,
                                rangeEnd = rangeEnd
                            )
                        )
                    },
                    modifier = Modifier.testTag("text-backup-copy")
                )
                LiquidGlassIconButton(
                    iconRes = R.drawable.ic_upload,
                    contentDescription = "导出",
                    onClick = onExport,
                    tint = colors.primary,
                    modifier = Modifier.testTag("text-backup-export")
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 文本备份：液态玻璃弹层
// ---------------------------------------------------------------------------

@Composable
private fun TextExportSheetContent(
    onSaveJson: () -> Unit,
    onExportIncremental: () -> Unit,
    onCopy: () -> Unit,
    onShare: () -> Unit,
    onExportCsv: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 标题行：标题 + 右上角 × 关闭（原底部整行「取消」文字按钮不再保留；点遮罩 / 返回键同样可关）。
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "导出备份文本",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            DialogCloseIcon(onClick = onCancel, modifier = Modifier.testTag("text-export-sheet-close"))
        }
        Text(
            "版本 1.0 明文 JSON，不加密，请只保存到值得信任的位置。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BackupSheetOption("保存 JSON 文件", R.drawable.ic_download, primary = true, onClick = onSaveJson)
            BackupSheetOption("导出增量 JSON", R.drawable.ic_upload, onClick = onExportIncremental)
            BackupSheetOption("复制 JSON 到剪贴板", R.drawable.ic_doc, onClick = onCopy)
            BackupSheetOption("调用系统分享", R.drawable.ic_link, onClick = onShare)
            BackupSheetOption("导出训练 CSV（最近 90 天）", R.drawable.ic_chart, onClick = onExportCsv, modifier = Modifier.testTag("text-backup-export-csv"))
        }
    }
}

@Composable
private fun TextImportSheetContent(
    onPickFile: () -> Unit,
    onPaste: () -> Unit,
    onCancel: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 22.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 标题行：标题 + 右上角 × 关闭（原底部整行「取消」文字按钮不再保留）。
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                "导入备份",
                Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            DialogCloseIcon(onClick = onCancel, modifier = Modifier.testTag("text-import-sheet-close"))
        }
        Text(
            "导入前会先校验并预览；覆盖或合并都只在一个事务中提交。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            BackupSheetOption("从文件选择", R.drawable.ic_folder, primary = true, onClick = onPickFile)
            BackupSheetOption("粘贴剪贴板文本并校验", R.drawable.ic_doc, onClick = onPaste)
        }
    }
}

@Composable
private fun DateRangeSheetContent(
    start: String,
    end: String,
    minDate: LocalDate,
    maxDate: LocalDate,
    onStartChange: (String) -> Unit,
    onEndChange: (String) -> Unit,
    onClear: () -> Unit,
    onCancel: () -> Unit,
    onConfirm: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    fun clampToRange(date: LocalDate): LocalDate = when {
        date.isBefore(minDate) -> minDate
        date.isAfter(maxDate) -> maxDate
        else -> date
    }
    val today = remember(minDate, maxDate) { clampToRange(LocalDate.now()) }
    val startDate = remember(start, minDate, maxDate) {
        runCatching { LocalDate.parse(start) }.getOrNull()?.let(::clampToRange)
    }
    val endDate = remember(end, minDate, maxDate) {
        runCatching { LocalDate.parse(end) }.getOrNull()?.let(::clampToRange)
    }
    var activeStart by remember { mutableStateOf(start.isNotBlank() || end.isBlank()) }
    val targetDate = clampToRange(
        when {
            activeStart -> startDate ?: minDate
            else -> endDate ?: startDate ?: maxDate
        }
    )
    val minYear = minDate.year
    val maxYear = maxDate.year
    val years = remember(minYear, maxYear) { (minYear..maxYear).map { "${it}年" } }
    val firstMonth = if (targetDate.year == minYear) minDate.monthValue else 1
    val lastMonth = if (targetDate.year == maxYear) maxDate.monthValue else 12
    val months = remember(firstMonth, lastMonth) { (firstMonth..lastMonth).map { "${it}月" } }
    val firstDay = if (targetDate.year == minYear && targetDate.monthValue == minDate.monthValue) {
        minDate.dayOfMonth
    } else 1
    val lastDay = if (targetDate.year == maxYear && targetDate.monthValue == maxDate.monthValue) {
        maxDate.dayOfMonth
    } else YearMonth.of(targetDate.year, targetDate.monthValue).lengthOfMonth()
    val days = remember(firstDay, lastDay) { (firstDay..lastDay).map { "${it}日" } }

    fun commit(date: LocalDate) {
        val bounded = clampToRange(date)
        val text = bounded.toString()
        if (activeStart) {
            onStartChange(text)
            if (endDate != null && endDate.isBefore(bounded)) onEndChange("")
        } else {
            if (startDate != null && bounded.isBefore(startDate)) {
                onStartChange(text)
                onEndChange(startDate.toString())
            } else {
                onEndChange(text)
            }
        }
    }

    Column(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("选择日期范围", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(
            "可选范围限数据记录最早到最晚一天（${minDate} ~ ${maxDate}）；留空表示不限制。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            BackupDateTargetCard(
                label = "开始日期",
                value = start,
                active = activeStart,
                onClick = { activeStart = true },
                modifier = Modifier.weight(1f).testTag("range-start")
            )
            BackupDateTargetCard(
                label = "结束日期",
                value = end,
                active = !activeStart,
                onClick = { activeStart = false },
                modifier = Modifier.weight(1f).testTag("range-end")
            )
        }
        Box(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(if (colors.background.luminance() < 0.5f) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.42f))
                .border(1.dp, colors.outlineVariant.copy(alpha = 0.36f), RoundedCornerShape(18.dp))
                .padding(vertical = 4.dp)
                .testTag("range-wheel-picker")
        ) {
            FitWheelPickerGroup(
                modifier = Modifier.fillMaxWidth(),
                itemHeight = 34.dp
            ) {
                FitWheelPicker(
                    items = years,
                    selectedIndex = (targetDate.year - minYear).coerceIn(0, years.lastIndex),
                    onSelectedIndexChange = { i ->
                        val y = minYear + i
                        val m = targetDate.monthValue.coerceIn(1, 12)
                        val maxDay = YearMonth.of(y, m).lengthOfMonth()
                        commit(LocalDate.of(y, m, targetDate.dayOfMonth.coerceAtMost(maxDay)))
                    },
                    modifier = Modifier.weight(1.25f),
                    visibleCount = 3,
                    itemHeight = 34.dp,
                    alignment = Alignment.CenterHorizontally
                )
                FitWheelPicker(
                    items = months,
                    selectedIndex = (targetDate.monthValue - firstMonth).coerceIn(0, months.lastIndex),
                    onSelectedIndexChange = { i ->
                        val m = firstMonth + i
                        val maxDay = YearMonth.of(targetDate.year, m).lengthOfMonth()
                        commit(LocalDate.of(targetDate.year, m, targetDate.dayOfMonth.coerceAtMost(maxDay)))
                    },
                    modifier = Modifier.weight(1f),
                    cyclic = false,
                    visibleCount = 3,
                    itemHeight = 34.dp,
                    alignment = Alignment.CenterHorizontally
                )
                FitWheelPicker(
                    items = days,
                    selectedIndex = (targetDate.dayOfMonth - firstDay).coerceIn(0, days.lastIndex),
                    onSelectedIndexChange = { i ->
                        commit(LocalDate.of(targetDate.year, targetDate.monthValue, firstDay + i))
                    },
                    modifier = Modifier.weight(1f),
                    cyclic = false,
                    visibleCount = 3,
                    itemHeight = 34.dp,
                    alignment = Alignment.CenterHorizontally
                )
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassButton(
                text = "清空",
                onClick = onClear,
                compact = true,
                modifier = Modifier.weight(1f).testTag("range-clear")
            )
            LiquidGlassButton(
                text = "取消",
                onClick = onCancel,
                compact = true,
                modifier = Modifier.weight(1f).testTag("range-cancel")
            )
            LiquidGlassButton(
                text = "确定",
                onClick = {
                    // 滚轮高亮的那一格就是当前选择：空着直接按确定时，把正在调整的这一端落成高亮日期。
                    if (activeStart && startDate == null) {
                        onStartChange(targetDate.toString())
                    } else if (!activeStart && endDate == null) {
                        onEndChange(targetDate.toString())
                    }
                    onConfirm()
                },
                compact = true,
                tint = Color(0xFF2F7BFF),
                modifier = Modifier.weight(1f).testTag("range-confirm")
            )
        }
    }
}

@Composable
private fun BackupSheetOption(
    text: String,
    iconRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    primary: Boolean = false
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.975f else 1f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
        label = "backupSheetOptionScale"
    )
    val shape = RoundedCornerShape(18.dp)
    val accent = Color(0xFF2F7BFF)
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val contentColor = if (primary) Color.White else colors.onSurface
    // 抽屉内为静态磨砂样式，这里直接画渐变底+描边，避免静态玻璃修饰符在固定宽度行内只按内容绘制。
    val fill: Brush = when {
        primary -> Brush.verticalGradient(listOf(accent.copy(alpha = 0.96f), accent.copy(alpha = 0.86f)))
        dark -> Brush.verticalGradient(listOf(Color(0xFF26262A), Color(0xFF1E1E21)))
        else -> Brush.verticalGradient(listOf(Color.White, Color(0xFFF1F5FC)))
    }
    val rim: Brush = if (dark) {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.03f)))
    } else {
        Brush.verticalGradient(listOf(Color.White.copy(alpha = 0.95f), Color(0xFFB4C0D6).copy(alpha = 0.55f)))
    }
    Row(
        modifier
            .fillMaxWidth()
            .height(50.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .background(fill, shape)
            .border(1.dp, rim, shape)
            .clickable(
                interactionSource = interaction,
                indication = null,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(19.dp),
            tint = contentColor
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            color = contentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun BackupDateTargetCard(
    label: String,
    value: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminanceLessThanHalf()
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .clip(shape)
            .background(
                when {
                    active -> colors.primary.copy(alpha = if (dark) 0.20f else 0.11f)
                    dark -> Color.White.copy(alpha = 0.07f)
                    else -> Color.White.copy(alpha = 0.5f)
                }
            )
            .border(
                1.dp,
                if (active) colors.primary.copy(alpha = 0.72f) else colors.outlineVariant.copy(alpha = 0.45f),
                shape
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 10.dp)
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            color = if (active) colors.primary else colors.onSurfaceVariant
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value.ifBlank { "请选择" },
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (value.isBlank()) colors.onSurfaceVariant.copy(alpha = 0.55f) else colors.onSurface
        )
    }
}

@Composable
private fun BackupMonthCalendar(
    month: YearMonth,
    startDate: LocalDate?,
    endDate: LocalDate?,
    today: LocalDate,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val dark = colors.background.luminanceLessThanHalf()
    val accent = Color(0xFF2F7BFF)
    val range = if (startDate != null && endDate != null) startDate..endDate else null
    val leadingBlanks = month.atDay(1).dayOfWeek.value - 1 // 周一为第一列
    val daysInMonth = month.lengthOfMonth()
    val weekLabels = listOf("一", "二", "三", "四", "五", "六", "日")

    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(if (dark) Color.White.copy(alpha = 0.055f) else Color.White.copy(alpha = 0.42f))
            .border(1.dp, colors.outlineVariant.copy(alpha = 0.36f), RoundedCornerShape(18.dp))
            .padding(horizontal = 10.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onPrevMonth)
                    .testTag("range-prev-month"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "上个月",
                    modifier = Modifier.size(18.dp).rotate(180f),
                    tint = colors.onSurfaceVariant
                )
            }
            Text(
                "${month.year}年${month.monthValue}月",
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold
            )
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onNextMonth)
                    .testTag("range-next-month"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = "下个月",
                    modifier = Modifier.size(18.dp),
                    tint = colors.onSurfaceVariant
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(Modifier.fillMaxWidth()) {
            weekLabels.forEach { label ->
                Text(
                    label,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                    fontSize = 12.sp,
                    color = colors.onSurfaceVariant.copy(alpha = 0.72f)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        repeat(6) { row ->
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(7) { col ->
                    val index = row * 7 + col
                    val dayNumber = index - leadingBlanks + 1
                    if (dayNumber !in 1..daysInMonth) {
                        Spacer(Modifier.weight(1f).height(36.dp))
                    } else {
                        val date = month.atDay(dayNumber)
                        val isStart = date == startDate
                        val isEnd = date == endDate
                        val isBoundary = isStart || isEnd
                        val isInRange = range != null && date in range && !isBoundary
                        val isToday = date == today
                        val shape = RoundedCornerShape(11.dp)
                        Box(
                            Modifier
                                .weight(1f)
                                .height(36.dp)
                                .padding(horizontal = 2.dp, vertical = 2.dp)
                                .clip(shape)
                                .background(
                                    when {
                                        isBoundary -> accent
                                        isInRange -> accent.copy(alpha = if (dark) 0.24f else 0.14f)
                                        else -> Color.Transparent
                                    }
                                )
                                .then(
                                    if (isToday && !isBoundary) {
                                        Modifier.border(1.dp, accent.copy(alpha = 0.55f), shape)
                                    } else Modifier
                                )
                                .clickable { onSelectDate(date) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                dayNumber.toString(),
                                fontSize = 14.sp,
                                fontWeight = if (isBoundary || isToday) FontWeight.SemiBold else FontWeight.Normal,
                                color = when {
                                    isBoundary -> Color.White
                                    isToday -> accent
                                    else -> colors.onSurface
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class BackupTextOptions(
    val includeTemplates: Boolean,
    val includePlan: Boolean,
    val includeActions: Boolean,
    val includeTraining: Boolean,
    val templateIds: Set<String>,
    val rangeStart: String,
    val rangeEnd: String
)

private fun formatBackupWeight(weightKg: Double): String {
    if (weightKg <= 0.0) return ""
    val raw = ((weightKg * 100.0).roundToInt() / 100.0).toString()
    return raw.removeSuffix(".0")
}

private fun buildReadableBackupText(
    templates: List<TemplateEntity>,
    templateActions: List<TemplateActionEntity>,
    actions: List<ActionEntity>,
    planMode: String,
    planLength: Int,
    days: List<DayEntity>,
    dayTemplates: List<DayTemplateEntity>,
    entries: List<EntryEntity>,
    stages: List<StageEntity>,
    options: BackupTextOptions
): String {
    val timeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
    val actionById = actions.associateBy { it.id }
    val templateById = templates.associateBy { it.id }
    val stagesByEntry = stages.groupBy { it.entryId }
    val actionsByTemplate = templateActions.groupBy { it.templateId }
    val entriesByDate = entries.filter { !it.isPlaceholder }.groupBy { it.date }
    val dayTemplatesByDate = dayTemplates.groupBy { it.date }

    val isAllRange = options.rangeStart.isBlank() && options.rangeEnd.isBlank()
    val rangeText = when {
        isAllRange -> "全部日期"
        options.rangeStart.isNotBlank() && options.rangeEnd.isNotBlank() -> "${options.rangeStart} 至 ${options.rangeEnd}"
        options.rangeStart.isNotBlank() -> "${options.rangeStart} 起"
        else -> "截至 ${options.rangeEnd}"
    }

    val out = StringBuilder()
    out.appendLine("FitNote 备份文本")
    out.appendLine("导出时间：${LocalDateTime.now().format(timeFormatter)}")
    if (options.includeTraining) out.appendLine("训练数据日期范围：$rangeText")
    out.appendLine("包含模块：" + buildList {
        if (options.includeTemplates) add("模板数据")
        if (options.includePlan) add("分化计划")
        if (options.includeActions) add("动作库")
        if (options.includeTraining) add("训练数据")
    }.joinToString("、").ifEmpty { "无" })

    if (options.includeTemplates) {
        out.appendLine()
        out.appendLine("【模板数据】")
        val selected = templates.filter { it.id in options.templateIds }
        out.appendLine("已选模板：${selected.size}/${templates.size}")
        if (selected.isEmpty()) {
            out.appendLine("（未选择模板）")
        }
        selected.forEach { template ->
            val links = actionsByTemplate[template.id].orEmpty().sortedBy { it.position }
            out.appendLine("◆ ${template.name}（${links.size} 个动作）")
            links.forEachIndexed { index, link ->
                val actionName = actionById[link.actionId]?.name ?: "已删除动作(${link.actionId})"
                out.appendLine("  ${index + 1}. $actionName  · 目标 ${link.targetSets} 组")
            }
        }
    }

    if (options.includePlan) {
        out.appendLine()
        out.appendLine("【分化计划】")
        out.appendLine("模式：${if (TrainingPlanRules.normalizeMode(planMode) == "weekly") "按周" else "按天数"}")
        out.appendLine("周期长度：$planLength 天")
    }

    if (options.includeActions) {
        out.appendLine()
        out.appendLine("【动作库】")
        val activeActions = actions.filter { it.deletedAt == null }
        out.appendLine("动作数量：${activeActions.size}")
        activeActions.sortedBy { it.name }.forEach { action ->
            val tags = buildList {
                if (action.categoryName.isNotBlank()) add(action.categoryName)
                val recordCapsule = action.resolvedRecordMode().capsule
                if (recordCapsule.isNotEmpty()) add(recordCapsule)
                if (action.bodyweightMode != "EXTERNAL") add("自重")
            }
            val suffix = if (tags.isEmpty()) "" else "（${tags.joinToString(" / ")}）"
            out.appendLine("- ${action.name}$suffix")
        }
    }

    if (options.includeTraining) {
        out.appendLine()
        out.appendLine("【训练数据】")
        val inRange = days.filter { day ->
            (options.rangeStart.isBlank() || day.date >= options.rangeStart) &&
                (options.rangeEnd.isBlank() || day.date <= options.rangeEnd)
        }.sortedBy { it.date }
        val recordDays = inRange.filter { day ->
            day.isRestDay || entriesByDate[day.date].orEmpty().isNotEmpty()
        }
        out.appendLine("日期范围：$rangeText")
        out.appendLine("记录天数：${recordDays.size}")
        if (recordDays.isEmpty()) {
            out.appendLine("（该范围内没有训练数据）")
        }
        recordDays.forEach { day ->
            out.appendLine()
            val dayEntries = entriesByDate[day.date].orEmpty().sortedBy { it.position }
            if (day.isRestDay) {
                val reason = day.restReason.takeIf { it.isNotBlank() }?.let { "（$it）" }.orEmpty()
                out.appendLine("${day.date}  休息日$reason")
            } else {
                out.appendLine(day.date)
            }
            if (dayEntries.isEmpty() && !day.isRestDay) {
                out.appendLine("  （无训练动作记录）")
                return@forEach
            }
            val dayTemplateNames = dayTemplatesByDate[day.date].orEmpty().associate { it.id to it.name }
            dayEntries.groupBy { it.templateId }.forEach { (templateId, group) ->
                val templateName = templateId?.let { dayTemplateNames[it] ?: templateById[it]?.name }
                    ?: "训练"
                out.appendLine("  ▸ $templateName")
                group.forEach { entry ->
                    val actionName = actionById[entry.actionId]?.name ?: "已删除动作(${entry.actionId})"
                    val entryStages = stagesByEntry[entry.id].orEmpty().sortedBy { it.position }
                    if (entryStages.isEmpty()) {
                        out.appendLine("    - $actionName：未记录组数")
                    } else {
                        val setsText = entryStages.joinToString(" / ") { stage ->
                            val weight = formatBackupWeight(stage.weightKg)
                            if (weight.isEmpty()) "${stage.reps}次" else "${weight}kg × ${stage.reps}次"
                        }
                        out.appendLine("    - $actionName：${entryStages.size} 组（$setsText）")
                    }
                }
            }
        }
    }

    return out.toString().trimEnd() + "\n"
}

// ---------------------------------------------------------------------------
// 通用视觉组件
// ---------------------------------------------------------------------------

@Composable
private fun BackupCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val dark = MaterialTheme.colorScheme.background.luminanceLessThanHalf()
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .clip(shape)
            .background(if (dark) Color(0xFF222225) else Color.White, shape)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        content = content
    )
}

private fun Color.luminanceLessThanHalf(): Boolean =
    (0.2126f * red + 0.7152f * green + 0.0722f * blue) < 0.5f

@Composable
private fun BadgePill(text: String, iconRes: Int? = null) {
    val colors = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(colors.primary.copy(alpha = .16f))
            .padding(horizontal = 7.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (iconRes != null) {
            Icon(painterResource(iconRes), null, Modifier.size(12.dp), tint = colors.primary)
            Spacer(Modifier.width(3.dp))
        }
        Text(text, color = colors.primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun IconTile(iconRes: Int) {
    val colors = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(colors.onSurface.copy(alpha = .07f))
            .border(1.dp, colors.outlineVariant.copy(alpha = .45f), RoundedCornerShape(12.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(painterResource(iconRes), null, Modifier.size(22.dp), tint = colors.onSurface.copy(alpha = .85f))
    }
}

@Composable
private fun BackupGlassActionButton(
    text: String,
    iconRes: Int,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    val colors = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.95f else 1f,
        animationSpec = Motion.spec(Motion.PressRelease, 0.001f),
        label = "backupGlassButtonScale"
    )
    val shape = RoundedCornerShape(23.dp)
    val accent = Color(0xFF2F7BFF)
    val contentColor = if (primary) Color.White else colors.onSurface
    Row(
        modifier
            .height(46.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (enabled) 1f else 0.45f
            }
            .fitLiquidGlassSurface(
                shape = shape,
                blurRadius = 4.dp,
                refractionHeight = 18.dp,
                refractionAmount = 30.dp,
                depthEffect = true,
                chromaticAberration = primary,
                tint = if (primary) accent else null,
                shadowRadius = 12.dp,
                shadowOffsetY = 3.dp,
                fallbackColor = if (primary) accent else null
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 18.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = contentColor
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            color = contentColor,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun OutlinedChipButton(
    text: String,
    color: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(34.dp)
            .clip(shape)
            .border(1.dp, color.copy(alpha = if (enabled) .75f else .3f), shape)
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = color.copy(alpha = if (enabled) 1f else .45f), fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}
