package com.fitnote.app.platform

import android.app.Activity
import android.app.Application
import android.os.Bundle
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Tracks whether any FitNote activity is currently visible (started). Used by the rest-timer
 * overlay to decide when the floating window should be shown (app in background) or hidden
 * (app back in foreground). Initial value is false so a process that is only started for a
 * background broadcast/service is treated as background.
 */
object AppForegroundTracker {
    private val startedCount = AtomicInteger(0)
    private val _isForeground = MutableStateFlow(false)
    val isForeground: StateFlow<Boolean> = _isForeground

    @Volatile
    private var attached = false

    fun isForegroundNow(): Boolean = _isForeground.value

    fun attach(application: Application) {
        if (attached) return
        attached = true
        application.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) {
                startedCount.incrementAndGet()
                _isForeground.value = true
            }

            override fun onActivityStopped(activity: Activity) {
                val count = startedCount.decrementAndGet().coerceAtLeast(0)
                if (startedCount.get() < 0) startedCount.set(0)
                if (count == 0) _isForeground.value = false
            }

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }
}