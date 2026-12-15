package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind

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

data class CloudBackupUiState(
    val serverUrl: String = "",
    val upload: CloudUploadState = CloudUploadState.Idle,
    val list: CloudListState = CloudListState.SignedOut,
    val query: String = "",
    val message: String? = null
)
