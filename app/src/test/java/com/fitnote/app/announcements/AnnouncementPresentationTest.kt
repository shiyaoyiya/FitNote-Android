package com.fitnote.app.announcements

import org.junit.Assert.assertEquals
import org.junit.Test

class AnnouncementPresentationTest {
    @Test
    fun summaryUsesFirstLineAndOriginalFiftyCharacterTruncation() {
        assertEquals("第一行", AnnouncementPresentation.summary("第一行\r\n第二行"))
        assertEquals("1234567890", AnnouncementPresentation.summary("1234567890", limit = 10))
        assertEquals("1234567890...", AnnouncementPresentation.summary("12345678901", limit = 10))
    }

    @Test
    fun dateAcceptsOriginalLocalDateTimeAndEpochForms() {
        assertEquals("2026-12-15", AnnouncementPresentation.date("2026-12-15T06:30:00"))
        assertEquals("2026-12-15", AnnouncementPresentation.date("2026-12-15 06:30:00"))
        assertEquals("", AnnouncementPresentation.date(null))
        assertEquals("不是日期", AnnouncementPresentation.date("不是日期"))
    }
}
