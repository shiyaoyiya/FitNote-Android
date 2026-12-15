package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountHttpResponse
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiResult
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CancellationException
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class HttpCloudBackupApiTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpCloudBackupApi
    private lateinit var baseUrl: String
    private val authHeader = AtomicReference<String?>()
    private val contentType = AtomicReference<String?>()
    private val method = AtomicReference<String?>()
    private val receivedBody = AtomicReference<String>()
    private val lastQuery = AtomicReference<String?>()
    private val unauthorized = AtomicBoolean(false)
    private val serverFailure = AtomicBoolean(false)
    private val malformed = AtomicBoolean(false)
    private val missingPageRecords = AtomicBoolean(false)
    private val slow = AtomicBoolean(false)
    private val zone = ZoneId.of("Asia/Shanghai")

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpCloudBackupApi(
            zoneId = zone,
            boundaryFactory = { "test-boundary" }
        )
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun uploadUsesOriginalMultipartContractProgressAndResponseMetadata() = runBlocking {
        val progress = mutableListOf<Int>()
        val content = """{"version":"1.0","backupType":"full","dayData":{"2026-12-15":{"note":"胸日"}}}"""

        val result = api.upload(
            serverUrl = "$baseUrl/",
            accessToken = "jwt-token",
            fileName = "fitnote_backup_1000.json",
            content = content,
            note = "睡前备份",
            timeoutMillis = 2_000,
            onProgress = { progress += it }
        )

        assertTrue(result is ApiResult.Success)
        val record = (result as ApiResult.Success).value
        assertEquals(77L, record.id)
        assertEquals("fitnote_backup_1000.json", record.fileName)
        assertEquals(2_048L, record.fileSize)
        assertEquals(4, record.totalDays)
        assertEquals(2, record.totalTemplates)
        assertEquals(8, record.totalActions)
        assertEquals(1234.5, record.totalVolumeKg!!, 0.001)
        assertEquals("睡前备份", record.remark)
        assertEquals("2026-12-15T06:30:00", record.createTime)
        assertEquals(
            LocalDateTime.of(2026, 12, 15, 6, 30).atZone(zone).toInstant().toEpochMilli(),
            record.createTimeMillis
        )
        assertEquals("Bearer jwt-token", authHeader.get())
        assertEquals("multipart/form-data; boundary=test-boundary", contentType.get())
        val body = receivedBody.get()
        assertTrue(body.contains("name=\"file\"; filename=\"fitnote_backup_1000.json\""))
        assertTrue(body.contains("Content-Type: application/json; charset=utf-8"))
        assertTrue(body.contains(content))
        assertTrue(body.contains("name=\"note\""))
        assertTrue(body.contains("睡前备份"))
        assertEquals(0, progress.first())
        assertEquals(100, progress.last())
        assertTrue(progress.size >= 2)
    }

    @Test
    fun listUsesAuthenticatedServerPaginationSearchAndParsesPageVo() = runBlocking {
        val result = api.list(
            serverUrl = baseUrl,
            accessToken = "list-token",
            page = 2,
            size = 10,
            keyword = "胸日",
            timeoutMillis = 2_000
        )

        assertTrue(result is ApiResult.Success)
        val page = (result as ApiResult.Success).value
        assertEquals(3, page.total)
        assertEquals(2, page.records.size)
        assertEquals("Bearer list-token", authHeader.get())
        val query = lastQuery.get().orEmpty()
        assertTrue(query.contains("page=2"))
        assertTrue(query.contains("size=10"))
        assertTrue(query.contains("keyword=%E8%83%B8%E6%97%A5"))

        val first = page.records[0]
        assertEquals(101L, first.id)
        assertEquals("第一份备份.json", first.fileName)
        assertEquals(10_240L, first.fileSize)
        assertEquals(15, first.totalDays)
        assertEquals("完整备份", first.remark)
        assertEquals(
            LocalDateTime.of(2026, 12, 15, 6, 0).atZone(zone).toInstant().toEpochMilli(),
            first.createTimeMillis
        )

        val arrayTime = page.records[1]
        assertEquals(102L, arrayTime.id)
        assertEquals(
            LocalDateTime.of(2026, 12, 15, 7, 5, 6).atZone(zone).toInstant().toEpochMilli(),
            arrayTime.createTimeMillis
        )
    }

    @Test
    fun unauthorizedServerFailureInvalidResponseAndTimeoutRemainDistinct() = runBlocking {
        unauthorized.set(true)
        val denied = api.list(baseUrl, "expired", 1, 10, "", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, denied.kind)
        assertEquals(401, denied.httpStatus)

        unauthorized.set(false)
        serverFailure.set(true)
        val serverError = api.upload(baseUrl, "jwt", "backup.json", "{}", "", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, serverError.kind)
        assertEquals(500, serverError.httpStatus)
        assertTrue(serverError.message.contains("云端空间不足"))

        serverFailure.set(false)
        malformed.set(true)
        val invalid = api.list(baseUrl, "jwt", 1, 10, "", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, invalid.kind)

        malformed.set(false)
        slow.set(true)
        val timeout = api.list(baseUrl, "jwt", 1, 10, "", 80) as ApiResult.Failure
        assertEquals(ApiFailureKind.TIMEOUT, timeout.kind)
    }

    @Test
    fun listRejectsAPageThatOmitsItsRecordsArrayEvenWhenTotalLooksValid() = runBlocking {
        missingPageRecords.set(true)

        val result = api.list(baseUrl, "jwt", 1, 10, "", 1_000)

        assertTrue(result is ApiResult.Failure)
        assertEquals(ApiFailureKind.INVALID_RESPONSE, (result as ApiResult.Failure).kind)
    }

    @Test
    fun downloadUsesAuthenticatedRawFileContractReportsProgressAndKeepsMissingTargetsDistinct() = runBlocking {
        val progress = mutableListOf<Int>()

        val result = api.download(
            serverUrl = "$baseUrl/",
            accessToken = "download-token",
            id = 101,
            timeoutMillis = 2_000,
            onProgress = { progress += it }
        )

        assertTrue(result is ApiResult.Success)
        assertEquals(downloadContent, (result as ApiResult.Success).value)
        assertEquals("Bearer download-token", authHeader.get())
        assertEquals("GET", method.get())
        assertEquals(0, progress.first())
        assertEquals(100, progress.last())
        assertTrue(progress.any { it in 1..99 })

        val missing = api.download(baseUrl, "download-token", 102, 2_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, missing.kind)
        assertEquals(404, missing.httpStatus)
        assertTrue(missing.message.contains("不存在"))
    }

    @Test
    fun deleteUsesAuthenticatedUserDeleteContractAndReportsRejectedDeletion() = runBlocking {
        val deleted = api.delete(baseUrl, "delete-token", 101, 2_000)

        assertTrue(deleted is ApiResult.Success)
        assertEquals("DELETE", method.get())
        assertEquals("/api/backup/101", lastPath.get())
        assertEquals("Bearer delete-token", authHeader.get())

        val missing = api.delete(baseUrl, "delete-token", 102, 2_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.SERVER, missing.kind)
        assertEquals(404, missing.httpStatus)
        assertTrue(missing.message.contains("不存在"))
    }

    @Test
    fun cancelledRequestsRemainCancellationsInsteadOfBecomingNetworkFailures() {
        val api = HttpCloudBackupApi(object : AccountTransport {
            override suspend fun execute(request: AccountHttpRequest): AccountHttpResponse =
                throw CancellationException("left the screen")
        })

        assertThrows(CancellationException::class.java) {
            runBlocking {
                api.list(baseUrl, "jwt", 1, 10, "", 1_000)
            }
        }
    }

    private fun handle(exchange: HttpExchange) {
        try {
            authHeader.set(exchange.requestHeaders.getFirst("Authorization"))
            contentType.set(exchange.requestHeaders.getFirst("Content-Type"))
            lastQuery.set(exchange.requestURI.rawQuery)
            lastPath.set(exchange.requestURI.path)
            method.set(exchange.requestMethod)
            val body = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            if (body.isNotBlank()) receivedBody.set(body)
            when (exchange.requestURI.path) {
                "/api/backup/upload" -> {
                    if (unauthorized.get()) {
                        respond(exchange, 401, """{"code":401,"message":"未登录","data":null}""")
                    } else if (serverFailure.get()) {
                        respond(exchange, 500, """{"code":500,"message":"云端空间不足","data":null}""")
                    } else {
                        respond(
                            exchange,
                            200,
                            ok(
                                """{"id":77,"fileName":"fitnote_backup_1000.json","fileSize":2048,"backupType":1,"version":"1.0","totalDays":4,"totalTemplates":2,"totalActions":8,"totalVolumeKg":1234.5,"remark":"睡前备份","createTime":"2026-12-15T06:30:00"}"""
                            )
                        )
                    }
                }
                "/api/backup/list" -> {
                    if (slow.get()) Thread.sleep(350)
                    if (unauthorized.get()) {
                        respond(exchange, 401, """{"code":401,"message":"未登录","data":null}""")
                    } else if (malformed.get()) {
                        respond(exchange, 200, "not-json")
                    } else if (missingPageRecords.get()) {
                        respond(exchange, 200, ok("""{"total":2}"""))
                    } else {
                        respond(
                            exchange,
                            200,
                            ok(
                                """{"total":3,"records":[{"id":101,"fileName":"第一份备份.json","fileSize":10240,"backupType":1,"version":"1.0","totalDays":15,"totalTemplates":4,"totalActions":9,"totalVolumeKg":9876.5,"remark":"完整备份","createTime":"2026-12-15T06:00:00"},{"id":102,"fileName":"第二份备份.json","fileSize":2048,"backupType":1,"version":"1.0","totalDays":2,"totalTemplates":1,"totalActions":3,"totalVolumeKg":0,"createTime":[2026,12,15,7,5,6]}]}"""
                            )
                        )
                    }
                }
                "/api/backup/download/101" -> respond(exchange, 200, downloadContent)
                "/api/backup/download/102" -> respond(
                    exchange,
                    200,
                    """{"code":404,"message":"备份记录不存在或已被清理","data":null}"""
                )
                "/api/backup/101" -> respond(exchange, 200, ok("null"))
                "/api/backup/102" -> respond(
                    exchange,
                    200,
                    """{"code":404,"message":"备份记录不存在或已被清理","data":null}"""
                )
                else -> respond(exchange, 404, """{"code":404,"message":"not found","data":null}""")
            }
        } catch (_: Throwable) {
            runCatching { exchange.sendResponseHeaders(500, -1) }
        } finally {
            exchange.close()
        }
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data,"timestamp":1}"""

    private val downloadContent =
        """{"version":"1.0","backupType":"full","data":{"fitness_daydata":{}},"padding":"${"x".repeat(20_000)}"}"""
    private val lastPath = AtomicReference<String?>()

    private fun respond(exchange: HttpExchange, status: Int, body: String) {
        val bytes = body.toByteArray(StandardCharsets.UTF_8)
        exchange.responseHeaders.set("Content-Type", "application/json; charset=utf-8")
        exchange.sendResponseHeaders(status, bytes.size.toLong())
        exchange.responseBody.use { it.write(bytes) }
    }
}
