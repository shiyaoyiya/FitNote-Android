package com.fitnote.app.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.fitnote.app.account.ApiFailureKind
import com.fitnote.app.account.ApiResult
import com.fitnote.app.platform.AppForegroundTracker
import com.google.gson.JsonParser
import com.google.gson.JsonPrimitive
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/** Version manifest served from the official static file (see docs/update/README.md). */
data class UpdateManifest(
    val versionCode: Int,
    val versionName: String,
    val apkUrl: String,
    val notes: String,
    val sha256: String,
    val minVersionCode: Int? = null,
    val force: Boolean = false,
    val sizeBytes: Long? = null
) {
    fun isForce(currentVersionCode: Long): Boolean =
        force || (minVersionCode != null && currentVersionCode < minVersionCode)
}

sealed interface UpdatePhase {
    data object Idle : UpdatePhase
    data object Checking : UpdatePhase
    data object UpToDate : UpdatePhase
    data class Available(val manifest: UpdateManifest) : UpdatePhase
    data class Downloading(val manifest: UpdateManifest, val progress: Int) : UpdatePhase
    data class Downloaded(val manifest: UpdateManifest, val apkPath: String) : UpdatePhase
    data class Failed(val manifest: UpdateManifest?, val message: String) : UpdatePhase
}

/** Fetches and parses the static update manifest. */
class UpdateApi {
    suspend fun fetch(url: String, timeoutMillis: Int = 8_000): ApiResult<UpdateManifest> {
        val body = try {
            kotlinx.coroutines.withContext(Dispatchers.IO) {
                val connection = URL(url).openConnection() as HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.connectTimeout = timeoutMillis
                    connection.readTimeout = timeoutMillis
                    connection.setRequestProperty("Accept", "application/json")
                    connection.setRequestProperty("Cache-Control", "no-cache")
                    val status = connection.responseCode
                    if (status !in 200..299) {
                        return@withContext ApiResult.Failure(
                            ApiFailureKind.SERVER,
                            "更新服务器返回 HTTP $status",
                            status
                        )
                    }
                    connection.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
                } finally {
                    connection.disconnect()
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Throwable) {
            return ApiResult.Failure(ApiFailureKind.NETWORK, "无法连接更新服务器，请检查网络后重试")
        }
        if (body is ApiResult.Failure) return body
        val text = body as String
        return parseManifest(text)
    }

    fun parseManifest(raw: String): ApiResult<UpdateManifest> {
        val json = try {
            JsonParser.parseString(raw).asJsonObject
        } catch (_: Throwable) {
            return ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "更新清单格式无效")
        }
        fun primitive(key: String): JsonPrimitive? =
            json.get(key)?.takeIf { it.isJsonPrimitive }?.asJsonPrimitive

        val versionCode = primitive("versionCode")?.asString?.trim()?.toIntOrNull() ?: -1
        val versionName = primitive("versionName")?.asString?.trim().orEmpty()
        val apkUrl = primitive("apkUrl")?.asString?.trim().orEmpty()
        val sha256 = primitive("sha256")?.asString?.trim().orEmpty()
        if (versionCode <= 0 || versionName.isEmpty() || apkUrl.isEmpty()) {
            return ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "更新清单缺少必要字段")
        }
        val lowerUrl = apkUrl.lowercase()
        if (!lowerUrl.startsWith("http://") && !lowerUrl.startsWith("https://")) {
            return ApiResult.Failure(ApiFailureKind.INVALID_RESPONSE, "更新清单里的下载地址无效")
        }
        val minVersion = primitive("minVersionCode")?.asString?.trim()?.toIntOrNull()?.takeIf { it > 0 }
        val size = primitive("sizeBytes")?.asString?.trim()?.toLongOrNull()?.takeIf { it > 0 }
        val force = primitive("force")?.let { runCatching { it.asBoolean }.getOrDefault(false) } ?: false
        return ApiResult.Success(
            UpdateManifest(
                versionCode = versionCode,
                versionName = versionName,
                apkUrl = apkUrl,
                notes = primitive("notes")?.asString?.trim().orEmpty(),
                sha256 = sha256.lowercase(),
                minVersionCode = minVersion,
                force = force,
                sizeBytes = size
            )
        )
    }
}

/**
 * Process-wide coordinator for the in-app updater.
 *
 * - 正式包：冷启动静默检查，清单 versionCode 严格大于当前版本才算可更新。
 * - 调试包（applicationId 以 ".debug" 结尾）：冷启动仍静默跳过，但手动「检查更新」会走真实检查，
 *   且 versionCode ≥ 当前版本即视为可更新，方便用线上的 .debug 安装包自测下载 / 校验 / 安装全流程。
 *   调试包只能安装包名同为 .debug 的 APK（下载服务会校验包名，避免误装成正式版）。
 */
object UpdateCenter {
    /** Static manifest on the official FitNote server (fixed; never follows the user-editable account server). */
    const val MANIFEST_URL = "http://47.106.64.79:814/fitnote/update.json"

    /**
     * 调试包专用清单：与正式版清单 update.json 完全分开，调试更新只写这份，
     * 调试包永远不会把调试版本推给正式版用户。
     */
    const val DEBUG_MANIFEST_URL = "http://47.106.64.79:814/fitnote/update-debug.json"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val api = UpdateApi()
    private val _phase = MutableStateFlow<UpdatePhase>(UpdatePhase.Idle)
    val phase: StateFlow<UpdatePhase> = _phase
    private val _dialogVisible = MutableStateFlow(false)
    val dialogVisible: StateFlow<Boolean> = _dialogVisible

    @Volatile
    private var entryCheckInFlight = false

    /** 本次前台会话内已点过「稍后」的版本；下次重新进入前台会清空，再次自动弹窗。 */
    @Volatile
    private var sessionDismissedVersion: Int? = null

    fun isReleaseBuild(context: Context): Boolean = !context.applicationContext.packageName.endsWith(".debug")

    /** 正式包读 update.json，调试包（包名 .debug 结尾）只读 update-debug.json。 */
    fun manifestUrl(context: Context): String =
        if (isReleaseBuild(context)) MANIFEST_URL else DEBUG_MANIFEST_URL

    fun currentVersionCode(context: Context): Long = runCatching {
        val info = context.applicationContext.packageManager.getPackageInfo(context.applicationContext.packageName, 0)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
    }.getOrDefault(0L)

    fun currentVersionName(context: Context): String = runCatching {
        context.applicationContext.packageManager
            .getPackageInfo(context.applicationContext.packageName, 0).versionName.orEmpty()
    }.getOrDefault("")

    /**
     * 每次进入前台（冷启动或从后台返回）调用：静默拉清单，确实有新版本才自动弹更新弹窗。
     * 自动弹窗一律严格判断清单 versionCode 大于当前已安装版本（正式包、调试包相同），
     * 已安装的版本即使清单同号也不会再弹「已下载」；调试包「同版本可更新」的自测规则只在手动检查时生效。
     * 已勾选「不再提醒此版本」或本次前台已点过「稍后」时不再自动弹，强制更新不受限制；
     * 手动「检查更新」不受影响，始终会弹出结果。
     */
    fun onAppForeground(context: Context) {
        val app = context.applicationContext
        if (entryCheckInFlight) return
        if (_dialogVisible.value) return
        val currentPhase = _phase.value
        if (currentPhase is UpdatePhase.Downloading || currentPhase is UpdatePhase.Checking) return
        entryCheckInFlight = true
        sessionDismissedVersion = null
        pruneInstalledDownload(app)
        clearStalePhase(app)
        scope.launch {
            try {
                val result = api.fetch(manifestUrl(app))
                if (result !is ApiResult.Success) return@launch
                val manifest = result.value
                if (manifest.versionCode <= currentVersionCode(app)) return@launch
                if (_phase.value is UpdatePhase.Downloading) return@launch
                val force = manifest.isForce(currentVersionCode(app))
                if (!force) {
                    if (ignoredVersion(app) == manifest.versionCode) return@launch
                    if (sessionDismissedVersion == manifest.versionCode) return@launch
                }
                val downloaded = downloadedApkFor(app, manifest)
                _phase.value = if (downloaded != null) {
                    UpdatePhase.Downloaded(manifest, downloaded.absolutePath)
                } else {
                    UpdatePhase.Available(manifest)
                }
                if (_dialogVisible.value.not()) _dialogVisible.value = true
            } finally {
                entryCheckInFlight = false
            }
        }
    }

    /** 用户勾选「不再提醒」的版本号（-1 表示未设置）；只对该版本生效，更新版本号变化后自动失效。 */
    fun ignoredVersion(context: Context): Int =
        downloadPrefs(context).getInt(KEY_IGNORED_VERSION, -1)

    private fun setIgnoredVersion(context: Context, versionCode: Int) {
        downloadPrefs(context).edit().putInt(KEY_IGNORED_VERSION, versionCode).apply()
    }

    /** 用户取消勾选并关闭弹窗时清掉该版本的「不再提醒」，恢复之后的自动弹窗。 */
    private fun clearIgnoredVersion(context: Context, versionCode: Int) {
        val prefs = downloadPrefs(context)
        if (prefs.getInt(KEY_IGNORED_VERSION, -1) == versionCode) {
            prefs.edit().remove(KEY_IGNORED_VERSION).apply()
        }
    }

    /** 手动入口从「检查更新」行触发：始终打开弹窗并展示结果，不受「不再提醒」影响。 */
    fun manualCheck(context: Context) {
        val app = context.applicationContext
        _dialogVisible.value = true
        if (_phase.value is UpdatePhase.Downloading) return
        pruneInstalledDownload(app)
        clearStalePhase(app)
        _phase.value = UpdatePhase.Checking
        scope.launch(Dispatchers.IO) {
            when (val result = api.fetch(manifestUrl(app))) {
                is ApiResult.Success -> {
                    val manifest = result.value
                    if (isNewerThanInstalled(app, manifest)) {
                        val downloaded = downloadedApkFor(app, manifest)
                        _phase.value = if (downloaded != null) {
                            UpdatePhase.Downloaded(manifest, downloaded.absolutePath)
                        } else {
                            UpdatePhase.Available(manifest)
                        }
                    } else {
                        _phase.value = UpdatePhase.UpToDate
                    }
                }
                is ApiResult.Failure -> _phase.value = UpdatePhase.Failed(null, result.message)
            }
        }
    }

    /** 正式包：严格大于当前 versionCode；调试包（手动检查）：同版本也算，便于自测整条更新链路。 */
    private fun isNewerThanInstalled(context: Context, manifest: UpdateManifest): Boolean {
        val current = currentVersionCode(context)
        return if (isReleaseBuild(context)) manifest.versionCode > current else manifest.versionCode >= current
    }

    fun startDownload(context: Context) {
        val app = context.applicationContext
        val manifest = when (val current = _phase.value) {
            is UpdatePhase.Available -> current.manifest
            is UpdatePhase.Failed -> current.manifest
            is UpdatePhase.Downloaded -> null
            else -> null
        } ?: return
        // 点击“立即更新”后弹窗立即收起，下载进度改由通知栏常驻展示。
        _dialogVisible.value = false
        _phase.value = UpdatePhase.Downloading(manifest, 0)
        val intent = Intent(app, UpdateDownloadService::class.java)
            .setAction(UpdateDownloadService.ACTION_START)
            .putExtra(UpdateDownloadService.EXTRA_VERSION_CODE, manifest.versionCode)
            .putExtra(UpdateDownloadService.EXTRA_VERSION_NAME, manifest.versionName)
            .putExtra(UpdateDownloadService.EXTRA_APK_URL, manifest.apkUrl)
            .putExtra(UpdateDownloadService.EXTRA_SHA256, manifest.sha256)
        runCatching { app.startForegroundService(intent) }
    }

    fun cancelDownload(context: Context) {
        val app = context.applicationContext
        val manifest = (phase.value as? UpdatePhase.Downloading)?.manifest
        runCatching {
            app.startService(Intent(app, UpdateDownloadService::class.java).setAction(UpdateDownloadService.ACTION_CANCEL))
        }
        if (manifest != null && _phase.value is UpdatePhase.Downloading) {
            _phase.value = UpdatePhase.Available(manifest)
        }
    }

    /**
     * 关闭更新弹窗。强制更新不可关闭。
     * @param neverRemind 用户在弹窗里勾选了「不再提醒此版本」：持久记录该版本号，之后自动检查不再弹窗；
     *   未勾选（点「稍后」或点外部关闭）只在本次前台会话内抑制，下次重新进入前台仍会弹出。
     */
    fun dismiss(context: Context, neverRemind: Boolean = false) {
        val app = context.applicationContext
        val current = _phase.value
        if (current is UpdatePhase.Available && current.manifest.isForce(currentVersionCode(app))) return
        if (current is UpdatePhase.Downloaded && current.manifest.isForce(currentVersionCode(app))) return
        when (current) {
            is UpdatePhase.Available -> {
                if (neverRemind) {
                    setIgnoredVersion(app, current.manifest.versionCode)
                } else {
                    clearIgnoredVersion(app, current.manifest.versionCode)
                    sessionDismissedVersion = current.manifest.versionCode
                }
            }
            is UpdatePhase.Downloaded -> {
                if (neverRemind) {
                    setIgnoredVersion(app, current.manifest.versionCode)
                } else {
                    clearIgnoredVersion(app, current.manifest.versionCode)
                    sessionDismissedVersion = current.manifest.versionCode
                }
            }
            is UpdatePhase.UpToDate, is UpdatePhase.Failed -> _phase.value = UpdatePhase.Idle
            else -> Unit
        }
        _dialogVisible.value = false
    }

    /** Installs the downloaded APK; opens the "install unknown apps" page when permission is still missing. */
    fun installDownloaded(context: Context): Boolean {
        val downloaded = _phase.value as? UpdatePhase.Downloaded ?: return false
        val app = context.applicationContext
        val pm = app.packageManager
        if (!pm.canRequestPackageInstalls()) {
            val settings = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${app.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(settings) }
            return false
        }
        return launchInstaller(app, File(downloaded.apkPath))
    }

    fun launchInstaller(context: Context, apkFile: File): Boolean = runCatching {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
        true
    }.getOrDefault(false)

    // ---- callbacks from UpdateDownloadService ---------------------------------------------------

    fun onDownloadProgress(manifest: UpdateManifest, percent: Int) {
        if (_phase.value is UpdatePhase.Downloading) {
            _phase.value = UpdatePhase.Downloading(manifest, percent)
        }
    }

    fun onDownloadFinished(context: Context, manifest: UpdateManifest, apkFile: File) {
        val app = context.applicationContext
        downloadPrefs(app).edit()
            .putInt(KEY_DOWNLOADED_CODE, manifest.versionCode)
            .putString(KEY_DOWNLOADED_PATH, apkFile.absolutePath)
            .apply()
        _phase.value = UpdatePhase.Downloaded(manifest, apkFile.absolutePath)
        if (AppForegroundTracker.isForegroundNow()) {
            if (app.packageManager.canRequestPackageInstalls()) {
                launchInstaller(app, apkFile)
            } else {
                _dialogVisible.value = true
            }
        }
    }

    fun onDownloadFailed(context: Context, manifest: UpdateManifest, message: String) {
        _phase.value = UpdatePhase.Failed(manifest, message)
        _dialogVisible.value = true
    }

    fun onDownloadCanceled() {
        val manifest = (_phase.value as? UpdatePhase.Downloading)?.manifest ?: return
        _phase.value = UpdatePhase.Available(manifest)
    }

    fun onDownloadFailedWithoutManifest(message: String) {
        _phase.value = UpdatePhase.Failed(null, message)
        _dialogVisible.value = true
    }

    /** 已安装版本对应（或更旧）的已下载 APK 没有意义：删掉缓存文件并清掉下载记录，避免更新完成后仍弹「已下载」。 */
    private fun pruneInstalledDownload(context: Context) {
        val prefs = downloadPrefs(context)
        val code = prefs.getInt(KEY_DOWNLOADED_CODE, -1)
        if (code > 0 && code <= currentVersionCode(context)) {
            prefs.getString(KEY_DOWNLOADED_PATH, null)?.let { path ->
                runCatching { File(path).delete() }
            }
            prefs.edit().remove(KEY_DOWNLOADED_CODE).remove(KEY_DOWNLOADED_PATH).apply()
        }
    }

    /** 清掉仍停留在「新版本/已下载」但该版本其实已经装上的旧状态。 */
    private fun clearStalePhase(context: Context) {
        val current = currentVersionCode(context)
        val stale = when (val phase = _phase.value) {
            is UpdatePhase.Available -> phase.manifest.versionCode <= current
            is UpdatePhase.Downloaded -> phase.manifest.versionCode <= current
            else -> false
        }
        if (stale) _phase.value = UpdatePhase.Idle
    }

    private fun downloadedApkFor(context: Context, manifest: UpdateManifest): File? {
        val prefs = downloadPrefs(context)
        if (prefs.getInt(KEY_DOWNLOADED_CODE, -1) != manifest.versionCode) return null
        val path = prefs.getString(KEY_DOWNLOADED_PATH, null) ?: return null
        return File(path).takeIf { it.exists() && it.length() > 0L }
    }

    private fun downloadPrefs(context: Context) =
        context.applicationContext.getSharedPreferences("fitnote_update", Context.MODE_PRIVATE)

    private const val KEY_DOWNLOADED_CODE = "downloaded_version_code"
    private const val KEY_DOWNLOADED_PATH = "downloaded_apk_path"
    private const val KEY_IGNORED_VERSION = "ignored_version_code"
}