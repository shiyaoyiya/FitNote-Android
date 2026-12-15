package com.fitnote.app.feedback

import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountHttpResponse
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.google.gson.JsonParser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.SocketTimeoutException

class HttpFeedbackApiTest {
    private class RecordingTransport(
        private val responder: suspend (AccountHttpRequest) -> AccountHttpResponse
    ) : AccountTransport {
        val requests = mutableListOf<AccountHttpRequest>()
        override suspend fun execute(request: AccountHttpRequest): AccountHttpResponse {
            requests += request
            return responder(request)
        }
    }

    @Test
    fun submitUsesTheAuthenticatedSpringContractAndParsesTheCreatedId() = runBlocking {
        val transport = RecordingTransport {
            AccountHttpResponse(200, ok("42"))
        }
        val api = HttpFeedbackApi(transport)

        val result = api.submit(
            serverUrl = "https://fitnote.example",
            accessToken = "jwt-token",
            draft = FeedbackDraft(2, "同步失败", "点击同步后一直显示网络错误，请检查")
        )

        assertEquals(42L, (result as ApiResult.Success).value)
        val request = transport.requests.single()
        assertEquals("POST", request.method)
        assertEquals("https://fitnote.example/api/feedback/submit", request.url)
        assertEquals("jwt-token", request.bearerToken)
        val body = JsonParser.parseString(request.body).asJsonObject
        assertEquals(2, body["category"].asInt)
        assertEquals("同步失败", body["title"].asString)
        assertEquals("点击同步后一直显示网络错误，请检查", body["content"].asString)
        assertTrue(request.body!!.contains("Content") || request.body!!.contains("category"))
    }

    @Test
    fun mineUsesTheRealPaginationShapeAndPreservesOfficialReplies() = runBlocking {
        val transport = RecordingTransport {
            AccountHttpResponse(
                200,
                ok(
                    """{"total":12,"records":[{"id":17,"category":2,"categoryText":"Bug 反馈","title":"同步失败","content":"完整描述内容不少于十个字","status":2,"statusText":"已解决","handlerAdminName":"值班同学","handleReply":"已在 1.2 版本修复","handleTime":"2026-12-14T09:30:00","createTime":"2026-12-13T20:01:02"}]}"""
                )
            )
        }
        val api = HttpFeedbackApi(transport)

        val result = api.mine(
            serverUrl = "https://fitnote.example",
            accessToken = "jwt-token",
            page = 2,
            size = 10
        )

        val page = (result as ApiResult.Success).value
        assertEquals(12L, page.total)
        val item = page.items.single()
        assertEquals(17L, item.id)
        assertEquals(2, item.categoryCode)
        assertEquals("Bug 反馈", item.categoryText)
        assertEquals(2, item.statusCode)
        assertEquals("已解决", item.statusText)
        assertEquals("值班同学", item.handlerAdminName)
        assertEquals("已在 1.2 版本修复", item.handleReply)
        assertEquals("2026-12-14T09:30:00", item.handleTime)
        val request = transport.requests.single()
        assertEquals("GET", request.method)
        assertEquals("https://fitnote.example/api/feedback/mine?page=2&size=10", request.url)
        assertEquals("jwt-token", request.bearerToken)
    }

    @Test
    fun recordsAndListAreAcceptedButMalformedPagesFailRatherThanLookingEmpty() = runBlocking {
        val transport = RecordingTransport {
            AccountHttpResponse(200, ok("""{"total":1,"list":[{"id":1,"category":1,"title":"建议","content":"这是一个完整的建议内容","status":0}]}"""))
        }
        val api = HttpFeedbackApi(transport)
        val page = (api.mine("https://x.example", "t", 1, 10) as ApiResult.Success).value
        assertEquals("建议", page.items.single().title)
        assertEquals("待处理", page.items.single().statusText)

        val malformed = HttpFeedbackApi(RecordingTransport {
            AccountHttpResponse(200, ok("""{"total":1,"records":[{"title":"缺少身份"}]}"""))
        })
        val failed = malformed.mine("https://x.example", "t", 1, 10) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, failed.kind)
    }

    @Test
    fun authenticationValidationAndTimeoutRemainDistinctAndRetryableFailures() = runBlocking {
        val unauthorized = HttpFeedbackApi(RecordingTransport {
            AccountHttpResponse(401, """{"code":401,"message":"登录失效","data":null}""")
        }).submit("https://x.example", "bad", FeedbackDraft(1, "标题", "这条描述已经超过十个字"))
        assertEquals(ApiFailureKind.UNAUTHORIZED, (unauthorized as ApiResult.Failure).kind)

        val validation = HttpFeedbackApi(RecordingTransport {
            AccountHttpResponse(200, """{"code":400,"message":"描述不少于10字","data":null}""")
        }).submit("https://x.example", "t", FeedbackDraft(1, "标题", "这条描述已经超过十个字"))
        val validationFailure = validation as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, validationFailure.kind)
        assertEquals(400, validationFailure.httpStatus)
        assertEquals("描述不少于10字", validationFailure.message)

        val timeout = HttpFeedbackApi(RecordingTransport {
            throw SocketTimeoutException("read timed out")
        }).mine("https://x.example", "t", 1, 10) as ApiResult.Failure
        assertEquals(ApiFailureKind.TIMEOUT, timeout.kind)
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data,"timestamp":1}"""
}
