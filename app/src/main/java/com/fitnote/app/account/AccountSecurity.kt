package com.fitnote.app.account

internal object AccountSecurityValidation {
    private const val MAX_EMAIL_LENGTH = 120
    private val emailPattern =
        Regex("^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$")
    private val usernamePattern = Regex("^[A-Za-z0-9_\\u4e00-\\u9fa5]+$")

    fun emailError(value: String, label: String = "邮箱"): String? {
        val email = value.trim()
        return when {
            email.isEmpty() -> "$label 必填"
            email.length > MAX_EMAIL_LENGTH -> "$label 不能超过 $MAX_EMAIL_LENGTH 个字符"
            !emailPattern.matches(email) -> "$label 格式不正确"
            else -> null
        }
    }

    fun newUsernameError(value: String): String? {
        val username = value.trim()
        return when {
            username.length !in 3..30 -> "新用户名需为 3-30 个字符"
            !usernamePattern.matches(username) -> "用户名仅支持中英文、数字与下划线"
            else -> null
        }
    }

    fun passwordError(value: String, confirmValue: String, label: String = "新密码"): String? = when {
        value.length !in 6..30 -> "${label}需为 6-30 个字符"
        value != confirmValue -> "两次输入的密码不一致"
        else -> null
    }

    fun maskEmail(value: String): String {
        val email = value.trim()
        val at = email.indexOf('@')
        if (at <= 0) return "*********"
        return email.first() + "*********" + email.substring(at)
    }
}
