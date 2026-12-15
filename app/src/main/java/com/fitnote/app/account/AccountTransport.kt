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

data class AccountBinaryRequest(
    val method: String,
    val url: String,
    val body: ByteArray? = null,
    val contentType: String? = null,
    val bearerToken: String? = null,
    val timeoutMillis: Int = 5_000,
    val onDownloadProgress: (Int) -> Unit = {},
    val maxResponseBytes: Int = 6 * 1024 * 1024
)

data class AccountBinaryResponse(
    val status: Int,
    val body: ByteArray,
    val contentType: String?
)

interface AccountTransport {
    suspend fun execute(request: AccountHttpRequest): AccountHttpResponse
    suspend fun executeBinary(request: AccountBinaryRequest): AccountBinaryResponse {
        val response = execute(
            AccountHttpRequest(
                method = request.method,
                url = request.url,
                bodyBytes = request.body,
                bearerToken = request.bearerToken,
                timeoutMillis = request.timeoutMillis,
                contentType = request.contentType
            )
        )
        if (response.status in 200..299) {
            request.onDownloadProgress(0)
            request.onDownloadProgress(100)
        }
        return AccountBinaryResponse(
            status = response.status,
            body = response.body.toByteArray(StandardCharsets.UTF_8),
            contentType = null
        )
    }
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
                if (status in 200..299) request.onDownloadProgress(0)
                val downloadProgress: (Int) -> Unit =
                    if (status in 200..299) request.onDownloadProgress else { _ -> }
                val body = stream?.use {
                    readLimited(
                        input = it,
                        limit = request.maxResponseBytes.coerceAtLeast(1),
                        totalLength = connection.contentLengthLong,
                        onProgress = downloadProgress
                    )
                } ?: ByteArray(0)
                if (status in 200..299) request.onDownloadProgress(100)
                coroutineContext.ensureActive()
                AccountBinaryResponse(status, body, connection.contentType)
            } finally {
                connection.disconnect()
            }
        }

    private fun readLimited(
        input: java.io.InputStream,
        limit: Int,
        totalLength: Long = -1L,
        onProgress: (Int) -> Unit = {}
    ): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        var total = 0
        var lastPercent = 0
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            total += count
            if (total > limit) throw java.io.IOException("服务器响应超过安全大小限制")
            output.write(buffer, 0, count)
            if (totalLength > 0L) {
                val percent = ((total.toLong() * 100L) / totalLength).toInt().coerceIn(0, 100)
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
        }
        return output.toByteArray()
    }

    private companion object {
        const val UPLOAD_CHUNK_BYTES = 16 * 1024
    }
}
