package com.fitnote.app.account

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HttpAccountSecurityApiTest {
    private val server = "http://127.0.0.1:8088"

    @Test
    fun allSecurityOperationsUseTheRealSpringRoutesPayloadsAndBearerTokens() = runBlocking {
        val requests = mutableListOf<AccountHttpRequest>()
        val api = HttpAccountApi(transport = RecordingTransport(requests))

        val hint = api.precheckPasswordRecovery(server, "tester", 1_000) as ApiResult.Success
        assertEquals("tester", hint.value.username)
        assertEquals("t*********@example.com", hint.value.maskedEmail)
        assertTrue(hint.value.emailBound)
        assertRequest(requests.last(), "POST", "/api/auth/user/forgot-password/precheck", null)
        assertTrue(requests.last().body!!.contains("\"username\":\"tester\""))

        val reset = api.resetPassword(
            server, "tester", "owner@example.com", "newpass1", "newpass1", 1_000
        )
        assertTrue(reset is ApiResult.Success)
        assertRequest(requests.last(), "POST", "/api/auth/user/reset-password", null)
        assertTrue(requests.last().body!!.contains("\"email\":\"owner@example.com\""))
        assertTrue(requests.last().body!!.contains("\"newPassword\":\"newpass1\""))
        assertTrue(requests.last().body!!.contains("\"confirmPassword\":\"newpass1\""))

        val bound = api.bindEmail(
            server, "jwt", "owner@example.com", "", 1_000
        ) as ApiResult.Success
        assertRequest(requests.last(), "POST", "/api/user/email", "jwt")
        assertFalse(requests.last().body!!.contains("oldEmail"))
        assertEquals("o*********@example.com", bound.value.emailMasked)
        assertTrue(bound.value.emailBound)

        api.bindEmail(server, "jwt", "replacement@new.example", "owner@example.com", 1_000)
        assertTrue(requests.last().body!!.contains("\"oldEmail\":\"owner@example.com\""))

        val renamed = api.changeUsername(
            server, "jwt", "new_name", "replacement@new.example", 1_000
        ) as ApiResult.Success
        assertRequest(requests.last(), "PUT", "/api/user/username", "jwt")
        assertTrue(requests.last().body!!.contains("\"newUsername\":\"new_name\""))
        assertEquals("new_name", renamed.value.username)

        val changed = api.changePassword(
            server, "jwt", "replacement@new.example", "newpass1", "newpass1", 1_000
        )
        assertTrue(changed is ApiResult.Success)
        assertRequest(requests.last(), "PUT", "/api/user/password", "jwt")
        assertTrue(requests.last().body!!.contains("\"email\":\"replacement@new.example\""))
        assertTrue(requests.last().body!!.contains("\"newPassword\":\"newpass1\""))
    }

    @Test
    fun serverValidationMessagesAndInvalidResponsesAreNotReportedAsSuccess() = runBlocking {
        val api = HttpAccountApi(transport = RecordingTransport(mutableListOf()))

        val rejected = api.changePassword(
            server, "jwt", "wrong@example.com", "newpass1", "newpass1", 1_000
        ) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, rejected.kind)
        assertTrue(rejected.message.contains("邮箱不正确"))

        val missingHint = api.precheckPasswordRecovery(server, "missing-fields", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, missingHint.kind)
        assertTrue(missingHint.message.contains("找回密码"))
    }

    private fun assertRequest(
        request: AccountHttpRequest,
        method: String,
        path: String,
        bearer: String?
    ) {
        assertEquals(method, request.method)
        assertEquals(server + path, request.url)
        assertEquals(bearer, request.bearerToken)
    }

    private class RecordingTransport(
        private val requests: MutableList<AccountHttpRequest>
    ) : AccountTransport {
        override suspend fun execute(request: AccountHttpRequest): AccountHttpResponse {
            requests += request
            return when {
                request.url.endsWith("/forgot-password/precheck") && request.body!!.contains("missing-fields") ->
                    AccountHttpResponse(200, """{"code":200,"message":"ok","data":{"username":"missing-fields"}}""")
                request.url.endsWith("/forgot-password/precheck") ->
                    AccountHttpResponse(
                        200,
                        """{"code":200,"message":"ok","data":{"username":"tester","maskedEmail":"t*********@example.com","emailBound":true}}"""
                    )
                request.url.endsWith("/reset-password") ->
                    AccountHttpResponse(200, ok("null"))
                request.url.endsWith("/api/user/email") -> {
                    val replacement = request.body!!.contains("replacement@new.example")
                    val masked = if (replacement) "r*********@new.example" else "o*********@example.com"
                    AccountHttpResponse(
                        200,
                        ok(
                            """{"id":7,"username":"tester","emailMasked":"$masked","emailBound":true,"avatarUrl":""}"""
                        )
                    )
                }
                request.url.endsWith("/api/user/username") ->
                    AccountHttpResponse(
                        200,
                        ok("""{"id":7,"username":"new_name","emailMasked":"r*********@new.example","emailBound":true}""")
                    )
                request.url.endsWith("/api/user/password") &&
                    request.body!!.contains("wrong@example.com") ->
                    AccountHttpResponse(200, """{"code":400,"message":"邮箱不正确，请输入完整的绑定邮箱","data":null}""")
                request.url.endsWith("/api/user/password") ->
                    AccountHttpResponse(200, ok("null"))
                else -> AccountHttpResponse(404, """{"code":404,"message":"not found"}""")
            }
        }
    }

    private companion object {
        fun ok(data: String) = """{"code":200,"message":"success","data":$data}"""
    }
}
