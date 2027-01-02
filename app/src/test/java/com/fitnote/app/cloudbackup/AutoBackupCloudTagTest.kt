package com.fitnote.app.cloudbackup

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AutoBackupCloudTagTest {
    private fun record(fileName: String, remark: String?) = CloudBackupRecord(
        id = 1L,
        fileName = fileName,
        fileSize = 1024L,
        backupType = 1,
        version = "1.0",
        totalDays = 1,
        totalTemplates = 0,
        totalActions = 0,
        totalVolumeKg = null,
        remark = remark,
        createTime = "2026-12-22 07:40:00",
        createTimeMillis = 0L
    )

    @Test
    fun autoUploadFileNameIsTaggedAsAuto() {
        assertTrue(isAutoBackupCloudRecord(record("fitnote-auto_2026-12-22-074000.json", null)))
        assertTrue(isAutoBackupCloudRecord(record("FITNOTE-AUTO_abc.json", "自动备份")))
        assertTrue(isAutoBackupCloudRecord(record("fitnote-auto_2027-01-03-080000.json", "自动备份")))
    }

    @Test
    fun autoUploadRemarkIsTaggedEvenWhenFileNameChanged() {
        assertTrue(isAutoBackupCloudRecord(record("backup_123.json", "自动备份")))
        // 旧版本写入的备注仍能识别
        assertTrue(isAutoBackupCloudRecord(record("backup_123.json", "每日自动备份")))
    }

    @Test
    fun manualBackupIsNotTaggedAsAuto() {
        assertFalse(isAutoBackupCloudRecord(record("fitnote-backup-2026-12-22.json", "手动备份")))
        assertFalse(isAutoBackupCloudRecord(record("backup_99.json", null)))
        assertFalse(isAutoBackupCloudRecord(record("fitnote-backup.json", "")))
    }
}