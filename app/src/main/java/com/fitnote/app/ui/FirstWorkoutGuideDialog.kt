package com.fitnote.app.ui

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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import com.fitnote.app.ui.components.FitCheckbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.DialogCloseIcon
import com.fitnote.app.ui.components.LiquidGlassButton

/**
 * 第一次打开软件时的「5 步开始第一次训练」弹窗。
 * 内容与「阅读说明」页共用 [quickStartSteps]，这里只展示每步的一行简化说明。
 */
@Composable
internal fun FirstWorkoutGuideDialogContent(
    dontShowAgain: Boolean,
    onDontShowAgainChange: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(20.dp)
            .testTag("first-workout-guide-dialog"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 标题行：标题 + 副标题 + 右上角 × 关闭（沿用原「知道了」按钮的 testTag），底部不再保留文字按钮。
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    "5 步开始第一次训练",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    "照着做一遍，第一次训练就完成了",
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant
                )
            }
            DialogCloseIcon(onClick = onDismiss, modifier = Modifier.testTag("first-workout-guide-ok"))
        }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            quickStartSteps.forEachIndexed { index, step ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(11.dp))
                            .background(colors.primary.copy(alpha = 0.12f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            painterResource(step.iconRes),
                            contentDescription = null,
                            tint = colors.primary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${index + 1}. ${step.title}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            step.shortBody,
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.onSurfaceVariant
                        )
                    }
                }
            }
        }
        HorizontalDivider(color = colors.primary.copy(alpha = 0.18f))
        Row(
            Modifier
                .clip(RoundedCornerShape(12.dp))
                .clickable { onDontShowAgainChange(!dontShowAgain) }
                .padding(horizontal = 2.dp, vertical = 2.dp)
                .testTag("first-workout-guide-never-row"),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            FitCheckbox(
                checked = dontShowAgain,
                onCheckedChange = onDontShowAgainChange,
                modifier = Modifier.testTag("first-workout-guide-never")
            )
            Text(
                "不再提示",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onSurfaceVariant
            )
        }
    }
}