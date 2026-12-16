package com.fitnote.app.notifications

import com.fitnote.app.account.ApiFailureKind
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class AndroidNotificationTargetResolverTest {
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val records = AtomicInteger(0)
    private val fail = AtomicInteger(0)

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/api/backup/list") { exchange ->
                val body = when {
                    fail.get() == 500 -> """{"code":500,"message":"服务暂不可用","data":null}"""
                    records.get() == 0 -> ok("""{"total":0,"records":[]}""")
                    else -> ok(
                        """{"total":1,"records":[{"id":91,"fileName":"backup.json","fileSize":128,"backupType":1,"version":"1.0","totalDays":2,"totalTemplates":1,"totalActions":1,"totalVolumeKg":100,"remark":"","createTime":"2026-12-16T01:00:00"}]}"""
                    )
                }
                val bytes = body.toByteArray(StandardCharsets.UTF_8)
                exchange.responseHeaders.set("Content-Type", "application/json")
                exchange.sendResponseHeaders(if (fail.get() == 500) 500 else 200, bytes.size.toLong())
                exchange.responseBody.use { it.write(bytes) }
                exchange.close()
            }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun backupTargetMustExistBeforeItCanBeOpenedAndFailuresStayRetryable() = runBlocking {
        val resolver = AndroidNotificationTargetResolver()
        val target = NotificationTarget.CloudBackup(91L, "backup.json")

        val missing = resolver.resolve(baseUrl, "token", target)
        assertTrue(missing is TargetResolution.Missing)
        assertTrue((missing as TargetResolution.Missing).message.contains("已删除"))

        records.set(1)
        assertEquals(TargetResolution.Available(target), resolver.resolve(baseUrl, "token", target))

        fail.set(500)
        val failed = resolver.resolve(baseUrl, "token", target) as TargetResolution.Failed
        assertEquals(ApiFailureKind.SERVER, failed.kind)
        assertTrue(failed.message.contains("服务暂不可用"))
    }

    private fun ok(data: String) = """{"code":200,"message":"success","data":$data}"""
}
