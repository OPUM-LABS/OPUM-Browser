package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WebDownloadShareTest {

    @Test
    fun fileLinksGoToTheDownloadDialog() {
        assertTrue(WebDownloadShare.isFile("https://github.com/a/b/releases/download/v1.0/app-release.apk"))
        assertTrue(WebDownloadShare.isFile("https://example.com/files/report.PDF?x=1#top"))
        assertTrue(WebDownloadShare.isFile("https://example.com/archive.tar.gz"))
        assertTrue(WebDownloadShare.isFile("https://example.com/backup.7z"))
    }

    @Test
    fun pageLinksOpenAsPages() {
        assertFalse(WebDownloadShare.isFile("https://github.com/a/b/releases/tag/v1.0"))
        assertFalse(WebDownloadShare.isFile("https://example.com/docs/version-2.10"))
        assertFalse(WebDownloadShare.isFile("https://example.com/"))
        assertFalse(WebDownloadShare.isFile("https://example.com"))
        assertFalse(WebDownloadShare.isFile("https://example.com/index.html"))
        assertFalse(WebDownloadShare.isFile("https://example.com/page.HTM"))
        assertFalse(WebDownloadShare.isFile("https://example.com/.well-known"))
        assertFalse(WebDownloadShare.isFile("https://example.com/name."))
    }

    @Test
    fun theLinkIsTakenFromSharedText() {
        assertEquals("https://x.org/a.apk", WebLauncher.sharedLink("Look: https://x.org/a.apk\nnice"))
        assertEquals("http://x.org/b", WebLauncher.sharedLink("http://x.org/b and https://y.org"))
        assertEquals("no link here", WebLauncher.sharedLink("no link here"))
    }
}
