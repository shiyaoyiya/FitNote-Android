package com.fitnote.app.notifications

import com.fitnote.app.account.ApiResult

enum class NotificationKind(val code: Int, val defaultLabel: String) {
    TEMPLATE_REJECTED(1, "模板审核驳回"),
    TEMPLATE_OFFLINE(2, "模板强制下架"),
    FEEDBACK_RESULT(3, "反馈处理结果"),
    ANNOUNCEMENT(4, "系统公告"),
    BACKUP_DOWNLOADED(5, "云端备份下载"),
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
    val total: Long,
    val announcements: Long,
    val notifications: Long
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
