package com.fitnote.app.planexchange

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.PlanEntity
import com.fitnote.app.data.PlanSlotEntity
import com.fitnote.app.data.TemplateActionEntity
import com.fitnote.app.data.TemplateEntity
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.GlassDialogV4
import com.fitnote.app.ui.components.LiquidGlassButton

@Composable
fun PlanExchangeDialog(
    plan: PlanEntity?,
    slots: List<PlanSlotEntity>,
    templates: List<TemplateEntity>,
    actions: List<ActionEntity>,
    templateActions: List<TemplateActionEntity>,
    onDismiss: () -> Unit,
    onConfirm: (mode: String, length: Int, slots: List<Pair<Int, String>>) -> Unit
) {
    val clipboard = LocalContext.current.getSystemService(ClipboardManager::class.java)
    // 导出的计划文本是中文可读排版（逐天模板 + 动作 + 目标组数），末尾只有一行机器识别信息。
    val exported = remember(plan, slots, templates, actions, templateActions) {
        PlanTextCodec.export(plan, slots, templates, actions, templateActions)
    }
    var copied by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var previewText by remember { mutableStateOf<String?>(null) }
    val preview = remember(previewText, templates) {
        previewText?.let { PlanTextCodec.parse(it, templates) }
    }
    val readyPreview = preview as? PlanImportResult.Ready
    // 液态玻璃弹窗：标题 + 右上角 × 关闭（原 AlertDialog 的「关闭」文字按钮），底部只保留「确认替换」。
    GlassDialogV4(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .testTag("plan-exchange-dialog")
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "交换分化计划文本",
                    Modifier.weight(1f),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("plan-exchange-close"))
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 430.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("导出当前已保存计划", style = MaterialTheme.typography.titleSmall)
                Text(
                    "下面是中文可读的计划文本：标题、用法与逐天安排，末尾一行识别信息供导入匹配模板使用（请连同正文一起复制）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                exported.fold(
                    onSuccess = { text ->
                        SelectionContainer {
                            Text(
                                text,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.05f),
                                        RoundedCornerShape(12.dp)
                                    )
                                    .padding(10.dp)
                                    .testTag("plan-export-text")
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
                Text(
                    "粘贴对方发来的整段计划文本（新版中文排版或旧版 v1 JSON 都能识别），点「解析预览」确认逐天匹配结果。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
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
                        Text("只有点击“确认替换”才会修改计划；预览、关闭弹窗都不会写入。")
                    }
                }
            }
            LiquidGlassButton(
                text = "确认替换",
                onClick = {
                    readyPreview?.let { onConfirm(it.mode, it.length, it.slots) }
                },
                enabled = readyPreview != null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().testTag("plan-import-confirm")
            )
        }
    }
}
