package com.fitnote.app.ui

import com.fitnote.app.ui.components.GlassAlertV4
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.ui.semantics.Role
import com.fitnote.app.ui.components.LiquidGlassFilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import com.fitnote.app.ui.components.FitRadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fitnote.app.FitNoteViewModel
import com.fitnote.app.trainingtext.MAX_TRAINING_TEXT_CHARS
import com.fitnote.app.trainingtext.TrainingTextActionDecision
import com.fitnote.app.trainingtext.TrainingTextActionPreview
import com.fitnote.app.trainingtext.TrainingTextImportRequest
import com.fitnote.app.trainingtext.TrainingTextMatch

@Composable
fun TrainingTextImportDialog(
    vm: FitNoteViewModel,
    date: String,
    onDismiss: () -> Unit
) {
    val preview by vm.pendingTrainingText.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current
    var input by remember(date) { mutableStateOf("") }
    var submitted by remember(date) { mutableStateOf(false) }
    val token = preview?.token
    val selectedExisting = remember(token) {
        mutableStateMapOf<String, String>().apply {
            preview?.actions?.forEach { action ->
                action.recommendedActionId?.let { put(action.key, it) }
            }
        }
    }
    val creatingNew = remember(token) {
        mutableStateMapOf<String, Boolean>().apply {
            preview?.actions?.forEach { action ->
                put(action.key, action.match == TrainingTextMatch.NEW)
            }
        }
    }
    val newNames = remember(token) {
        mutableStateMapOf<String, String>().apply {
            preview?.actions?.forEach { put(it.key, it.sourceName) }
        }
    }
    val newCategories = remember(token) { mutableStateMapOf<String, String>() }
    val newConfirmed = remember(token) { mutableStateMapOf<String, Boolean>() }

    LaunchedEffect(token) {
        if (submitted && token == null) onDismiss()
    }

    fun resolved(action: TrainingTextActionPreview): Boolean =
        if (creatingNew[action.key] == true) {
            newConfirmed[action.key] == true &&
                newNames[action.key].orEmpty().isNotBlank() &&
                categories.any { it.id == newCategories[action.key] }
        } else {
            selectedExisting[action.key]?.let { id -> action.candidates.any { it.actionId == id } } == true
        }

    fun closeWithoutImport() {
        vm.cancelTrainingTextImport()
        onDismiss()
    }

    GlassAlertV4(
        onDismissRequest = { if (!busy) closeWithoutImport() },
        title = { Text("导入训练文本") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 560.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "支持原版自由文本与简洁格式。先解析预览；确认前不会写入训练事实。",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = input,
                    onValueChange = {
                        input = it
                        submitted = false
                        if (preview != null) vm.cancelTrainingTextImport()
                    },
                    modifier = Modifier.fillMaxWidth().testTag("training-text-input"),
                    label = { Text("粘贴当天训练文本") },
                    minLines = 5,
                    maxLines = 10,
                    enabled = !busy
                )
                if (input.length > MAX_TRAINING_TEXT_CHARS) {
                    Text(
                        "训练文本超过 $MAX_TRAINING_TEXT_CHARS 字符限制，请缩短后再解析。",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.testTag("training-text-too-large")
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            val pasted = clipboard.getText()?.text.orEmpty()
                            input = pasted
                            submitted = false
                            if (preview != null) vm.cancelTrainingTextImport()
                        },
                        enabled = !busy,
                        modifier = Modifier.testTag("training-text-paste")
                    ) { Text("粘贴") }
                    TextButton(
                        onClick = {
                            submitted = false
                            vm.previewTrainingText(date, input)
                        },
                        enabled = input.isNotBlank() && input.length <= MAX_TRAINING_TEXT_CHARS && !busy,
                        modifier = Modifier.testTag("training-text-preview-action")
                    ) { Text("解析预览") }
                }

                preview?.let { current ->
                    if (current.issues.isNotEmpty()) {
                        Text(
                            "这份文本有无法识别的内容，整份不会写入。请修正后重新解析。",
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.SemiBold
                        )
                        current.issues.forEach { issue ->
                            Text(
                                (if (issue.line > 0) "第 ${issue.line} 行：" else "") + issue.message,
                                color = MaterialTheme.colorScheme.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                    if (current.actions.isNotEmpty()) {
                        Text(
                            "预览 · ${current.actions.sumOf { it.sets.size }} 组",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    current.actions.forEach { action ->
                        Column(
                            modifier = Modifier.fillMaxWidth().testTag("training-text-preview-${action.key}"),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(action.sourceName, fontWeight = FontWeight.Bold)
                            Text(
                                action.sets.joinToString("；") { set ->
                                    val stages = set.stages.joinToString(" + ") {
                                        "${it.reps}次 × ${formatNumber(it.weightKg)}kg"
                                    }
                                    if (set.type.label == "普通") stages else "${set.type.label} $stages"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            val matchLabel = when (action.match) {
                                TrainingTextMatch.EXACT -> "匹配现有动作"
                                TrainingTextMatch.FUZZY -> "模糊匹配候选"
                                TrainingTextMatch.AMBIGUOUS -> "有多个候选，请选择"
                                TrainingTextMatch.NEW -> "动作库中没有匹配"
                            }
                            Text(matchLabel, color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.labelLarge)
                            action.candidates.forEach { candidate ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FitRadioButton(
                                        selected = creatingNew[action.key] != true &&
                                            selectedExisting[action.key] == candidate.actionId,
                                        onClick = {
                                            creatingNew[action.key] = false
                                            selectedExisting[action.key] = candidate.actionId
                                        },
                                        enabled = !busy
                                    )
                                    Text(
                                        candidate.name +
                                            candidate.categoryName.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty()
                                    )
                                }
                            }
                            if (action.candidates.isNotEmpty()) {
                                TextButton(
                                    onClick = { creatingNew[action.key] = true },
                                    enabled = !busy,
                                    modifier = Modifier.testTag("training-text-create-${action.key}")
                                ) { Text("都不是，确认新建动作") }
                            }
                            if (creatingNew[action.key] == true) {
                                OutlinedTextField(
                                    value = newNames[action.key].orEmpty(),
                                    onValueChange = {
                                        newNames[action.key] = it
                                        newConfirmed[action.key] = false
                                    },
                                    label = { Text("新动作名称") },
                                    singleLine = true,
                                    enabled = !busy,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Text("选择动作分类", style = MaterialTheme.typography.labelLarge)
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    categories.forEach { category ->
                                        LiquidGlassFilterChip(
                                            selected = newCategories[action.key] == category.id,
                                            onClick = {
                                                newCategories[action.key] = category.id
                                                newConfirmed[action.key] = false
                                            },
                                            label = category.name,
                                            enabled = !busy,
                                            role = Role.RadioButton
                                        )
                                    }
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    FitCheckbox(
                                        checked = newConfirmed[action.key] == true,
                                        onCheckedChange = { newConfirmed[action.key] = it },
                                        enabled = !busy &&
                                            newNames[action.key].orEmpty().isNotBlank() &&
                                            newCategories[action.key] != null
                                    )
                                    Text("已确认新动作名称和分类")
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val current = preview ?: return@TextButton
                    val decisions = current.actions.mapNotNull { action ->
                        val decision = if (creatingNew[action.key] == true) {
                            TrainingTextActionDecision.Create(
                                newNames[action.key].orEmpty().trim(),
                                newCategories[action.key].orEmpty()
                            )
                        } else {
                            selectedExisting[action.key]?.let(TrainingTextActionDecision::Existing)
                        }
                        decision?.let { action.key to it }
                    }.toMap()
                    submitted = true
                    vm.confirmTrainingTextImport(TrainingTextImportRequest(decisions))
                },
                enabled = preview?.canConfirm == true &&
                    preview?.actions?.all(::resolved) == true && !busy,
                modifier = Modifier.testTag("training-text-confirm")
            ) { Text("确认导入") }
        },
        dismissButton = {
            TextButton(onClick = ::closeWithoutImport, enabled = !busy) { Text("取消") }
        }
    )
}
