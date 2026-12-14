package com.fitnote.app.account

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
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

data class AccountBinaryRequest(
    val method: String,
    val url: String,
    val body: ByteArray? = null,
    val contentType: String? = null,
    val bearerToken: String? = null,
    val timeoutMillis: Int = 5_000
)

data class AccountBinaryResponse(
    val status: Int,
    val body: ByteArray,
    val contentType: String?
)

interface AccountTransport {
    suspend fun execute(request: AccountHttpRequest): AccountHttpResponse
    suspend fun executeBinary(request: AccountBinaryRequest): AccountBinaryResponse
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

    override suspend fun executeBinary(request: AccountBinaryRequest): AccountBinaryResponse =
        withContext(Dispatchers.IO) {
            coroutineContext.ensureActive()
            val connection = URL(request.url).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = request.method
                connection.connectTimeout = request.timeoutMillis
                connection.readTimeout = request.timeoutMillis
                connection.instanceFollowRedirects = false
                connection.useCaches = false
                connection.setRequestProperty("Accept", "application/json, image/*")
                request.bearerToken?.let {
                    connection.setRequestProperty("Authorization", "Bearer $it")
                }
                if (request.body != null) {
                    connection.doOutput = true
                    connection.setRequestProperty("Content-Type", request.contentType ?: "application/octet-stream")
                    connection.setFixedLengthStreamingMode(request.body.size)
                    connection.outputStream.use { it.write(request.body) }
                }
                coroutineContext.ensureActive()
                val status = connection.responseCode
                val stream = if (status in 200..299) connection.inputStream else connection.errorStream
                val body = stream?.use { readLimited(it, MAX_BINARY_RESPONSE_BYTES) } ?: ByteArray(0)
                coroutineContext.ensureActive()
                AccountBinaryResponse(status, body, connection.contentType)
            } finally {
                connection.disconnect()
            }
        }

    private fun readLimited(input: java.io.InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) throw java.io.IOException("服务器响应超过安全大小限制")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private companion object {
        const val MAX_BINARY_RESPONSE_BYTES = 6 * 1024 * 1024
    }
}
