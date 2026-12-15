package com.fitnote.app.community

import com.fitnote.app.account.AccountSession
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.HttpAccountApi
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

class TemplateSquareApiContractTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpTemplateSquareApi
    private lateinit var baseUrl: String
    private val mode = AtomicReference("normal")
    private val requestTarget = AtomicReference("")
    private val authorization = AtomicReference<String?>()
    private val method = AtomicReference("")

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpTemplateSquareApi()
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun publicBrowsingAndAuthenticatedDetailUseTheRealServerContract() = runBlocking {
        val page = api.list(
            baseUrl,
            SquareQuery(page = 2, size = 20, keyword = "上肢", tagId = 3, sort = SquareSort.HOT),
            timeoutMillis = 1_000
        ) as ApiResult.Success
        assertEquals("/api/template/square/page", requestTarget.get().substringBefore('?'))
        assertNull(authorization.get())
        val params = query(requestTarget.get())
        assertEquals("2", params["page"])
        assertEquals("20", params["size"])
        assertEquals("上肢", params["keyword"])
        assertEquals("3", params["tagId"])
        assertEquals("hot", params["sort"])
        assertEquals(31L, page.value.total)
        assertEquals(listOf(11L, 12L), page.value.templates.map { it.id })
        assertEquals(listOf("胸部", "上斜"), page.value.templates[0].tags.map { it.name })
        assertEquals("教练甲", page.value.templates[0].userName)
        assertEquals(1, page.value.templates[0].isOfficial)

        val tags = api.tags(baseUrl, 1_000) as ApiResult.Success
        assertEquals("/api/template/tag/list", requestTarget.get())
        assertNull(authorization.get())
        assertEquals(listOf("胸部", "腿部"), tags.value.map { it.name })

        val anonymous = api.detail(baseUrl, 11, null, 1_000) as ApiResult.Success
        assertEquals("/api/template/square/11", requestTarget.get())
        assertNull(authorization.get())
        assertEquals(123, anonymous.value.summary.viewCount)
        assertEquals(9, anonymous.value.summary.downloadCount)
        assertEquals(8, anonymous.value.totalSets)
        assertEquals(
            listOf(TemplateActionPreview("哑铃卧推", 4), TemplateActionPreview("哑铃飞鸟", 4)),
            anonymous.value.actions
        )

        // The token comes from the production account client's real HTTP login, not a test-only bypass.
        val session = (HttpAccountApi().login(baseUrl, "alice", "secret123", 1_000)
            as ApiResult.Success<AccountSession>).value
        val signedIn = api.detail(baseUrl, 11, session.accessToken, 1_000) as ApiResult.Success
        assertEquals("Bearer jwt-from-login", authorization.get())
        assertEquals(124, signedIn.value.summary.viewCount)
        assertTrue(signedIn.value.collected)
    }

    @Test
    fun structuredTemplateDataSuppliesActionTargetSets() = runBlocking {
        val detail = api.detail(baseUrl, 12, null, 1_000) as ApiResult.Success

        assertEquals(listOf(TemplateActionPreview("杠铃深蹲", 5)), detail.value.actions)
        assertEquals(5, detail.value.totalSets)
    }

    @Test
    fun originalActionListAliasAndServerTotalSetsArePreserved() = runBlocking {
        val detail = api.detail(baseUrl, 13, null, 1_000) as ApiResult.Success

        assertEquals(
            listOf(TemplateActionPreview("引体向上", 4), TemplateActionPreview("哑铃划船", 3)),
            detail.value.actions
        )
        assertEquals(9, detail.value.totalSets)
    }

    @Test
    fun invalidOptionalSessionDoesNotHideAPublicDetail() = runBlocking {
        mode.set("invalid-session")

        val detail = api.detail(baseUrl, 11, "expired-session", 1_000) as ApiResult.Success

        assertEquals("上肢推", detail.value.summary.name)
        assertNull(authorization.get())
    }

    @Test
    fun signedInFavoritesUseTheAuthoritativePaginatedEndpoint() = runBlocking {
        val result = api.collections(baseUrl, page = 2, size = 100, "jwt-from-login", 1_000)
            as ApiResult.Success

        assertEquals("/api/template/collect/page", requestTarget.get().substringBefore('?'))
        assertEquals("2", query(requestTarget.get())["page"])
        assertEquals("100", query(requestTarget.get())["size"])
        assertEquals("Bearer jwt-from-login", authorization.get())
        assertEquals(23L, result.value.total)
        assertEquals(listOf(12L), result.value.templates.map { it.id })
        assertEquals("下肢日", result.value.templates.single().name)
    }

    @Test
    fun authenticatedDownloadAndCollectionMutationsUseExistingServerContract() = runBlocking {
        val session = (HttpAccountApi().login(baseUrl, "alice", "secret123", 1_000)
            as ApiResult.Success<AccountSession>).value

        val imported = api.download(baseUrl, 11, session.accessToken, 1_000) as ApiResult.Success
        assertEquals("/api/template/square/11/download", requestTarget.get())
        assertEquals("GET", method.get())
        assertEquals("Bearer jwt-from-login", authorization.get())
        assertTrue(imported.value.contains("\"actions\":[\"哑铃卧推\",\"哑铃飞鸟\"]"))

        assertTrue(api.collect(baseUrl, 11, session.accessToken, 1_000) is ApiResult.Success)
        assertEquals("/api/template/collect/11", requestTarget.get())
        assertEquals("POST", method.get())
        assertEquals("Bearer jwt-from-login", authorization.get())

        assertTrue(api.uncollect(baseUrl, 11, session.accessToken, 1_000) is ApiResult.Success)
        assertEquals("/api/template/collect/11", requestTarget.get())
        assertEquals("DELETE", method.get())
        assertEquals("Bearer jwt-from-login", authorization.get())
    }

    @Test
    fun downloadAndCollectionNeverMutateWithoutSessionOrValidResponse() = runBlocking {
        val missing = api.download(baseUrl, 11, " ", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, missing.kind)
        assertEquals("", requestTarget.get())

        val denied = api.collect(baseUrl, 11, "expired", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, denied.kind)
        assertEquals("/api/template/collect/11", requestTarget.get())

        mode.set("malformed-download")
        val malformed = api.download(baseUrl, 11, "jwt-from-login", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, malformed.kind)
    }

    @Test
    fun serverUnauthorizedMalformedAndTimeoutResponsesRemainFailures() = runBlocking {
        mode.set("server-error")
        val failed = api.list(baseUrl, SquareQuery(), 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, failed.kind)
        assertEquals(500, failed.httpStatus)

        mode.set("unauthorized")
        val denied = api.detail(baseUrl, 11, "expired", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, denied.kind)
        assertEquals(401, denied.httpStatus)

        mode.set("malformed")
        val invalid = api.tags(baseUrl, 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, invalid.kind)

        mode.set("slow")
        val timeout = api.detail(baseUrl, 11, null, 80) as ApiResult.Failure
        assertEquals(ApiFailureKind.TIMEOUT, timeout.kind)
    }

    private fun handle(exchange: HttpExchange) {
        try {
            requestTarget.set(exchange.requestURI.toString())
            authorization.set(exchange.requestHeaders.getFirst("Authorization"))
            method.set(exchange.requestMethod)
            val path = exchange.requestURI.path
            if (path == "/api/auth/user/login") {
                exchange.requestBody.readBytes()
                respond(
                    exchange,
                    200,
                    ok("""{"token":"jwt-from-login","expiresIn":3600,"user":{"id":42,"username":"alice"}}""")
                )
                return
            }
            when (mode.get()) {
                "server-error" -> {
                    respond(exchange, 500, """{"code":500,"message":"服务维护中","data":null}""")
                    return
                }
                "unauthorized" -> {
                    respond(exchange, 401, """{"code":401,"message":"登录状态无效或已过期","data":null}""")
                    return
                }
                "invalid-session" -> if (authorization.get() != null) {
                    respond(exchange, 401, """{"code":401,"message":"登录状态无效或已过期","data":null}""")
                    return
                }
                "malformed" -> {
                    respond(exchange, 200, "not-json")
                    return
                }
                "malformed-download" -> {
                    respond(exchange, 200, ok("null"))
                    return
                }
                "slow" -> Thread.sleep(350)
            }
            when (path) {
                "/api/template/square/page" -> respond(
                    exchange,
                    200,
                    ok(
                        """
                        {"total":31,"records":[
                          {"id":11,"name":"上肢推","description":"胸部训练","coverColor":"#379bff",
                           "actionCount":2,"totalSets":8,"isOfficial":1,"sortWeight":4,
                           "viewCount":122,"collectCount":6,"downloadCount":9,
                           "createTime":"2026-12-14T12:30:00","userName":"教练甲",
                           "tags":[{"id":1,"name":"胸部","color":"#f00"},{"id":2,"name":"上斜","color":"#0f0"}]},
                          {"id":12,"name":"下肢日","description":"","coverColor":"#52c41a",
                           "actionCount":1,"totalSets":5,"isOfficial":0,"sortWeight":0,
                           "viewCount":7,"collectCount":0,"downloadCount":2,
                           "createTime":"2026-12-13T08:00:00","userName":null,"tags":[]}
                        ]}
                        """.trimIndent()
                    )
                )
                "/api/template/tag/list" -> respond(
                    exchange,
                    200,
                    ok("""[{"id":1,"name":"胸部","color":"#f00"},{"id":2,"name":"腿部","color":"#0f0"}]""")
                )
                "/api/template/collect/page" -> {
                    if (authorization.get() != "Bearer jwt-from-login") {
                        respond(exchange, 401, """{"code":401,"message":"请先登录","data":null}""")
                    } else {
                        respond(
                            exchange,
                            200,
                            ok(
                                """
                                {"total":23,"records":[
                                  {"id":12,"name":"下肢日","description":"","coverColor":"#52c41a",
                                   "actionCount":1,"totalSets":5,"isOfficial":0,"sortWeight":0,
                                   "viewCount":7,"collectCount":2,"downloadCount":2,
                                   "createTime":"2026-12-13T08:00:00","userName":null,"tags":[]}
                                ]}
                                """.trimIndent()
                            )
                        )
                    }
                }
                "/api/template/square/11" -> {
                    val signedIn = authorization.get() == "Bearer jwt-from-login"
                    respond(
                        exchange,
                        200,
                        ok(
                            """
                            {"id":11,"name":"上肢推","description":"胸部训练","coverColor":"#379bff",
                             "actionCount":2,"totalSets":8,"isOfficial":1,"sortWeight":4,
                             "viewCount":${if (signedIn) 124 else 123},"collectCount":6,"downloadCount":9,
                             "createTime":"2026-12-14T12:30:00","userName":"教练甲",
                             "tags":[{"id":1,"name":"胸部","color":"#f00"}],
                             "templateData":"{\"actions\":[\"哑铃卧推\",\"哑铃飞鸟\"],\"actionSets\":{\"哑铃卧推\":4,\"哑铃飞鸟\":4}}",
                             "collected":$signedIn}
                            """.trimIndent()
                        )
                    )
                }
                "/api/template/square/12" -> respond(
                    exchange,
                    200,
                    ok(
                        """
                        {"id":12,"name":"下肢日","description":"","coverColor":"#52c41a",
                         "actionCount":1,"totalSets":0,"isOfficial":0,"sortWeight":0,
                         "viewCount":8,"collectCount":0,"downloadCount":2,
                         "createTime":"2026-12-13T08:00:00","userName":null,"tags":[],
                         "templateData":"{\"actions\":[{\"name\":\"杠铃深蹲\",\"sets\":5}]}"}
                        """.trimIndent()
                    )
                )
                "/api/template/square/13" -> respond(
                    exchange,
                    200,
                    ok(
                        """
                        {"id":13,"name":"背部训练","description":"","coverColor":"#1890ff",
                         "actionCount":2,"totalSets":9,"isOfficial":0,"sortWeight":0,
                         "viewCount":8,"collectCount":0,"downloadCount":2,
                         "createTime":"2026-12-13T08:00:00","userName":"教练乙","tags":[],
                         "templateData":"{\"actionList\":[\"引体向上\",\"哑铃划船\"],\"actionSets\":{\"引体向上\":4,\"哑铃划船\":3}}"}
                        """.trimIndent()
                    )
                )
                "/api/template/square/11/download" -> {
                    if (authorization.get() != "Bearer jwt-from-login") {
                        respond(exchange, 401, """{"code":401,"message":"请先登录后再下载","data":null}""")
                    } else {
                        respond(
                            exchange,
                            200,
                            ok(
                                "\"{\\\"name\\\":\\\"上肢推\\\",\\\"actions\\\":[\\\"哑铃卧推\\\",\\\"哑铃飞鸟\\\"],\\\"actionSets\\\":{\\\"哑铃卧推\\\":4,\\\"哑铃飞鸟\\\":4}}\""
                            )
                        )
                    }
                }
                "/api/template/collect/11" -> {
                    if (authorization.get() != "Bearer jwt-from-login") {
                        respond(exchange, 401, """{"code":401,"message":"请先登录","data":null}""")
                    } else if (exchange.requestMethod in setOf("POST", "DELETE")) {
                        respond(exchange, 200, ok("null"))
                    } else {
                        respond(exchange, 405, """{"code":405,"message":"方法不支持","data":null}""")
                    }
                }
                else -> respond(exchange, 404, """{"code":404,"message":"模板不存在","data":null}""")
            }
        } finally {
            exchange.close()
        }
    }

    private fun query(target: String): Map<String, String> =
        target.substringAfter('?', "").split('&').filter { it.isNotBlank() }.associate { pair ->
            val (key, value) = pair.split('=', limit = 2)
            URLDecoder.decode(key, StandardCharsets.UTF_8) to
                URLDecoder.decode(value, StandardCharsets.UTF_8)
        }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data,"timestamp":1}"""

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
