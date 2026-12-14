package ch.opumlabs.opumbrowser.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Settings for "this site" exist for real pages only, not for the app's own ones. */
class SitePageTest {
    @Test
    fun ownPagesAreNoSite() {
        for (url in listOf(null, "", "file:///android_asset/shortcut.html", "ssh:start", "about:blank")) assertNull(url, UrlUtil.sitePage(url))
    }

    @Test
    fun realPagesStay() {
        assertEquals("https://example.org/a", UrlUtil.sitePage("https://example.org/a"))
        assertEquals("http://example.org", UrlUtil.sitePage("http://example.org/"))
    }
}
