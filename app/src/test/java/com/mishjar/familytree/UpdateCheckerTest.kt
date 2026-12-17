package com.mishjar.familytree

import com.mishjar.familytree.update.UpdateChecker
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateCheckerTest {

    @Test
    fun comparesSemanticVersions() {
        assertTrue(UpdateChecker.isNewer("3.7", "3.6"))
        assertTrue(UpdateChecker.isNewer("v3.10", "3.9"))
        assertTrue(UpdateChecker.isNewer("4.0.0", "3.99.99"))
        assertTrue(UpdateChecker.isNewer("3.7.1", "3.7"))
        assertFalse(UpdateChecker.isNewer("3.7", "3.7"))
        assertFalse(UpdateChecker.isNewer("3.6.9", "3.7"))
        assertEquals(0, UpdateChecker.compareVersions("v3.7", "3.7.0"))
        assertEquals(1, UpdateChecker.compareVersions("3.8", "3.7"))
        assertEquals(-1, UpdateChecker.compareVersions("3.6", "3.7"))
    }

    @Test
    fun normalizesTags() {
        assertEquals("3.7", UpdateChecker.normalize(" v3.7 "))
        assertEquals("3.7", UpdateChecker.normalize("V3.7"))
        assertEquals("3.7", UpdateChecker.normalize("3.7"))
    }

    @Test
    fun parsesGithubReleaseJson() {
        val json = """
            {
              "tag_name": "v3.8",
              "name": "مشجر العائلة 3.8",
              "body": "إصلاحات وتحسينات\n- ألوان الأجيال\n- سرعة أكبر",
              "html_url": "https://github.com/example/repo/releases/tag/v3.8",
              "assets": [
                {"name": "mishjar-3.8.apk", "browser_download_url": "https://github.com/example/repo/releases/download/v3.8/mishjar-3.8.apk"},
                {"name": "checksums.txt", "browser_download_url": "https://example.com/checksums.txt"}
              ],
              "draft": false,
              "unknown_field": 12
            }
        """.trimIndent()
        val release = UpdateChecker.parseRelease(json, "example/repo")
        assertEquals("3.8", release?.version)
        assertTrue(release?.notes?.contains("ألوان الأجيال") == true)
        assertEquals("https://github.com/example/repo/releases/tag/v3.8", release?.pageUrl)
        assertEquals(
            "https://github.com/example/repo/releases/download/v3.8/mishjar-3.8.apk",
            release?.apkUrl,
        )
    }

    @Test
    fun parsesReleaseWithoutAssets() {
        val json = """{"tag_name":"v4.0","name":"4.0","body":"","html_url":"https://github.com/example/repo/releases/tag/v4.0","assets":[]}"""
        val release = UpdateChecker.parseRelease(json)
        assertEquals("4.0", release?.version)
        assertNull(release?.apkUrl)
        assertEquals("https://github.com/example/repo/releases/tag/v4.0", release?.pageUrl)
    }

    @Test
    fun rejectsMalformedPayloads() {
        assertNull(UpdateChecker.parseRelease("not json"))
        assertNull(UpdateChecker.parseRelease("""{"tag_name":""}"""))
    }
}
