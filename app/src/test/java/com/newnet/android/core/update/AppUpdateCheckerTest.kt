package com.newnet.android.core.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun comparesSemverVersionsCorrectly() {
        assertTrue(AppUpdateChecker.isNewerVersion("v1.0.1", "1.0.0-debug"))
        assertTrue(AppUpdateChecker.isNewerVersion("v1.2.0", "1.1.9"))
        assertTrue(AppUpdateChecker.isNewerVersion("2.0", "1.9.9"))
        assertFalse(AppUpdateChecker.isNewerVersion("v1.0.0", "1.0.0-debug"))
        assertFalse(AppUpdateChecker.isNewerVersion("v0.9.9", "1.0.0"))
    }

    @Test
    fun parsesLatestReleaseAndPrefersArm64Apk() {
        val raw = """
            {
              "tag_name": "v1.1.0",
              "name": "NewNet 1.1.0",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/sfdcnaveen/NewNet-Android/releases/tag/v1.1.0",
              "assets": [
                {
                  "name": "NewNet-universal.apk",
                  "browser_download_url": "https://github.com/sfdcnaveen/NewNet-Android/releases/download/v1.1.0/NewNet-universal.apk",
                  "size": 90000000
                },
                {
                  "name": "NewNet-arm64-v8a.apk",
                  "browser_download_url": "https://github.com/sfdcnaveen/NewNet-Android/releases/download/v1.1.0/NewNet-arm64-v8a.apk",
                  "size": 75000000
                }
              ]
            }
        """.trimIndent()
        val update = AppUpdateChecker.parseAndCompare(raw, "1.0.0")
        assertNotNull(update)
        assertEquals("v1.1.0", update!!.versionTag)
        assertEquals("NewNet-arm64-v8a.apk", update.apkFileName)
    }

    @Test
    fun rejectsDraftPrereleaseAndUntrustedHosts() {
        val draft = """{"tag_name":"v2.0.0","draft":true,"prerelease":false,"assets":[]}"""
        val pre = """{"tag_name":"v2.0.0","draft":false,"prerelease":true,"assets":[]}"""
        assertNull(AppUpdateChecker.parseAndCompare(draft, "1.0.0"))
        assertNull(AppUpdateChecker.parseAndCompare(pre, "1.0.0"))

        assertFalse(AppUpdateChecker.isTrustedUpdateUrl("http://github.com/test.apk"))
        assertFalse(AppUpdateChecker.isTrustedUpdateUrl("https://evil.example/NewNet-arm64-v8a.apk"))
        assertTrue(AppUpdateChecker.isTrustedUpdateUrl("https://objects.githubusercontent.com/some/path.apk"))
    }

    @Test
    fun formatsReleaseNotesAndDateVersions() {
        val raw = "## Changes\n- **Fixed** share crash\n* Updated `yt-dlp`\n"
        assertEquals("Changes\n• Fixed share crash\n• Updated yt-dlp", AppUpdateChecker.formatReleaseNotes(raw))
        assertTrue(AppUpdateChecker.isNewerVersion("2026.12.12", "2025.11.12"))
        assertFalse(AppUpdateChecker.isNewerVersion("2026.12.12", "2026.12.12"))
        assertEquals("12.5 MB", AppUpdateChecker.formatByteSize(13_107_200L))
    }

    @Test
    fun selectsMatchingAbiSplitApk() {
        val raw = """
            {
              "tag_name": "V0.2.2",
              "name": "NewNet V0.2.2",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/sfdcnaveen/NewNet-Android/releases/tag/V0.2.2",
              "assets": [
                {
                  "name": "NewNet-Android-V0.2.2-arm64-v8a.apk",
                  "browser_download_url": "https://github.com/sfdcnaveen/NewNet-Android/releases/download/V0.2.2/NewNet-Android-V0.2.2-arm64-v8a.apk",
                  "size": 52000000
                },
                {
                  "name": "NewNet-Android-V0.2.2-armeabi-v7a.apk",
                  "browser_download_url": "https://github.com/sfdcnaveen/NewNet-Android/releases/download/V0.2.2/NewNet-Android-V0.2.2-armeabi-v7a.apk",
                  "size": 46000000
                }
              ]
            }
        """.trimIndent()
        val v7 = AppUpdateChecker.parseAndCompare(raw, "0.2.1", listOf("armeabi-v7a"))
        assertEquals("NewNet-Android-V0.2.2-armeabi-v7a.apk", v7?.apkFileName)
        val v8 = AppUpdateChecker.parseAndCompare(raw, "0.2.1", listOf("arm64-v8a"))
        assertEquals("NewNet-Android-V0.2.2-arm64-v8a.apk", v8?.apkFileName)
    }
}
