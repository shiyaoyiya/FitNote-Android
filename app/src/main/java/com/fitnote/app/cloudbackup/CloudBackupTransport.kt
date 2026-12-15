package com.fitnote.app.cloudbackup

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets
import kotlin.coroutines.coroutineContext

data class CloudBackupHttpRequest(
    val method: String,
    val url: String,
    val headers: Map<String, String> = emptyMap(),
    val contentType: String? = null,
    val body: ByteArray? = null,
    val timeoutMillis: Int = 10_000
)

data class CloudBackupHttpResponse(
    val status: Int,
    val body: String
)

interface CloudBackupTransport {
    suspend fun execute(
        request: CloudBackupHttpRequest,
        onUploadProgress: (Int) -> Unit = {}
    ): CloudBackupHttpResponse
}

class UrlConnectionCloudBackupTransport : CloudBackupTransport {
    override suspend fun execute(
        request: CloudBackupHttpRequest,
        onUploadProgress: (Int) -> Unit
    ): CloudBackupHttpResponse = withContext(Dispatchers.IO) {
        coroutineContext.ensureActive()
        val connection = URL(request.url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = request.method
            connection.connectTimeout = request.timeoutMillis
            connection.readTimeout = request.timeoutMillis
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            request.headers.forEach { (name, value) -> connection.setRequestProperty(name, value) }
            request.contentType?.let { connection.setRequestProperty("Content-Type", it) }
            val body = request.body
            if (body != null) {
                connection.doOutput = true
                connection.setFixedLengthStreamingMode(body.size)
                connection.outputStream.use { output ->
                    onUploadProgress(0)
                    var sent = 0
                    var lastPercent = 0
                    while (sent < body.size) {
                        coroutineContext.ensureActive()
                        val count = minOf(UPLOAD_CHUNK_BYTES, body.size - sent)
                        output.write(body, sent, count)
                        sent += count
                        val percent = ((sent.toLong() * 100L) / body.size.toLong()).toInt().coerceIn(0, 100)
                        if (percent != lastPercent) {
                            lastPercent = percent
                            onUploadProgress(percent)
                        }
                    }
                    output.flush()
                    onUploadProgress(100)
                }
            }
            coroutineContext.ensureActive()
            val status = connection.responseCode
            val stream = if (status in 200..299) connection.inputStream else connection.errorStream
            val responseBody = stream?.bufferedReader(StandardCharsets.UTF_8)?.use(BufferedReader::readText).orEmpty()
            coroutineContext.ensureActive()
            CloudBackupHttpResponse(status, responseBody)
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val UPLOAD_CHUNK_BYTES = 16 * 1024
    }
}
