package com.fitnote.app.update

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.FileProvider
import com.fitnote.app.MainActivity
import com.fitnote.app.R
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Foreground dataSync downloader for in-app updates: shows progress / cancel in the
 * notification shade, verifies sha256, then either launches the system installer directly
 * (when the app is in the foreground) or posts a tappable "下载完成·点击安装" notification.
 */
class UpdateDownloadService : Service() {

    companion object {
        const val ACTION_START = "com.fitnote.app.update.action.START"
        const val ACTION_CANCEL = "com.fitnote.app.update.action.CANCEL"
        const val EXTRA_VERSION_CODE = "version_code"
        const val EXTRA_VERSION_NAME = "version_name"
        const val EXTRA_APK_URL = "apk_url"
        const val EXTRA_SHA256 = "sha256"

        private const val CHANNEL_ID = "app_update_download"
        private const val NOTIFICATION_ID = 4301
        private const val EXTRA_CANCEL_TARGET = "cancel_target"
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var downloadJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                cancelDownload()
                return START_NOT_STICKY
            }
            else -> {
                val versionCode = intent?.getIntExtra(EXTRA_VERSION_CODE, -1) ?: -1
                val versionName = intent?.getStringExtra(EXTRA_VERSION_NAME).orEmpty()
                val apkUrl = intent?.getStringExtra(EXTRA_APK_URL).orEmpty()
                val sha256 = intent?.getStringExtra(EXTRA_SHA256).orEmpty()
                if (versionCode <= 0 || versionName.isEmpty() || apkUrl.isEmpty()) {
                    UpdateCenter.onDownloadFailedWithoutManifest("更新参数无效，请重新检查更新")
                    stopSelf()
                    return START_NOT_STICKY
                }
                val manifest = UpdateManifest(
                    versionCode = versionCode,
                    versionName = versionName,
                    apkUrl = apkUrl,
                    notes = "",
                    sha256 = sha256
                )
                if (downloadJob?.isActive == true) return START_NOT_STICKY
                startDownload(manifest)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        downloadJob?.cancel()
        releaseWakeLock()
        super.onDestroy()
    }

    private fun startDownload(manifest: UpdateManifest) {
        // Must enter the foreground within 5s of startForegroundService().
        startForegroundCompat(buildProgressNotification(manifest, 0, indeterminate = true))
        acquireWakeLock()
        downloadJob = serviceScope.launch { doDownload(manifest) }
    }

    private suspend fun doDownload(manifest: UpdateManifest) {
        val updatesDir = File(cacheDir, "updates").apply { mkdirs() }
        val apkFile = File(updatesDir, "fitnote-${manifest.versionName}.apk")
        val partFile = File(updatesDir, "fitnote-${manifest.versionName}.apk.part")
        var connection: HttpURLConnection? = null
        try {
            if (partFile.exists()) partFile.delete()
            connection = (URL(manifest.apkUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = true
                setRequestProperty("Accept", "application/vnd.android.package-archive")
                setRequestProperty("Cache-Control", "no-cache")
            }
            val status = connection.responseCode
            if (status !in 200..299) {
                fail(manifest, partFile, "更新服务器返回 HTTP $status，请稍后重试")
                return
            }
            val totalBytes = connection.contentLengthLong.takeIf { it > 0L }
                ?: manifest.sizeBytes
                ?: -1L
            var downloaded = 0L
            var lastPercent = -1
            var lastNotifyAt = 0L
            connection.inputStream.use { input ->
                FileOutputStream(partFile).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    while (currentCoroutineContext().isActive) {
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloaded += read
                        val percent = if (totalBytes > 0L) ((downloaded * 100L) / totalBytes).toInt().coerceIn(0, 100) else -1
                        val now = System.currentTimeMillis()
                        if (percent != lastPercent && (now - lastNotifyAt >= 120L || percent == 100)) {
                            lastPercent = percent
                            lastNotifyAt = now
                            mainHandler.post {
                                if (downloadJob?.isActive == true) {
                                    updateProgressNotification(manifest, percent)
                                    UpdateCenter.onDownloadProgress(manifest, percent)
                                }
                            }
                        }
                    }
                    if (!currentCoroutineContext().isActive) {
                        // Coroutine cancelled: fall through to CancellationException handling below.
                        throw CancellationException("cancelled")
                    }
                    output.flush()
                }
            }
            // Verify sha256 before exposing the file to the installer.
            val expected = manifest.sha256.trim().lowercase()
            if (expected.isEmpty()) {
                fail(manifest, partFile, "更新清单缺少 sha256 校验值，已停止安装")
                return
            }
            val actual = sha256Of(partFile)
            if (!actual.equals(expected, ignoreCase = true)) {
                fail(manifest, partFile, "安装包校验失败（SHA-256 不匹配），文件可能已损坏，请重试")
                return
            }
            // 包名校验：下载到的 APK 必须与当前应用同包名（.debug 测试时防止把正式包/别的包盖上）。
            val archivePackage = runCatching {
                packageManager.getPackageArchiveInfo(partFile.absolutePath, 0)?.packageName
            }.getOrNull()
            if (archivePackage == null) {
                fail(manifest, partFile, "下载到的文件不是有效的安卓安装包，请检查更新清单里的 apkUrl")
                return
            }
            if (archivePackage != packageName) {
                fail(
                    manifest, partFile,
                    "安装包包名不匹配：下载到的是 $archivePackage，当前应用是 $packageName，已取消安装"
                )
                return
            }
            if (apkFile.exists()) apkFile.delete()
            if (!partFile.renameTo(apkFile)) {
                fail(manifest, partFile, "无法保存安装包，请清理存储空间后重试")
                return
            }
            onSuccess(manifest, apkFile)
        } catch (canceled: CancellationException) {
            // Cancel path cleans up in cancelDownload(); just exit quietly.
        } catch (_: Throwable) {
            fail(manifest, partFile, "下载失败，请检查网络后重试")
        } finally {
            runCatching { connection?.disconnect() }
            releaseWakeLock()
        }
    }

    private fun onSuccess(manifest: UpdateManifest, apkFile: File) {
        mainHandler.post {
            UpdateCenter.onDownloadFinished(this, manifest, apkFile)
            runCatching { startForegroundCompat(buildDoneNotification(manifest, apkFile)) }
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH) }
            stopSelf()
        }
    }

    private fun fail(manifest: UpdateManifest, partFile: File, message: String) {
        runCatching { if (partFile.exists()) partFile.delete() }
        mainHandler.post {
            UpdateCenter.onDownloadFailed(this, manifest, message)
            runCatching { startForegroundCompat(buildFailedNotification(manifest, message)) }
            runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_DETACH) }
            stopSelf()
        }
    }

    private fun cancelDownload() {
        downloadJob?.cancel()
        downloadJob = null
        val versionName = cancelVersionName
        if (versionName.isNotEmpty()) {
            runCatching {
                val part = File(File(cacheDir, "updates"), "fitnote-$versionName.apk.part")
                if (part.exists()) part.delete()
            }
        }
        UpdateCenter.onDownloadCanceled()
        runCatching { ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE) }
        releaseWakeLock()
        stopSelf()
    }

    /** Remembered so ACTION_CANCEL (a separate onStartCommand) can delete the `.part` file. */
    private var cancelVersionName: String = ""

    // ---- notifications ---------------------------------------------------------------------------

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(CHANNEL_ID, "应用更新下载", NotificationManager.IMPORTANCE_LOW).apply {
            description = "FitNote 新版本安装包的后台下载进度"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun startForegroundCompat(notification: Notification) {
        startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
    }

    private fun openAppIntent(): PendingIntent =
        PendingIntent.getActivity(
            this,
            21,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

    private fun cancelIntent(): PendingIntent {
        val intent = Intent(this, UpdateDownloadService::class.java)
            .setAction(ACTION_CANCEL)
            .putExtra(EXTRA_CANCEL_TARGET, cancelVersionName)
        return PendingIntent.getService(
            this,
            22,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildProgressNotification(manifest: UpdateManifest, percent: Int, indeterminate: Boolean): Notification {
        cancelVersionName = manifest.versionName
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("正在下载 FitNote v${manifest.versionName}")
            .setContentText(if (indeterminate || percent < 0) "正在连接更新服务器…" else "已下载 $percent%")
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_PROGRESS)
            .addAction(0, "取消", cancelIntent())
        if (indeterminate || percent < 0) {
            builder.setProgress(0, 0, true)
        } else {
            builder.setProgress(100, percent, false)
        }
        return builder.build()
    }

    private fun updateProgressNotification(manifest: UpdateManifest, percent: Int) {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        runCatching { manager.notify(NOTIFICATION_ID, buildProgressNotification(manifest, percent, indeterminate = percent < 0)) }
    }

    private fun buildDoneNotification(manifest: UpdateManifest, apkFile: File): Notification {
        val contentIntent = installIntent(apkFile)
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("FitNote v${manifest.versionName} 下载完成")
            .setContentText("点击安装新版本")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    /** Tap target of the "下载完成" notification: system installer when allowed, otherwise the permission page. */
    private fun installIntent(apkFile: File): PendingIntent {
        val intent = if (packageManager.canRequestPackageInstalls()) {
            runCatching {
                val uri: Uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", apkFile)
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            }.getOrElse {
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } else {
            Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return PendingIntent.getActivity(
            this,
            23,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun buildFailedNotification(manifest: UpdateManifest, message: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_download)
            .setContentTitle("FitNote v${manifest.versionName} 下载失败")
            .setContentText("$message · 点击重试")
            .setContentIntent(openAppIntent())
            .setAutoCancel(true)
            .setOngoing(false)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

    // ---- helpers ---------------------------------------------------------------------------------

    private fun acquireWakeLock() {
        runCatching {
            val pm = getSystemService(PowerManager::class.java)
            wakeLock = pm?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "FitNote:UpdateDownload")?.apply {
                setReferenceCounted(false)
                acquire(10 * 60 * 1000L)
            }
        }
    }

    private fun releaseWakeLock() {
        runCatching { wakeLock?.takeIf { it.isHeld }?.release() }
        wakeLock = null
    }

    private fun sha256Of(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}