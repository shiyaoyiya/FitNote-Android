package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.domain.BackupSummary

data class CloudBackupRecord(
    val id: Long?,
    val fileName: String,
    val fileSize: Long,
    val backupType: Int?,
    val version: String?,
    val totalDays: Int,
    val totalTemplates: Int,
    val totalActions: Int,
    val totalVolumeKg: Double?,
    val remark: String?,
    val createTime: String,
    val createTimeMillis: Long?
)

/** 自动备份上传时使用的文件名前缀与备注，用于在云端列表里识别并打「自动」标签。 */
const val AUTO_BACKUP_CLOUD_FILE_PREFIX = "fitnote-auto"
const val AUTO_BACKUP_CLOUD_NOTE = "自动备份"
/** 旧版本自动备份写入的备注（新版本改为「自动备份」，旧记录仍要能识别）。 */
const val AUTO_BACKUP_CLOUD_NOTE_LEGACY = "每日自动备份"

/** 云端记录是否来自自动备份（旧记录只有备注能识别时也兼容）。 */
fun isAutoBackupCloudRecord(record: CloudBackupRecord): Boolean {
    val fileName = record.fileName.trim().lowercase()
    if (fileName.startsWith(AUTO_BACKUP_CLOUD_FILE_PREFIX)) return true
    val remark = record.remark?.trim()
    return remark == AUTO_BACKUP_CLOUD_NOTE || remark == AUTO_BACKUP_CLOUD_NOTE_LEGACY
}

data class CloudBackupPage(
    val total: Int,
    val records: List<CloudBackupRecord>
)

sealed interface CloudUploadState {
    data object Idle : CloudUploadState
    data class Uploading(val progress: Int) : CloudUploadState
    data class Success(
        val record: CloudBackupRecord,
        val completedAtMillis: Long
    ) : CloudUploadState

    data class Failure(
        val message: String,
        val kind: ApiFailureKind,
        val canRetry: Boolean = true
    ) : CloudUploadState
}

sealed interface CloudListState {
    data object SignedOut : CloudListState
    data object Loading : CloudListState
    data object Empty : CloudListState

    data class Content(
        val records: List<CloudBackupRecord>,
        val page: Int,
        val pageSize: Int,
        val total: Int,
        val refreshing: Boolean = false
    ) : CloudListState {
        val totalPages: Int
            get() = if (total <= 0) 1 else (total + pageSize - 1) / pageSize
        val hasPrevious: Boolean
            get() = page > 1
        val hasNext: Boolean
            get() = page < totalPages
    }

    data class Offline(
        val message: String,
        val page: Int = 1,
        val pageSize: Int = 10,
        val query: String = ""
    ) : CloudListState

    data class Error(
        val message: String,
        val needsLogin: Boolean,
        val page: Int = 1,
        val pageSize: Int = 10,
        val query: String = ""
    ) : CloudListState
}

data class CloudBackupPreview(
    val version: String,
    val isFull: Boolean,
    val summary: BackupSummary
)

sealed interface CloudDownloadState {
    data object Idle : CloudDownloadState
    data class Downloading(
        val record: CloudBackupRecord,
        val progress: Int
    ) : CloudDownloadState

    data class Preview(
        val record: CloudBackupRecord,
        val preview: CloudBackupPreview
    ) : CloudDownloadState

    data class Restoring(
        val record: CloudBackupRecord,
        val preview: CloudBackupPreview,
        val overwrite: Boolean
    ) : CloudDownloadState

    data class Restored(
        val record: CloudBackupRecord,
        val preview: CloudBackupPreview,
        val overwrite: Boolean
    ) : CloudDownloadState

    data class Failure(
        val record: CloudBackupRecord,
        val message: String,
        val kind: ApiFailureKind,
        val canRetry: Boolean,
        val preview: CloudBackupPreview? = null,
        val overwrite: Boolean? = null
    ) : CloudDownloadState
}

sealed interface CloudDeleteState {
    data object Idle : CloudDeleteState
    data class Confirmation(val record: CloudBackupRecord) : CloudDeleteState
    data class Deleting(val record: CloudBackupRecord) : CloudDeleteState
    data class Success(val record: CloudBackupRecord) : CloudDeleteState
    data class Failure(
        val record: CloudBackupRecord,
        val message: String,
        val kind: ApiFailureKind,
        val canRetry: Boolean
    ) : CloudDeleteState
}

data class CloudBackupUiState(
    val serverUrl: String = "",
    val upload: CloudUploadState = CloudUploadState.Idle,
    val list: CloudListState = CloudListState.SignedOut,
    val query: String = "",
    val download: CloudDownloadState = CloudDownloadState.Idle,
    val delete: CloudDeleteState = CloudDeleteState.Idle,
    val message: String? = null
)
