package com.fitnote.app.platform

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** One-shot signal: tapping the floating countdown asks the app to open the in-app rest countdown dialog. */
object RestCountdownPrompt {
    private val _pending = MutableStateFlow(false)
    val pending: StateFlow<Boolean> = _pending

    fun request() {
        _pending.value = true
    }

    fun consume() {
        _pending.value = false
    }
}