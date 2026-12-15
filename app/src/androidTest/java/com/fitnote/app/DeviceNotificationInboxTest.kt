package com.fitnote.app

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.SessionState
import com.fitnote.app.notifications.NotificationInboxScreen
import com.fitnote.app.notifications.NotificationInboxUiState
import com.fitnote.app.notifications.NotificationItem
import com.fitnote.app.notifications.NotificationKind
import com.fitnote.app.ui.theme.FitNoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceNotificationInboxTest {
    @get:Rule
    val compose = createComposeRule()

    private val signedIn = SessionState.Authenticated(
        AccountSession(
            serverUrl = "https://fitnote.example",
            accessToken = "token",
            refreshToken = "token",
            expiresAtMillis = Long.MAX_VALUE,
            user = AccountUser(id = "7", username = "tester")
        )
    )

    @Test
    fun signedOutInboxGuidesLoginWithoutOpeningAnyAccountData() {
        var login = 0
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                NotificationInboxScreen(
                    session = SessionState.SignedOut(),
                    state = NotificationInboxUiState(signedIn = false),
                    onBack = {},
                    onLogin = { login++ },
                    onRefresh = {},
                    onLoadMore = {},
                    onMarkAllRead = {},
                    onOpen = {},
                    onDismissDetail = {}
                )
            }
        }

        compose.onNodeWithTag("notification-login-guide").assertIsDisplayed()
        compose.onNodeWithText("未登录不影响本地训练", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("notification-login").performClick()
        assertEquals(1, login)
    }

    @Test
    fun inboxShowsUnreadStyleTypesTimePaginationAndReadAllAction() {
        val announcement = notification(43, NotificationKind.ANNOUNCEMENT, read = false)
        val backup = notification(42, NotificationKind.BACKUP_DOWNLOADED, read = true)
        var opened: NotificationItem? = null
        var readAll = 0
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                NotificationInboxScreen(
                    session = signedIn,
                    state = NotificationInboxUiState(
                        serverUrl = "https://fitnote.example",
                        signedIn = true,
                        items = listOf(announcement, backup),
                        total = 3,
                        unreadCount = 1,
                        hasMore = true
                    ),
                    onBack = {},
                    onLogin = {},
                    onRefresh = {},
                    onLoadMore = {},
                    onMarkAllRead = { readAll++ },
                    onOpen = { opened = it },
                    onDismissDetail = {}
                )
            }
        }

        compose.onNodeWithTag("notification-unread-summary")
            .assertTextContains("未读 1 条 · 共 3 条")
        compose.onNodeWithTag("notification-item-43").assertTextContains("未读", substring = true)
        compose.onNodeWithText("云端备份下载").assertIsDisplayed()
        assert(compose.onAllNodesWithText("2026-12-16 01:02").fetchSemanticsNodes().isNotEmpty())
        compose.onNodeWithTag("notification-read-all").performClick()
        assertEquals(1, readAll)
        compose.onNodeWithTag("notification-item-43").performClick()
        assertEquals(43L, opened?.id)
        compose.onNodeWithTag("notification-list")
            .performScrollToNode(hasTestTag("notification-load-more"))
        compose.onNodeWithTag("notification-load-more").assertIsDisplayed()
    }

    @Test
    fun missingTargetStaysInInboxDetailAndExplainsThatReadStateWasNotChanged() {
        val item = notification(51, NotificationKind.TEMPLATE_REJECTED, read = false)
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                NotificationInboxScreen(
                    session = signedIn,
                    state = NotificationInboxUiState(
                        signedIn = true,
                        items = listOf(item),
                        unreadCount = 1,
                        selected = item,
                        actionError = "关联的分享模板已删除或不在当前账号下"
                    ),
                    onBack = {},
                    onLogin = {},
                    onRefresh = {},
                    onLoadMore = {},
                    onMarkAllRead = {},
                    onOpen = {},
                    onDismissDetail = {}
                )
            }
        }

        compose.onNodeWithTag("notification-detail-title").assertIsDisplayed()
        compose.onNodeWithTag("notification-fallback-reason")
            .assertTextContains("已删除", substring = true)
        compose.onNodeWithText("目标不可用或读取失败时不会标记已读", substring = true)
            .assertIsDisplayed()
    }

    private fun notification(
        id: Long,
        kind: NotificationKind,
        read: Boolean
    ) = NotificationItem(
        id = id,
        type = kind.code,
        kind = kind,
        typeText = kind.defaultLabel,
        title = "通知$id",
        content = "服务端返回的内容$id",
        relatedId = id + 100,
        relatedLabel = "关联对象$id",
        isRead = read,
        createTime = "2026-12-16T01:02:03"
    )
}
