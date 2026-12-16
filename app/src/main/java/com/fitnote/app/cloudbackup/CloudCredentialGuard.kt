package com.fitnote.app.cloudbackup

import com.fitnote.app.account.AccountSession
import java.util.concurrent.atomic.AtomicLong

/**
 * Owns the credential used by every cloud request and a monotonically increasing
 * generation. Coordinators compare both values before publishing late responses.
 */
internal class CloudCredentialGuard {
    @Volatile
    private var credential: CloudCredential? = null

    private val generation = AtomicLong()

    fun current(): CloudCredential? = credential

    fun generation(): Long = generation.get()

    fun replace(next: CloudCredential?): Boolean {
        if (next == credential) return false
        generation.incrementAndGet()
        credential = next
        return true
    }

    fun isCurrent(credential: CloudCredential, expectedGeneration: Long): Boolean =
        generation.get() == expectedGeneration && this.credential == credential

    suspend fun expire(
        credential: CloudCredential,
        expectedGeneration: Long,
        onSessionExpired: suspend (AccountSession, String) -> Unit
    ) {
        if (isCurrent(credential, expectedGeneration)) {
            onSessionExpired(
                credential.session,
                "云端请求发现账号会话已失效，请重新登录；本地训练和本地备份未改变"
            )
        }
    }
}
