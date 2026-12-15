package com.fitnote.app.planexchange

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateEntity

@Composable
fun PlanExchangeDialog(
    plan: PlanEntity?,
    slots: List<PlanSlotEntity>,
    templates: List<TemplateEntity>,
    onDismiss: () -> Unit,
    onConfirm: (mode: String, length: Int, slots: List<Pair<Int, String>>) -> Unit
) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    val exported = remember(plan, slots, templates) { PlanTextCodec.export(plan, slots, templates) }
    var copied by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var previewText by remember { mutableStateOf<String?>(null) }
    val preview = remember(previewText, templates) {
        previewText?.let { PlanTextCodec.parse(it, templates) }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("交换分化计划文本") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("导出当前已保存计划", style = MaterialTheme.typography.titleSmall)
                exported.fold(
                    onSuccess = { text ->
                        SelectionContainer {
                            Text(
                                text,
                                fontFamily = FontFamily.Monospace,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.fillMaxWidth().testTag("plan-export-text")
                            )
                        }
                        Button(
                            onClick = {
                                clipboard.setPrimaryClip(ClipData.newPlainText("FitNote 分化计划", text))
                                copied = true
                            },
                            modifier = Modifier.testTag("plan-export-copy")
                        ) { Text(if (copied) "已复制" else "复制计划文本") }
                    },
                    onFailure = { Text(it.message ?: "没有可导出的计划") }
                )
                Text("粘贴另一个计划文本", style = MaterialTheme.typography.titleSmall)
                OutlinedTextField(
                    value = pasted,
                    onValueChange = {
                        pasted = it
                        previewText = null
                    },
                    modifier = Modifier.fillMaxWidth().testTag("plan-import-text"),
                    label = { Text("粘贴到此处") },
                    minLines = 3,
                    maxLines = 8
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = { previewText = pasted },
                        enabled = pasted.isNotBlank(),
                        modifier = Modifier.testTag("plan-import-preview")
                    ) { Text("解析预览") }
                }
                when (val result = preview) {
                    null -> Unit
                    is PlanImportResult.Invalid -> Text(
                        "无法导入：${result.message}。当前计划不会改变。",
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("plan-import-error")
                    )
                    is PlanImportResult.Ready -> {
                        Text(
                            "${if (result.mode == "weekly") "按周" else "循环"} · ${result.length} 天 · 尚待确认",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.testTag("plan-import-summary")
                        )
                        result.days.forEach { day ->
                            Text(
                                if (result.mode == "weekly") "周${"一二三四五六日"[day.dayIndex]}：${day.label}"
                                else "第 ${day.dayIndex + 1} 天：${day.label}",
                                modifier = Modifier.testTag("plan-import-day-${day.dayIndex}")
                            )
                        }
                        Text("只有点击“确认替换”才会修改计划；预览和取消都不会写入。")
                    }
                }
            }
        },
        confirmButton = {
            val ready = preview as? PlanImportResult.Ready
            Button(
                onClick = {
                    ready?.let { onConfirm(it.mode, it.length, it.slots) }
                },
                enabled = ready != null,
                modifier = Modifier.testTag("plan-import-confirm")
            ) { Text("确认替换") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.testTag("plan-exchange-close")) { Text("关闭") }
        }
    )
}
