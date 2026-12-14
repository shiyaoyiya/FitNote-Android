package com.fitnote.app.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.google.gson.Gson
import java.io.File
import java.security.KeyStore
import java.security.MessageDigest
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Account-scoped profile and avatar cache. Both the text profile and last usable avatar bytes
 * are encrypted with a non-exportable Android Keystore key; only ciphertext reaches app files.
 */
class AndroidAccountProfileCache(
    context: Context,
    private val gson: Gson = Gson()
) : AccountProfileCacheStore {
    private val directory = File(context.applicationContext.filesDir, "account_profile_cache")

    @Synchronized
    override fun read(serverUrl: String, userId: String): CachedAccountProfile? {
        val file = fileFor(serverUrl, userId)
        if (!file.isFile) return null
        return runCatching {
            val ciphertext = file.readBytes()
            val clear = decrypt(ciphertext)
            gson.fromJson(clear, CachedAccountProfile::class.java)
                ?.takeIf { it.serverUrl == serverUrl && it.userId == userId }
        }.getOrNull()
    }

    @Synchronized
    override fun write(value: CachedAccountProfile) {
        if (!directory.exists() && !directory.mkdirs()) error("无法创建账号资料缓存目录")
        val encrypted = encrypt(gson.toJson(value).toByteArray(Charsets.UTF_8))
        val target = fileFor(value.serverUrl, value.userId)
        val temporary = File(directory, "${target.name}.tmp")
        temporary.writeBytes(encrypted)
        if (!temporary.renameTo(target)) {
            temporary.delete()
            error("无法替换账号资料缓存")
        }
    }

    @Synchronized
    override fun clear() {
        directory.listFiles()?.forEach { it.delete() }
    }

    private fun fileFor(serverUrl: String, userId: String): File {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$serverUrl\n$userId".toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        return File(directory, "$digest.bin")
    }

    private fun encrypt(clear: ByteArray): ByteArray {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ciphertext = cipher.doFinal(clear)
        return cipher.iv + ciphertext
    }

    private fun decrypt(encoded: ByteArray): String {
        require(encoded.size > IV_BYTES)
        val iv = encoded.copyOfRange(0, IV_BYTES)
        val ciphertext = encoded.copyOfRange(IV_BYTES, encoded.size)
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
        return cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
    }

    private fun secretKey(): SecretKey {
        val keyStore = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (keyStore.getKey(KEY_ALIAS, null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                    KEY_ALIAS,
                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT
                )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setRandomizedEncryptionRequired(true)
                    .build()
            )
            generateKey()
        }
    }

    private companion object {
        const val KEY_ALIAS = "fitnote.account.profile.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
    }
}
