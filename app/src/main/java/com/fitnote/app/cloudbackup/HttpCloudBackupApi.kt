package com.fitnote.app.cloudbackup

import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.AccountBinaryRequest
import com.fitnote.app.account.AccountBinaryResponse
import com.fitnote.app.account.AccountHttpRequest
import com.fitnote.app.account.AccountHttpResponse
import com.fitnote.app.account.AccountTransport
import com.fitnote.app.account.ApiResult
import com.fitnote.app.account.UrlConnectionAccountTransport
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.JsonParseException
import com.google.gson.JsonParser
import kotlinx.coroutines.CancellationException
import java.io.ByteArrayOutputStream
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.net.UnknownHostException
import java.nio.charset.StandardCharsets
import java.nio.charset.CharacterCodingException
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.UUID
import javax.net.ssl.SSLException

interface CloudBackupApi {
    suspend fun upload(
        serverUrl: String,
        accessToken: String,
        fileName: String,
        content: String,
        note: String,
        timeoutMillis: Int,
        onProgress: (Int) -> Unit = {}
    ): ApiResult<CloudBackupRecord>

    suspend fun list(
        serverUrl: String,
        accessToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<CloudBackupPage>

    suspend fun download(
        serverUrl: String,
        accessToken: String,
        id: Long,
        timeoutMillis: Int,
        onProgress: (Int) -> Unit = {}
    ): ApiResult<String>

    suspend fun delete(
        serverUrl: String,
        accessToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit>
}

/**
 * Implements the original Spring Boot UserBackupController contract:
 * POST /api/backup/upload (multipart file + optional note)
 * GET  /api/backup/list?page=&size=&keyword=
 * GET  /api/backup/download/{id} (authenticated raw backup JSON)
 * DELETE /api/backup/{id}
 */
class HttpCloudBackupApi(
    private val transport: AccountTransport = UrlConnectionAccountTransport(),
    private val zoneId: ZoneId = ZoneId.systemDefault(),
    private val boundaryFactory: () -> String = { "fitnote-${UUID.randomUUID()}" }
) : CloudBackupApi {
    override suspend fun upload(
        serverUrl: String,
        accessToken: String,
        fileName: String,
        content: String,
        note: String,
        timeoutMillis: Int,
        onProgress: (Int) -> Unit
    ): ApiResult<CloudBackupRecord> {
        val boundary = boundaryFactory()
        val safeFileName = fileName.replace("\"", "_").replace("\r", "_").replace("\n", "_")
        val body = buildMultipart(boundary, safeFileName, content, note)
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = "POST",
                    url = "${serverUrl.trimEnd('/')}/api/backup/upload",
                    bearerToken = accessToken,
                    contentType = "multipart/form-data; boundary=$boundary",
                    bodyBytes = body,
                    timeoutMillis = timeoutMillis,
                    onUploadProgress = onProgress
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return failureFor(error)
        }
        return when (val envelope = parseEnvelope(response)) {
            is ApiResult.Failure -> envelope
            is ApiResult.Success -> {
                val data = envelope.value.data
                if (data == null || !data.isJsonObject) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "上传响应缺少备份记录")
                } else {
                    runCatching { parseRecord(data.asJsonObject) }.fold(
                        onSuccess = { ApiResult.Success(it) },
                        onFailure = { failure(ApiFailureKind.INVALID_RESPONSE, "上传响应中的备份记录格式无效") }
                    )
                }
            }
        }
    }

    override suspend fun list(
        serverUrl: String,
        accessToken: String,
        page: Int,
        size: Int,
        keyword: String,
        timeoutMillis: Int
    ): ApiResult<CloudBackupPage> {
        val safePage = page.coerceAtLeast(1)
        val safeSize = size.coerceIn(1, 100)
        val query = buildString {
            append("page=").append(safePage)
            append("&size=").append(safeSize)
            if (keyword.isNotBlank()) {
                append("&keyword=").append(URLEncoder.encode(keyword.trim(), StandardCharsets.UTF_8))
            }
        }
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = "GET",
                    url = "${serverUrl.trimEnd('/')}/api/backup/list?$query",
                    bearerToken = accessToken,
                    timeoutMillis = timeoutMillis
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return failureFor(error)
        }
        return when (val envelope = parseEnvelope(response)) {
            is ApiResult.Failure -> envelope
            is ApiResult.Success -> {
                val data = envelope.value.data
                if (data == null || !data.isJsonObject) {
                    failure(ApiFailureKind.INVALID_RESPONSE, "备份列表响应缺少分页数据")
                } else {
                    runCatching { parsePage(data.asJsonObject) }.fold(
                        onSuccess = { ApiResult.Success(it) },
                        onFailure = { failure(ApiFailureKind.INVALID_RESPONSE, "备份列表响应格式无效") }
                    )
                }
            }
        }
    }

    override suspend fun download(
        serverUrl: String,
        accessToken: String,
        id: Long,
        timeoutMillis: Int,
        onProgress: (Int) -> Unit
    ): ApiResult<String> {
        val response = try {
            transport.executeBinary(
                AccountBinaryRequest(
                    method = "GET",
                    url = "${serverUrl.trimEnd('/')}/api/backup/download/$id",
                    bearerToken = accessToken,
                    timeoutMillis = timeoutMillis,
                    onDownloadProgress = onProgress,
                    maxResponseBytes = MAX_CLOUD_BACKUP_BYTES
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return failureFor(error)
        }
        if (response.status == 401 || response.status == 403) {
            return failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或已过期，请重新登录账号", response.status)
        }
        val text = try {
            response.body.decodeToString(throwOnInvalidSequence = true)
        } catch (_: CharacterCodingException) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "下载的备份不是有效的 UTF-8 文本", response.status)
        }
        if (response.status !in 200..299) {
            return failureFromDownloadResponse(response, text)
        }
        if (looksLikeResultEnvelope(text)) {
            return when (val envelope = parseEnvelope(AccountHttpResponse(response.status, text))) {
                is ApiResult.Failure -> envelope
                is ApiResult.Success ->
                    failure(ApiFailureKind.INVALID_RESPONSE, "下载接口返回了结果包装而不是备份文件", response.status)
            }
        }
        if (text.isBlank()) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "下载的备份文件为空", response.status)
        }
        return ApiResult.Success(text)
    }

    override suspend fun delete(
        serverUrl: String,
        accessToken: String,
        id: Long,
        timeoutMillis: Int
    ): ApiResult<Unit> {
        val response = try {
            transport.execute(
                AccountHttpRequest(
                    method = "DELETE",
                    url = "${serverUrl.trimEnd('/')}/api/backup/$id",
                    bearerToken = accessToken,
                    timeoutMillis = timeoutMillis
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            return failureFor(error)
        }
        return when (val envelope = parseEnvelope(response)) {
            is ApiResult.Failure -> envelope
            is ApiResult.Success -> ApiResult.Success(Unit)
        }
    }

    private data class Envelope(
        val code: Int?,
        val message: String?,
        val data: JsonElement?
    )

    private fun parseEnvelope(response: AccountHttpResponse): ApiResult<Envelope> {
        if (response.status == 401 || response.status == 403) {
            return failure(ApiFailureKind.UNAUTHORIZED, "登录状态无效或已过期，请重新登录账号", response.status)
        }
        val root = try {
            JsonParser.parseString(response.body) as? JsonObject
        } catch (_: JsonParseException) {
            null
        } catch (_: RuntimeException) {
            null
        }
        if (response.status !in 200..299) {
            val reason = root?.string("message")?.takeIf { it.isNotBlank() }
                ?: "服务器返回 HTTP ${response.status}"
            return failure(ApiFailureKind.SERVER, reason, response.status)
        }
        if (root == null) {
            return failure(ApiFailureKind.INVALID_RESPONSE, "服务器响应不是有效的 JSON 契约", response.status)
        }
        val code = root.int("code")
        val message = root.string("message")
        if (code != 200) {
            val kind = if (code == 401 || code == 403) ApiFailureKind.UNAUTHORIZED else ApiFailureKind.SERVER
            return ApiResult.Failure(
                kind,
                message?.takeIf { it.isNotBlank() } ?: "服务器拒绝了备份请求",
                code
            )
        }
        return ApiResult.Success(Envelope(code, message, root.get("data")))
    }

    private fun parsePage(data: JsonObject): CloudBackupPage {
        val array = data.get("records") as? JsonArray
            ?: data.get("list") as? JsonArray
            ?: throw IllegalArgumentException("Backup page is missing its records array")
        val records = array.mapNotNull { element ->
            (element as? JsonObject)?.let { runCatching { parseRecord(it) }.getOrNull() }
        }
        if (array.size() > 0 && records.size != array.size()) {
            throw IllegalArgumentException("Backup page contains an invalid record")
        }
        val total = data.long("total")
            ?: throw IllegalArgumentException("Backup page is missing total")
        if (total !in records.size.toLong()..Int.MAX_VALUE.toLong()) {
            throw IllegalArgumentException("Backup page total is invalid")
        }
        return CloudBackupPage(total.toInt(), records)
    }

    private fun parseRecord(obj: JsonObject): CloudBackupRecord {
        val createTimeElement = obj.get("createTime")
        val createTimeRaw = when {
            createTimeElement == null || createTimeElement.isJsonNull -> ""
            createTimeElement.isJsonPrimitive -> createTimeElement.asString
            createTimeElement.isJsonArray -> createTimeElement.asJsonArray.joinToString("-") { it.asString }
            else -> ""
        }
        require(createTimeRaw.isNotBlank()) { "Backup record is missing createTime" }
        val id = obj.long("id") ?: throw IllegalArgumentException("Backup record is missing id")
        val fileName = obj.string("fileName")?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("Backup record is missing fileName")
        val fileSize = obj.long("fileSize")?.takeIf { it > 0L }
            ?: throw IllegalArgumentException("Backup record is missing fileSize")
        return CloudBackupRecord(
            id = id,
            fileName = fileName,
            fileSize = fileSize,
            backupType = obj.int("backupType"),
            version = obj.string("version"),
            totalDays = obj.int("totalDays") ?: 0,
            totalTemplates = obj.int("totalTemplates") ?: 0,
            totalActions = obj.int("totalActions") ?: 0,
            totalVolumeKg = obj.double("totalVolumeKg"),
            remark = obj.string("remark")?.takeIf { it.isNotBlank() },
            createTime = createTimeRaw,
            createTimeMillis = parseTimeMillis(createTimeElement, zoneId)
        )
    }

    private fun buildMultipart(
        boundary: String,
        fileName: String,
        content: String,
        note: String
    ): ByteArray {
        val output = ByteArrayOutputStream()
        fun writeText(value: String) = output.write(value.toByteArray(StandardCharsets.UTF_8))
        writeText("--$boundary\r\n")
        writeText("Content-Disposition: form-data; name=\"file\"; filename=\"$fileName\"\r\n")
        writeText("Content-Type: application/json; charset=utf-8\r\n\r\n")
        output.write(content.toByteArray(StandardCharsets.UTF_8))
        writeText("\r\n")
        if (note.isNotBlank()) {
            writeText("--$boundary\r\n")
            writeText("Content-Disposition: form-data; name=\"note\"\r\n")
            writeText("Content-Type: text/plain; charset=utf-8\r\n\r\n")
            output.write(note.trim().toByteArray(StandardCharsets.UTF_8))
            writeText("\r\n")
        }
        writeText("--$boundary--\r\n")
        return output.toByteArray()
    }

    private fun failureFromDownloadResponse(response: AccountBinaryResponse, text: String): ApiResult.Failure {
        val root = runCatching { JsonParser.parseString(text) as? JsonObject }.getOrNull()
        val code = root?.int("code")
        val reason = root?.string("message")?.takeIf { it.isNotBlank() }
            ?: "服务器返回 HTTP ${response.status}"
        val status = if (code in 400..599) code else response.status
        val kind = if (status == 401 || status == 403) ApiFailureKind.UNAUTHORIZED else ApiFailureKind.SERVER
        return failure(kind, reason, status)
    }

    private fun looksLikeResultEnvelope(text: String): Boolean {
        val prefix = text.trimStart().take(128)
        return RESULT_CODE_PREFIX.containsMatchIn(prefix)
    }

    private fun failureFor(error: Throwable): ApiResult.Failure {
        val causes = generateSequence(error) { it.cause }.toList()
        return when {
            causes.any { it is SocketTimeoutException } ->
                failure(ApiFailureKind.TIMEOUT, "连接服务器超时，请检查网络或地址")
            causes.any { it is UnknownHostException } ->
                failure(ApiFailureKind.NETWORK, "无法解析服务器主机名")
            causes.any { it is SSLException } ->
                failure(ApiFailureKind.NETWORK, "安全连接失败，请检查 HTTPS 证书")
            causes.any { it is ConnectException } ->
                failure(ApiFailureKind.NETWORK, "无法连接服务器，请检查地址、端口和服务状态")
            causes.any { it is java.net.MalformedURLException || it is IllegalArgumentException } ->
                failure(ApiFailureKind.INVALID_ADDRESS, "服务器地址无效")
            causes.any { it.message?.contains("安全大小限制") == true } ->
                failure(ApiFailureKind.INVALID_RESPONSE, "云端备份超过安全下载大小限制")
            else ->
                failure(ApiFailureKind.NETWORK, error.message?.takeIf { it.isNotBlank() } ?: "网络请求失败")
        }
    }

    private fun failure(kind: ApiFailureKind, message: String, status: Int? = null) =
        ApiResult.Failure(kind, message, status)

    private companion object {
        const val MAX_CLOUD_BACKUP_BYTES = 30_000_000
        val RESULT_CODE_PREFIX = Regex("""^\{\s*"code"\s*:""")
    }
}

private fun JsonObject.string(name: String): String? {
    val value = get(name) ?: return null
    if (value.isJsonNull || !value.isJsonPrimitive) return null
    return runCatching { value.asString }.getOrNull()
}

private fun JsonObject.int(name: String): Int? = string(name)?.toIntOrNull()

private fun JsonObject.long(name: String): Long? = string(name)?.toLongOrNull()

private fun JsonObject.double(name: String): Double? = string(name)?.toDoubleOrNull()

private fun parseTimeMillis(element: JsonElement?, zoneId: ZoneId): Long? {
    if (element == null || element.isJsonNull) return null
    if (element.isJsonArray) {
        val values = element.asJsonArray.mapNotNull { runCatching { it.asInt }.getOrNull() }
        if (values.size < 3) return null
        return runCatching {
            val nano = values.getOrNull(6)?.coerceIn(0, 999_999_999) ?: 0
            LocalDateTime.of(
                values[0],
                values[1],
                values[2],
                values.getOrNull(3) ?: 0,
                values.getOrNull(4) ?: 0,
                values.getOrNull(5) ?: 0,
                nano
            ).atZone(zoneId).toInstant().toEpochMilli()
        }.getOrNull()
    }
    if (!element.isJsonPrimitive) return null
    val raw = runCatching { element.asString }.getOrNull()?.trim().orEmpty()
    if (raw.isEmpty()) return null
    if (raw.all { it.isDigit() }) return raw.toLongOrNull()
    return runCatching {
        OffsetDateTime.parse(raw).toInstant().toEpochMilli()
    }.recoverCatching {
        LocalDateTime.parse(raw.replace(' ', 'T')).atZone(zoneId).toInstant().toEpochMilli()
    }.getOrNull()
}
