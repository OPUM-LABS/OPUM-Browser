package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Split screen end to end (2026-12-07): Main menu › Split screen › New tab makes the page one half of a split (the
 * divider shows, it is still one tab, its card names both halves), and Separate tabs makes two tabs of it.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class SplitFlowTest {
    private lateinit var server: TestServer

    @Before
    fun setUp() {
        server = TestServer(mapOf("/alpha.html" to TestServer.article("Alpha page"), "/ads.html" to ADS_PAGE))
        Browser.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    /** Main menu › All actions › Split screen (found by the actions search, it is not in the default menu). */
    private fun splitScreenSheet() {
        Browser.menu(str(R.string.all_actions))
        Browser.tapText(str(R.string.search_actions))
        find(By.clazz("android.widget.EditText").focused(true)).text = "split"
        // the keyboard slides up and pushes the sheet: tap once the entry stays in its place, or the tap hits a key
        var before = find(By.text(str(R.string.split_screen))).visibleBounds
        for (i in 1..10) {
            Thread.sleep(400)
            val now = find(By.text(str(R.string.split_screen))).visibleBounds
            if (now == before) break
            before = now
        }
        Browser.tapText(str(R.string.split_screen))
    }

    @Test
    fun splitWithNewTabThenSeparate() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))

        splitScreenSheet()
        Browser.tapText(str(R.string.split_new_tab))
        assertTrue("divider shows", has(By.desc(str(R.string.split_divider)), 10_000))
        assertEquals("a split is one tab", 1, Browser.tabCount())

        // the card names both halves, "Alpha page | …"
        Browser.overview()
        assertTrue("pair card", has(By.textStartsWith("Alpha page | ")) || has(By.textEndsWith(" | Alpha page")))
        Browser.device.pressBack()
        find(Browser.tabButton)

        splitScreenSheet()
        Browser.tapText(str(R.string.split_separate))
        assertTrue("two tabs after Separate tabs", Browser.hasTabCount(2))
        assertTrue("divider gone", Browser.device.wait(Until.gone(By.desc(str(R.string.split_divider))), 5_000) == true)
    }

    /** The two ways out that are in sight (2026-12-13): the divider's menu, and the button on the split's card with Undo. */
    @Test
    fun separateFromDividerAndOverview() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        splitScreenSheet()
        Browser.tapText(str(R.string.split_new_tab))
        assertTrue("divider shows", has(By.desc(str(R.string.split_divider)), 10_000))

        Browser.overview()
        find(By.desc(str(R.string.split_separate))).click()
        assertTrue("Undo offered", has(By.text(str(R.string.undo_action))))
        assertTrue("the card is no split any more", Browser.device.wait(Until.gone(By.desc(str(R.string.split_separate))), 5_000) == true)
        Browser.tapText(str(R.string.undo_action))
        assertTrue("the split is back", has(By.desc(str(R.string.split_separate))))
        Browser.device.pressBack()

        // a tap on the line opens its menu at the grip
        assertTrue("divider still there", has(By.desc(str(R.string.split_divider)), 10_000))
        find(Browser.tabButton)
        val divider = find(By.desc(str(R.string.split_divider))).visibleBounds
        Browser.device.click(divider.centerX(), divider.centerY())
        Browser.tapText(str(R.string.split_separate))
        assertTrue("two tabs after Separate tabs", Browser.hasTabCount(2))
        assertTrue("divider gone", Browser.device.wait(Until.gone(By.desc(str(R.string.split_divider))), 5_000) == true)
    }

    /**
     * The half without the focus is filtered by its own site: beside the focused start page nothing was blocked in it
     * (2026-12-13). The page keeps asking for a plain picture and one with an advert's name; only the plain one arrives.
     */
    @Test
    fun adsStayBlockedBesideTheStartPage() {
        // a name instead of 127.0.0.1: requests to a bare local address are not filtered
        Browser.open(server.url("/ads.html").replace("127.0.0.1", "shop.localhost"))
        assertTrue(Browser.currentTitleIs("Ads page"))
        assertTrue("the filter blocks on a page of its own", blocksAds())

        splitScreenSheet()
        Browser.tapText(str(R.string.split_new_tab))
        assertTrue("divider shows", has(By.desc(str(R.string.split_divider)), 10_000))
        Thread.sleep(2_000)
        assertTrue("the filter blocks beside the start page", blocksAds())
    }

    /**
     * The page's plain pictures reach the server for three seconds and its adverts don't. Patient: after a fresh install
     * the filter lists load first, and until then everything is let through. Without the filter it never comes true.
     */
    private fun blocksAds(): Boolean {
        for (i in 1..15) {
            server.requests.clear()
            Thread.sleep(3_000)
            val paths = synchronized(server.requests) { server.requests.toList() }
            if (paths.contains("/plain.png") && paths.none { it.startsWith("/banner-ad/") }) return true
        }
        return false
    }

    private companion object {
        const val ADS_PAGE = "<!doctype html><html><head><title>Ads page</title></head><body><h1>Ads page</h1><script>" +
            "var n=0;setInterval(function(){n++;['/plain.png','/banner-ad/728x90.gif'].forEach(function(p){" +
            "new Image().src='http://cdn.shop.localhost:'+location.port+p+'?n='+n;});},500);</script></body></html>"
    }
}
