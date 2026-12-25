package com.fitnote.app.planshare

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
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

class PlanApiContractTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpPlanApi
    private lateinit var baseUrl: String
    private val requestTarget = AtomicReference("")
    private val authorization = AtomicReference<String?>()
    private val method = AtomicReference("")
    private val requestBody = AtomicReference("")

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { handle(it) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpPlanApi()
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun publicListTagsAndDetailFollowContract() = runBlocking {
        val page = api.list(baseUrl, PlanQuery(page = 2, size = 20, keyword = "上肢", tagId = 3), 1_000) as ApiResult.Success
        assertEquals("/api/plan/square/page", requestTarget.get().substringBefore('?'))
        assertNull(authorization.get())
        val params = query(requestTarget.get())
        assertEquals("2", params["page"])
        assertEquals("20", params["size"])
        assertEquals("上肢", params["keyword"])
        assertEquals("3", params["tagId"])
        assertEquals(31L, page.value.total)
        assertEquals(listOf(11L, 12L), page.value.plans.map { it.id })
        assertEquals("胸部", page.value.plans[0].tags[0].name)
        assertEquals("教练甲", page.value.plans[0].userName)
        assertEquals(2, page.value.plans[0].trainingDayCount)
        assertEquals(12, page.value.plans[0].totalSets)

        val tags = api.tags(baseUrl, 1_000) as ApiResult.Success
        assertEquals("/api/plan/tag/list", requestTarget.get())
        assertEquals(listOf("胸部", "腿部"), tags.value.map { it.name })

        val detail = api.detail(baseUrl, 11, null, 1_000) as ApiResult.Success
        assertEquals("/api/plan/square/11", requestTarget.get())
        assertEquals(123, detail.value.summary.viewCount)
        assertEquals(9, detail.value.summary.downloadCount)
        assertEquals(2, detail.value.days.size)
        assertEquals("卧推", detail.value.days[0].actions[0].name)
        assertEquals(4, detail.value.days[0].actions[0].targetSets)
        assertTrue(detail.value.days[1].isTraining.not())
    }

    @Test
    fun expiredTokenDoesNotHidePublicDetail() = runBlocking {
        val detail = api.detail(baseUrl, 11, "expired-session", 1_000) as ApiResult.Success
        assertNull(authorization.get())
        assertEquals("上肢推", detail.value.summary.name)
    }

    @Test
    fun downloadReturnsSnapshotStringAndRequiresToken() = runBlocking {
        val download = api.download(baseUrl, 11, "jwt-from-login", 1_000) as ApiResult.Success
        assertEquals("/api/plan/square/11/download", requestTarget.get().substringBefore('?'))
        assertEquals("Bearer jwt-from-login", authorization.get())
        assertTrue(download.value.planData.contains("\"mode\":\"cycle\""))
        assertTrue(PlanSnapshotCodec.decode(download.value.planData).isSuccess)

        val missing = api.download(baseUrl, 11, " ", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, missing.kind)
    }

    @Test
    fun mineAndShareMutationsFollowContract() = runBlocking {
        val mine = api.mine(baseUrl, "jwt-from-login", 1, 20, "腿部", 1_000) as ApiResult.Success
        assertEquals("/api/plan/mine/page", requestTarget.get().substringBefore('?'))
        assertEquals("1", query(requestTarget.get())["page"])
        val record = mine.value.records.single()
        assertEquals(PlanShareStatus.REJECTED, record.status)
        assertEquals("模板动作已归档", record.rejectReason)
        assertEquals(listOf(2), record.rejectDays)

        val share = api.share(
            baseUrl, "jwt-from-login",
            SharePlanRequest("我的计划", "描述", "#378BFF", "{\"version\":1}", listOf(1L)),
            1_000
        ) as ApiResult.Success
        assertEquals("/api/plan/share", requestTarget.get())
        assertEquals("POST", method.get())
        assertEquals(55L, share.value.id)
        assertTrue(requestBody.get().contains("\"tagIds\":[1]"))

        assertTrue(api.update(baseUrl, "jwt-from-login", 55, SharedPlanUpdate("改名", "描述", "#18B68C", emptyList()), 1_000) is ApiResult.Success)
        assertEquals("PUT", method.get())
        assertTrue(api.offline(baseUrl, "jwt-from-login", 55, 1_000) is ApiResult.Success)
        assertTrue(api.resubmit(baseUrl, "jwt-from-login", 55, 1_000) is ApiResult.Success)
    }

    private fun handle(exchange: HttpExchange) {
        try {
            requestTarget.set(exchange.requestURI.toString())
            authorization.set(exchange.requestHeaders.getFirst("Authorization"))
            method.set(exchange.requestMethod)
            val body = exchange.requestBody.readBytes()
            requestBody.set(String(body, StandardCharsets.UTF_8))
            val path = exchange.requestURI.path

            when (path) {
                "/api/plan/tag/list" -> respond(
                    exchange, 200,
                    ok("""[{"id":1,"name":"胸部","color":"#f00"},{"id":2,"name":"腿部","color":"#0f0"}]""")
                )

                "/api/plan/square/page" -> respond(
                    exchange, 200,
                    ok("""
                    {"total":31,"records":[
                      {"id":11,"name":"上肢推","description":"胸部计划","coverColor":"#379BFF","mode":"cycle","length":3,
                       "trainingDayCount":2,"templateCount":2,"actionCount":3,"totalSets":12,
                       "dayStrip":[{"day":1,"kind":"training","templateName":"胸部","color":"#379BFF"},{"day":2,"kind":"rest","templateName":null,"color":null}],
                       "viewCount":122,"collectCount":6,"downloadCount":9,"createTime":"2026-12-14T12:30:00","userName":"教练甲",
                       "tags":[{"id":1,"name":"胸部","color":"#f00"}]},
                      {"id":12,"name":"下肢日","description":"","coverColor":"#52C41A","mode":"weekly","length":7,
                       "trainingDayCount":3,"templateCount":1,"actionCount":1,"totalSets":5,
                       "dayStrip":[],"viewCount":7,"collectCount":0,"downloadCount":2,"createTime":null,"userName":null,"tags":[]}
                    ]}
                    """.trimIndent())
                )

                "/api/plan/square/11" -> {
                    if (authorization.get() == "Bearer expired-session") {
                        respond(exchange, 401, """{"code":401,"message":"登录状态无效或已过期","data":null}""")
                        return
                    }
                    respond(
                        exchange, 200,
                        ok("""
                    {"id":11,"name":"上肢推","description":"胸部计划","coverColor":"#379BFF","mode":"cycle","length":3,
                     "trainingDayCount":2,"templateCount":2,"actionCount":3,"totalSets":12,
                     "dayStrip":[],"viewCount":123,"collectCount":6,"downloadCount":9,"createTime":null,"userName":"教练甲","tags":[],
                     "collected":false,
                     "days":[{"day":1,"kind":"training","templateName":"胸部","color":"#379BFF","actions":[{"name":"卧推","targetSets":4}]},
                             {"day":2,"kind":"rest","templateName":null,"color":null,"actions":[]}]}
                    """.trimIndent())
                    )
                }

                "/api/plan/square/11/download" -> {
                    if (authorization.get() != "Bearer jwt-from-login") {
                        respond(exchange, 401, """{"code":401,"message":"请先登录后再使用","data":null}""")
                    } else {
                        val snapshot = PlanSnapshotCodec.encode(
                            PlanSnapshot(1, "cycle", 3, listOf(
                                SnapshotDay(1, "training", "胸部", "#378BFF", listOf(SnapshotAction("卧推", 4))),
                                SnapshotDay(2, "rest", null, null, emptyList()),
                                SnapshotDay(3, "training", "背部", "#18B68C", listOf(SnapshotAction("下拉", 5)))
                            ))
                        )
                        respond(exchange, 200, ok("""{"summary":{"id":11,"name":"上肢推"},"planData":${encoded(snapshot)}}"""))
                    }
                }

                "/api/plan/mine/page" -> respond(
                    exchange, 200,
                    ok("""
                    {"total":1,"records":[
                      {"id":21,"name":"我的计划","description":"","coverColor":"#378BFF","mode":"cycle","length":3,
                       "trainingDayCount":2,"templateCount":1,"actionCount":2,"totalSets":8,"dayStrip":[],
                       "viewCount":3,"collectCount":1,"downloadCount":2,"createTime":"2026-12-20T10:00:00","userName":"我","tags":[],
                       "status":2,"rejectReason":"模板动作已归档","rejectDays":[2],"auditTime":null,"shareCode":"ABC123","shareUrl":null}
                    ]}
                    """.trimIndent())
                )

                "/api/plan/share" -> respond(exchange, 200, ok("""{"id":55,"shareCode":"NEW001","shareUrl":"http://x/p/55"}"""))
                "/api/plan/share/55" -> respond(exchange, 200, ok("null"))
                "/api/plan/share/55/offline" -> respond(exchange, 200, ok("null"))
                "/api/plan/share/55/resubmit" -> respond(exchange, 200, ok("null"))

                else -> respond(exchange, 404, """{"code":404,"message":"不存在","data":null}""")
            }
        } finally {
            exchange.close()
        }
    }

    private fun encoded(json: String): String = "\"" + json.replace("\"", "\\\"") + "\""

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
