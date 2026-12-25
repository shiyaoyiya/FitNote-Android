package com.fitnote.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

/**
 * 私链分享弹层：顶部只读内容预览 + 主按钮「复制链接」+ 次要入口「复制文本（离线分享）」，
 * 底部提供「失效链接 / 重新生成」。关闭统一放右上角圆形 ×（符合 FitNote 弹窗约定）。
 */
@Composable
fun PrivateShareSheet(
    kindLabel: String,
    name: String,
    meta: String,
    shareCode: String,
    shareUrl: String,
    busy: Boolean,
    onCopyLink: () -> Unit,
    onCopyText: () -> Unit,
    onRevoke: () -> Unit,
    onRegenerate: () -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    GlassDialog(visible = true, onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().padding(18.dp).testTag("private-share-sheet"),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text("分享给你朋友", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    Text(
                        "链接立即可用，仅凭链接查看，不会出现在广场",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Box(
                    Modifier
                        .size(32.dp)
                        .background(colors.surfaceVariant.copy(alpha = 0.55f), CircleShape)
                        .clickable(enabled = !busy, onClick = onDismiss)
                        .testTag("private-share-close"),
                    contentAlignment = Alignment.Center
                ) {
                    Text("×", style = MaterialTheme.typography.titleMedium, color = colors.onSurfaceVariant)
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(colors.surfaceVariant.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("将分享的$kindLabel", style = MaterialTheme.typography.labelSmall, color = colors.onSurfaceVariant)
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                if (meta.isNotBlank()) {
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = colors.onSurfaceVariant)
                }
                Spacer(Modifier.size(4.dp))
                Text("分享码 $shareCode", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                Text(
                    shareUrl,
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.onSurfaceVariant,
                    maxLines = 2
                )
            }

            LiquidGlassButton(
                text = if (busy) "处理中…" else "复制链接",
                onClick = onCopyLink,
                enabled = !busy,
                tint = colors.primary,
                modifier = Modifier.fillMaxWidth().testTag("private-share-copy-link")
            )
            LiquidGlassButton(
                text = "复制文本（离线分享）",
                onClick = onCopyText,
                enabled = !busy,
                compact = true,
                modifier = Modifier.fillMaxWidth().testTag("private-share-copy-text")
            )

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiquidGlassButton(
                    text = "失效链接",
                    onClick = onRevoke,
                    enabled = !busy,
                    tint = colors.error,
                    compact = true,
                    modifier = Modifier.weight(1f).testTag("private-share-revoke")
                )
                LiquidGlassButton(
                    text = "重新生成",
                    onClick = onRegenerate,
                    enabled = !busy,
                    compact = true,
                    modifier = Modifier.weight(1f).testTag("private-share-regen")
                )
            }
        }
    }
}