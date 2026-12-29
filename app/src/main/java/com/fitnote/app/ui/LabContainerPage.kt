package com.fitnote.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.fitnote.app.ui.components.ContainerTransformPage
import com.fitnote.app.ui.components.GlassBackButton
import com.fitnote.app.ui.components.LocalContainerTransformBack

/** 调试页慢放倍率：由组件调试页滑杆写入，只有 lab/container/{key} 测试子页读取；业务页恒 1×。 */
object ContainerLabMotion {
    var scale by mutableFloatStateOf(1f)
}

/**
 * 组件调试页里「弹窗菜单行 → 页面」的弹窗状态挂在组件外：从调试页进入测试子页后调试页会离开组合，
 * 返回时由容器引擎在落回来源后调用恢复动作，把弹窗以「已打开、无进场动画」的状态直接恢复并高亮该行。
 */
object ContainerLabDialogState {
    var open by mutableStateOf(false)
    var instant by mutableStateOf(false)
    var highlightRow by mutableStateOf(false)
}

/**
 * 容器变换测试子页：所有五类入口（圆角卡片 / 胶囊 / 圆形按钮 / 弹窗菜单行 / 无来源）都进入同一条路由
 * `lab/container/{key}`，与业务页共用同一套 [ContainerTransformPage] 通用引擎。
 * 进入时被点击元素本身放大铺满成整页；预测性返回由根布局统一显示为 86% 圆角浮层，松手收回到来源。
 */
@Composable
fun LabContainerPage(sourceKey: String?, onBack: () -> Unit) {
    val colors = MaterialTheme.colorScheme
    ContainerTransformPage(
        sourceKey = sourceKey,
        onPopBack = onBack,
        modifier = Modifier.fillMaxSize().testTag("lab-container-page")
    ) {
        // 必须在 ContainerTransformPage 的 content 内部读取：LocalContainerTransformBack 由它内部提供，
        // 在外部读取拿到的是 null，会退化成直接出栈（返回没有收回动画）。
        val back = LocalContainerTransformBack.current ?: onBack
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 18.dp)
        ) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlassBackButton(
                    onClick = { back() },
                    modifier = Modifier.testTag("lab-container-back")
                )
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(
                        "容器变换测试页",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = colors.onBackground
                    )
                    Text(
                        "来源 key：${sourceKey ?: "无（占位方块 72dp）"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant,
                        modifier = Modifier.testTag("lab-container-source-label")
                    )
                }
            }
            Spacer(Modifier.height(18.dp))
            Text(
                "点击的元素本身就是容器：它跟着容器一起放大并逐渐淡出，整页内容从同一个矩形长出来，" +
                    "最后铺满全屏；背景同时逐渐压暗，不再额外套一张悬浮卡片。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackground
            )
            Spacer(Modifier.height(10.dp))
            Text(
                "返回方式都能原路收回同一来源：页内左上角返回按钮、系统返回键、从屏幕边缘侧滑的预测性返回" +
                    "（按住拖动时容器跟着手指收回，松手提交剩余进度，中途取消会回弹到整屏）。",
                style = MaterialTheme.typography.bodyMedium,
                color = colors.onBackground
            )
            Spacer(Modifier.height(16.dp))
            Text(
                "可滚动卡片（往下滚，再点返回或侧滑验证收回）",
                style = MaterialTheme.typography.labelLarge,
                color = colors.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            val cardColors = listOf(
                Color(0xFF651FFF),
                Color(0xFF00B0FF),
                Color(0xFF00C853),
                Color(0xFFFF6D00),
                Color(0xFFD500F9),
                Color(0xFF2979FF)
            )
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                cardColors.forEachIndexed { index, tint ->
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(112.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Brush.horizontalGradient(listOf(tint, tint.copy(alpha = 0.72f))))
                            .padding(16.dp),
                        contentAlignment = Alignment.CenterStart
                    ) {
                        Text(
                            "卡片 ${index + 1} · 容器变换测试内容",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White
                        )
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(colors.surfaceVariant.copy(alpha = 0.4f))
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}