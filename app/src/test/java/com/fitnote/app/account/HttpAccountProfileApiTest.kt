package com.fitnote.app.account

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicReference

class HttpAccountProfileApiTest {
    private lateinit var server: HttpServer
    private lateinit var baseUrl: String
    private val authorization = AtomicReference<String?>()
    private val contentType = AtomicReference<String?>()
    private val requestBody = AtomicReference<ByteArray>()
    private val image = byteArrayOf(
        0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a, 0, 1, 2, 3
    )

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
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
    fun profileUpdateMultipartUploadAndAvatarDownloadUseTheSpringContract() = runBlocking {
        val api = HttpAccountApi(now = { 50_000 })

        val profile = api.getProfile(baseUrl, "jwt", 1_000) as ApiResult.Success
        assertEquals("7", profile.value.userId)
        assertEquals("tester", profile.value.username)
        assertEquals("铁人", profile.value.nickname)
        assertEquals("/avatars/old.png", profile.value.avatarUrl)
        assertEquals("2026-01-02T03:04:05", profile.value.registerTime)
        assertTrue(profile.value.emailBound)
        assertEquals("t***@example.com", profile.value.emailMasked)
        assertEquals("Bearer jwt", authorization.get())

        val changed = api.updateNickname(baseUrl, "jwt", "新昵称", 1_000) as ApiResult.Success
        assertEquals("新昵称", changed.value.nickname)
        assertTrue(String(requestBody.get(), StandardCharsets.UTF_8).contains("\"nickname\":\"新昵称\""))

        val upload = AvatarUpload(byteArrayOf(11, 22, 33, 44), "image/png", "my photo.png")
        val uploaded = api.uploadAvatar(baseUrl, "jwt-upload", upload, 1_000) as ApiResult.Success
        assertEquals("/avatars/new.png", uploaded.value)
        assertEquals("Bearer jwt-upload", authorization.get())
        assertTrue(contentType.get()!!.startsWith("multipart/form-data; boundary="))
        val multipart = String(requestBody.get(), StandardCharsets.ISO_8859_1)
        assertTrue(multipart.contains("name=\"file\"; filename=\"my photo.png\""))
        assertTrue(multipart.contains("Content-Type: image/png"))
        assertTrue(multipart.contains(byteArrayOf(11, 22, 33, 44).toString(StandardCharsets.ISO_8859_1)))

        val avatar = api.downloadAvatar(baseUrl, "/avatars/new.png", 1_000) as ApiResult.Success
        assertArrayEquals(image, avatar.value)
    }

    @Test
    fun serverThatIgnoresNicknameAndForeignAvatarUrlsAreNeverReportedAsSuccess() = runBlocking {
        val api = HttpAccountApi()
        val update = api.updateNickname(baseUrl, "jwt", "服务器忽略的值", 1_000)
        assertTrue(update is ApiResult.Failure)
        assertEquals(ApiFailureKind.INVALID_RESPONSE, (update as ApiResult.Failure).kind)

        val foreign = api.downloadAvatar(baseUrl, "https://other.example/avatars/x.png", 1_000)
        assertTrue(foreign is ApiResult.Failure)
        assertFalse((foreign as ApiResult.Failure).message.contains("HTTP"))
    }

    private fun handle(exchange: HttpExchange) {
        try {
            authorization.set(exchange.requestHeaders.getFirst("Authorization"))
            contentType.set(exchange.requestHeaders.getFirst("Content-Type"))
            val bodyBytes = exchange.requestBody.readBytes()
            requestBody.set(bodyBytes)
            when {
                exchange.requestURI.path == "/api/user/profile" && exchange.requestMethod == "GET" ->
                    respond(
                        exchange, 200,
                        ok("""{"id":7,"username":"tester","nickname":"铁人","avatarUrl":"/avatars/old.png","emailMasked":"t***@example.com","emailBound":true,"registerTime":"2026-01-02T03:04:05"}""")
                    )
                exchange.requestURI.path == "/api/user/profile" && exchange.requestMethod == "PUT" -> {
                    val requested = String(bodyBytes, StandardCharsets.UTF_8).contains("新昵称")
                    val nickname = if (requested) """"nickname":"新昵称",""" else ""
                    respond(
                        exchange, 200,
                        ok("""{"id":7,"username":"tester",$nickname"avatarUrl":"/avatars/old.png","emailMasked":"t***@example.com","emailBound":true,"registerTime":"2026-01-02T03:04:05"}""")
                    )
                }
                exchange.requestURI.path == "/api/user/avatar" && exchange.requestMethod == "POST" ->
                    respond(exchange, 200, ok("\"/avatars/new.png\""))
                exchange.requestURI.path == "/avatars/new.png" -> {
                    exchange.responseHeaders.set("Content-Type", "image/png")
                    exchange.sendResponseHeaders(200, image.size.toLong())
                    exchange.responseBody.use { it.write(image) }
                }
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
