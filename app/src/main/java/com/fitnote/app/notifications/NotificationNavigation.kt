package com.fitnote.app.notifications

import com.fitnote.app.account.ApiFailureKind

sealed interface NotificationTarget {
    data class TemplateShare(val recordId: Long, val label: String?) : NotificationTarget
    data class Feedback(val feedbackId: Long, val label: String?) : NotificationTarget
    data class Announcement(val announcementId: Long, val label: String?) : NotificationTarget
    data class CloudBackup(val backupId: Long, val label: String?) : NotificationTarget
    data object InboxFallback : NotificationTarget
}

sealed interface TargetResolution {
    data class Available(val target: NotificationTarget) : TargetResolution
    data class Missing(val message: String) : TargetResolution
    data class Failed(
        val kind: ApiFailureKind,
        val message: String
    ) : TargetResolution
}

fun interface NotificationTargetResolver {
    suspend fun resolve(
        serverUrl: String,
        accessToken: String,
        target: NotificationTarget
    ): TargetResolution
}

data class NotificationNavigation(
    val serial: Long,
    val target: NotificationTarget
)

object NotificationDestinations {
    fun plan(item: NotificationItem): NotificationTarget {
        val id = item.relatedId?.takeIf { it > 0L } ?: return NotificationTarget.InboxFallback
        return when (item.kind) {
            NotificationKind.TEMPLATE_REJECTED,
            NotificationKind.TEMPLATE_OFFLINE -> NotificationTarget.TemplateShare(id, item.relatedLabel)
            NotificationKind.FEEDBACK_RESULT -> NotificationTarget.Feedback(id, item.relatedLabel)
            NotificationKind.ANNOUNCEMENT -> NotificationTarget.Announcement(id, item.relatedLabel)
            NotificationKind.BACKUP_DOWNLOADED -> NotificationTarget.CloudBackup(id, item.relatedLabel)
            NotificationKind.UNKNOWN -> NotificationTarget.InboxFallback
        }
    }
}
