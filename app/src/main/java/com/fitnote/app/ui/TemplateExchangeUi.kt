package com.fitnote.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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
import java.time.LocalDate

@Composable
fun TemplateExchangeSection(
    vm: FitNoteViewModel,
    activeTemplates: List<TemplateEntity>,
    selectedIds: MutableList<String>
) {
    val activeIds = activeTemplates.mapTo(mutableSetOf()) { it.id }
    val validSelected = selectedIds.filter { it in activeIds }.toSet()
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri?.let(vm::previewTemplateExchange)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        uri?.let { vm.exportTemplatesTo(it, validSelected) }
    }
    Panel(Modifier.fillMaxWidth()) {
        Text("模板 JSON 交换", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(
            "选择单个或一组模板导出为版本化 JSON。导入先预览；同名模板可覆盖或跳过，未知动作必须映射或确认新建。交换不改训练历史或源文件。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(
                onClick = { importLauncher.launch(arrayOf("application/json", "text/plain", "*/*")) },
                modifier = Modifier.weight(1f).testTag("import-template-json")
            ) { Text("导入模板 JSON") }
            Button(
                onClick = { exportLauncher.launch("fitnote-templates-${LocalDate.now()}.json") },
                enabled = validSelected.isNotEmpty(),
                modifier = Modifier.weight(1f).testTag("export-template-json")
            ) { Text("导出所选 (${validSelected.size})") }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(
                onClick = {
                    if (validSelected.size == activeIds.size) selectedIds.removeAll { it in activeIds }
                    else {
                        selectedIds.removeAll { it in activeIds }
                        selectedIds.addAll(activeTemplates.map { it.id })
                    }
                },
                enabled = activeTemplates.isNotEmpty(),
                modifier = Modifier.testTag("toggle-all-template-export")
            ) { Text(if (activeTemplates.isNotEmpty() && validSelected.size == activeIds.size) "取消全选" else "全选") }
            Text(
                if (validSelected.isEmpty()) "请勾选模板卡片左上角的选择框" else "已选择 ${validSelected.size} 个模板",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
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

    AlertDialog(
        modifier = Modifier.testTag("template-import-dialog"),
        onDismissRequest = vm::cancelTemplateExchange,
        title = { Text("预览模板 JSON") },
        text = {
            Column(
                Modifier.heightIn(max = 470.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text("识别到 ${preview.templates.size} 个模板。仅模板定义与所需动作会写入；已有训练日和训练历史不会改变。")
                preview.templates.forEach { template ->
                    Column(
                        Modifier.fillMaxWidth().testTag("preview-template-${template.sourceId}"),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            "${template.name} · ${template.color}",
                            fontWeight = FontWeight.Bold
                        )
                        if (template.existingTemplateId != null) {
                            Text(
                                "本机已有同名模板，请选择覆盖或跳过（默认跳过）。",
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = overwrite[template.sourceId] == true,
                                    onClick = { overwrite[template.sourceId] = true },
                                    label = { Text("覆盖") },
                                    modifier = Modifier.testTag("overwrite-template-${template.sourceId}")
                                )
                                FilterChip(
                                    selected = overwrite[template.sourceId] != true,
                                    onClick = { overwrite[template.sourceId] = false },
                                    label = { Text("跳过") },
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
                                    MaterialTheme.colorScheme.error
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
                if (preview.unknownActions.isNotEmpty()) {
                    Spacer(Modifier.height(4.dp))
                    Text("未知动作处理", fontWeight = FontWeight.Bold)
                    Text(
                        "可映射到本机已有动作，或明确确认新建。被跳过同名模板引用的动作不写入；映射不能让同一模板出现重复动作。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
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
                                    if (action.isUnilateral) " · 单侧" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = decision == TemplateActionDecision.Create,
                                    onClick = { decisions[action.id] = TemplateActionDecision.Create },
                                    label = { Text("确认新建") },
                                    modifier = Modifier.testTag("create-action-${action.id}")
                                )
                                val mappedName = (decision as? TemplateActionDecision.MapTo)?.let {
                                    selectedActionName(it.actionId)
                                }
                                FilterChip(
                                    selected = decision is TemplateActionDecision.MapTo,
                                    onClick = { mappingAction = action },
                                    label = { Text(mappedName?.let { "映射到 $it" } ?: "映射到现有动作") },
                                    modifier = Modifier.testTag("map-action-${action.id}")
                                )
                            }
                        }
                    }
                }
                if (errors.isNotEmpty()) {
                    Text(
                        "请先处理：${errors.first()}",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                Text(
                    "确认后只有模板与所选动作在一个事务中写入；取消、校验失败、映射错误或数据库失败都不会改动本地模板与训练历史。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { vm.confirmTemplateExchange(request) },
                enabled = errors.isEmpty() && !busy,
                modifier = Modifier.testTag("confirm-template-import")
            ) { Text("确认导入") }
        },
        dismissButton = {
            TextButton(
                onClick = vm::cancelTemplateExchange,
                modifier = Modifier.testTag("cancel-template-import")
            ) { Text("取消") }
        }
    )

    mappingAction?.let { unknown ->
        val choices = preview.localActions
            .filter { it.deletedAt == null && !it.archived }
            .sortedWith(compareBy({ it.name }, { it.id }))
        AlertDialog(
            onDismissRequest = { mappingAction = null },
            title = { Text("映射“${unknown.name}”") },
            text = {
                Column(
                    Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        "选择本机已有动作。映射不会改写该动作的训练历史。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    if (choices.isEmpty()) Text("本机没有可映射的动作，请关闭并选择“确认新建”。")
                    choices.forEach { action ->
                        Column(
                            Modifier.fillMaxWidth()
                                .testTag("map-to-${action.id}")
                                .clickable {
                                    decisions[unknown.id] = TemplateActionDecision.MapTo(action.id)
                                    mappingAction = null
                                }
                                .padding(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(action.name, fontWeight = FontWeight.SemiBold)
                            Text(
                                action.categories.replace('|', '·').ifBlank { "未分类" },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { mappingAction = null }) { Text("取消") } }
        )
    }
}
