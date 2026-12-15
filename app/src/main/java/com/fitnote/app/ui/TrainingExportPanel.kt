package com.fitnote.app.ui

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight

@Composable
internal fun TrainingExportPanel(
    busy: Boolean,
    onExportCsv: () -> Unit
) {
    Panel(Modifier.fillMaxWidth()) {
        Text(
            "训练数据导出",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "CSV 保留原版的日期、模板、动作、组数、总容量和总次数列，导出最近 90 天并附带 UTF-8 BOM，可用常见表格工具打开。",
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Button(
            onClick = onExportCsv,
            enabled = !busy,
            modifier = Modifier.testTag("training-csv-export")
        ) {
            Text("导出最近 90 天 CSV")
        }
        Text(
            "单日文本请在日历中打开具体训练日，使用“复制训练文本”；内容按当天动作顺序保留有效组与复杂组阶段。",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
