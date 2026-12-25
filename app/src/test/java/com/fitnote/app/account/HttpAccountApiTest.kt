package com.fitnote.app.account

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.net.InetSocketAddress
import java.nio.charset.StandardCharsets
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

class HttpAccountApiTest {
    private lateinit var server: HttpServer
    private lateinit var api: HttpAccountApi
    private lateinit var baseUrl: String
    private val unauthorized = AtomicBoolean(false)
    private val malformed = AtomicBoolean(false)
    private val slow = AtomicBoolean(false)
    private val registrationNeedsLogin = AtomicBoolean(false)
    private val authorization = AtomicReference<String?>()
    private val receivedBody = AtomicReference<String>()
    private val registerBody = AtomicReference<String>()

    @Before
    fun start() {
        server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            executor = Executors.newCachedThreadPool()
            createContext("/") { exchange -> handle(exchange) }
            start()
        }
        baseUrl = "http://127.0.0.1:${server.address.port}"
        api = HttpAccountApi(now = { 100_000L })
    }

    @After
    fun stop() {
        server.stop(0)
        (server.executor as java.util.concurrent.ExecutorService).shutdownNow()
    }

    @Test
    fun cancelledAccountRequestsRemainCancellationsInsteadOfNetworkFailures() {
        val cancelled = HttpAccountApi(transport = object : AccountTransport {
            override suspend fun execute(request: AccountHttpRequest): AccountHttpResponse =
                throw CancellationException("left the account screen")
        })

        assertThrows(CancellationException::class.java) {
            runBlocking {
                cancelled.check(baseUrl, 1_000)
            }
        }
    }

    @Test
    fun healthLoginRefreshAndLogoutUseTheRealSpringHttpContract() = runBlocking {
        assertTrue(api.check(baseUrl, 1_000) is ApiResult.Success)

        val login = api.login(baseUrl, "tester", "secret1", 1_000) as ApiResult.Success
        assertEquals("jwt-one", login.value.accessToken)
        assertEquals("tester", login.value.user.username)
        assertEquals(3_600_000L, login.value.expiresAtMillis - 100_000L)
        assertEquals("7", login.value.user.id)
        assertTrue(receivedBody.get().contains("\"username\":\"tester\""))

        val refresh = api.refresh(baseUrl, "jwt-one", 1_000) as ApiResult.Success
        assertEquals("jwt-two", refresh.value.first)
        assertEquals("Bearer jwt-one", authorization.get())

        assertTrue(api.logout(baseUrl, "jwt-two", 1_000) is ApiResult.Success)
        assertEquals("Bearer jwt-two", authorization.get())
    }

    @Test
    fun registrationWithoutFirstTokenFallsBackToTheContractLoginCall() = runBlocking {
        registrationNeedsLogin.set(true)
        val registered = api.register(baseUrl, "tester", "secret1", "secret1", "tester@example.com", 1_000)
        assertTrue(registered is ApiResult.Success)
        assertEquals("jwt-one", (registered as ApiResult.Success).value.accessToken)
        assertTrue(receivedBody.get().contains("\"password\":\"secret1\""))
        assertTrue(registerBody.get().contains("\"email\":\"tester@example.com\""))
    }

    @Test
    fun unauthorizedInvalidResponseAndTimeoutRemainDistinctFailures() = runBlocking {
        unauthorized.set(true)
        val denied = api.login(baseUrl, "tester", "wrong1", 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.UNAUTHORIZED, denied.kind)
        assertEquals(401, denied.httpStatus)

        unauthorized.set(false)
        malformed.set(true)
        val invalid = api.check(baseUrl, 1_000) as ApiResult.Failure
        assertEquals(ApiFailureKind.INVALID_RESPONSE, invalid.kind)

        malformed.set(false)
        slow.set(true)
        val timeout = api.check(baseUrl, 80) as ApiResult.Failure
        assertEquals(ApiFailureKind.TIMEOUT, timeout.kind)
    }

    private fun handle(exchange: HttpExchange) {
        try {
            val text = exchange.requestBody.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
            if (text.isNotBlank()) receivedBody.set(text)
            if (exchange.requestURI.path == "/api/auth/user/register" && text.isNotBlank()) {
                registerBody.set(text)
            }
            authorization.set(exchange.requestHeaders.getFirst("Authorization"))
            when (exchange.requestURI.path) {
                "/api/announce/list" -> {
                    if (slow.get()) Thread.sleep(350)
                    respond(exchange, 200, if (malformed.get()) "not-json" else ok("{}"))
                }
                "/api/auth/user/login" -> {
                    if (unauthorized.get()) {
                        respond(exchange, 401, """{"code":401,"message":"用户名或密码错误","data":null}""")
                    } else {
                        respond(
                            exchange,
                            200,
                            ok("""{"token":"jwt-one","expiresIn":3600,"user":{"id":7,"username":"tester","emailMasked":"","emailBound":false,"avatarUrl":""}}""")
                        )
                    }
                }
                "/api/auth/user/register" -> {
                    if (registrationNeedsLogin.get()) {
                        respond(exchange, 200, ok("null"))
                    } else {
                        respond(
                            exchange,
                            200,
                            ok("""{"token":"jwt-register","expiresIn":3600,"user":{"id":8,"username":"newuser"}}""")
                        )
                    }
                }
                "/api/auth/refresh" ->
                    respond(exchange, 200, ok("""{"token":"jwt-two","expiresIn":7200}"""))
                "/api/auth/logout" -> respond(exchange, 200, ok("null"))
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
