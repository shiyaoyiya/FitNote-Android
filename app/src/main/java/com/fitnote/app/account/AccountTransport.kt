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
    val bodyBytes: ByteArray? = null,
    val bearerToken: String? = null,
    val timeoutMillis: Int = 5_000,
    val contentType: String? = null,
    val onUploadProgress: (Int) -> Unit = {}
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
                val bytes = request.bodyBytes
                    ?: request.body?.toByteArray(StandardCharsets.UTF_8)
                if (bytes != null) {
                    connection.doOutput = true
                    connection.setRequestProperty(
                        "Content-Type",
                        request.contentType ?: "application/json; charset=utf-8"
                    )
                    connection.setFixedLengthStreamingMode(bytes.size)
                    connection.outputStream.use { output ->
                        request.onUploadProgress(0)
                        var sent = 0
                        var lastPercent = 0
                        while (sent < bytes.size) {
                            coroutineContext.ensureActive()
                            val count = minOf(UPLOAD_CHUNK_BYTES, bytes.size - sent)
                            output.write(bytes, sent, count)
                            sent += count
                            val percent = ((sent.toLong() * 100L) / bytes.size.toLong())
                                .toInt()
                                .coerceIn(0, 100)
                            if (percent != lastPercent) {
                                lastPercent = percent
                                request.onUploadProgress(percent)
                            }
                        }
                        output.flush()
                        if (lastPercent != 100) request.onUploadProgress(100)
                    }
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

    private companion object {
        const val UPLOAD_CHUNK_BYTES = 16 * 1024
    }
}
