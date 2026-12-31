package com.fitnote.app.ui.components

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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * 文本分享弹层：离线文本预览（可选中）+ 一键复制。文本不经过服务器，对方粘贴到「导入模板」或
 * 「交换分化计划文本」即可导入。
 */
@Composable
fun TextShareSheet(
    kindLabel: String,
    name: String,
    meta: String,
    text: String,
    onCopy: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    var copied by remember { mutableStateOf(false) }
    GlassDialogV4(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp).testTag("text-share-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("文本分享", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "复制下面的文本发给好友，对方在 App 里粘贴导入",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("text-share-close"))
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text("将分享的$kindLabel", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(
                    name,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (meta.isNotBlank()) {
                    Text(
                        meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            SelectionContainer {
                Text(
                    text,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 240.dp)
                        .background(colors.surfaceVariant.copy(alpha = 0.35f), RoundedCornerShape(12.dp))
                        .verticalScroll(rememberScrollState())
                        .padding(10.dp)
                        .testTag("text-share-preview")
                )
            }

            LiquidGlassButton(
                text = if (copied) "已复制" else "复制文本",
                onClick = {
                    onCopy()
                    copied = true
                },
                tint = colors.primary,
                modifier = Modifier.fillMaxWidth().testTag("text-share-copy")
            )
        }
    }
}
