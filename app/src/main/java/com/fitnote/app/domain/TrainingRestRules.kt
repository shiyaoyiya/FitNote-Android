package com.fitnote.app.domain

/**
 * Chooses the default rest duration from the categories of the action being trained.
 * Chest / back / legs default to 3 minutes, shoulders / arms to 2 minutes, abs to 1 minute;
 * those defaults are configurable in training preferences.
 */
object TrainingRestRules {
    val GROUP_CHOICES_SECONDS = listOf(60, 90, 120, 180, 240, 300)

    private val chestBackLegTokens = setOf("chest", "back", "legs", "胸部", "背部", "腿部")
    private val shoulderArmTokens = setOf("shoulders", "arms", "shoulder", "arm", "肩部", "手臂")
    private val absTokens = setOf("abs", "腹部", "腹")

    fun secondsFor(categoryTokens: Collection<String>, settings: ThemeSettings): Int {
        val tokens = categoryTokens.map { it.trim().lowercase() }.filter { it.isNotEmpty() }
        if (tokens.any { it in chestBackLegTokens || it.contains("胸") || it.contains("背") || it.contains("腿") }) {
            return settings.chestBackLegRestSeconds
        }
        if (tokens.any { it in shoulderArmTokens || it.contains("肩") || it.contains("手臂") }) {
            return settings.shoulderArmRestSeconds
        }
        if (tokens.any { it in absTokens || it.contains("腹") }) {
            return settings.absRestSeconds
        }
        return settings.defaultRestSeconds
    }

    fun normalizeSeconds(seconds: Int): Int = seconds.coerceIn(15, 600)

    fun formatMinutes(seconds: Int): String =
        if (seconds > 0 && seconds % 60 == 0) "${seconds / 60} 分钟" else "$seconds 秒"
}