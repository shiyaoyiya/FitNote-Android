package com.fitnote.app.community

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.google.gson.JsonParser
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

class TemplateSharingApiContractTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpTemplateSharingApi
    private lateinit var baseUrl: String
    private val mode = AtomicReference("normal")
    private val method = AtomicReference("")
    private val target = AtomicReference("")
    private val authorization = AtomicReference<String?>()
    private val requestBody = AtomicReference("")

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpTemplateSharingApi()
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun publishMineEditOfflineAndResubmitUseTheAuthenticatedOriginalContract() = runBlocking {
        val published = api.share(
            baseUrl,
            "jwt",
            ShareTemplateRequest(
                name = "上肢推",
                description = "推日分享",
                coverColor = "#378BFF",
                actionCount = 2,
                totalSets = 8,
                templateData = """{"actions":["卧推","飞鸟"],"actionSets":{"卧推":4,"飞鸟":4}}""",
                tagIds = listOf(1L, 3L)
            ),
            1_000
        ) as ApiResult.Success
        assertEquals("POST", method.get())
        assertEquals("/api/template/share", target.get())
        assertEquals("Bearer jwt", authorization.get())
        assertEquals(91L, published.value.id)
        val share = JsonParser.parseString(requestBody.get()).asJsonObject
        assertEquals("上肢推", share.get("name").asString)
        assertEquals(2, share.get("actionCount").asInt)
        assertEquals(8, share.get("totalSets").asInt)
        assertEquals("[1,3]", share.getAsJsonArray("tagIds").toString())

        val mine = api.mine(baseUrl, "jwt", 2, 20, "上肢", 1_000) as ApiResult.Success
        assertEquals("GET", method.get())
        assertEquals("/api/template/mine/page", target.get().substringBefore('?'))
        val query = query(target.get())
        assertEquals(mapOf("page" to "2", "size" to "20", "keyword" to "上肢"), query)
        assertEquals("Bearer jwt", authorization.get())
        assertEquals(2L, mine.value.total)
        val approved = mine.value.records[0]
        assertEquals(SharedTemplateStatus.APPROVED, approved.status)
        assertEquals("FN-CODE-91", approved.shareCode)
        assertEquals("https://fitnote.example/share/91", approved.shareUrl)
        assertEquals(listOf("胸部"), approved.tags.map { it.name })
        val rejected = mine.value.records[1]
        assertEquals(SharedTemplateStatus.REJECTED, rejected.status)
        assertEquals("说明不完整", rejected.rejectReason)
        assertEquals("2026-12-15T11:30:00", rejected.auditTime)

        val updated = api.update(
            baseUrl,
            "jwt",
            91,
            SharedTemplateUpdate("新名称", "新介绍", "#112233", listOf(2L)),
            1_000
        )
        assertTrue(updated is ApiResult.Success)
        assertEquals("PUT", method.get())
        assertEquals("/api/template/share/91", target.get())
        assertEquals("Bearer jwt", authorization.get())
        val update = JsonParser.parseString(requestBody.get()).asJsonObject
        assertEquals("新名称", update.get("name").asString)
        assertEquals("#112233", update.get("coverColor").asString)
        assertEquals("[2]", update.getAsJsonArray("tagIds").toString())
        assertTrue(!update.has("templateData"))

        assertTrue(api.takeOffline(baseUrl, "jwt", 91, 1_000) is ApiResult.Success)
        assertEquals("PUT", method.get())
        assertEquals("/api/template/share/91/offline", target.get())
        assertEquals("Bearer jwt", authorization.get())

        assertTrue(api.resubmit(baseUrl, "jwt", 91, 1_000) is ApiResult.Success)
        assertEquals("PUT", method.get())
        assertEquals("/api/template/share/91/resubmit", target.get())

        val tags = api.tags(baseUrl, 1_000) as ApiResult.Success
        assertEquals("/api/template/tag/list", target.get())
        assertEquals(listOf("胸部", "腿部"), tags.value.map { it.name })
    }

    @Test
    fun objectShapedPublishResponseKeepsOptionalShareFields() = runBlocking {
        mode.set("object-publish")

        val result = api.share(
            baseUrl,
            "jwt",
            ShareTemplateRequest("模板", "介绍", "#378BFF", 1, 3, "{}", emptyList()),
            1_000
        ) as ApiResult.Success

        assertEquals(92L, result.value.id)
        assertEquals("FN-92", result.value.shareCode)
        assertEquals("https://fitnote.example/share/92", result.value.shareUrl)
    }

    @Test
    fun unauthorizedValidationMalformedAndTimeoutResponsesStayDistinct() = runBlocking {
        mode.set("unauthorized")
        val denied = api.mine(baseUrl, "expired", 1, 20, "", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, denied.kind)
        assertEquals(401, denied.httpStatus)

        mode.set("validation")
        val invalid = api.share(
            baseUrl,
            "jwt",
            ShareTemplateRequest("", "介绍", "#378BFF", 1, 3, "{}", emptyList()),
            1_000
        ) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, invalid.kind)
        assertEquals("名称必填", invalid.message)
        assertEquals(400, invalid.httpStatus)

        mode.set("malformed")
        val malformed = api.mine(baseUrl, "jwt", 1, 20, "", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, malformed.kind)

        mode.set("missing-status")
        val missing = api.mine(baseUrl, "jwt", 1, 20, "", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, missing.kind)

        mode.set("slow")
        val timeout = api.tags(baseUrl, 80) as ApiResult.Failure
        assertEquals(ApiFailureKind.TIMEOUT, timeout.kind)
    }

    private fun handle(exchange: HttpExchange) {
        try {
            method.set(exchange.requestMethod)
            target.set(exchange.requestURI.toString())
            authorization.set(exchange.requestHeaders.getFirst("Authorization"))
            requestBody.set(exchange.requestBody.readBytes().toString(StandardCharsets.UTF_8))
            when (mode.get()) {
                "unauthorized" -> {
                    respond(exchange, 401, """{"code":401,"message":"登录状态无效","data":null}""")
                    return
                }
                "validation" -> {
                    respond(exchange, 400, """{"code":400,"message":"名称必填","data":null}""")
                    return
                }
                "malformed" -> {
                    respond(exchange, 200, "not-json")
                    return
                }
                "missing-status" -> {
                    respond(
                        exchange,
                        200,
                        ok("""{"total":1,"records":[{"id":1,"name":"缺状态"}]}""")
                    )
                    return
                }
                "slow" -> Thread.sleep(350)
            }
            val path = exchange.requestURI.path
            when {
                path == "/api/template/share" && exchange.requestMethod == "POST" -> {
                    val data = if (mode.get() == "object-publish") {
                        """{"id":92,"shareCode":"FN-92","shareUrl":"https://fitnote.example/share/92"}"""
                    } else {
                        "91"
                    }
                    respond(exchange, 200, ok(data))
                }
                path == "/api/template/mine/page" -> respond(
                    exchange,
                    200,
                    ok(
                        """
                        {"total":2,"records":[
                          {"id":91,"name":"上肢推","description":"推日","coverColor":"#378BFF",
                           "actionCount":2,"totalSets":8,"isOfficial":0,"sortWeight":0,
                           "viewCount":12,"collectCount":3,"downloadCount":5,
                           "createTime":"2026-12-15T09:00:00","userName":"alice",
                           "status":1,"rejectReason":null,"auditTime":"2026-12-15T10:00:00",
                           "shareCode":"FN-CODE-91","shareUrl":"https://fitnote.example/share/91",
                           "tags":[{"id":1,"name":"胸部","color":"#f00"}]},
                          {"id":92,"name":"另一份","description":"介绍","coverColor":"#52C41A",
                           "actionCount":1,"totalSets":4,"viewCount":0,"collectCount":0,
                           "downloadCount":0,"status":2,"rejectReason":"说明不完整",
                           "auditTime":"2026-12-15T11:30:00","tags":[]}
                        ]}
                        """.trimIndent()
                    )
                )
                path == "/api/template/share/91" && exchange.requestMethod == "PUT" ->
                    respond(exchange, 200, ok("null"))
                path == "/api/template/share/91/offline" && exchange.requestMethod == "PUT" ->
                    respond(exchange, 200, ok("null"))
                path == "/api/template/share/91/resubmit" && exchange.requestMethod == "PUT" ->
                    respond(exchange, 200, ok("null"))
                path == "/api/template/tag/list" -> respond(
                    exchange,
                    200,
                    ok("""[{"id":1,"name":"胸部","color":"#f00"},{"id":2,"name":"腿部","color":"#0f0"}]""")
                )
                else -> respond(exchange, 404, """{"code":404,"message":"不存在","data":null}""")
            }
        } finally {
            exchange.close()
        }
    }

    private fun query(raw: String): Map<String, String> =
        raw.substringAfter('?', "").split('&').filter { it.isNotBlank() }.associate { pair ->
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
