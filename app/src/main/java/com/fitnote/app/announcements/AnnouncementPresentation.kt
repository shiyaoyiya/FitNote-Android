package com.fitnote.app.announcements

import java.time.Instant
import java.time.ZoneId

object AnnouncementPresentation {
    fun summary(content: String, limit: Int = 50): String {
        val firstLine = content.lineSequence().firstOrNull().orEmpty()
        return if (firstLine.length > limit) firstLine.take(limit) + "..." else firstLine
    }

    fun date(raw: String?): String {
        if (raw.isNullOrBlank()) return ""
        val text = raw.trim()
        val iso = Regex("""^(\d{4}-\d{2}-\d{2})""").find(text)
        if (iso != null) return iso.groupValues[1]
        val millis = text.toLongOrNull()?.takeIf { it > 0 } ?: return text
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate().toString()
    }
}
