package com.fitnote.app.ui

import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.UnderlineTextTabs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.backup.ExchangedAction
import com.fitnote.app.backup.TemplateActionDecision
import com.fitnote.app.backup.TemplateActionMatch
import com.fitnote.app.backup.TemplateImportPreview
import com.fitnote.app.backup.TemplateImportRequest
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassButton
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.GlassSegmentedTabs
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.fitLiquidGlassSurface

@Composable
fun TemplateExchangeSection(
    vm: FitNoteViewModel,
    activeTemplates: List<TemplateEntity>,
    selectedIds: MutableList<String>,
    onExported: () -> Unit = {}
) {
    val activeIds = activeTemplates.mapTo(mutableSetOf()) { it.id }
    val validSelected = selectedIds.filter { it in activeIds }
    val busy by vm.busy.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    val colors = MaterialTheme.colorScheme
    var mode by rememberSaveable { mutableIntStateOf(0) }
    var importText by rememberSaveable { mutableStateOf("") }

    UnderlineTextTabs(
        options = listOf("导出文本", "导入文本"),
        selectedIndex = mode,
        onSelect = { mode = it },
        modifier = Modifier.fillMaxWidth(),
        testTagPrefix = "template-exchange-tab"
    )

    if (mode == 0) {
        Text(
            "勾选要导出的模板，点击后直接复制到剪贴板。格式：第一行是模板名加冒号，之后每行一个动作“动作名×组数”，多个模板之间空一行。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        if (activeTemplates.isEmpty()) {
            Text("暂无可用模板", color = colors.onSurfaceVariant)
        } else {
            Column(
                Modifier
                    .fillMaxWidth()
                    .heightIn(max = 184.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                activeTemplates.forEach { tpl ->
                    val checked = tpl.id in validSelected
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                if (checked) selectedIds.remove(tpl.id)
                                else if (tpl.id !in selectedIds) selectedIds.add(tpl.id)
                            }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        FitCheckbox(
                            checked = checked,
                            onCheckedChange = { next ->
                                if (next) { if (tpl.id !in selectedIds) selectedIds += tpl.id }
                                else selectedIds.remove(tpl.id)
                            },
                            modifier = Modifier.testTag("select-template-${tpl.id}")
                        )
                        Box(
                            Modifier
                                .width(6.dp)
                                .height(22.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(colorFromHex(tpl.color))
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(tpl.name, fontWeight = FontWeight.SemiBold, maxLines = 1)
                    }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LiquidGlassButton(
                    text = if (activeTemplates.isNotEmpty() && validSelected.size == activeIds.size) "取消全选" else "全选",
                    onClick = {
                        if (validSelected.size == activeIds.size) selectedIds.removeAll { it in activeIds }
                        else {
                            selectedIds.removeAll { it in activeIds }
                            selectedIds.addAll(activeTemplates.map { it.id })
                        }
                    },
                    enabled = activeTemplates.isNotEmpty(),
                    compact = true,
                    modifier = Modifier.testTag("toggle-all-template-export")
                )
                Text(
                    if (validSelected.isEmpty()) "请先勾选模板" else "已选择 ${validSelected.size} 个模板",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            LiquidGlassButton(
                text = "导出所选 (${validSelected.size})",
                onClick = {
                    val ids = validSelected.toSet()
                    vm.loadTemplateExportText(ids) { text ->
                        if (!text.isNullOrBlank()) {
                            clipboard.setText(AnnotatedString(text))
                            vm.reportMessage("已复制 ${ids.size} 个模板到剪贴板")
                            onExported()
                        } else {
                            vm.reportMessage("导出失败：没有可导出的模板内容")
                        }
                    }
                },
                enabled = validSelected.isNotEmpty() && !busy,
                tint = colors.primary,
                modifier = Modifier.fillMaxWidth().testTag("export-template-json")
            )
        }
    } else {
        Text(
            "粘贴模板文本后预览导入。第一行是模板名（末尾可带冒号），之后每行一个动作“动作名×组数”；多个模板之间空一行。旧格式“动作名 次数”也兼容。",
            style = MaterialTheme.typography.bodySmall,
            color = colors.onSurfaceVariant
        )
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 132.dp, max = 196.dp)
                .fitLiquidGlassSurface(
                    shape = RoundedCornerShape(20.dp),
                    blurRadius = 4.dp,
                    refractionHeight = 16.dp,
                    refractionAmount = 24.dp,
                    shadowRadius = 8.dp,
                    shadowOffsetY = 2.dp
                )
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            if (importText.isEmpty()) {
                Text(
                    "例如：\n胸日：\n卧推×4组\n哑铃飞鸟×3组",
                    color = colors.onSurfaceVariant.copy(alpha = 0.8f),
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            BasicTextField(
                value = importText,
                onValueChange = { importText = it },
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .testTag("template-import-text-input"),
                textStyle = MaterialTheme.typography.bodyMedium.copy(color = colors.onSurface),
                cursorBrush = SolidColor(colors.primary)
            )
        }
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LiquidGlassButton(
                text = "粘贴",
                onClick = {
                    clipboard.getText()?.text?.let { if (it.isNotBlank()) importText = it }
                },
                compact = true,
                modifier = Modifier.testTag("paste-template-text")
            )
            LiquidGlassButton(
                text = "清空",
                onClick = { importText = "" },
                enabled = importText.isNotEmpty(),
                compact = true,
                modifier = Modifier.testTag("clear-template-text")
            )
            Spacer(Modifier.weight(1f))
            LiquidGlassButton(
                text = "预览导入",
                onClick = { vm.previewTemplateExchangeText(importText) },
                enabled = importText.isNotBlank() && !busy,
                tint = colors.primary,
                compact = true,
                modifier = Modifier.testTag("preview-template-import")
            )
        }
    }
}

@Composable
fun TemplateExchangePreviewDialog(vm: FitNoteViewModel) {
    val preview by vm.pendingTemplateExchange.collectAsStateWithLifecycle()
    preview?.let { value -> TemplateExchangeImportDialog(vm, value) }
}

@Composable
private fun TemplateExchangeImportDialog(vm: FitNoteViewModel, preview: TemplateImportPreview) {
    val busy by vm.busy.collectAsStateWithLifecycle()
    val colors = MaterialTheme.colorScheme
    val overwrite = remember(preview.document) { mutableStateMapOf<String, Boolean>() }
    val decisions = remember(preview.document) { mutableStateMapOf<String, TemplateActionDecision>() }
    var mappingAction by remember(preview.document) { mutableStateOf<ExchangedAction?>(null) }
    val request = TemplateImportRequest(
        overwriteTemplateIds = overwrite.filterValues { it }.keys,
        actionDecisions = decisions.toMap()
    )
    val errors = preview.requestErrors(request)
    val selectedActionName = { actionId: String? ->
        actionId?.let { id -> preview.localActions.firstOrNull { it.id == id }?.name ?: id }
    }

    GlassDialogV4(visible = true, onDismissRequest = vm::cancelTemplateExchange) {
        val currentMapping = mappingAction
        if (currentMapping == null) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("template-import-dialog")
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("预览模板导入", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        "识别到 ${preview.templates.size} 个模板。仅模板定义与所需动作会写入；已有训练日和训练历史不会改变。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                    preview.templates.forEach { template ->
                        Column(
                            Modifier.fillMaxWidth().testTag("preview-template-${template.sourceId}"),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text("${template.name} · ${template.color}", fontWeight = FontWeight.Bold)
                            if (template.existingTemplateId != null) {
                                Text(
                                    "本机已有同名模板，请选择覆盖或跳过（默认跳过）。",
                                    color = colors.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LiquidGlassFilterChip(
                                        selected = overwrite[template.sourceId] == true,
                                        onClick = { overwrite[template.sourceId] = true },
                                        label = "覆盖",
                                        modifier = Modifier.testTag("overwrite-template-${template.sourceId}")
                                    )
                                    LiquidGlassFilterChip(
                                        selected = overwrite[template.sourceId] != true,
                                        onClick = { overwrite[template.sourceId] = false },
                                        label = "跳过",
                                        modifier = Modifier.testTag("skip-template-${template.sourceId}")
                                    )
                                }
                            }
                            template.actions.forEach { action ->
                                val status = when (action.match) {
                                    TemplateActionMatch.BY_ID -> "匹配已有动作"
                                    TemplateActionMatch.BY_NAME -> "按同名匹配"
                                    TemplateActionMatch.UNKNOWN -> when (val decision = decisions[action.actionId]) {
                                        TemplateActionDecision.Create -> "确认新建"
                                        is TemplateActionDecision.MapTo -> "映射到 ${selectedActionName(decision.actionId)}"
                                        null -> "未知动作，需处理"
                                    }
                                }
                                Text(
                                    "• ${action.name} × ${action.targetSets} 组 · $status",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (action.match == TemplateActionMatch.UNKNOWN && action.actionId !in decisions) {
                                        colors.error
                                    } else {
                                        colors.onSurfaceVariant
                                    }
                                )
                            }
                        }
                    }
                    if (preview.unknownActions.isNotEmpty()) {
                        Spacer(Modifier.height(2.dp))
                        Text("未知动作处理", fontWeight = FontWeight.Bold)
                        Text(
                            "可映射到本机已有动作，或明确确认新建。被跳过同名模板引用的动作不写入；映射不能让同一模板出现重复动作。",
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                        preview.unknownActions.forEach { action ->
                            val decision = decisions[action.id]
                            Column(
                                Modifier.fillMaxWidth().testTag("unknown-action-${action.id}"),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(action.name, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "负重语义：${action.bodyweightMode}" +
                                        action.resolvedMode.capsule.takeIf { it.isNotEmpty() }?.let { " · $it" }.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = colors.onSurfaceVariant
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    LiquidGlassFilterChip(
                                        selected = decision == TemplateActionDecision.Create,
                                        onClick = { decisions[action.id] = TemplateActionDecision.Create },
                                        label = "确认新建",
                                        modifier = Modifier.testTag("create-action-${action.id}")
                                    )
                                    val mappedName = (decision as? TemplateActionDecision.MapTo)?.let {
                                        selectedActionName(it.actionId)
                                    }
                                    LiquidGlassFilterChip(
                                        selected = decision is TemplateActionDecision.MapTo,
                                        onClick = { mappingAction = action },
                                        label = mappedName?.let { "映射到 $it" } ?: "映射到现有动作",
                                        modifier = Modifier.testTag("map-action-${action.id}")
                                    )
                                }
                            }
                        }
                    }
                    if (errors.isNotEmpty()) {
                        Text(
                            "请先处理：${errors.first()}",
                            color = colors.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        "确认后只有模板与所选动作在一个事务中写入；取消、校验失败、映射错误或数据库失败都不会改动本地模板与训练历史。",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LiquidGlassButton(
                        text = "取消",
                        onClick = vm::cancelTemplateExchange,
                        modifier = Modifier.weight(1f).testTag("cancel-template-import")
                    )
                    LiquidGlassButton(
                        text = "确认导入",
                        onClick = { vm.confirmTemplateExchange(request) },
                        enabled = errors.isEmpty() && !busy,
                        tint = colors.primary,
                        modifier = Modifier.weight(1f).testTag("confirm-template-import")
                    )
                }
            }
        } else {
            val choices = preview.localActions
                .filter { it.deletedAt == null && !it.archived }
                .sortedWith(compareBy({ it.name }, { it.id }))
            Column(
                Modifier
                    .fillMaxWidth()
                    .testTag("template-import-dialog")
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("映射“${currentMapping.name}”", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text(
                    "选择本机已有动作。映射不会改写该动作的训练历史。",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
                Column(
                    Modifier
                        .fillMaxWidth()
                        .heightIn(max = 340.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (choices.isEmpty()) Text("本机没有可映射的动作，请返回并选择“确认新建”。")
                    choices.forEach { action ->
                        Column(
                            Modifier
                                .fillMaxWidth()
                                .testTag("map-to-${action.id}")
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    decisions[currentMapping.id] = TemplateActionDecision.MapTo(action.id)
                                    mappingAction = null
                                }
                                .padding(horizontal = 10.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(action.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                action.categories.replace('|', '·').ifBlank { "未分类" },
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant
                            )
                        }
                    }
                }
                GlassBackButton(
                    onClick = { mappingAction = null },
                    modifier = Modifier.testTag("mapping-back")
                )
            }
        }
    }
}
