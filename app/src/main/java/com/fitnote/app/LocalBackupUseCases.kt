package com.fitnote.app

import android.app.Application
import com.fitnote.app.backup.BackupGateway
import com.fitnote.app.backup.FileBackupBaselineStore
import com.fitnote.app.backup.IncrementalBackupService
import com.fitnote.app.backup.PreparedBackup
import java.io.File

/**
 * Creates compatible backups and owns the successful-exchange baseline. Private
 * auto recovery points deliberately never advance that baseline.
 */
internal class LocalBackupUseCases(
    private val app: Application,
    private val gateway: BackupGateway
) {
    private val incrementalBackups = IncrementalBackupService(
        exportFull = { gateway.export() },
        baselineStore = FileBackupBaselineStore(
            File(app.filesDir, "backups/last-successful-baseline.json")
        )
    )

    suspend fun prepare(backupType: String): PreparedBackup =
        if (backupType.equals("incremental", ignoreCase = true)) {
            incrementalBackups.prepareIncremental()
        } else {
            incrementalBackups.prepareFull()
        }

    suspend fun prepareFull(): PreparedBackup = incrementalBackups.prepareFull()

    fun recordSuccessfulBackup(prepared: PreparedBackup) {
        incrementalBackups.recordSuccessfulBackup(prepared.snapshotToCommit)
    }

    suspend fun saveAutoBackup(key: String) {
        // Private recovery points are not exchange baselines. Advancing the incremental baseline
        // here would make a completed workout disappear from the next cross-device backup.
        gateway.saveAutoBackup(key, File(app.filesDir, "auto_backups"))
    }
}
