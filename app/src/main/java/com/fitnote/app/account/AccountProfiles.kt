package com.fitnote.app.account

import com.fitnote.app.data.ActionEntity
import com.fitnote.app.data.DayEntity
import com.fitnote.app.data.DayTemplateEntity
import com.fitnote.app.data.EntryEntity
import com.fitnote.app.data.StageEntity
import com.fitnote.app.domain.TrainingSummaryCalculator
import kotlin.math.roundToLong

data class AccountProfile(
    val serverUrl: String,
    val userId: String,
    val username: String,
    val nickname: String = "",
    val avatarUrl: String = "",
    val emailMasked: String = "",
    val emailBound: Boolean = false,
    val registerTime: String = "",
    val refreshedAtMillis: Long = 0
) {
    val displayName: String get() = nickname.ifBlank { username }
}

data class CachedAccountProfile(
    val serverUrl: String,
    val userId: String,
    val profile: AccountProfile,
    val avatarBytes: ByteArray?,
    val cachedAtMillis: Long
)

data class AccountProfileSnapshot(
    val profile: AccountProfile,
    val avatarBytes: ByteArray?,
    val isCached: Boolean,
    val cachedAtMillis: Long
)

data class AvatarUpload(
    val bytes: ByteArray,
    val contentType: String,
    val filename: String
)

data class ProfileTrainingTotals(
    val trainingDays: Int,
    val volumeKg: Double
)

object ProfileTrainingTotalsCalculator {
    fun calculate(
        entries: List<EntryEntity>,
        stages: List<StageEntity>,
        actions: List<ActionEntity>,
        days: List<DayEntity>,
        dayTemplates: List<DayTemplateEntity>
    ): ProfileTrainingTotals {
        val facts = TrainingSummaryCalculator.strengthFacts(entries, stages, actions, days, dayTemplates)
        return ProfileTrainingTotals(
            trainingDays = facts.map { it.date }.distinct().size,
            volumeKg = roundProfileTwo(facts.sumOf { it.volumeKg })
        )
    }
}

interface AccountProfileApi {
    suspend fun getProfile(serverUrl: String, accessToken: String, timeoutMillis: Int): ApiResult<AccountProfile>
    suspend fun updateNickname(
        serverUrl: String,
        accessToken: String,
        nickname: String,
        timeoutMillis: Int
    ): ApiResult<AccountProfile>

    suspend fun uploadAvatar(
        serverUrl: String,
        accessToken: String,
        upload: AvatarUpload,
        timeoutMillis: Int
    ): ApiResult<String>

    suspend fun downloadAvatar(
        serverUrl: String,
        avatarUrl: String,
        timeoutMillis: Int
    ): ApiResult<ByteArray>
}

interface AccountProfileCacheStore {
    fun read(serverUrl: String, userId: String): CachedAccountProfile?
    fun write(value: CachedAccountProfile)
    fun clear()
}

internal object NoOpAccountProfileCache : AccountProfileCacheStore {
    override fun read(serverUrl: String, userId: String): CachedAccountProfile? = null
    override fun write(value: CachedAccountProfile) = Unit
    override fun clear() = Unit
}

internal object AccountProfileValidation {
    const val MAX_AVATAR_BYTES = 5 * 1024 * 1024
    private val allowedTypes = setOf("image/png", "image/jpeg", "image/webp", "image/gif")

    fun nicknameError(value: String): String? {
        val trimmed = value.trim()
        return when {
            trimmed.length !in 1..30 -> "昵称需为 1-30 个字符"
            trimmed.any { it.isISOControl() } -> "昵称包含不支持的控制字符"
            else -> null
        }
    }

    fun avatarError(upload: AvatarUpload): String? = when {
        upload.bytes.isEmpty() -> "头像文件为空"
        upload.bytes.size > MAX_AVATAR_BYTES -> "头像不能超过 5MB"
        upload.contentType.lowercase() !in allowedTypes -> "仅支持 png、jpg、webp 或 gif 图片"
        !looksLikeSupportedImage(upload.bytes) -> "头像文件内容与支持的图片格式不符"
        upload.filename.isBlank() || upload.filename.any { it == '\r' || it == '\n' || it == '\u0000' } ->
            "头像文件名无效"
        else -> null
    }

    fun looksLikeSupportedImage(bytes: ByteArray): Boolean {
        fun startsWith(prefix: ByteArray): Boolean =
            bytes.size >= prefix.size && prefix.indices.all { bytes[it] == prefix[it] }
        val png = byteArrayOf(0x89.toByte(), 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a)
        val jpeg = byteArrayOf(0xff.toByte(), 0xd8.toByte(), 0xff.toByte())
        val gif = "GIF8".toByteArray(Charsets.US_ASCII)
        val webp = "RIFF".toByteArray(Charsets.US_ASCII)
        return startsWith(png) || startsWith(jpeg) || startsWith(gif) ||
            (startsWith(webp) && bytes.size >= 12 &&
                bytes.copyOfRange(8, 12).contentEquals("WEBP".toByteArray(Charsets.US_ASCII)))
    }
}

private fun roundProfileTwo(value: Double): Double = (value * 100.0).roundToLong() / 100.0
