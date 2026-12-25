package com.fitnote.app.notifications

import com.fitnote.app.account.ApiResult

enum class NotificationKind(val code: Int, val defaultLabel: String) {
    TEMPLATE_REJECTED(1, "模板审核驳回"),
    TEMPLATE_OFFLINE(2, "模板强制下架"),
    FEEDBACK_RESULT(3, "反馈处理结果"),
    BACKUP_DOWNLOADED(5, "云端备份下载"),
    PLAN_OFFLINE(6, "计划强制下架"),
    PLAN_REJECTED(7, "计划审核驳回"),
    SHARE_REPORTED_HIDDEN(8, "分享被举报隐藏"),
    SHARE_REVIEW_RESTORED(9, "分享复核恢复"),
    SHARE_APPROVED(10, "分享已上架"),
    UNKNOWN(-1, "系统消息");

    companion object {
        fun fromCode(code: Int?): NotificationKind =
            entries.firstOrNull { it != UNKNOWN && it.code == code } ?: UNKNOWN
    }
}

data class NotificationItem(
    val id: Long,
    val type: Int?,
    val kind: NotificationKind,
    val typeText: String,
    val title: String,
    val content: String,
    val relatedId: Long?,
    val relatedLabel: String?,
    val isRead: Boolean,
    val createTime: String
)

data class NotificationPage(
    val total: Long,
    val records: List<NotificationItem>
)

data class NotificationUnreadCounts(
    val total: Long
)

interface NotificationApi {
    suspend fun list(
        serverUrl: String,
        accessToken: String,
        page: Int,
        size: Int,
        timeoutMillis: Int
    ): ApiResult<NotificationPage>

    suspend fun unreadCounts(
        serverUrl: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<NotificationUnreadCounts>

    suspend fun markRead(
        serverUrl: String,
        accessToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit>

    suspend fun markAllRead(
        serverUrl: String,
        accessToken: String,
        timeoutMillis: Int
    ): ApiResult<Unit>
}
