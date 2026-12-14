package com.fitnote.app.account

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import androidx.core.content.edit
import com.google.gson.Gson
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

class AndroidAccountSettingsStore(context: Context) : AccountSettingsStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        "fitnote_account_preferences",
        Context.MODE_PRIVATE
    )

    override fun readServerUrl(): String =
        preferences.getString(KEY_SERVER_URL, null)?.takeIf { it.isNotBlank() }
            ?: AccountUrl.DEFAULT_SERVER

    override fun writeServerUrl(serverUrl: String) {
        preferences.edit { putString(KEY_SERVER_URL, serverUrl) }
    }

    private companion object {
        const val KEY_SERVER_URL = "server_url"
    }
}

/**
 * The token envelope is encrypted with a non-exportable Android Keystore AES-GCM key.
 * Only ciphertext is written to SharedPreferences; this preferences file is excluded
 * from Android cloud backup and device transfer in the XML backup rules.
 */
class AndroidSecureSessionStore(
    context: Context,
    private val gson: Gson = Gson()
) : SecureSessionStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE
    )

    @Synchronized
    override fun read(): AccountSession? {
        val encoded = preferences.getString(KEY_SESSION, null) ?: return null
        return runCatching {
            val parts = encoded.split(':', limit = 2)
            require(parts.size == 2)
            val iv = Base64.decode(parts[0], Base64.NO_WRAP)
            val ciphertext = Base64.decode(parts[1], Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(128, iv))
            val clear = cipher.doFinal(ciphertext).toString(Charsets.UTF_8)
            gson.fromJson(clear, AccountSession::class.java)
        }.getOrElse {
            clear()
            null
        }
    }

    @Synchronized
    override fun write(session: AccountSession) {
        val cipher = Cipher.getInstance(TRANSFORMATION)
        cipher.init(Cipher.ENCRYPT_MODE, secretKey())
        val ciphertext = cipher.doFinal(gson.toJson(session).toByteArray(Charsets.UTF_8))
        val encoded = Base64.encodeToString(cipher.iv, Base64.NO_WRAP) +
            ":" + Base64.encodeToString(ciphertext, Base64.NO_WRAP)
        preferences.edit(commit = true) { putString(KEY_SESSION, encoded) }
    }

    @Synchronized
    override fun clear() {
        preferences.edit(commit = true) { remove(KEY_SESSION) }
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

    companion object {
        const val PREFS_NAME = "fitnote_account_secure"
        private const val KEY_SESSION = "session"
        private const val KEY_ALIAS = "fitnote.account.session.v1"
        private const val TRANSFORMATION = "AES/GCM/NoPadding"
    }
}
