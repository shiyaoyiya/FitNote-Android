package com.fitnote.app.cloudbackup

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val cloudBackupTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
private val cloudUploadTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")

fun formatCloudBackupTime(record: CloudBackupRecord, zoneId: ZoneId = ZoneId.systemDefault()): String =
    record.createTimeMillis?.let { formatCloudBackupEpochMillis(it, zoneId) }
        ?: record.createTime.takeIf { it.isNotBlank() }
        ?: "时间未知"

fun formatCloudBackupEpochMillis(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
    cloudBackupTimeFormatter.format(Instant.ofEpochMilli(millis).atZone(zoneId))

fun formatCloudBackupCompletionTime(millis: Long, zoneId: ZoneId = ZoneId.systemDefault()): String =
    cloudUploadTimeFormatter.format(Instant.ofEpochMilli(millis).atZone(zoneId))

fun formatCloudBackupSize(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0)
    return when {
        safe < 1_024 -> "$safe B"
        safe < 1_024 * 1_024 -> String.format(Locale.US, "%.1f KB", safe / 1_024.0)
        else -> String.format(Locale.US, "%.2f MB", safe / (1_024.0 * 1_024.0))
    }
}

fun CloudBackupRecord.summaryText(): String {
    val base = "$totalDays 个训练日 · $totalTemplates 个模板 · $totalActions 个动作"
    val volume = totalVolumeKg?.takeIf { it > 0.0 } ?: return base
    val volumeText = if (volume == volume.toLong().toDouble()) {
        volume.toLong().toString()
    } else {
        String.format(Locale.US, "%.1f", volume)
    }
    return "$base · 总容量 $volumeText kg"
}
