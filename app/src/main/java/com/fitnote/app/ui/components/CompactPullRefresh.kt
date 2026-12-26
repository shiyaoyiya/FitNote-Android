package com.fitnote.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 广场下拉刷新的紧凑提示条：只有一个胶囊，随下拉距离淡入并给出「下拉刷新 / 松开立即刷新 / 正在刷新…」文案，
 * 不再显示容易看花的标准大圆环指示器。
 */
@Composable
fun CompactPullRefreshIndicator(
    state: PullToRefreshState,
    isRefreshing: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val fraction = state.distanceFraction.coerceIn(0f, 1f)
    val alpha = if (isRefreshing) 1f else (fraction / 0.12f).coerceIn(0f, 1f)
    val ready = isRefreshing || fraction >= 0.82f
    val label = when {
        isRefreshing -> "正在刷新…"
        ready -> "松开立即刷新"
        else -> "下拉刷新"
    }
    Row(
        modifier
            .graphicsLayer { this.alpha = alpha }
            .clip(RoundedCornerShape(percent = 50))
            .background(colors.surface.copy(alpha = 0.96f))
            .border(0.5.dp, colors.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(percent = 50))
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (isRefreshing) {
            CircularProgressIndicator(
                modifier = Modifier.size(14.dp),
                strokeWidth = 1.8.dp,
                color = colors.primary,
            )
        } else {
            Text(
                text = if (ready) "↑" else "↓",
                color = colors.primary,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
            )
        }
        Text(
            text = label,
            color = if (ready) colors.primary else colors.onSurfaceVariant,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}
