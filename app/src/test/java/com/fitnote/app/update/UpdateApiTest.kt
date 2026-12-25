package com.fitnote.app.update

import com.fitnote.app.account.ApiResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateApiTest {
    private val api = UpdateApi()

    @Test
    fun `parses a complete manifest`() {
        val raw = """
            {
              "versionCode": 4,
              "versionName": "1.1.1",
              "apkUrl": "http://47.106.64.79:5303/fitnote/fitnote-1.1.1.apk",
              "sizeBytes": 12845056,
              "sha256": "ABCDEF0123",
              "force": false,
              "minVersionCode": 2,
              "notes": "1. 修复\n2. 优化"
            }
        """.trimIndent()
        val result = api.parseManifest(raw)
        assertTrue(result is ApiResult.Success)
        val manifest = (result as ApiResult.Success).value
        assertEquals(4, manifest.versionCode)
        assertEquals("1.1.1", manifest.versionName)
        assertEquals("http://47.106.64.79:5303/fitnote/fitnote-1.1.1.apk", manifest.apkUrl)
        assertEquals(12845056L, manifest.sizeBytes)
        assertEquals("abcdef0123", manifest.sha256)
        assertEquals(2, manifest.minVersionCode)
        assertEquals("1. 修复\n2. 优化", manifest.notes)
        assertFalse(manifest.isForce(4))
        assertTrue(manifest.isForce(1))
    }

    @Test
    fun `force flag forces update regardless of version code`() {
        val manifest = UpdateManifest(
            versionCode = 5, versionName = "1.2.0", apkUrl = "http://example.com/a.apk",
            notes = "", sha256 = "x", force = true
        )
        assertTrue(manifest.isForce(100))
    }

    @Test
    fun `rejects manifests with missing fields or non http apk url`() {
        assertTrue(api.parseManifest("not json") is ApiResult.Failure)
        assertTrue(api.parseManifest("""{"versionCode": 4}""") is ApiResult.Failure)
        assertTrue(
            api.parseManifest(
                """{"versionCode": 4, "versionName": "1.1.1", "apkUrl": "ftp://example.com/a.apk", "sha256": "x"}"""
            ) is ApiResult.Failure
        )
    }
}