package com.fitnote.app.announcements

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
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class HttpAnnouncementApiTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpAnnouncementApi
    private lateinit var baseUrl: String
    private val malformed = AtomicBoolean(false)
    private val slow = AtomicBoolean(false)
    private val lastQuery = AtomicReference<String?>()
    private val lastAuthorization = AtomicReference<String?>()
    private var detailViews = 12

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpAnnouncementApi()
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun publicListUsesOriginalCategoryPaginationAndDetailUpdatesViews() = runBlocking {
        val listed = api.list(
            serverUrl = baseUrl,
            page = 2,
            size = 5,
            category = AnnouncementCategory.EVENT,
            timeoutMillis = 1_000
        ) as ApiResult.Success

        assertEquals("page=2&size=5&type=2", lastQuery.get())
        assertNull(lastAuthorization.get())
        assertEquals(7L, listed.value.total)
        assertEquals(2, listed.value.page)
        assertEquals(1, listed.value.records.size)
        val row = listed.value.records.single()
        assertEquals(11L, row.id)
        assertEquals("活动开启", row.title)
        assertEquals("活动通知", row.typeText)
        assertEquals(1, row.priority)
        assertEquals(12, row.viewCount)
        assertEquals("管理员甲", row.publishAdminName)

        val detail = api.detail(baseUrl, 11, 1_000) as ApiResult.Success
        assertEquals(13, detail.value.viewCount)
        assertEquals("活动开启\n完整说明", detail.value.content)
        assertNull(lastAuthorization.get())
    }

    @Test
    fun allCategoryOmitsTypeAndCachedCompatibleListKeyIsAccepted() = runBlocking {
        val result = api.list(baseUrl, 1, 10, AnnouncementCategory.ALL, 1_000) as ApiResult.Success

        assertEquals("page=1&size=10", lastQuery.get())
        assertEquals(listOf(3L), result.value.records.map { it.id })
    }

    @Test
    fun malformedServerAndTimeoutRemainDistinctFailures() = runBlocking {
        malformed.set(true)
        val invalid = api.list(baseUrl, 1, 10, AnnouncementCategory.ALL, 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, invalid.kind)

        malformed.set(false)
        val missing = api.detail(baseUrl, 404, 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, missing.kind)
        assertEquals("公告不存在或已下架", missing.message)

        slow.set(true)
        val timeout = api.detail(baseUrl, 11, 80) as ApiResult.Failure
        assertEquals(ApiFailureKind.TIMEOUT, timeout.kind)
    }

    private fun handle(exchange: HttpExchange) {
        try {
            lastQuery.set(exchange.requestURI.rawQuery)
            lastAuthorization.set(exchange.requestHeaders.getFirst("Authorization"))
            val path = exchange.requestURI.path
            when {
                path == "/api/announce/list" && malformed.get() -> respond(exchange, 200, "not-json")
                path == "/api/announce/list" && lastQuery.get() == "page=1&size=10" ->
                    respond(
                        exchange,
                        200,
                        ok("""{"total":1,"list":[{"id":3,"title":"缓存兼容","content":"正文","type":3,"priority":0,"viewCount":2}]}""")
                    )
                path == "/api/announce/list" -> respond(
                    exchange,
                    200,
                    ok(
                        """{"total":7,"records":[{"id":11,"title":"活动开启","content":"活动开启\n完整说明","type":2,"typeText":"活动通知","priority":1,"viewCount":12,"publishAdminName":"管理员甲","publishTime":"2026-12-15T06:00:00"}]}"""
                    )
                )
                path == "/api/announce/11" && slow.get() -> {
                    Thread.sleep(350)
                    respond(exchange, 200, ok("""{"id":11}"""))
                }
                path == "/api/announce/11" -> {
                    detailViews += 1
                    respond(
                        exchange,
                        200,
                        ok("""{"id":11,"title":"活动开启","content":"活动开启\n完整说明","type":2,"typeText":"活动通知","priority":1,"viewCount":$detailViews,"publishAdminName":"管理员甲"}""")
                    )
                }
                path == "/api/announce/404" ->
                    respond(exchange, 200, """{"code":404,"message":"公告不存在或已下架","data":null}""")
                else -> respond(exchange, 404, """{"code":404,"message":"not found","data":null}""")
            }
        } finally {
            exchange.close()
        }
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data,"timestamp":1}"""

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
