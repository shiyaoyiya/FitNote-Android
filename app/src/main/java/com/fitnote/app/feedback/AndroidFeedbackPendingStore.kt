package com.fitnote.app.feedback

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.fitnote.app.account.AndroidSecureSessionStore
import com.google.gson.Gson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidFeedbackPendingStore(
    context: Context,
    private val gson: Gson = Gson()
) : FeedbackPendingStore {
    private data class Envelope(
        val identity: String,
        val pending: PendingFeedback
    )

    private val preferences = context.applicationContext.getSharedPreferences(
        AndroidSecureSessionStore.PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun read(identity: String): PendingFeedback? {
        val encoded = preferences.getString(KEY_PENDING, null) ?: return null
        return runCatching {
            val parts = encoded.split(':', limit = 2)
            require(parts.size == 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            val clear = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            val envelope = gson.fromJson(clear, Envelope::class.java)
            envelope.pending.takeIf { identity == envelope.identity }
        }.getOrElse {
            clear()
            null
        }
    }

    @Synchronized
    override fun write(identity: String, pending: PendingFeedback) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val clear = gson.toJson(Envelope(identity, pending)).toByteArray(Charsets.UTF_8)
        val ciphertext = cipher.doFinal(clear)
        val encoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
            ":" + Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        preferences.edit(commit = true) { putString(KEY_PENDING, encoded) }
    }

    @Synchronized
    override fun clear() {
        preferences.edit(commit = true) { remove(KEY_PENDING) }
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
        const val KEY_PENDING = "feedback_pending_v1"
        const val KEY_ALIAS = "fitnote.feedback.pending.v1"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
