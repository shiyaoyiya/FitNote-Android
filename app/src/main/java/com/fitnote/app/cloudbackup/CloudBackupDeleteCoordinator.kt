package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicLong

internal data class CloudCredential(
    val serverUrl: String,
    val session: AccountSession
)

/** Owns confirmation, request ordering and retry semantics for remote backup deletion. */
internal class CloudBackupDeleteCoordinator(
    private val api: CloudBackupApi,
    private val state: MutableStateFlow<CloudBackupUiState>,
    private val credential: () -> CloudCredential?,
    private val generation: () -> Long,
    private val timeoutMillis: Int,
    private val expireCredential: suspend (CloudCredential, Long) -> Unit,
    private val reloadPage: suspend (Int, String) -> Unit,
    private val failureMessage: (ApiResult.Failure) -> String,
    private val isMissingTarget: (ApiResult.Failure) -> Boolean
) {
    private val requestId = AtomicLong()

    fun request(record: CloudBackupRecord) {
        if (state.value.delete is CloudDeleteState.Deleting) return
        state.update { it.copy(delete = CloudDeleteState.Confirmation(record)) }
    }

    fun cancel() {
        if (state.value.delete is CloudDeleteState.Deleting) return
        requestId.incrementAndGet()
        state.update { it.copy(delete = CloudDeleteState.Idle) }
    }

    fun invalidate() {
        requestId.incrementAndGet()
    }

    suspend fun confirm() {
        val confirmation = state.value.delete as? CloudDeleteState.Confirmation ?: return
        perform(confirmation.record)
    }

    suspend fun retry() {
        val failure = state.value.delete as? CloudDeleteState.Failure ?: return
        if (!failure.canRetry) return
        perform(failure.record)
    }

    private suspend fun perform(record: CloudBackupRecord) {
        val cred = credential()
        val expectedGeneration = generation()
        val expectedRequestId = requestId.incrementAndGet()
        if (cred == null) {
            state.update {
                it.copy(
                    delete = CloudDeleteState.Failure(
                        record,
                        "请先登录账号再删除云端备份；本地训练和本地备份未改变。",
                        ApiFailureKind.UNAUTHORIZED,
                        canRetry = false
                    )
                )
            }
            return
        }
        state.update { it.copy(delete = CloudDeleteState.Deleting(record)) }
        val result = try {
            api.delete(
                serverUrl = cred.serverUrl,
                accessToken = cred.session.accessToken,
                id = requireNotNull(record.id) { "云端备份记录缺少 id" },
                timeoutMillis = timeoutMillis
            )
        } catch (error: CancellationException) {
            if (isCurrent(cred, expectedGeneration, expectedRequestId)) {
                state.update {
                    if (it.delete is CloudDeleteState.Deleting) it.copy(delete = CloudDeleteState.Idle) else it
                }
            }
            throw error
        } catch (error: Throwable) {
            ApiResult.Failure(
                ApiFailureKind.SERVER,
                error.message?.takeIf { it.isNotBlank() } ?: "删除请求失败"
            )
        }
        if (!isCurrent(cred, expectedGeneration, expectedRequestId)) return
        when (result) {
            is ApiResult.Failure -> {
                state.update {
                    it.copy(
                        delete = CloudDeleteState.Failure(
                            record = record,
                            message = failureMessage(result),
                            kind = result.kind,
                            canRetry = result.kind != ApiFailureKind.UNAUTHORIZED && !isMissingTarget(result)
                        )
                    )
                }
                if (result.kind == ApiFailureKind.UNAUTHORIZED) expireCredential(cred, expectedGeneration)
            }

            is ApiResult.Success -> {
                var refreshPage = 1
                state.update { current ->
                    val content = current.list as? CloudListState.Content
                    val remaining = content?.records?.filterNot { it.id == record.id }
                    if (content != null && remaining != null) {
                        val updated = content.copy(
                            records = remaining,
                            total = (content.total - 1).coerceAtLeast(remaining.size)
                        )
                        refreshPage = if (updated.records.isEmpty() && updated.page > 1) {
                            updated.page - 1
                        } else {
                            updated.page
                        }
                        current.copy(list = updated, delete = CloudDeleteState.Success(record))
                    } else {
                        current.copy(delete = CloudDeleteState.Success(record))
                    }
                }
                reloadPage(refreshPage, state.value.query)
            }
        }
    }

    private fun isCurrent(cred: CloudCredential, expectedGeneration: Long, expectedRequestId: Long): Boolean =
        credential() == cred &&
            generation() == expectedGeneration &&
            requestId.get() == expectedRequestId
}
