package com.fitnote.app.notifications

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class HttpNotificationApiTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpNotificationApi
    private lateinit var baseUrl: String
    private val malformed = AtomicBoolean(false)
    private val calls = mutableListOf<Call>()

    private data class Call(
        val method: String,
        val path: String,
        val query: String?,
        val authorization: String?
    )

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpNotificationApi()
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun inboxPageIncludesAnnouncementsAndPreservesServerTypeAndReadState() = runBlocking {
        val result = api.list(baseUrl, "jwt", page = 2, size = 5, timeoutMillis = 1_000)
            as ApiResult.Success

        val call = calls.single()
        assertEquals("GET", call.method)
        assertEquals("/api/notification/list", call.path)
        assertEquals("page=2&size=5&includeAnnouncements=true", call.query)
        assertEquals("Bearer jwt", call.authorization)
        assertEquals(4L, result.value.total)
        assertEquals(listOf(43L, 42L), result.value.records.map { it.id })
        assertEquals(NotificationKind.ANNOUNCEMENT, result.value.records[0].kind)
        assertEquals("系统公告", result.value.records[0].typeText)
        assertEquals(41L, result.value.records[0].relatedId)
        assertFalse(result.value.records[0].isRead)
        assertEquals(NotificationKind.BACKUP_DOWNLOADED, result.value.records[1].kind)
        assertTrue(result.value.records[1].isRead)
        assertEquals("2026-12-16T01:02:03", result.value.records[1].createTime)
    }

    @Test
    fun unreadCountAndBothReadOperationsUseAuthenticatedInboxContract() = runBlocking {
        val counts = api.unreadCounts(baseUrl, "token", 1_000) as ApiResult.Success
        assertEquals(9L, counts.value.total)
        assertEquals(2L, counts.value.announcements)
        assertEquals(7L, counts.value.notifications)

        assertTrue(api.markRead(baseUrl, "token", 41L, 1_000) is ApiResult.Success)
        assertTrue(api.markAllRead(baseUrl, "token", 1_000) is ApiResult.Success)

        assertEquals(
            listOf(
                "GET /api/notification/unread-count null Bearer token",
                "PUT /api/notification/41/read null Bearer token",
                "PUT /api/notification/read-all includeAnnouncements=true Bearer token"
            ),
            calls.map { "${it.method} ${it.path} ${it.query} ${it.authorization}" }
        )
    }

    @Test
    fun malformedAndExpiredResponsesStayExplicitAndNeverReportReadSuccess() = runBlocking {
        malformed.set(true)
        val invalid = api.list(baseUrl, "token", 1, 20, 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, invalid.kind)

        malformed.set(false)
        val expired = api.markAllRead(baseUrl, "expired", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, expired.kind)
        assertEquals(401, expired.httpStatus)
    }

    private fun handle(exchange: HttpExchange) {
        try {
            calls += Call(
                exchange.requestMethod,
                exchange.requestURI.path,
                exchange.requestURI.rawQuery,
                exchange.requestHeaders.getFirst("Authorization")
            )
            val auth = exchange.requestHeaders.getFirst("Authorization")
            when {
                malformed.get() -> respond(exchange, 200, "not-json")
                auth == "Bearer expired" ->
                    respond(exchange, 401, """{"code":401,"message":"expired","data":null}""")
                exchange.requestURI.path == "/api/notification/list" -> respond(
                    exchange,
                    200,
                    ok(
                        """{"total":4,"records":[
                          {"id":43,"type":4,"typeText":"系统公告","title":"维护","content":"今晚维护","relatedId":41,"relatedLabel":"维护","isRead":0,"createTime":"2026-12-16T01:02:03"},
                          {"id":42,"type":5,"typeText":"云端备份下载","title":"备份已下载","content":"备份记录","relatedId":91,"relatedLabel":"backup.json","isRead":1,"createTime":"2026-12-16T01:02:03"}
                        ]}"""
                    )
                )
                exchange.requestURI.path == "/api/notification/unread-count" -> respond(
                    exchange,
                    200,
                    ok("""{"unread":9,"announcementUnread":2,"notificationUnread":7}""")
                )
                exchange.requestURI.path == "/api/notification/41/read" -> respond(exchange, 200, ok("null"))
                exchange.requestURI.path == "/api/notification/read-all" -> respond(exchange, 200, ok("null"))
                else -> respond(exchange, 404, """{"code":404,"message":"not found","data":null}""")
            }
        } finally {
            exchange.close()
        }
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data}"""

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
