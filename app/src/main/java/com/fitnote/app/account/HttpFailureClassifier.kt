package com.fitnote.app.account

import java.net.ConnectException
import java.net.MalformedURLException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/**
 * Maps transport failures from the complete cause chain to the user-facing API vocabulary.
 * Feature APIs may customize wording, but classification lives in one place.
 */
object HttpFailureClassifier {
    fun classify(error: Throwable, messages: HttpFailureMessages = HttpFailureMessages()): ApiResult.Failure {
        val causes = generateSequence(error) { it.cause }.toList()
        return when {
            causes.any { it is SocketTimeoutException } ->
                ApiResult.Failure(ApiFailureKind.TIMEOUT, messages.timeout)
            causes.any { it is UnknownHostException } ->
                ApiResult.Failure(ApiFailureKind.NETWORK, messages.unknownHost)
            causes.any { it is SSLException } ->
                ApiResult.Failure(ApiFailureKind.NETWORK, messages.tls)
            causes.any { it is ConnectException } ->
                ApiResult.Failure(ApiFailureKind.NETWORK, messages.connect)
            causes.any { it is MalformedURLException || it is IllegalArgumentException } ->
                ApiResult.Failure(ApiFailureKind.INVALID_ADDRESS, messages.invalidAddress)
            else -> ApiResult.Failure(
                ApiFailureKind.NETWORK,
                error.message?.takeIf { it.isNotBlank() } ?: messages.fallback
            )
        }
    }
}

data class HttpFailureMessages(
    val timeout: String = "连接服务器超时，请检查网络或地址",
    val unknownHost: String = "无法解析服务器主机名",
    val tls: String = "安全连接失败，请检查 HTTPS 证书",
    val connect: String = "无法连接服务器，请检查地址、端口和服务状态",
    val invalidAddress: String = "服务器地址无效",
    val fallback: String = "网络请求失败"
)
