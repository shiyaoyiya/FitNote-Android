package com.fitnote.app.ui

import android.graphics.BitmapFactory
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.fitnote.app.R
import com.fitnote.app.account.AccountUiState
import com.fitnote.app.account.SessionState as AccountSessionState
import com.fitnote.app.backup.AutoBackupState
import com.fitnote.app.domain.ThemeSettings
import com.fitnote.app.ui.components.ContainerSourceShape
import com.fitnote.app.ui.components.GlassMorphDialog
import com.fitnote.app.ui.components.LocalGlassDialogStatic
import com.fitnote.app.ui.components.containerSource
import com.fitnote.app.ui.components.fitLiquidGlassSurface
import com.fitnote.app.ui.components.rememberContainerSource
import com.fitnote.app.ui.components.rememberSpringVerticalOverscrollEffect
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.onTapOrigin

/** 头像右上角未读小红点的统一颜色。 */
private val MeRedDotColor = Color(0xFFFF3B30)

/**
 * 五个主页面共用的顶栏右上角「我的」头像圆钮。
 * 未登录显示人形轮廓，已登录显示账号头像；有未读通知时右上角挂小红点。
 */
@Composable
fun MeHeaderButton(
    accountState: AccountUiState,
    hasRedDot: Boolean,
    onClick: (Rect) -> Unit,
    modifier: Modifier = Modifier
) {
    val authenticated = accountState.session as? AccountSessionState.Authenticated
    val colors = MaterialTheme.colorScheme
    // 每次点击现取「当前这个头像按钮」自己的窗口坐标：页面转场/其他页面的头不会覆盖这里，
    // 保证更多菜单的 V1 液滴始终从被点到的那个右上角头像吐出来。
    var buttonCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // 外层不做圆形裁切，只有内层玻璃圆钮 clip 到圆；小红点挂在外层右上角，避免外沿被圆裁掉。
    Box(modifier.size(44.dp).onGloballyPositioned { buttonCoords = it }) {
        Box(
            Modifier
                .matchParentSize()
                .fitLiquidGlassSurface(
                    shape = CircleShape,
                    blurRadius = 4.dp,
                    refractionHeight = 14.dp,
                    refractionAmount = 22.dp,
                    depthEffect = true,
                    chromaticAberration = true,
                    shadowRadius = 10.dp,
                    shadowOffsetY = 2.dp
                )
                .clip(CircleShape)
                .then(
                    if (authenticated != null) Modifier.border(1.2.dp, colors.primary.copy(alpha = .55f), CircleShape)
                    else Modifier
                )
                .clickable(role = Role.Button, onClick = {
                    onClick(buttonCoords?.boundsInWindow() ?: Rect.Zero)
                })
                .testTag("header-me")
                .semantics { contentDescription = "我的" },
            contentAlignment = Alignment.Center
        ) {
            if (authenticated != null) {
                val fallback = accountState.profile?.profile?.displayName
                    ?.takeIf { it.isNotBlank() }
                    ?: authenticated.session.user.nickname.ifBlank { authenticated.session.user.username }
                AccountAvatar(
                    bytes = accountState.profile?.avatarBytes,
                    fallbackText = fallback,
                    size = 40.dp,
                    modifier = Modifier.size(40.dp)
                )
            } else {
                Icon(
                    painter = painterResource(R.drawable.ic_person),
                    contentDescription = null,
                    tint = colors.primary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
        if (hasRedDot) {
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 1.dp, end = 1.dp)
                    .size(10.dp)
                    .background(MeRedDotColor, CircleShape)
                    .border(1.5.dp, colors.background, CircleShape)
                    .testTag("header-me-red-dot")
            )
        }
    }
}

/**
 * 五页通用的「我的」玻璃弹层：由原日历「更多」弹层合并原顶栏四个入口而来。
 * 通知未读时「我的通知」行右侧显示未读数。
 */
@Composable
fun MePanelDialog(
    accountState: AccountUiState,
    dark: Boolean,
    settings: ThemeSettings,
    autoBackupState: AutoBackupState,
    notificationUnreadCount: Long,
    sourceBounds: Rect,
    highlightedKey: String? = null,
    scrollState: androidx.compose.foundation.ScrollState = rememberScrollState(),
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit,
    onUpdateSettings: ((ThemeSettings) -> ThemeSettings) -> Unit,
    onOpenAutoBackup: (Rect) -> Unit,
    onCheckUpdate: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val accountShape = RoundedCornerShape(20.dp)
    val context = LocalContext.current
    val themeSwitcher = LocalThemeModeSwitcher.current
    var themeRowTapOrigin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    var autoBackupRowBounds by remember { mutableStateOf(Rect.Zero) }
    val sheetOverscrollEffect = rememberSpringVerticalOverscrollEffect()
    val accountSource = rememberContainerSource("account", ContainerSourceShape.Rounded(20.dp), colors.surface)
    // 合并四入口后条目变多，上限仍比内容矮一些，超出部分在弹窗内滚动。
    GlassMorphDialog(
        visible = true,
        sourceBounds = sourceBounds,
        onDismissRequest = onDismiss,
        maxWidth = 560.dp,
        maxHeightReduction = 300.dp,
        verticalMargin = 24.dp,
        contentPadding = 0.dp,
        panelCornerRadius = 30.dp,
        adaptiveMotion = true
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState, overscrollEffect = sheetOverscrollEffect)
                .padding(vertical = 10.dp)
                .testTag("calendar-more-menu-sheet")
        ) {
            // 账号卡片
            val authenticated = accountState.session as? AccountSessionState.Authenticated
            val displayName = accountState.profile?.profile?.displayName?.takeIf { it.isNotBlank() }
                ?: authenticated?.session?.user?.nickname?.takeIf { it.isNotBlank() }
                ?: authenticated?.session?.user?.username
            val subtitle = if (authenticated != null) {
                "云端已同步 · ID ${authenticated.session.user.id ?: "-"}"
            } else {
                "点击登录或连接云端账号"
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .containerSource(accountSource)
                    .fitLiquidGlassSurface(
                        shape = accountShape,
                        blurRadius = 3.dp,
                        refractionHeight = 14.dp,
                        refractionAmount = 22.dp,
                        surfaceColor = colors.primary.copy(
                            alpha = if (highlightedKey == "account") 0.22f else 0.08f
                        ),
                        shadowEnabled = false
                    )
                    .clip(accountShape)
                    .clickable {
                        accountSource.record()
                        onNavigate("account")
                    }
                    .padding(horizontal = 14.dp, vertical = 15.dp)
                    .testTag("menu-account-card"),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AccountAvatar(
                    bytes = if (authenticated != null) accountState.profile?.avatarBytes else null,
                    fallbackText = displayName.orEmpty(),
                    size = 48.dp,
                    modifier = Modifier.size(48.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        displayName?.takeIf { it.isNotBlank() } ?: "未登录",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.onSurface
                    )
                    Text(
                        subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
                Icon(
                    painter = painterResource(R.drawable.ic_chevron_right),
                    contentDescription = null,
                    tint = colors.onSurfaceVariant,
                    modifier = Modifier.size(22.dp)
                )
            }

            HorizontalDivider(
                Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                color = colors.primary.copy(alpha = 0.18f)
            )
            MenuSectionLabel("通知与反馈")
            MoreMenuRow(
                R.drawable.ic_reminder,
                "我的通知",
                if (notificationUnreadCount > 0) "未读 $notificationUnreadCount 条" else "驳回 / 下架",
                highlightTrailing = notificationUnreadCount > 0,
                testTag = "menu-row-notifications",
                containerKey = "notifications",
                highlighted = highlightedKey == "notifications"
            ) { onNavigate("notifications") }
            MoreMenuRow(
                R.drawable.ic_feedback,
                "反馈与建议",
                "提交 Issue",
                testTag = "menu-row-feedback",
                containerKey = "feedback",
                highlighted = highlightedKey == "feedback"
            ) { onNavigate("feedback") }

            MenuSectionLabel("身体数据")
            MoreMenuRow(
                R.drawable.ic_scale,
                "身体数据",
                "体重 / TDEE 记录",
                containerKey = "profile-body",
                highlighted = highlightedKey == "profile-body"
            ) { onNavigate("profile-body") }

            MenuSectionLabel("训练与计划")
            MoreMenuRow(
                R.drawable.ic_reminder,
                "每日训练提醒",
                "按分化计划提醒",
                testTag = "menu-row-reminders",
                containerKey = "reminders",
                highlighted = highlightedKey == "reminders"
            ) { onNavigate("reminders") }
            MoreMenuRow(
                R.drawable.ic_calendar,
                "分化计划",
                "按天数 / 按周安排",
                containerKey = "profile-plan",
                highlighted = highlightedKey == "profile-plan"
            ) { onNavigate("profile-plan") }
            MoreMenuRow(
                R.drawable.ic_tune,
                "训练偏好与设置",
                "休息 · 提示音 · 记录方式",
                containerKey = "profile-settings",
                highlighted = highlightedKey == "profile-settings"
            ) { onNavigate("profile-settings") }
            MoreMenuRow(
                R.drawable.ic_timer,
                "悬浮窗倒计时",
                "后台继续显示",
                containerKey = "profile-rest-overlay",
                highlighted = highlightedKey == "profile-rest-overlay"
            ) { onNavigate("profile-rest-overlay") }

            MenuSectionLabel("数据与备份")
            MoreMenuRow(
                R.drawable.ic_tab_backup,
                "自动备份",
                autoBackupMoreTrailing(autoBackupState),
                onBounds = { autoBackupRowBounds = it }
            ) { onOpenAutoBackup(autoBackupRowBounds) }

            MenuSectionLabel("显示与偏好")
            ThemeModeMenuRow(
                dark = dark,
                modifier = Modifier.onTapOrigin { themeRowTapOrigin = it },
                onClick = {
                    val target = if (dark) "light" else "dark"
                    val switcher = themeSwitcher
                    if (switcher != null) {
                        switcher.requestThemeMode(target, themeRowTapOrigin)
                    } else {
                        onUpdateSettings { it.copy(themeMode = target) }
                    }
                }
            )
            MoreMenuRow(
                R.drawable.ic_eye,
                if (settings.showTodayEntry) "隐藏快捷训练按钮" else "显示快捷训练按钮",
                null
            ) {
                onUpdateSettings {
                    val enabled = !it.showTodayEntry
                    it.copy(
                        showTodayEntry = enabled,
                        showQuickWeightEntry = if (enabled) it.showQuickWeightEntry else false
                    )
                }
            }
            MoreMenuRow(
                R.drawable.ic_book,
                "阅读说明 / 新手指引",
                null,
                containerKey = "guide",
                highlighted = highlightedKey == "guide"
            ) { onNavigate("guide") }

            // 仅调试包（.debug）显示：给调试包测试组件用，正式包不出现入口。
            if (!com.fitnote.app.update.UpdateCenter.isReleaseBuild(context)) {
                MenuSectionLabel("调试")
                MoreMenuRow(
                    R.drawable.ic_sparkle,
                    "组件调试",
                    "下拉菜单对照",
                    testTag = "menu-row-component-lab",
                    containerKey = "component-lab",
                    highlighted = highlightedKey == "component-lab"
                ) { onNavigate("component-lab") }
                MoreMenuRow(
                    R.drawable.ic_tune,
                    "UI 调试",
                    "视觉层级方案 Demo",
                    testTag = "menu-row-ui-hierarchy-lab",
                    containerKey = "ui-hierarchy-lab",
                    highlighted = highlightedKey == "ui-hierarchy-lab"
                ) { onNavigate("ui-hierarchy-lab") }
                MoreMenuRow(
                    R.drawable.ic_moon,
                    "深色可读性",
                    "深色模式对照 Demo",
                    testTag = "menu-row-dark-readability-lab",
                    containerKey = "dark-readability-lab",
                    highlighted = highlightedKey == "dark-readability-lab"
                ) { onNavigate("dark-readability-lab") }
                MoreMenuRow(
                    R.drawable.ic_sparkle,
                    "浅色高光",
                    "浅色模式高光对照 Demo",
                    testTag = "menu-row-light-highlight-lab",
                    containerKey = "light-highlight-lab",
                    highlighted = highlightedKey == "light-highlight-lab"
                ) { onNavigate("light-highlight-lab") }
            }

            HorizontalDivider(
                Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
                color = colors.primary.copy(alpha = 0.18f)
            )
            val versionLabel = remember { "v${com.fitnote.app.update.UpdateCenter.currentVersionName(context)}" }
            MoreMenuRow(R.drawable.ic_refresh, "检查更新", versionLabel, testTag = "menu-row-update") { onCheckUpdate() }
        }
    }
}

@Composable
private fun AccountAvatar(
    bytes: ByteArray?,
    fallbackText: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val bitmap = remember(bytes) {
        bytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
    }
    Box(
        modifier.clip(CircleShape),
        contentAlignment = Alignment.Center
    ) {
        when {
            bitmap != null -> Image(
                bitmap = bitmap.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )
            fallbackText.isNotBlank() -> Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = .22f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    fallbackText.trim().take(1).uppercase(),
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp
                )
            }
            else -> Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.primary.copy(alpha = .18f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_person),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(size * 0.62f)
                )
            }
        }
    }
}

@Composable
private fun MenuSectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = .8f),
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 4.dp)
    )
}

/** 「显示与偏好」里的深浅切换行：图标按当前要切到的目标主题在月亮/太阳之间短促交叉旋转切换。 */
@Composable
private fun ThemeModeMenuRow(
    dark: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val iconRotation by animateFloatAsState(
        targetValue = if (dark) 90f else 0f,
        animationSpec = tween(250),
        label = "themeRowIconRotation"
    )
    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(22.dp).graphicsLayer { rotationZ = iconRotation },
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = dark,
                transitionSpec = {
                    (fadeIn(tween(250)) + scaleIn(initialScale = 0.55f, animationSpec = tween(250))) togetherWith
                        (fadeOut(tween(250)) + scaleOut(targetScale = 0.55f, animationSpec = tween(250)))
                },
                label = "themeRowIcon"
            ) { isDark ->
                Icon(
                    painter = painterResource(if (isDark) R.drawable.ic_sun else R.drawable.ic_moon),
                    contentDescription = null,
                    tint = colors.onSurface.copy(alpha = .88f),
                    modifier = Modifier.size(22.dp)
                )
            }
        }
        Spacer(Modifier.width(14.dp))
        Text(
            if (dark) "切换浅色模式" else "切换深色模式",
            Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = colors.onSurface
        )
    }
}

@Composable
private fun MoreMenuRow(
    iconRes: Int,
    title: String,
    trailing: String?,
    highlightTrailing: Boolean = false,
    testTag: String? = null,
    containerKey: String? = null,
    highlighted: Boolean = false,
    onBounds: (Rect) -> Unit = {},
    onClick: () -> Unit
) {
    val colors = MaterialTheme.colorScheme
    val source = if (containerKey != null) {
        rememberContainerSource(containerKey, ContainerSourceShape.Rounded(14.dp), colors.surface)
    } else {
        null
    }
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp)
            .then(if (source != null) Modifier.containerSource(source) else Modifier)
            .clip(RoundedCornerShape(14.dp))
            .background(if (highlighted) colors.primary.copy(alpha = 0.22f) else Color.Transparent)
            .onGloballyPositioned { onBounds(it.boundsInWindow()) }
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .clickable {
                source?.record()
                onClick()
            }
            // 每行上下各收 2dp（10 行共 40dp），让弹窗真正变矮，而不是被行高撑满。
            .padding(horizontal = 12.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            painter = painterResource(iconRes),
            contentDescription = null,
            tint = colors.onSurface.copy(alpha = .88f),
            modifier = Modifier.size(22.dp)
        )
        Spacer(Modifier.width(14.dp))
        Row(
            Modifier.weight(1f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = colors.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            Text(
                trailing,
                style = MaterialTheme.typography.bodySmall,
                color = if (highlightTrailing) colors.primary else colors.onSurfaceVariant.copy(alpha = .75f),
                fontWeight = if (highlightTrailing) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.widthIn(max = 176.dp)
            )
        }
    }
}