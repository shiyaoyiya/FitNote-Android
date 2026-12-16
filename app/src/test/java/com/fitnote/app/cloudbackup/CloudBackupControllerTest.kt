package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.AccountUser
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.SessionState
import com.fitnote.app.backup.ParsedBackup
import com.fitnote.app.backup.PreparedBackup
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudBackupControllerTest {
    private data class ListCall(
        val serverUrl: String,
        val token: String,
        val page: Int,
        val size: Int,
        val keyword: String
    )

    private data class UploadCall(
        val serverUrl: String,
        val token: String,
        val fileName: String,
        val content: String,
        val note: String
    )

    private data class DownloadCall(
        val serverUrl: String,
        val token: String,
        val id: Long
    )

    private data class DeleteCall(
        val serverUrl: String,
        val token: String,
        val id: Long
    )

    private class FakeApi(
        var onList: suspend (ListCall) -> ApiResult<CloudBackupPage> = {
            ApiResult.Success(CloudBackupPage(0, emptyList()))
        },
        var onUpload: suspend (UploadCall, (Int) -> Unit) -> ApiResult<CloudBackupRecord> = { _, _ ->
            ApiResult.Failure(ApiFailureKind.SERVER, "未配置上传响应")
        },
        var onDownload: suspend (DownloadCall, (Int) -> Unit) -> ApiResult<String> = { _, _ ->
            ApiResult.Failure(ApiFailureKind.SERVER, "未配置下载响应")
        },
        var onDelete: suspend (DeleteCall) -> ApiResult<Unit> = {
            ApiResult.Failure(ApiFailureKind.SERVER, "未配置删除响应")
        }
    ) : CloudBackupApi {
        val listCalls = mutableListOf<ListCall>()
        val uploadCalls = mutableListOf<UploadCall>()
        val downloadCalls = mutableListOf<DownloadCall>()
        val deleteCalls = mutableListOf<DeleteCall>()

        override suspend fun upload(
            serverUrl: String,
            accessToken: String,
            fileName: String,
            content: String,
            note: String,
            timeoutMillis: Int,
            onProgress: (Int) -> Unit
        ): ApiResult<CloudBackupRecord> {
            val call = UploadCall(serverUrl, accessToken, fileName, content, note)
            uploadCalls += call
            return onUpload(call, onProgress)
        }

        override suspend fun list(
            serverUrl: String,
            accessToken: String,
            page: Int,
            size: Int,
            keyword: String,
            timeoutMillis: Int
        ): ApiResult<CloudBackupPage> {
            val call = ListCall(serverUrl, accessToken, page, size, keyword)
            listCalls += call
            return onList(call)
        }

        override suspend fun download(
            serverUrl: String,
            accessToken: String,
            id: Long,
            timeoutMillis: Int,
            onProgress: (Int) -> Unit
        ): ApiResult<String> {
            val call = DownloadCall(serverUrl, accessToken, id)
            downloadCalls += call
            return onDownload(call, onProgress)
        }

        override suspend fun delete(
            serverUrl: String,
            accessToken: String,
            id: Long,
            timeoutMillis: Int
        ): ApiResult<Unit> {
            val call = DeleteCall(serverUrl, accessToken, id)
            deleteCalls += call
            return onDelete(call)
        }
    }

    private fun session(token: String = "jwt-token", id: String = "7", username: String = "tester") =
        SessionState.Authenticated(
            AccountSession(
                serverUrl = "http://127.0.0.1:8088",
                accessToken = token,
                refreshToken = token,
                expiresAtMillis = Long.MAX_VALUE,
                user = AccountUser(id = id, username = username)
            )
        )

    private fun record(
        id: Long,
        name: String = "fitnote_backup_$id.json",
        days: Int = 12,
        templates: Int = 3,
        actions: Int = 8,
        volume: Double = 1234.5,
        remark: String? = "睡前备份",
        created: String = "2026-12-15T06:30:00"
    ) = CloudBackupRecord(
        id = id,
        fileName = name,
        fileSize = 15_360,
        backupType = 1,
        version = "1.0",
        totalDays = days,
        totalTemplates = templates,
        totalActions = actions,
        totalVolumeKg = volume,
        remark = remark,
        createTime = created,
        createTimeMillis = parseKnownTime(created)
    )

    private fun parseKnownTime(value: String): Long =
        java.time.LocalDateTime.parse(value).atZone(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()

    private fun downloadedBackup(day: String = "2026-12-15"): String =
        """{"version":"1.0","backupType":"full","data":{"fitness_actions":[{"id":"a1","name":"卧推"}],"fitness_templates":[{"id":"t1","name":"胸日","actionOrder":["卧推"],"actionSets":{"卧推":1}}],"fitness_daydata":{"$day":{"templates":{"胸日":{"actionOrder":["卧推"],"actionSets":{"卧推":1}}},"entries":{"卧推":[{"input":"8x60","stages":[{"weight":60,"reps":8}]}]}}},"fitness_annivs":[]}}"""

    @Test
    fun signedOutStateNeverExportsUploadsOrListsAndExplainsLoginGuidance() = runBlocking {
        val api = FakeApi()
        var exportCalls = 0
        val controller = CloudBackupController(api, exportBackup = {
            exportCalls++
            """{"version":"1.0"}"""
        })

        assertFalse(controller.updateAccount("http://127.0.0.1:8088", SessionState.SignedOut()))
        assertTrue(controller.state.value.list is CloudListState.SignedOut)
        controller.refresh()
        controller.upload("备注")

        assertEquals(0, exportCalls)
        assertTrue(api.uploadCalls.isEmpty())
        assertTrue(api.listCalls.isEmpty())
        val failure = controller.state.value.upload as CloudUploadState.Failure
        assertTrue(failure.message.contains("登录账号"))
        assertFalse(failure.canRetry)
    }

    @Test
    fun authenticatedAccountLoadsPaginatedServerListSearchAndDistinctFailureStates() = runBlocking {
        val api = FakeApi()
        val controller = CloudBackupController(api, exportBackup = { "{}" }, pageSize = 10)
        api.onList = {
            ApiResult.Success(CloudBackupPage(total = 12, records = listOf(record(101), record(102))))
        }

        assertTrue(controller.updateAccount("http://127.0.0.1:8088/", session()))
        controller.refresh()
        val first = controller.state.value.list as CloudListState.Content
        assertEquals(1, first.page)
        assertEquals(10, first.pageSize)
        assertEquals(12, first.total)
        assertEquals(2, first.totalPages)
        assertTrue(first.hasNext)
        assertFalse(first.hasPrevious)
        assertEquals("jwt-token", api.listCalls.single().token)
        assertEquals("http://127.0.0.1:8088", api.listCalls.single().serverUrl)

        api.onList = {
            ApiResult.Success(CloudBackupPage(total = 12, records = listOf(record(111))))
        }
        controller.nextPage()
        val second = controller.state.value.list as CloudListState.Content
        assertEquals(2, second.page)
        assertTrue(second.hasPrevious)
        assertFalse(second.hasNext)
        assertEquals(2, api.listCalls.last().page)

        api.onList = { ApiResult.Success(CloudBackupPage(total = 0, records = emptyList())) }
        controller.search("  胸日  ")
        assertTrue(controller.state.value.list is CloudListState.Empty)
        assertEquals("胸日", controller.state.value.query)
        assertEquals("胸日", api.listCalls.last().keyword)
        assertEquals(1, api.listCalls.last().page)

        api.onList = { ApiResult.Failure(ApiFailureKind.NETWORK, "无法连接服务器") }
        controller.refresh()
        val offline = controller.state.value.list as CloudListState.Offline
        assertEquals("无法连接服务器", offline.message)
        assertEquals("胸日", offline.query)

        api.onList = { ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "令牌过期", 401) }
        controller.refresh()
        val unauthorized = controller.state.value.list as CloudListState.Error
        assertTrue(unauthorized.needsLogin)
        assertTrue(unauthorized.message.contains("重新登录"))

        api.onList = { ApiResult.Failure(ApiFailureKind.SERVER, "服务器内部错误", 500) }
        controller.refresh()
        val serverError = controller.state.value.list as CloudListState.Error
        assertFalse(serverError.needsLogin)
        assertTrue(serverError.message.contains("服务器内部错误"))
    }

    @Test
    fun explicitUploadReportsProgressUsesFullBackupAndRefreshesListOnSuccess() = runBlocking {
        val api = FakeApi()
        val emittedProgress = mutableListOf<Int>()
        val uploaded = record(201)
        api.onUpload = { call, onProgress ->
            emittedProgress += listOf(0, 20, 75, 100)
            onProgress(20)
            onProgress(75)
            onProgress(100)
            assertEquals("""{"version":"1.0","entries":[{"reps":5}]}""", call.content)
            assertEquals("fitnote_backup_4000.json", call.fileName)
            assertEquals("睡前备份", call.note)
            assertEquals("Bearer jwt-token", "Bearer ${call.token}")
            ApiResult.Success(uploaded)
        }
        api.onList = { ApiResult.Success(CloudBackupPage(1, listOf(uploaded))) }
        var exportCalls = 0
        val controller = CloudBackupController(
            api = api,
            exportBackup = {
                exportCalls++
                """{"version":"1.0","entries":[{"reps":5}]}"""
            },
            clock = { 4_000L }
        )
        controller.updateAccount("http://127.0.0.1:8088", session())

        controller.upload("  睡前备份  ")

        assertEquals(1, exportCalls)
        assertEquals(1, api.uploadCalls.size)
        assertEquals("睡前备份", api.uploadCalls.single().note)
        assertEquals(listOf(0, 20, 75, 100), emittedProgress)
        val success = controller.state.value.upload as CloudUploadState.Success
        assertEquals(uploaded, success.record)
        assertEquals(4_000L, success.completedAtMillis)
        val content = controller.state.value.list as CloudListState.Content
        assertEquals(listOf(uploaded), content.records)
        assertEquals(1, api.listCalls.last().page)
    }

    @Test
    fun failedUploadKeepsLocalBackupReadOnlyAndRetrySendsTheSameSnapshot() = runBlocking {
        val api = FakeApi()
        val uploaded = record(301)
        var attempts = 0
        api.onUpload = { _, _ ->
            attempts++
            if (attempts == 1) {
                ApiResult.Failure(ApiFailureKind.NETWORK, "连接重置")
            } else {
                ApiResult.Success(uploaded)
            }
        }
        api.onList = { ApiResult.Success(CloudBackupPage(1, listOf(uploaded))) }
        var exportCalls = 0
        val exported = """{"version":"1.0","entries":[]}"""
        val controller = CloudBackupController(api, exportBackup = {
            exportCalls++
            if (exportCalls == 1) exported else """{"version":"1.0","entries":[{"changed":true}]}"""
        }, clock = { 8_000L })
        controller.updateAccount("http://127.0.0.1:8088", session())

        controller.upload("手动备份")
        val failed = controller.state.value.upload as CloudUploadState.Failure
        assertTrue(failed.canRetry)
        assertTrue(failed.message.contains("本地数据未改变"))
        assertTrue(api.listCalls.isEmpty())
        assertEquals(exported, api.uploadCalls.single().content)

        controller.retryUpload()

        assertEquals(1, exportCalls)
        assertEquals(listOf("手动备份", "手动备份"), api.uploadCalls.map { it.note })
        assertEquals(listOf(exported, exported), api.uploadCalls.map { it.content })
        assertEquals(
            listOf("fitnote_backup_8000.json", "fitnote_backup_8000.json"),
            api.uploadCalls.map { it.fileName }
        )
        assertTrue(controller.state.value.upload is CloudUploadState.Success)
        assertEquals(1, api.listCalls.size)
    }

    @Test
    fun aSecondUploadActionCannotStartWhileAnExplicitUploadIsStillInFlight() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val gate = CompletableDeferred<Unit>()
        val api = FakeApi()
        api.onUpload = { call, _ ->
            if (call.note == "第一次") {
                started.complete(Unit)
                gate.await()
            }
            ApiResult.Success(record(350))
        }
        var exportCalls = 0
        val controller = CloudBackupController(api, exportBackup = {
            exportCalls++
            """{"version":"1.0"}"""
        })
        controller.updateAccount("http://127.0.0.1:8088", session())

        val first = launch(Dispatchers.Default) { controller.upload("第一次") }
        withTimeout(2_000) { started.await() }
        controller.upload("第二次")

        assertEquals(1, exportCalls)
        assertEquals(listOf("第一次"), api.uploadCalls.map { it.note })
        assertTrue(controller.state.value.upload is CloudUploadState.Uploading)
        gate.complete(Unit)
        first.join()
    }

    @Test
    fun exportFailureAndUnauthorizedUploadDoNotPretendToSucceed() = runBlocking {
        val api = FakeApi()
        val controller = CloudBackupController(
            api = api,
            exportBackup = { error("数据库读取失败") }
        )
        controller.updateAccount("http://127.0.0.1:8088", session())

        controller.upload("备注")
        val exportFailure = controller.state.value.upload as CloudUploadState.Failure
        assertTrue(exportFailure.message.contains("数据库读取失败"))
        assertTrue(api.uploadCalls.isEmpty())

        val deniedApi = FakeApi(onUpload = { _, _ ->
            ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "过期", 401)
        })
        val denied = CloudBackupController(deniedApi, exportBackup = { "{}" })
        denied.updateAccount("http://127.0.0.1:8088", session())
        denied.upload("备注")
        val deniedState = denied.state.value.upload as CloudUploadState.Failure
        assertFalse(deniedState.canRetry)
        assertTrue(deniedState.message.contains("重新登录"))
    }

    @Test
    fun rejectedCloudListAndUploadAskAccountsToClearTheMatchingExpiredSession() = runBlocking {
        val expired = mutableListOf<Pair<AccountSession, String>>()
        val listApi = FakeApi(onList = {
            ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "令牌过期", 401)
        })
        val listController = CloudBackupController(
            api = listApi,
            exportBackup = { "{}" },
            onSessionExpired = { session, reason -> expired += session to reason }
        )
        val current = session(token = "expired-token")
        listController.updateAccount("http://127.0.0.1:8088", current)

        listController.refresh()

        val listFailure = listController.state.value.list as CloudListState.Error
        assertTrue(listFailure.needsLogin)
        assertEquals(current.session, expired.single().first)
        assertTrue(expired.single().second.contains("重新登录"))
        assertTrue(expired.single().second.contains("本地训练和本地备份未改变"))

        val uploadApi = FakeApi(onUpload = { _, _ ->
            ApiResult.Failure(ApiFailureKind.UNAUTHORIZED, "令牌过期", 401)
        })
        val uploadController = CloudBackupController(
            api = uploadApi,
            exportBackup = { """{"version":"1.0"}""" },
            onSessionExpired = { session, reason -> expired += session to reason }
        )
        uploadController.updateAccount("http://127.0.0.1:8088", current)

        uploadController.upload("手动")

        val uploadFailure = uploadController.state.value.upload as CloudUploadState.Failure
        assertTrue(uploadFailure.message.contains("重新登录"))
        assertFalse(uploadFailure.canRetry)
        assertEquals(2, expired.size)
        assertEquals(expired[0].first, expired[1].first)
    }

    @Test
    fun staleInFlightResponsesCannotLeakBetweenAccounts() = runBlocking {
        val listStarted = CompletableDeferred<Unit>()
        val listGate = CompletableDeferred<Unit>()
        val uploadStarted = CompletableDeferred<Unit>()
        val uploadGate = CompletableDeferred<Unit>()
        val api = FakeApi()
        api.onList = {
            listStarted.complete(Unit)
            listGate.await()
            ApiResult.Success(CloudBackupPage(1, listOf(record(401, remark = "账号 A 的私有备份"))))
        }
        api.onUpload = { _, _ ->
            uploadStarted.complete(Unit)
            uploadGate.await()
            ApiResult.Success(record(402))
        }
        val controller = CloudBackupController(api, exportBackup = { "{}" })
        controller.updateAccount("http://127.0.0.1:8088", session(token = "token-a", id = "7", username = "alice"))
        val listJob = launch(Dispatchers.Default) { controller.refresh() }
        withTimeout(2_000) { listStarted.await() }

        val uploadJob = launch(Dispatchers.Default) { controller.upload("A") }
        withTimeout(2_000) { uploadStarted.await() }

        assertTrue(controller.updateAccount(
            "http://127.0.0.1:8088",
            session(token = "token-b", id = "8", username = "bob")
        ))
        listGate.complete(Unit)
        uploadGate.complete(Unit)
        listJob.join()
        uploadJob.join()

        assertEquals(CloudListState.Loading, controller.state.value.list)
        assertEquals(CloudUploadState.Idle, controller.state.value.upload)
    }

    @Test
    fun newerSearchWinsWhenAnOlderListRequestCompletesLast() = runBlocking {
        val olderStarted = CompletableDeferred<Unit>()
        val olderGate = CompletableDeferred<Unit>()
        val api = FakeApi()
        api.onList = { call ->
            if (call.keyword == "旧查询") {
                olderStarted.complete(Unit)
                olderGate.await()
                ApiResult.Success(CloudBackupPage(1, listOf(record(601, name = "旧结果.json"))))
            } else {
                ApiResult.Success(CloudBackupPage(1, listOf(record(602, name = "新结果.json"))))
            }
        }
        val controller = CloudBackupController(api, exportBackup = { "{}" })
        controller.updateAccount("http://127.0.0.1:8088", session())

        val olderJob = launch(Dispatchers.Default) { controller.search("旧查询") }
        withTimeout(2_000) { olderStarted.await() }
        controller.search("新查询")
        olderGate.complete(Unit)
        olderJob.join()

        val content = controller.state.value.list as CloudListState.Content
        assertEquals("新查询", controller.state.value.query)
        assertEquals(listOf("新结果.json"), content.records.map { it.fileName })
    }

    @Test
    fun downloadOnlyPreviewsAndCancelNeverRestoresUntilTheUserChoosesMergeOrOverwrite() = runBlocking {
        val api = FakeApi()
        val progress = mutableListOf<Int>()
        val backup = downloadedBackup()
        api.onDownload = { _, onProgress ->
            emittedDownloadProgress += listOf(0, 25, 75, 100)
            onProgress(25)
            onProgress(75)
            onProgress(100)
            ApiResult.Success(backup)
        }
        val restores = mutableListOf<Pair<ParsedBackup, Boolean>>()
        var exports = 0
        val controller = CloudBackupController(
            api = api,
            exportBackup = { exports++; "{}" },
            restoreBackup = { parsed, overwrite -> restores += parsed to overwrite }
        )
        controller.updateAccount("http://127.0.0.1:8088/", session())
        val record = record(701)

        controller.download(record)

        assertEquals(DownloadCall("http://127.0.0.1:8088", "jwt-token", 701), api.downloadCalls.single())
        assertEquals(listOf(0, 25, 75, 100), emittedDownloadProgress)
        val preview = controller.state.value.download as CloudDownloadState.Preview
        assertEquals(record, preview.record)
        assertEquals(1, preview.preview.summary.days)
        assertEquals(1, preview.preview.summary.actions)
        assertEquals(1, preview.preview.summary.templates)
        assertEquals(emptyList<String>(), preview.preview.summary.ignoredLegacyFields)
        assertTrue(restores.isEmpty())

        controller.cancelRestore()

        assertEquals(CloudDownloadState.Idle, controller.state.value.download)
        assertTrue(restores.isEmpty())

        controller.download(record)
        controller.confirmRestore(overwrite = false)

        assertEquals(1, restores.size)
        assertEquals(false, restores.single().second)
        assertEquals(1, restores.single().first.summary.days)
        assertTrue(controller.state.value.download is CloudDownloadState.Restored)

        controller.download(record)
        controller.confirmRestore(overwrite = true)

        assertEquals(2, restores.size)
        assertEquals(true, restores.last().second)
        assertEquals(0, exports)
    }

    @Test
    fun failedTransactionKeepsTheDownloadedPreviewRetryableWithoutDownloadingAgain() = runBlocking {
        val api = FakeApi()
        api.onDownload = { _, onProgress ->
            onProgress(100)
            ApiResult.Success(downloadedBackup())
        }
        var attempts = 0
        val controller = CloudBackupController(
            api = api,
            exportBackup = { "{}" },
            restoreBackup = { _, _ ->
                attempts++
                if (attempts == 1) error("模拟事务提交失败")
            }
        )
        controller.updateAccount("http://127.0.0.1:8088", session())
        val record = record(702)
        controller.download(record)

        controller.confirmRestore(overwrite = false)

        val failed = controller.state.value.download as CloudDownloadState.Failure
        assertTrue(failed.canRetry)
        assertTrue(failed.message.contains("恢复失败"))
        assertTrue(failed.message.contains("模拟事务提交失败"))
        assertTrue(failed.message.contains("本地数据未改变"))
        assertTrue(failed.preview != null)
        assertEquals(record, failed.record)

        controller.retryRestore()

        assertEquals(2, attempts)
        assertEquals(1, api.downloadCalls.size)
        assertTrue(controller.state.value.download is CloudDownloadState.Restored)
    }

    @Test
    fun downloadFailuresExplainOfflineDeletedAndInvalidFilesWithoutChangingLocalData() = runBlocking {
        val api = FakeApi(onDownload = { _, _ ->
            ApiResult.Failure(ApiFailureKind.NETWORK, "连接重置")
        })
        var restores = 0
        val controller = CloudBackupController(
            api = api,
            exportBackup = { "{}" },
            restoreBackup = { _, _ -> restores++ }
        )
        controller.updateAccount("http://127.0.0.1:8088", session())
        val record = record(703)

        controller.download(record)

        val offline = controller.state.value.download as CloudDownloadState.Failure
        assertTrue(offline.canRetry)
        assertTrue(offline.message.contains("下载失败"))
        assertTrue(offline.message.contains("本地数据未改变"))
        assertTrue(offline.preview == null)

        api.onDownload = { _, _ ->
            ApiResult.Failure(ApiFailureKind.SERVER, "备份记录不存在或已被清理", 404)
        }
        controller.download(record)
        val deleted = controller.state.value.download as CloudDownloadState.Failure
        assertFalse(deleted.canRetry)
        assertTrue(deleted.message.contains("不存在或已被清理"))
        assertTrue(deleted.message.contains("本地数据未改变"))

        api.onDownload = { _, _ -> ApiResult.Success("""{"version":"9.0"}""") }
        controller.download(record)
        val invalid = controller.state.value.download as CloudDownloadState.Failure
        assertTrue(invalid.message.contains("备份无法预览"))
        assertTrue(invalid.message.contains("版本 1.0"))
        assertTrue(invalid.preview == null)
        assertEquals(0, restores)
    }

    @Test
    fun cloudDeletionNeedsExplicitConfirmationOnlyDeletesTheServerRecordAndCanRetry() = runBlocking {
        val api = FakeApi()
        val first = record(801)
        val second = record(802)
        var serverRecords = listOf(first, second)
        api.onList = {
            ApiResult.Success(pageOf(serverRecords))
        }
        var attempts = 0
        api.onDelete = { call ->
            attempts++
            if (attempts == 1) {
                ApiResult.Failure(ApiFailureKind.NETWORK, "连接重置")
            } else {
                serverRecords = serverRecords.filterNot { it.id == call.id }
                ApiResult.Success(Unit)
            }
        }
        var exports = 0
        var restores = 0
        val controller = CloudBackupController(
            api = api,
            exportBackup = { exports++; "{}" },
            restoreBackup = { _, _ -> restores++ }
        )
        controller.updateAccount("http://127.0.0.1:8088", session())
        controller.refresh()

        controller.requestDelete(first)

        assertTrue(controller.state.value.delete is CloudDeleteState.Confirmation)
        assertTrue(api.deleteCalls.isEmpty())
        assertEquals(listOf(first, second), (controller.state.value.list as CloudListState.Content).records)
        controller.cancelDelete()
        assertEquals(CloudDeleteState.Idle, controller.state.value.delete)
        assertTrue(api.deleteCalls.isEmpty())

        controller.requestDelete(first)
        controller.confirmDelete()

        val failed = controller.state.value.delete as CloudDeleteState.Failure
        assertTrue(failed.canRetry)
        assertTrue(failed.message.contains("删除失败"))
        assertTrue(failed.message.contains("本地训练和本地备份未改变"))
        assertEquals(listOf(first, second), (controller.state.value.list as CloudListState.Content).records)

        controller.retryDelete()

        assertEquals(listOf(DeleteCall("http://127.0.0.1:8088", "jwt-token", 801), DeleteCall("http://127.0.0.1:8088", "jwt-token", 801)), api.deleteCalls)
        assertTrue(controller.state.value.delete is CloudDeleteState.Success)
        val refreshed = controller.state.value.list as CloudListState.Content
        assertEquals(listOf(second), refreshed.records)
        assertEquals(1, refreshed.total)
        assertEquals(0, exports)
        assertEquals(0, restores)
    }

    @Test
    fun staleDownloadAndDeleteResponsesCannotCrossAccounts() = runBlocking {
        val downloadStarted = CompletableDeferred<Unit>()
        val downloadGate = CompletableDeferred<Unit>()
        val deleteStarted = CompletableDeferred<Unit>()
        val deleteGate = CompletableDeferred<Unit>()
        val api = FakeApi(onDelete = {
            deleteStarted.complete(Unit)
            deleteGate.await()
            ApiResult.Success(Unit)
        })
        api.onList = { ApiResult.Success(CloudBackupPage(1, listOf(record(901)))) }
        api.onDownload = { _, _ ->
            downloadStarted.complete(Unit)
            downloadGate.await()
            ApiResult.Success(downloadedBackup())
        }
        val controller = CloudBackupController(api, exportBackup = { "{}" })
        controller.updateAccount("http://127.0.0.1:8088", session(token = "token-a", id = "7"))
        controller.refresh()

        val downloadJob = launch(Dispatchers.Default) { controller.download(record(901)) }
        withTimeout(2_000) { downloadStarted.await() }
        controller.updateAccount("http://127.0.0.1:8088", session(token = "token-b", id = "8"))
        downloadGate.complete(Unit)
        downloadJob.join()
        assertEquals(CloudDownloadState.Idle, controller.state.value.download)

        controller.refresh()
        controller.requestDelete(record(901))
        val deleteJob = launch(Dispatchers.Default) { controller.confirmDelete() }
        withTimeout(2_000) { deleteStarted.await() }
        controller.updateAccount("http://127.0.0.1:8088", session(token = "token-c", id = "9"))
        deleteGate.complete(Unit)
        deleteJob.join()

        assertEquals(CloudDeleteState.Idle, controller.state.value.delete)
        assertEquals(CloudListState.Loading, controller.state.value.list)
    }

    @Test
    fun incrementalUploadSendsPreparedPatchAndCommitsItsBaselineOnlyAfterSuccess() = runBlocking {
        val api = FakeApi()
        val uploaded = record(951, name = "fitnote_incremental_12000.json")
        var attempts = 0
        api.onUpload = { _, _ ->
            attempts++
            if (attempts == 1) ApiResult.Failure(ApiFailureKind.NETWORK, "连接重置")
            else ApiResult.Success(uploaded)
        }
        api.onList = { ApiResult.Success(pageOf(listOf(uploaded))) }
        var fullExports = 0
        var incrementalExports = 0
        val committed = mutableListOf<String>()
        val patch = """{"version":"1.0","backupType":"incremental","baselineFingerprint":"abc","data":{"fitness_daydata":{"2026-12-15":{}}}}"""
        val snapshot = """{"version":"1.0","backupType":"full","backupTime":"2026-12-15T00:00:00Z","data":{"fitness_daydata":{}}}"""
        val controller = CloudBackupController(
            api = api,
            exportBackup = { fullExports++; error("完整导出不应执行") },
            exportIncrementalBackup = {
                incrementalExports++
                PreparedBackup(patch, snapshot, incremental = true)
            },
            onBackupSucceeded = { committed += it },
            clock = { 12_000L }
        )
        controller.updateAccount("http://127.0.0.1:8088", session())

        controller.uploadIncremental("仅变更")

        assertEquals(0, fullExports)
        assertEquals(1, incrementalExports)
        assertEquals(patch, api.uploadCalls.single().content)
        assertEquals("fitnote_incremental_12000.json", api.uploadCalls.single().fileName)
        assertTrue(committed.isEmpty())
        assertTrue(controller.state.value.upload is CloudUploadState.Failure)

        controller.retryUpload()

        assertEquals(1, incrementalExports)
        assertEquals(listOf(patch, patch), api.uploadCalls.map { it.content })
        assertEquals(listOf(snapshot), committed)
        assertTrue(controller.state.value.upload is CloudUploadState.Success)
    }

    private val emittedDownloadProgress = mutableListOf<Int>()

    private fun pageOf(records: List<CloudBackupRecord>) = CloudBackupPage(records.size, records)

    @Test
    fun recordPresentationUsesServerSummarySizeAndTime() {
        val created = "2026-12-15T06:30:00"
        val record = record(501, created = created)
        assertEquals(
            "2026-12-15 06:30",
            formatCloudBackupTime(record, java.time.ZoneOffset.UTC)
        )
        assertEquals("15.0 KB", formatCloudBackupSize(record.fileSize))
        assertEquals(
            "12 个训练日 · 3 个模板 · 8 个动作 · 总容量 1234.5 kg",
            record.summaryText()
        )
    }
}
