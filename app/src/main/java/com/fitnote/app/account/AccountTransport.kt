package com.fitnote.app.account

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlin.coroutines.coroutineContext

data class AccountHttpRequest(
    val method: String,
    val url: String,
    val body: String? = null,
    val bearerToken: String? = null,
    val timeoutMillis: Int = 5_000
)

data class AccountHttpResponse(
    val status: Int,
    val body: String
)

interface AccountTransport {
    suspend fun execute(request: AccountHttpRequest): AccountHttpResponse
}

class UrlConnectionAccountTransport : AccountTransport {
    override suspend fun execute(request: AccountHttpRequest): AccountHttpResponse =
        withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            val connection = URL(request.url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = request.method
                connection.connectTimeout = request.timeoutMillis
                connection.readTimeout = request.timeoutMillis
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json")
                request.bearerToken?.let {
                    connection.setRequestProperty("Authorization", "Bearer $it")
                }
                if (request.body != null) {
                    val bytes = request.body.toByteArray(StandardCharsets.UTF_8)
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { it.write(bytes) }
                }
                coroutineContext.ensureActive()
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.bufferedReader(StandardCharsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
                coroutineContext.ensureActive()
                AccountHttpResponse(status, body)
            } finally {
                connection.disconnect()
            }
        }
}
