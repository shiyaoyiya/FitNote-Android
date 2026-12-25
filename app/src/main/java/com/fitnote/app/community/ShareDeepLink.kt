package com.fitnote.app.community

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * 站外分享深链 `fitnote://share/{template|plan}/{code}` 的解析与待处理目标。
 * MainActivity 解析 intent 后写入 [request]；FitNoteRoot 负责切到「模板」页，
 * TemplateCenterScreen 切到对应广场子页，最终由对应广场 Route 取走并打开详情。
 */
object ShareDeepLink {
    enum class Kind { TEMPLATE, PLAN }

    data class Target(val kind: Kind, val code: String)

    private val pattern = Regex("^fitnote://share/(template|plan)/([A-Za-z0-9_-]+)/?$", RegexOption.IGNORE_CASE)

    private val _pending = MutableStateFlow<Target?>(null)
    val pending: StateFlow<Target?> = _pending.asStateFlow()

    fun parse(raw: String?): Target? {
        val text = raw?.trim().orEmpty()
        if (text.isEmpty()) return null
        val match = pattern.matchEntire(text) ?: return null
        val kind = when (match.groupValues[1].lowercase()) {
            "template" -> Kind.TEMPLATE
            "plan" -> Kind.PLAN
            else -> return null
        }
        val code = match.groupValues[2]
        if (code.isEmpty()) return null
        return Target(kind, code)
    }

    fun request(target: Target) {
        _pending.value = target
    }

    /** 只清除仍然相等的目标，避免把刚到的新链接清掉。 */
    fun clear(target: Target) {
        if (_pending.value == target) _pending.value = null
    }

    fun reset() {
        _pending.value = null
    }
}