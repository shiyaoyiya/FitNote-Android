package com.fitnote.app.notifications

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.announcements.AnnouncementApi
import com.fitnote.app.announcements.AnnouncementCategory
import com.fitnote.app.announcements.HttpAnnouncementApi
import com.fitnote.app.cloudbackup.CloudBackupApi
import com.fitnote.app.cloudbackup.HttpCloudBackupApi
import com.fitnote.app.community.HttpTemplateSharingApi
import com.fitnote.app.community.TemplateSharingApi
import com.fitnote.app.feedback.FeedbackApi
import com.fitnote.app.feedback.HttpFeedbackApi

class AndroidNotificationTargetResolver(
    private val templates: TemplateSharingApi = HttpTemplateSharingApi(),
    private val feedback: FeedbackApi = HttpFeedbackApi(),
    private val announcements: AnnouncementApi = HttpAnnouncementApi(),
    private val backups: CloudBackupApi = HttpCloudBackupApi(),
    private val pageSize: Int = 20,
    private val timeoutMillis: Int = 10_000
) : NotificationTargetResolver {
    private sealed interface Lookup {
        data object Found : Lookup
        data class Missing(val message: String) : Lookup
        data class Failed(val kind: ApiFailureKind, val message: String) : Lookup
    }

    override suspend fun resolve(
        serverUrl: String,
        accessToken: String,
        target: NotificationTarget
    ): TargetResolution = when (target) {
        NotificationTarget.InboxFallback -> TargetResolution.Available(target)
        is NotificationTarget.TemplateShare -> lookup(
            target.recordId,
            target.label.orEmpty(),
            "关联的分享模板已删除或不在当前账号下"
        ) { page ->
            when (
                val result = templates.mine(
                    serverUrl,
                    accessToken,
                    page,
                    pageSize,
                    target.label.orEmpty(),
                    timeoutMillis
                )
            ) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> ApiResult.Success(
                    result.value.total to result.value.records.map { it.id }
                )
            }
        }.map(target)
        is NotificationTarget.Feedback -> lookup(
            target.feedbackId,
            "",
            "关联反馈不存在或已删除"
        ) { page ->
            when (val result = feedback.mine(serverUrl, accessToken, page, pageSize, timeoutMillis)) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> ApiResult.Success(
                    result.value.total to result.value.items.map { it.id }
                )
            }
        }.map(target)
        is NotificationTarget.Announcement -> lookup(
            target.announcementId,
            "",
            "公告不存在或已下架"
        ) { page ->
            when (
                val result = announcements.list(
                    serverUrl,
                    page,
                    pageSize,
                    AnnouncementCategory.ALL,
                    timeoutMillis
                )
            ) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> ApiResult.Success(
                    result.value.total to result.value.records.map { it.id }
                )
            }
        }.map(target)
        is NotificationTarget.CloudBackup -> lookup(
            target.backupId,
            target.label.orEmpty(),
            "云端备份记录已删除或不存在"
        ) { page ->
            when (
                val result = backups.list(
                    serverUrl,
                    accessToken,
                    page,
                    pageSize,
                    target.label.orEmpty(),
                    timeoutMillis
                )
            ) {
                is ApiResult.Failure -> result
                is ApiResult.Success -> ApiResult.Success(
                    result.value.total.toLong() to result.value.records.mapNotNull { it.id }
                )
            }
        }.map(target)
    }

    private suspend fun lookup(
        requestedId: Long,
        @Suppress("UNUSED_PARAMETER") hint: String,
        missingMessage: String,
        loadPage: suspend (Int) -> ApiResult<Pair<Long, List<Long>>>
    ): Lookup {
        if (requestedId <= 0L) return Lookup.Missing(missingMessage)
        var page = 1
        var rawCount = 0
        while (page <= MAX_PAGES) {
            when (val result = loadPage(page)) {
                is ApiResult.Failure -> return Lookup.Failed(result.kind, result.message)
                is ApiResult.Success -> {
                    val (total, rows) = result.value
                    if (requestedId in rows) return Lookup.Found
                    rawCount += rows.size
                    if (rows.isEmpty() || rawCount.toLong() >= total) {
                        return Lookup.Missing(missingMessage)
                    }
                }
            }
            page++
        }
        return Lookup.Failed(
            ApiFailureKind.INVALID_RESPONSE,
            "关联记录过多，无法完成目标核对，通知保持原状态"
        )
    }

    private fun Lookup.map(target: NotificationTarget): TargetResolution = when (this) {
        Lookup.Found -> TargetResolution.Available(target)
        is Lookup.Missing -> TargetResolution.Missing(message)
        is Lookup.Failed -> TargetResolution.Failed(kind, message)
    }

    private companion object {
        const val MAX_PAGES = 100
    }
}
