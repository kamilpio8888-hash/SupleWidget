package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppUpdateCheckerTest {

    @Test
    fun `isRemoteNewer compares semantic version parts accurately`() {
        assertTrue(AppUpdateChecker.isRemoteNewer("8.3", "8.2"))
        assertTrue(AppUpdateChecker.isRemoteNewer("8.10", "8.2"))
        assertTrue(AppUpdateChecker.isRemoteNewer("9.0", "8.9"))
        assertTrue(AppUpdateChecker.isRemoteNewer("8.2.1", "8.2"))

        assertFalse(AppUpdateChecker.isRemoteNewer("8.2", "8.2"))
        assertFalse(AppUpdateChecker.isRemoteNewer("8.1", "8.2"))
        assertFalse(AppUpdateChecker.isRemoteNewer("7.9", "8.2"))
        assertFalse(AppUpdateChecker.isRemoteNewer("8.2.0", "8.2"))
    }

    @Test
    fun `parseLatestReleaseJson returns UpdateAvailable when remote release is newer and has apk asset`() {
        val json = """
            {
              "tag_name": "v8.3",
              "html_url": "https://github.com/kamilpio8888-hash/SupleWidget/releases/tag/v8.3",
              "body": "Nowa wersja z poprawkami.",
              "assets": [
                {
                  "name": "SupleWidget-v8.3.apk",
                  "browser_download_url": "https://github.com/kamilpio8888-hash/SupleWidget/releases/download/v8.3/SupleWidget-v8.3.apk",
                  "size": 5600000
                }
              ]
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseLatestReleaseJson(json, currentVersion = "8.2")
        assertTrue(result is UpdateCheckResult.UpdateAvailable)
        val avail = result as UpdateCheckResult.UpdateAvailable
        assertEquals("8.2", avail.currentVersion)
        assertEquals("v8.3", avail.info.tagName)
        assertEquals("8.3", avail.info.versionName)
        assertEquals("Nowa wersja z poprawkami.", avail.info.releaseNotes)
        assertEquals(
            "https://github.com/kamilpio8888-hash/SupleWidget/releases/download/v8.3/SupleWidget-v8.3.apk",
            AppUpdateChecker.resolveDownloadUrl(avail.info)
        )
        assertEquals(
            "https://github.com/kamilpio8888-hash/SupleWidget/releases/tag/v8.3",
            AppUpdateChecker.resolveReleasePageUrl(avail.info)
        )
        assertEquals(5600000L, avail.info.assetSizeBytes)
    }

    @Test
    fun `parseLatestReleaseJson returns UpToDate when remote version is equal or older`() {
        val json = """
            {
              "tag_name": "v8.2",
              "html_url": "https://github.com/kamilpio8888-hash/SupleWidget/releases/tag/v8.2",
              "body": "Biezace wydanie",
              "assets": []
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseLatestReleaseJson(json, currentVersion = "8.2")
        assertTrue(result is UpdateCheckResult.UpToDate)
        assertEquals("v8.2", (result as UpdateCheckResult.UpToDate).latestTag)
    }

    @Test
    fun `parseLatestReleaseJson returns NoReleaseAvailable when newer tag has no apk asset yet`() {
        val json = """
            {
              "tag_name": "v8.3",
              "html_url": "https://github.com/kamilpio8888-hash/SupleWidget/releases/tag/v8.3",
              "body": "Draft",
              "assets": [
                {
                  "name": "checksums.txt",
                  "browser_download_url": "https://github.com/kamilpio8888-hash/SupleWidget/releases/download/v8.3/checksums.txt",
                  "size": 128
                }
              ]
            }
        """.trimIndent()

        val result = AppUpdateChecker.parseLatestReleaseJson(json, currentVersion = "8.2")
        assertTrue(result is UpdateCheckResult.NoReleaseAvailable)
    }

    @Test
    fun `resolveDownloadUrl and resolveReleasePageUrl safely fall back and reject non-http schemes`() {
        val withDirectApk = ReleaseUpdateInfo(
            tagName = "v8.3",
            versionName = "8.3",
            releaseNotes = "",
            apkDownloadUrl = "https://github.com/kamilpio8888-hash/SupleWidget/releases/download/v8.3/app.apk",
            htmlUrl = "https://github.com/kamilpio8888-hash/SupleWidget/releases/tag/v8.3",
            assetSizeBytes = 100L
        )
        assertEquals(
            "https://github.com/kamilpio8888-hash/SupleWidget/releases/download/v8.3/app.apk",
            AppUpdateChecker.resolveDownloadUrl(withDirectApk)
        )

        val fallbackToReleasePage = withDirectApk.copy(apkDownloadUrl = "")
        assertEquals(
            "https://github.com/kamilpio8888-hash/SupleWidget/releases/tag/v8.3",
            AppUpdateChecker.resolveDownloadUrl(fallbackToReleasePage)
        )

        val unsafeUrls = withDirectApk.copy(
            apkDownloadUrl = "file:///sdcard/evil.apk",
            htmlUrl = "javascript:alert(1)"
        )
        assertEquals(AppUpdateChecker.RELEASES_URL, AppUpdateChecker.resolveDownloadUrl(unsafeUrls))
        assertEquals(AppUpdateChecker.RELEASES_URL, AppUpdateChecker.resolveReleasePageUrl(unsafeUrls))
    }
}
