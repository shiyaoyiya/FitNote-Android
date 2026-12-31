package com.fitnote.app

import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fitnote.app.community.LocalShareTemplate
import com.fitnote.app.community.ShareField
import com.fitnote.app.community.ShareFormMode
import com.fitnote.app.community.SharedTemplateRecord
import com.fitnote.app.community.SharedTemplateStatus
import com.fitnote.app.community.TemplateShareForm
import com.fitnote.app.community.TemplateSharingScreen as SharingScreen
import com.fitnote.app.community.TemplateSharingUiState
import com.fitnote.app.community.TemplateTag
import com.fitnote.app.ui.theme.FitNoteTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DeviceTemplateSharingUiTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun signedOutPublishManagementExplainsLoginAndKeepsLocalModeUsable() {
        var login = 0
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                Host(
                    state = TemplateSharingUiState(
                        serverUrl = "https://fitnote.example",
                        signedIn = false
                    ),
                    actions = noops().copy(onLogin = { login += 1 })
                )
            }
        }

        compose.onNodeWithTag("sharing-login-prompt").assertIsDisplayed()
        compose.onNodeWithText("未登录时仍可照常训练", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("sharing-login-button").performClick()
        assertEquals(1, login)
    }

    @Test
    fun publishFormShowsCorrectableFieldsAndServerFailureWithoutClosing() {
        val state = mutableStateOf(
            TemplateSharingUiState(
                serverUrl = "https://fitnote.example",
                signedIn = true,
                localTemplates = listOf(
                    LocalShareTemplate("t1", "上肢推", "#378BFF", 2, 8, "{}")
                ),
                tags = listOf(TemplateTag(1, "胸部"), TemplateTag(2, "力量")),
                form = TemplateShareForm(
                    mode = ShareFormMode.PUBLISH,
                    recordId = null,
                    sourceTemplateId = "t1",
                    sourceName = "上肢推",
                    actionCount = 2,
                    totalSets = 8,
                    templateData = "{}",
                    name = "",
                    description = "太短但有效",
                    coverColor = "blue",
                    tagIds = emptyList(),
                    fieldErrors = mapOf(
                        ShareField.NAME to "名称必填",
                        ShareField.COVER_COLOR to "封面色需为 #RRGGBB"
                    ),
                    serverError = "服务器要求修正名称"
                )
            )
        )
        var submits = 0
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                Host(
                    state = state.value,
                    actions = noops().copy(
                        onSubmitForm = { submits += 1 },
                        onUpdateFields = { name, description, color, tags ->
                            val form = state.value.form!!
                            state.value = state.value.copy(
                                form = form.copy(
                                    name = name,
                                    description = description,
                                    coverColor = color,
                                    tagIds = tags,
                                    fieldErrors = form.fieldErrors - ShareField.NAME
                                )
                            )
                        }
                    )
                )
            }
        }

        compose.onNodeWithTag("sharing-form").assertIsDisplayed()
        compose.onNodeWithText("名称必填").assertIsDisplayed()
        compose.onNodeWithText("封面色需为 #RRGGBB").assertIsDisplayed()
        compose.onNodeWithText("服务器要求修正名称").assertIsDisplayed()
        compose.onNodeWithTag("sharing-name-input").performClick()
        compose.onNodeWithTag("sharing-form-submit").performClick()
        assertEquals(1, submits)

        state.value = state.value.copy(
            form = state.value.form!!.copy(
                name = "上肢推",
                fieldErrors = state.value.form!!.fieldErrors - ShareField.NAME
            )
        )
        compose.waitForIdle()
        compose.onNodeWithText("名称必填").assertDoesNotExist()
    }

    @Test
    fun approvalReasonsCopyEditAndOfflineUseTheSelectedShareOnly() {
        val approved = record(91, "已上架模板", SharedTemplateStatus.APPROVED)
        val rejected = record(
            92,
            "待修正模板",
            SharedTemplateStatus.REJECTED,
            reason = "动作说明不完整"
        )
        val state = mutableStateOf(
            TemplateSharingUiState(
                serverUrl = "https://fitnote.example",
                signedIn = true,
                shares = listOf(approved, rejected)
            )
        )
        var edited = 0L
        var offline = 0L
        compose.setContent {
            FitNoteTheme(darkTheme = false) {
                Host(
                    state = state.value,
                    actions = noops().copy(
                        onBeginEdit = { edited = it },
                        onRequestOffline = {
                            offline = it
                            state.value = state.value.copy(pendingOffline = approved)
                        },
                        onConfirmOffline = {
                            state.value = state.value.copy(
                                shares = state.value.shares.map {
                                    if (it.id == offline) {
                                        it.copy(status = SharedTemplateStatus.OFFLINE)
                                    } else it
                                },
                                pendingOffline = null
                            )
                        }
                    )
                )
            }
        }

        compose.onNodeWithTag("sharing-list").performScrollToNode(hasTestTag("sharing-record-91"))
        compose.onNodeWithTag("sharing-status-91").assertTextContains("已上架")
        // 只保留广场渠道：已上架主操作是「编辑」，下架收在卡片右下角的 ⋯ 更多菜单里（点完自动收起）。
        compose.onNodeWithTag("sharing-edit-91").performClick()
        assertEquals(91L, edited)
        compose.onNodeWithTag("sharing-more-91").performClick()
        compose.onNodeWithText("下架分享").performClick()
        assertEquals(91L, offline)
        compose.onNodeWithTag("sharing-offline-confirm").assertIsDisplayed().performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("sharing-status-91").assertTextContains("已下架")
        compose.onNodeWithTag("sharing-list").performScrollToNode(hasTestTag("sharing-reason-92"))
        compose.onNodeWithText("动作说明不完整", substring = true).assertIsDisplayed()
        compose.onNodeWithTag("sharing-resubmit-92").assertIsDisplayed()
    }

    private fun record(
        id: Long,
        name: String,
        status: SharedTemplateStatus,
        reason: String? = null
    ) = SharedTemplateRecord(
        id = id,
        name = name,
        description = "训练介绍",
        coverColor = "#378BFF",
        actionCount = 2,
        totalSets = 8,
        status = status,
        rejectReason = reason,
        auditTime = null,
        createTime = "2026-12-15T10:00:00",
        viewCount = 3,
        collectCount = 1,
        downloadCount = 2,
        tags = emptyList()
    )

    private fun noops(): SharingActions = SharingActions()
}

private data class SharingActions(
    val onBack: () -> Unit = {},
    val onLogin: () -> Unit = {},
    val onRefresh: () -> Unit = {},
    val onReload: () -> Unit = {},
    val onSearch: (String) -> Unit = {},
    val onLoadMore: () -> Unit = {},
    val onBeginPublish: (String) -> Unit = {},
    val onBeginEdit: (Long) -> Unit = {},
    val onUpdateFields: (String, String, String, List<Long>) -> Unit = { _, _, _, _ -> },
    val onCancelForm: () -> Unit = {},
    val onSubmitForm: () -> Unit = {},
    val onResubmit: (Long) -> Unit = {},
    val onRequestOffline: (Long) -> Unit = {},
    val onCancelOffline: () -> Unit = {},
    val onConfirmOffline: () -> Unit = {},
    val onOpenTextShare: (String) -> Unit = {},
    val onCopyTextShare: () -> Unit = {},
    val onDismissTextShare: () -> Unit = {},
    val onDismissMessage: () -> Unit = {}
)

@androidx.compose.runtime.Composable
private fun Host(state: TemplateSharingUiState, actions: SharingActions) {
    SharingScreen(
        state = state,
        onBack = actions.onBack,
        onLogin = actions.onLogin,
        onRefresh = actions.onRefresh,
        onReload = actions.onReload,
        onSearch = actions.onSearch,
        onLoadMore = actions.onLoadMore,
        onBeginPublish = actions.onBeginPublish,
        onBeginEdit = actions.onBeginEdit,
        onUpdateFields = actions.onUpdateFields,
        onCancelForm = actions.onCancelForm,
        onSubmitForm = actions.onSubmitForm,
        onResubmit = actions.onResubmit,
        onRequestOffline = actions.onRequestOffline,
        onCancelOffline = actions.onCancelOffline,
        onConfirmOffline = actions.onConfirmOffline,
        onCopyTextShare = actions.onCopyTextShare,
        onDismissMessage = actions.onDismissMessage,
        onOpenTextShare = actions.onOpenTextShare,
        onDismissTextShare = actions.onDismissTextShare
    )
}
