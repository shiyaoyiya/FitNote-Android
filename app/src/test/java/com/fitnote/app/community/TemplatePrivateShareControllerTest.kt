package com.fitnote.app.community

import com.fitnote.app.account.ApiResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TemplatePrivateShareControllerTest {
    private val server = "http://fitnote.test"
    private val token = "jwt-sharing"

    private val local = LocalShareTemplate(
        id = "local-1",
        name = "上肢推",
        color = "#378BFF",
        actionCount = 1,
        totalSets = 7,
        templateData = """{"actions":["哑铃卧推"]}"""
    )

    private class FakeApi : TemplateSharingApi {
        var privateHandler: suspend () -> ApiResult<PrivateLinkShare> =
            { ApiResult.Success(PrivateLinkShare(51, "上肢推", "ABCD2345", "http://fitnote.test/share/template/ABCD2345", 1, 7)) }
        var publishHandler: suspend () -> ApiResult<TemplatePublishResult> =
            { ApiResult.Success(TemplatePublishResult(51, 1, "PASS")) }
        var revokeHandler: suspend () -> ApiResult<Unit> = { ApiResult.Success(Unit) }
        var regenHandler: suspend () -> ApiResult<PrivateLinkShare> =
            { ApiResult.Success(PrivateLinkShare(51, "上肢推", "WXYZ6789", "http://fitnote.test/share/template/WXYZ6789", 1, 7)) }
        var mineHandler: suspend () -> ApiResult<SharedTemplatePage> =
            { ApiResult.Success(SharedTemplatePage(1, 1, emptyList())) }
        val privateRequests = mutableListOf<ShareTemplateRequest>()
        val publishRequests = mutableListOf<SharedTemplateUpdate>()

        override suspend fun share(serverUrl: String, bearerToken: String, request: ShareTemplateRequest, timeoutMillis: Int): ApiResult<PublishedTemplate> =
            ApiResult.Failure(com.fitnote.app.account.ApiFailureKind.INVALID_RESPONSE, "unused")

        override suspend fun sharePrivate(serverUrl: String, bearerToken: String, request: ShareTemplateRequest, timeoutMillis: Int): ApiResult<PrivateLinkShare> {
            privateRequests += request
            return privateHandler()
        }

        override suspend fun publish(serverUrl: String, bearerToken: String, id: Long, request: SharedTemplateUpdate, timeoutMillis: Int): ApiResult<TemplatePublishResult> {
            publishRequests += request
            return publishHandler()
        }

        override suspend fun revoke(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int): ApiResult<Unit> = revokeHandler()

        override suspend fun regenerateLink(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int): ApiResult<PrivateLinkShare> = regenHandler()

        override suspend fun unpublish(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int): ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun report(serverUrl: String, bearerToken: String, targetId: Long, reason: Int, detail: String, timeoutMillis: Int): ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun mine(serverUrl: String, bearerToken: String, page: Int, size: Int, keyword: String, timeoutMillis: Int): ApiResult<SharedTemplatePage> = mineHandler()

        override suspend fun update(serverUrl: String, bearerToken: String, id: Long, request: SharedTemplateUpdate, timeoutMillis: Int): ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun takeOffline(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int): ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun resubmit(serverUrl: String, bearerToken: String, id: Long, timeoutMillis: Int): ApiResult<Unit> = ApiResult.Success(Unit)

        override suspend fun tags(serverUrl: String, timeoutMillis: Int): ApiResult<List<TemplateTag>> = ApiResult.Success(emptyList())
    }

    private fun controller(api: FakeApi): TemplateSharingController = TemplateSharingController(
        api = api,
        localSource = object : LocalTemplateShareSource {
            override suspend fun list(): List<LocalShareTemplate> = listOf(local)
        },
        serverUrl = server,
        bearerToken = token
    )

    @Test
    fun privateShareCreatesUsableLinkWithoutSquareFormFields() = runBlocking {
        val api = FakeApi()
        val controller = controller(api)
        controller.load()

        controller.sharePrivateLink("local-1")

        val sent = api.privateRequests.single()
        assertEquals("上肢推", sent.name)
        assertEquals("", sent.description)
        assertEquals("#378BFF", sent.coverColor)
        assertEquals(1, sent.actionCount)
        assertEquals(7, sent.totalSets)
        assertEquals("""{"actions":["哑铃卧推"]}""", sent.templateData)
        val share = controller.state.value.privateShare
        assertNotNull(share)
        assertEquals("ABCD2345", share!!.shareCode)
        assertEquals("http://fitnote.test/share/template/ABCD2345", share.shareUrl)
        assertTrue(controller.privateShareText().orEmpty().contains("ABCD2345"))
        assertFalse(controller.state.value.messageIsError)
    }

    @Test
    fun moderationRejectionKeepsSheetClosedAndShowsMessage() = runBlocking {
        val api = FakeApi()
        api.privateHandler = { ApiResult.Failure(com.fitnote.app.account.ApiFailureKind.SERVER, "「名称」包含联系方式") }
        val controller = controller(api)
        controller.load()

        controller.sharePrivateLink("local-1")

        assertNull(controller.state.value.privateShare)
        assertTrue(controller.state.value.messageIsError)
        assertEquals("「名称」包含联系方式", controller.state.value.message)
    }

    @Test
    fun regenerateReplacesCodeAndRevokeClosesSheet() = runBlocking {
        val api = FakeApi()
        val controller = controller(api)
        controller.load()
        controller.sharePrivateLink("local-1")

        controller.regeneratePrivateLink()
        assertEquals("WXYZ6789", controller.state.value.privateShare?.shareCode)

        controller.revokePrivateLink()
        assertNull(controller.state.value.privateShare)
        assertTrue(controller.state.value.message.orEmpty().contains("失效"))
    }

    @Test
    fun publishFromPrivateRecordUsesRecordFieldsAndReportsModerationResult() = runBlocking {
        val api = FakeApi()
        api.mineHandler = {
            ApiResult.Success(
                SharedTemplatePage(
                    1, 1, listOf(
                        SharedTemplateRecord(
                            id = 51, name = "上肢推", description = "", coverColor = "#378BFF",
                            actionCount = 1, totalSets = 7, status = SharedTemplateStatus.PENDING,
                            rejectReason = null, auditTime = null, createTime = null,
                            viewCount = 0, collectCount = 0, downloadCount = 0, tags = emptyList(),
                            shareCode = "ABCD2345", shareUrl = "http://fitnote.test/share/template/ABCD2345",
                            visibility = 0
                        )
                    )
                )
            )
        }
        val controller = controller(api)
        controller.load()

        controller.publishRecord(51)

        val form = controller.state.value.form
        assertNotNull(form)
        assertEquals(ShareFormMode.PUBLISH_RECORD, form!!.mode)
        assertEquals(51L, form.recordId)
        assertTrue(api.publishRequests.isEmpty())

        controller.updateFields("上肢推", "推胸入门", "#378BFF", emptyList())
        controller.submitForm()

        val sent = api.publishRequests.single()
        assertEquals("推胸入门", sent.description)
        assertEquals("#378BFF", sent.coverColor)
        assertNull(controller.state.value.form)
        assertTrue(controller.state.value.message.orEmpty().contains("广场"))
    }
}