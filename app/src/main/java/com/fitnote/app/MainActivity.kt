package com.fitnote.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.database.ContentObserver
import android.graphics.Bitmap
import android.graphics.drawable.ColorDrawable
import android.os.Handler
import android.os.Looper
import android.os.Bundle
import android.provider.Settings
import android.os.PowerManager
import android.view.PixelCopy
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewmodel.compose.viewModel
import com.fitnote.app.community.ShareDeepLink
import com.fitnote.app.data.SettingsStore
import com.fitnote.app.data.ThemeModeCache
import com.fitnote.app.domain.SystemVisualState
import com.fitnote.app.platform.AppForegroundTracker
import com.fitnote.app.platform.RestCountdownPrompt
import com.fitnote.app.platform.RestOverlayContract
import com.fitnote.app.platform.TimerScheduler
import com.fitnote.app.reminders.TrainingReminderContract
import com.fitnote.app.ui.FitNoteRoot
import com.fitnote.app.ui.theme.FitNoteTheme
import com.fitnote.app.ui.theme.LocalThemeModeSwitcher
import com.fitnote.app.ui.theme.ThemeModeSwitcher
import com.fitnote.app.ui.theme.ThemeRevealController
import com.fitnote.app.ui.theme.ThemeRevealOverlay
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val pendingWorkoutDate = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        AppForegroundTracker.attach(application)
        // 在 super.onCreate 之前就按已保存主题选定窗口主题：首帧背景、系统启动画面都直接是正确
        // 的底色，不会再出现“先深色/先白屏，再跳到设置里的浅色”。
        val themeCache = ThemeModeCache(this)
        var cachedMode = themeCache.read()?.trim()?.lowercase()
        if (themeCache.needsDefaultLightMigration()) {
            // 首次升级到“默认浅色”的版本：首帧直接按浅色启动，后续由 FitNoteViewModel 落库并打标记。
            cachedMode = "light"
        } else if (cachedMode == null) {
            // 缓存缺失（首次安装 / 升级后第一次启动）：同步读一次已持久化的主题（DataStore 很小，
            // 正常几毫秒，带 400ms 超时兜底），写回缓存后再决定窗口主题与首帧主题，
            // 避免“先按某个猜测主题画出来，再跳到真实设置”造成深色闪屏。
            val persisted = runCatching {
                kotlinx.coroutines.runBlocking(Dispatchers.IO) {
                    kotlinx.coroutines.withTimeoutOrNull(400L) {
                        SettingsStore(applicationContext).settings.first().themeMode
                    }
                }
            }.getOrNull()
            if (!persisted.isNullOrBlank()) {
                themeCache.write(persisted)
                cachedMode = persisted.trim().lowercase()
            }
        }
        val systemDark = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES
        // 没有任何持久化值时，DataStore 的默认值就是 "system"，这里保持一致按系统主题启动。
        val launchDark = when (cachedMode) {
            "dark" -> true
            "light" -> false
            else -> systemDark
        }
        setTheme(if (launchDark) R.style.Theme_FitNote_Dark else R.style.Theme_FitNote)
        super.onCreate(savedInstanceState)
        applyWindowBackground(launchDark)
        enableEdgeToEdge()
        pendingWorkoutDate.value = workoutDateFromIntent(intent)
        handleShareLink(intent)
        // 冷启动路径上不做任何阻塞式读取：主题缓存缺失时在后台补齐，首帧先用系统主题。
        if (cachedMode == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                runCatching {
                    SettingsStore(applicationContext).settings.first().themeMode
                }.getOrNull()?.let(themeCache::write)
            }
        }
        lifecycleScope.launch(Dispatchers.IO) { TimerScheduler.createChannels(this@MainActivity) }
        setContent {
            val vm: FitNoteViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val systemDarkTheme = isSystemInDarkTheme()
            val derivedDark = when (settings.themeMode.trim().lowercase()) {
                "light" -> false
                "dark" -> true
                else -> systemDarkTheme
            }
            val systemVisualState = rememberSystemVisualState()
            val scope = rememberCoroutineScope()
            val reveal = remember {
                ThemeRevealController(
                    initialDark = launchDark,
                    captureFrame = ::captureWindowFrame
                )
            }
            LaunchedEffect(derivedDark) { reveal.syncDerived(derivedDark) }
            val latestSystemDark by rememberUpdatedState(systemDarkTheme)
            val latestReduceMotion by rememberUpdatedState(systemVisualState.reduceMotion)
            val switcher = remember(vm, reveal, scope) {
                ThemeModeSwitcher { mode, origin ->
                    vm.updateSettings { it.copy(themeMode = mode) }
                    val targetDark = when (mode.trim().lowercase()) {
                        "light" -> false
                        "dark" -> true
                        else -> latestSystemDark
                    }
                    if (latestReduceMotion) reveal.applyInstant(targetDark)
                    else reveal.requestReveal(targetDark, origin, scope)
                }
            }
            val density = LocalDensity.current
            val statusInsetPx = WindowInsets.systemBars.getTop(density).toFloat()
            val navigationInsetPx = WindowInsets.systemBars.getBottom(density).toFloat()
            var rootSize by remember { mutableStateOf(IntSize.Zero) }
            SideEffect { reveal.updateViewport(rootSize, statusInsetPx, navigationInsetPx) }
            val dark = reveal.effectiveDark
            val statusBarDark = reveal.statusBarDark
            val navigationBarDark = reveal.navigationBarDark
            // 主题真正确定后同步窗口底色，这样从最近任务返回时也不会闪出旧颜色。
            SideEffect { applyWindowBackground(dark) }
            // 系统栏图标颜色由控制器决定：扩散时等圆前沿扫到状态栏/导航栏再切换。
            SideEffect { applySystemBars(statusBarDark, navigationBarDark) }
            FitNoteTheme(darkTheme = dark) {
                Box(Modifier.fillMaxSize().onSizeChanged { rootSize = it }) {
                    val forceGuidePrompt = remember {
                        intent?.getBooleanExtra("fitnote.debug.first_workout_guide", false) == true
                    }
                    // 对齐 mochi 主题揭开：新主题画面从 0.97 倍微微放大到 1，旧主题快照满屏不动，
                    // 圆洞扫过时能明确看到新内容从手指处铺开；只在揭开动画期间缩放。
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        val active = reveal.snapshot != null
                        val s = if (active) 0.97f + 0.03f * reveal.progress.coerceIn(0f, 1f) else 1f
                        scaleX = s
                        scaleY = s
                    }) {
                        CompositionLocalProvider(LocalThemeModeSwitcher provides switcher) {
                            FitNoteRoot(
                            vm,
                            dark,
                            systemVisualState.reduceMotion,
                            systemVisualState.reduceTransparency,
                            systemVisualState.highContrast,
                            pendingWorkoutDate.value,
                            onWorkoutNavigated = {
                                pendingWorkoutDate.value = null
                                intent?.removeExtra(TrainingReminderContract.WORKOUT_DATE_EXTRA)
                                intent?.removeExtra(RestOverlayContract.EXTRA_OPEN_REST_COUNTDOWN)
                                intent?.removeExtra(RestOverlayContract.EXTRA_REST_WORKOUT_DATE)
                            },
                            forceFirstWorkoutGuide = forceGuidePrompt
                        )
                        }
                    }
                    ThemeRevealOverlay(reveal, Modifier.fillMaxSize())
                }
            }
        }
    }

    private fun captureWindowFrame(onCaptured: (ImageBitmap?) -> Unit) {
        val decor = window?.decorView
        val width = decor?.width ?: 0
        val height = decor?.height ?: 0
        if (decor == null || width <= 0 || height <= 0) {
            onCaptured(null)
            return
        }
        val bitmap = try {
            Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        } catch (_: Throwable) {
            onCaptured(null)
            return
        }
        try {
            PixelCopy.request(window, bitmap, { result ->
                if (result == PixelCopy.SUCCESS) onCaptured(bitmap.asImageBitmap()) else onCaptured(null)
            }, Handler(Looper.getMainLooper()))
        } catch (_: Throwable) {
            onCaptured(null)
        }
    }

    private fun applySystemBars(statusDark: Boolean, navigationDark: Boolean) {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.isAppearanceLightStatusBars = !statusDark
        controller.isAppearanceLightNavigationBars = !navigationDark
    }

    private fun applyWindowBackground(dark: Boolean) {
        val color = if (dark) 0xFF090C12.toInt() else 0xFFF4F7FB.toInt()
        window.setBackgroundDrawable(ColorDrawable(color))
    }

    public override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingWorkoutDate.value = workoutDateFromIntent(intent)
        handleShareLink(intent)
    }

    /** 站外分享链接 fitnote://share/{template|plan}/{code}：写入待处理目标，由根界面切到模板页并打开详情。 */
    private fun handleShareLink(intent: Intent?) {
        val target = ShareDeepLink.parse(intent?.dataString) ?: return
        ShareDeepLink.request(target)
    }

    /** 通知提醒直接打开对应日期的训练页；悬浮窗点按则回到这次休息所属训练日的训练页并自动展开休息倒计时弹窗。 */
    private fun workoutDateFromIntent(intent: Intent?): String? {
        reminderWorkoutDate(intent)?.let { return it }
        if (intent?.getBooleanExtra(RestOverlayContract.EXTRA_OPEN_REST_COUNTDOWN, false) == true) {
            RestCountdownPrompt.request()
            val raw = intent.getStringExtra(RestOverlayContract.EXTRA_REST_WORKOUT_DATE)
            return raw?.takeIf { Regex("\\d{4}-\\d{2}-\\d{2}").matches(it) } ?: LocalDate.now().toString()
        }
        return null
    }

    private fun reminderWorkoutDate(intent: Intent?): String? {
        if (intent?.action != TrainingReminderContract.ACTION_OPEN_TRAINING) return null
        val raw = intent.getStringExtra(TrainingReminderContract.WORKOUT_DATE_EXTRA) ?: return null
        return runCatching { LocalDate.parse(raw).toString() }.getOrNull()
    }
}

@androidx.compose.runtime.Composable
private fun rememberSystemVisualState(): SystemVisualState {
    val context = LocalContext.current
    val resolver = context.contentResolver
    var reduceMotion by remember {
        mutableStateOf(
            Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
        )
    }
    var systemRevision by remember { mutableIntStateOf(0) }

    DisposableEffect(context) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduceMotion =
                    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer
        )
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                systemRevision++
            }
        }
        context.registerReceiver(
            receiver,
            IntentFilter().apply {
                addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
                addAction(Intent.ACTION_CONFIGURATION_CHANGED)
            },
            Context.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            resolver.unregisterContentObserver(observer)
            context.unregisterReceiver(receiver)
        }
    }

    // Reading the revision makes configuration and power-save broadcasts recompute the signals.
    val revision = systemRevision
    val highContrast = revision >= 0 && runCatching {
        Settings.Secure.getInt(resolver, "high_text_contrast_enabled", 0) == 1
    }.getOrDefault(false)
    // Liquid glass is the single visual style; only a real readability signal degrades it.
    // Battery saver is intentionally not treated as reduce-transparency: it must not silently
    // strip the glass while the user still sees the normal UI.
    val reduceTransparency = highContrast
    return SystemVisualState(
        reduceMotion = reduceMotion,
        reduceTransparency = reduceTransparency,
        highContrast = highContrast
    )
}
