package com.fitnote.app.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShareDeepLinkTest {
    @Test
    fun parsesTemplateAndPlanLinks() {
        assertEquals(
            ShareDeepLink.Target(ShareDeepLink.Kind.TEMPLATE, "ABCD2345"),
            ShareDeepLink.parse("fitnote://share/template/ABCD2345")
        )
        assertEquals(
            ShareDeepLink.Target(ShareDeepLink.Kind.PLAN, "Plan_99"),
            ShareDeepLink.parse("FITNOTE://share/plan/Plan_99/")
        )
    }

    @Test
    fun rejectsMalformedLinks() {
        assertNull(ShareDeepLink.parse(null))
        assertNull(ShareDeepLink.parse(""))
        assertNull(ShareDeepLink.parse("http://47.106.64.79:814/share/template/ABCD2345"))
        assertNull(ShareDeepLink.parse("fitnote://share/unknown/ABCD2345"))
        assertNull(ShareDeepLink.parse("fitnote://share/template/"))
        assertNull(ShareDeepLink.parse("fitnote://share/template/ABC/extra"))
    }
}