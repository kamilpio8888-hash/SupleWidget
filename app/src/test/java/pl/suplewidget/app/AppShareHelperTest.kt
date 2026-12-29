package pl.suplewidget.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppShareHelperTest {

    @Test
    fun `direct flavor uses GitHub Pages download URL and keeps update checker URL independent`() {
        val expectedUrl = "https://kamilpio8888-hash.github.io/SupleWidget/"
        assertEquals(expectedUrl, AppShareHelper.SHARE_URL_DIRECT)
        assertNotEquals(AppUpdateChecker.RELEASES_URL, AppShareHelper.SHARE_URL_DIRECT)

        val url = AppShareHelper.resolveShareUrl(
            isDirectFlavor = true,
            packageName = "pl.suplewidget.app"
        )
        assertEquals(expectedUrl, url)
        assertTrue(url.startsWith("https://"))
        assertFalse(url.isBlank())

        val message = AppShareHelper.buildShareMessage(
            isDirectFlavor = true,
            packageName = "pl.suplewidget.app"
        )
        assertTrue(message.contains("SupleWidget"))
        assertTrue(message.endsWith("\n$expectedUrl"))
        assertFalse(message.contains("play.google.com"))
    }

    @Test
    fun `play flavor builds Google Play store link from packageName and valid Polish message`() {
        val pkg = "pl.suplewidget.app"
        val expectedUrl = "https://play.google.com/store/apps/details?id=$pkg"

        val url = AppShareHelper.resolveShareUrl(
            isDirectFlavor = false,
            packageName = pkg
        )
        assertEquals(expectedUrl, url)
        assertTrue(url.startsWith("https://play.google.com/store/apps/details?id="))
        assertFalse(url.isBlank())

        val message = AppShareHelper.buildShareMessage(
            isDirectFlavor = false,
            packageName = pkg
        )
        assertTrue(message.contains("SupleWidget"))
        assertTrue(message.endsWith("\n$expectedUrl"))
        assertFalse(message.contains("github.io"))
    }

    @Test
    fun `direct and play flavors produce distinct valid links and handle blank fallback safely`() {
        val directUrl = AppShareHelper.resolveShareUrl(
            isDirectFlavor = true,
            packageName = "pl.suplewidget.app",
            directDownloadUrl = "   "
        )
        val playUrl = AppShareHelper.resolveShareUrl(
            isDirectFlavor = false,
            packageName = "   "
        )

        assertEquals("https://kamilpio8888-hash.github.io/SupleWidget/", directUrl)
        assertEquals("https://play.google.com/store/apps/details?id=pl.suplewidget.app", playUrl)
        assertNotEquals(directUrl, playUrl)
    }

    @Test
    fun `play flavor respects custom packageName without trailing whitespace`() {
        val url = AppShareHelper.resolveShareUrl(
            isDirectFlavor = false,
            packageName = "  pl.suplewidget.custom  "
        )
        assertEquals("https://play.google.com/store/apps/details?id=pl.suplewidget.custom", url)
    }
}
