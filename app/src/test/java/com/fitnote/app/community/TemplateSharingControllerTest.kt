package com.fitnote.app.community

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplateSharingControllerTest {
    private val server = "http://fitnote.test"
    private val token = "jwt-sharing"

    @Test
    fun publishingUsesASnapshotOfTheSelectedLocalTemplateAndShowsPendingReview() = runBlocking {
        val source = MemoryLocalTemplateShareSource(
            listOf(
                localTemplate("local-1", "上肢推", "#378BFF", 7),
                localTemplate("local-2", "下肢日", "#52C41A", 5)
            )
        )
        val api = ScriptedTemplateSharingApi().apply {
            shareHandler = { bearerToken, _ ->
                assertEquals("jwt-sharing", bearerToken)
                ApiResult.Success(PublishedTemplate(91, shareCode = null, shareUrl = null))
            }
            mineHandler = { _, _, page ->
                ApiResult.Success(
                    sharedPage(
                        1,
                        sharedRecord(91, "改过的标题", status = 0, totalSets = 7)
                    )
                )
            }
        }
        val controller = TemplateSharingController(api, source, server, token)

        controller.load()
        controller.beginPublish("local-1")
        controller.updateFields(
            name = "改过的标题",
            description = "适合推日训练",
            coverColor = "#112233",
            tagIds = listOf(2L, 1L, 2L)
        )
        source.replace(
            "local-1",
            localTemplate("local-1", "上肢推", "#378BFF", 7)
                .copy(templateData = """{"name":"后来修改的本地模板"}""")
        )
        controller.submitForm()

        val sent = api.shareRequests.single()
        assertEquals("改过的标题", sent.name)
        assertEquals("适合推日训练", sent.description)
        assertEquals("#112233", sent.coverColor)
        assertEquals(listOf(2L, 1L), sent.tagIds)
        assertEquals(1, sent.actionCount)
        assertEquals(7, sent.totalSets)
        assertTrue(sent.templateData.contains("\"actions\":[\"哑铃卧推\"]"))
        assertTrue(sent.templateData.contains("\"actionSets\":{\"哑铃卧推\":7}"))
        assertFalse(sent.templateData.contains("后来修改的本地模板"))

        val state = controller.state.value
        assertNull(state.form)
        assertEquals(listOf(91L), state.shares.map { it.id })
        assertEquals(SharedTemplateStatus.PENDING, state.shares.single().status)
        assertTrue(state.message.orEmpty().contains("等待审核"))
        assertEquals(listOf(1, 1), api.mineRequests)
    }

    @Test
    fun invalidFieldsAreReportedTogetherWithoutCallingTheServer() = runBlocking {
        val api = ScriptedTemplateSharingApi()
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(listOf(localTemplate("local-1", "上肢推", "#378BFF", 4))),
            server,
            token
        )
        controller.load()
        controller.beginPublish("local-1")
        controller.updateFields(
            name = " ",
            description = "",
            coverColor = "blue",
            tagIds = listOf(0L)
        )

        controller.submitForm()

        val errors = controller.state.value.form!!.fieldErrors
        assertTrue(errors.containsKey(ShareField.NAME))
        assertTrue(errors.containsKey(ShareField.DESCRIPTION))
        assertTrue(errors.containsKey(ShareField.COVER_COLOR))
        assertTrue(errors.containsKey(ShareField.TAGS))
        assertTrue(api.shareRequests.isEmpty())
        assertFalse(controller.state.value.form!!.submitting)
    }

    @Test
    fun serverValidationMessagesPointToTheFieldThatNeedsCorrection() = runBlocking {
        val api = ScriptedTemplateSharingApi().apply {
            shareHandler = { _, _ ->
                ApiResult.Failure(ApiFailureKind.SERVER, "名称不超过50字", 400)
            }
        }
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(listOf(localTemplate("local-1", "上肢推", "#378BFF", 4))),
            server,
            token
        )
        controller.load()
        controller.beginPublish("local-1")
        controller.updateFields("有效名称", "有效介绍", "#378BFF", emptyList())

        controller.submitForm()

        val form = controller.state.value.form
        assertNotNull(form)
        assertEquals("名称不超过50字", form!!.fieldErrors[ShareField.NAME])
        assertTrue(controller.state.value.shares.isEmpty())
        assertFalse(form.submitting)
    }

    @Test
    fun signedOutStateExplainsLoginAndNeverCallsAuthenticatedEndpoints() = runBlocking {
        val api = ScriptedTemplateSharingApi()
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(listOf(localTemplate("local-1", "上肢推", "#378BFF", 4))),
            server,
            bearerToken = null
        )

        controller.load()

        assertTrue(controller.state.value.requiresLogin)
        assertEquals(listOf("上肢推"), controller.state.value.localTemplates.map { it.name })
        assertTrue(api.mineRequests.isEmpty())
        assertTrue(api.shareRequests.isEmpty())
    }

    @Test
    fun localTemplateReadFailureDoesNotBlockManagingAlreadySharedTemplates() = runBlocking {
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ ->
                ApiResult.Success(sharedPage(1, sharedRecord(31, "云端已有分享", status = 1)))
            }
        }
        val controller = TemplateSharingController(
            api,
            object : LocalTemplateShareSource {
                override suspend fun list(): List<LocalShareTemplate> =
                    error("本地模板暂时不可读")
            },
            server,
            token
        )

        controller.load()

        assertEquals("本地模板暂时不可读", controller.state.value.localError)
        assertEquals(listOf(31L), controller.state.value.shares.map { it.id })
        assertFalse(controller.state.value.localLoading)
        assertFalse(controller.state.value.sharesLoading)
    }

    @Test
    fun editingAnApprovedShareReopensReviewWithoutChangingTheLocalTemplate() = runBlocking {
        val local = localTemplate("local-1", "上肢推", "#378BFF", 7)
        val source = MemoryLocalTemplateShareSource(listOf(local))
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, page ->
                val edited = updateRequests.isNotEmpty()
                ApiResult.Success(
                    sharedPage(
                        1,
                        if (edited) {
                            sharedRecord(51, "新版上肢推", status = 0, totalSets = 7)
                                .copy(description = "新版介绍", coverColor = "#00AA88")
                        } else {
                            sharedRecord(51, "上肢推", status = 1, totalSets = 7)
                        }
                    )
                )
            }
        }
        val controller = TemplateSharingController(api, source, server, token)
        controller.load()

        controller.beginEdit(51)
        controller.updateFields("新版上肢推", "新版介绍", "#00aa88", listOf(3L, 4L))
        controller.submitForm()

        val request = api.updateRequests.single()
        assertEquals(51L, request.id)
        assertEquals("新版上肢推", request.request.name)
        assertEquals("新版介绍", request.request.description)
        assertEquals("#00AA88", request.request.coverColor)
        assertEquals(listOf(3L, 4L), request.request.tagIds)
        assertNull(controller.state.value.form)
        assertEquals(SharedTemplateStatus.PENDING, controller.state.value.shares.single().status)
        assertTrue(controller.state.value.message.orEmpty().contains("重新审核"))
        assertEquals(local, source.list().single())
    }

    @Test
    fun failedEditKeepsTheDraftAndOldVisibleShareWithoutReportingSuccess() = runBlocking {
        val approved = sharedRecord(52, "原分享", status = 1)
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ -> ApiResult.Success(sharedPage(1, approved)) }
            updateHandler = { _, _, _ -> ApiResult.Failure(ApiFailureKind.NETWORK, "网络中断") }
        }
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(emptyList()),
            server,
            token
        )
        controller.load()
        controller.beginEdit(52)
        controller.updateFields("尚未保存", "新介绍", "#112233", emptyList())

        controller.submitForm()

        val state = controller.state.value
        assertEquals("尚未保存", state.form!!.name)
        assertEquals("网络中断", state.form!!.serverError)
        assertFalse(state.form!!.submitting)
        assertEquals("原分享", state.shares.single().name)
        assertEquals(SharedTemplateStatus.APPROVED, state.shares.single().status)
        assertFalse(state.messageIsError)
        assertNull(state.message)
    }

    @Test
    fun takingAShareOfflineNeedsConfirmationAndNeverChangesLocalTemplates() = runBlocking {
        val source = MemoryLocalTemplateShareSource(
            listOf(localTemplate("local-1", "上肢推", "#378BFF", 7))
        )
        lateinit var api: ScriptedTemplateSharingApi
        api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ ->
                val offline = offlineRequests.isNotEmpty()
                ApiResult.Success(
                    sharedPage(
                        1,
                        sharedRecord(
                            61,
                            "公开分享",
                            status = if (offline) 3 else 1
                        )
                    )
                )
            }
        }
        val controller = TemplateSharingController(api, source, server, token)
        controller.load()

        controller.requestOffline(61)
        assertEquals(61L, controller.state.value.pendingOffline!!.id)
        assertTrue(api.offlineRequests.isEmpty())
        controller.cancelOffline()
        assertNull(controller.state.value.pendingOffline)
        assertTrue(api.offlineRequests.isEmpty())

        controller.requestOffline(61)
        controller.confirmOffline()

        assertEquals(listOf(61L), api.offlineRequests)
        assertNull(controller.state.value.pendingOffline)
        assertEquals(SharedTemplateStatus.OFFLINE, controller.state.value.shares.single().status)
        assertTrue(controller.state.value.message.orEmpty().contains("本地原模板"))
        assertEquals("上肢推", source.list().single().name)
    }

    @Test
    fun failedOfflineRequestKeepsTheShareLiveAndAllowsRetry() = runBlocking {
        val approved = sharedRecord(62, "仍在广场", status = 1)
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ -> ApiResult.Success(sharedPage(1, approved)) }
            offlineHandler = { _, _ -> ApiResult.Failure(ApiFailureKind.TIMEOUT, "请求超时") }
        }
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(emptyList()),
            server,
            token
        )
        controller.load()
        controller.requestOffline(62)

        controller.confirmOffline()

        assertEquals(SharedTemplateStatus.APPROVED, controller.state.value.shares.single().status)
        assertEquals(62L, controller.state.value.pendingOffline!!.id)
        assertEquals("请求超时", controller.state.value.message)
        assertTrue(controller.state.value.messageIsError)
        assertNull(controller.state.value.busyShareId)
    }

    @Test
    fun rejectedAndOfflineSharesShowReasonsAndCanReturnToReview() = runBlocking {
        val rejected = sharedRecord(
            71,
            "待修正模板",
            status = 2,
            rejectReason = "动作说明不完整"
        ).copy(auditTime = "2026-12-15T11:30:00")
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ ->
                ApiResult.Success(
                    sharedPage(
                        1,
                        if (resubmitRequests.isEmpty()) rejected else {
                            rejected.copy(
                                status = SharedTemplateStatus.PENDING,
                                rejectReason = null,
                                auditTime = null
                            )
                        }
                    )
                )
            }
        }
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(emptyList()),
            server,
            token
        )
        controller.load()
        assertEquals("动作说明不完整", controller.state.value.shares.single().rejectReason)

        controller.resubmit(71)

        assertEquals(listOf(71L), api.resubmitRequests)
        assertEquals(SharedTemplateStatus.PENDING, controller.state.value.shares.single().status)
        assertNull(controller.state.value.shares.single().rejectReason)
        assertTrue(controller.state.value.message.orEmpty().contains("重新提交"))
    }

    @Test
    fun onlyApprovedSharesExposeCopyableInformationUsingTheServerLinkWhenAvailable() = runBlocking {
        val approved = sharedRecord(81, "可传播模板", status = 1).copy(
            shareCode = "FN-CODE-81",
            shareUrl = "https://fitnote.example/share/81"
        )
        val pending = sharedRecord(82, "未通过模板", status = 0)
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ -> ApiResult.Success(sharedPage(1, approved, pending)) }
        }
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(emptyList()),
            server,
            token
        )
        controller.load()

        val text = controller.shareText(81).orEmpty()

        assertTrue(text.contains("可传播模板"))
        assertTrue(text.contains("FN-CODE-81"))
        assertTrue(text.contains("https://fitnote.example/share/81"))
        assertTrue(text.contains(server))
        assertNull(controller.shareText(82))

        val fallback = TemplateSharingController(
            ScriptedTemplateSharingApi().apply {
                mineHandler = { _, _, _ ->
                    ApiResult.Success(sharedPage(1, sharedRecord(83, "无服务字段", status = 1)))
                }
            },
            MemoryLocalTemplateShareSource(emptyList()),
            server,
            token
        )
        fallback.load()
        val fallbackText = fallback.shareText(83).orEmpty()
        assertTrue(fallbackText.contains("$server/api/template/square/83"))
        assertFalse(fallbackText.contains("FN-83"))
    }

    @Test
    fun switchingAccountClearsSharesDraftsAndUsesOnlyTheNewToken() = runBlocking {
        val api = ScriptedTemplateSharingApi().apply {
            mineHandler = { _, _, _ ->
                ApiResult.Success(sharedPage(1, sharedRecord(91, "旧账号分享", status = 1)))
            }
        }
        val controller = TemplateSharingController(
            api,
            MemoryLocalTemplateShareSource(emptyList()),
            server,
            token
        )
        controller.load()
        controller.beginEdit(91)

        controller.updateSource(server, "jwt-new-account")

        assertTrue(controller.state.value.shares.isEmpty())
        assertNull(controller.state.value.form)
        assertTrue(controller.state.value.signedIn)
        controller.load()
        assertEquals(listOf("jwt-sharing", "jwt-new-account"), api.mineTokens)
    }

    private fun localTemplate(
        id: String,
        name: String,
        color: String,
        totalSets: Int
    ) = LocalShareTemplate(
        id = id,
        name = name,
        color = color,
        actionCount = 1,
        totalSets = totalSets,
        templateData = """{"name":"$name","desc":"","color":"$color","actions":["哑铃卧推"],"actionSets":{"哑铃卧推":$totalSets}}"""
    )

    private fun sharedRecord(
        id: Long,
        name: String,
        status: Int,
        totalSets: Int = 4,
        rejectReason: String? = null
    ) = SharedTemplateRecord(
        id = id,
        name = name,
        description = "介绍",
        coverColor = "#378BFF",
        actionCount = 1,
        totalSets = totalSets,
        status = SharedTemplateStatus.fromCode(status),
        rejectReason = rejectReason,
        auditTime = null,
        createTime = "2026-12-15T10:00:00",
        viewCount = 0,
        collectCount = 0,
        downloadCount = 0,
        tags = emptyList(),
        shareCode = null,
        shareUrl = null
    )

    private fun sharedPage(page: Int, vararg records: SharedTemplateRecord) =
        SharedTemplatePage(total = records.size.toLong(), page = page, records = records.toList())
}

private class ScriptedTemplateSharingApi : TemplateSharingApi {
    var shareHandler: suspend (String, ShareTemplateRequest) -> ApiResult<PublishedTemplate> = {
            _, _ -> ApiResult.Success(PublishedTemplate(1, null, null))
    }
    var mineHandler: suspend (String, String, Int) -> ApiResult<SharedTemplatePage> = { _, _, page ->
        ApiResult.Success(SharedTemplatePage(0, page, emptyList()))
    }
    var updateHandler: suspend (String, Long, SharedTemplateUpdate) -> ApiResult<Unit> = { _, _, _ ->
        ApiResult.Success(Unit)
    }
    var offlineHandler: suspend (String, Long) -> ApiResult<Unit> = { _, _ -> ApiResult.Success(Unit) }
    var resubmitHandler: suspend (String, Long) -> ApiResult<Unit> = { _, _ -> ApiResult.Success(Unit) }
    var tagsHandler: suspend (String) -> ApiResult<List<TemplateTag>> = {
        ApiResult.Success(emptyList())
    }

    val shareRequests = mutableListOf<ShareTemplateRequest>()
    val mineRequests = mutableListOf<Int>()
    val mineTokens = mutableListOf<String>()
    val updateRequests = mutableListOf<RecordedUpdate>()
    val offlineRequests = mutableListOf<Long>()
    val resubmitRequests = mutableListOf<Long>()

    override suspend fun share(
        serverUrl: String,
        bearerToken: String,
        request: ShareTemplateRequest,
        timeoutMillis: Int
    ): ApiResult<PublishedTemplate> {
        shareRequests += request
        return shareHandler(bearerToken, request)
    }

    override suspend fun mine(
        serverUrl: String,
        bearerToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<SharedTemplatePage> {
        mineRequests += page
        mineTokens += bearerToken
        return mineHandler(bearerToken, keyword, page)
    }

    override suspend fun update(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        request: SharedTemplateUpdate,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        updateRequests += RecordedUpdate(id, request)
        return updateHandler(bearerToken, id, request)
    }

    override suspend fun takeOffline(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        offlineRequests += id
        return offlineHandler(bearerToken, id)
    }

    override suspend fun resubmit(
        serverUrl: String,
        bearerToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        resubmitRequests += id
        return resubmitHandler(bearerToken, id)
    }

    override suspend fun tags(
        serverUrl: String,
        timeoutMillis: Int
    ): ApiResult<List<TemplateTag>> = tagsHandler(serverUrl)
}

private data class RecordedUpdate(
    val id: Long,
    val request: SharedTemplateUpdate
)

private class MemoryLocalTemplateShareSource(
    initial: List<LocalShareTemplate>
) : LocalTemplateShareSource {
    private var templates = initial

    override suspend fun list(): List<LocalShareTemplate> = templates

    fun replace(id: String, replacement: LocalShareTemplate) {
        templates = templates.map { if (it.id == id) replacement else it }
    }
}
