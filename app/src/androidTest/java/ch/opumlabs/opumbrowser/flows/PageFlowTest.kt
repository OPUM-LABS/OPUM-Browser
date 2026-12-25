package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.currentTitleIs
import ch.opumlabs.opumbrowser.flows.Browser.str
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Pages end to end, served by [TestServer] inside the test: open, back and forward, rotation, reader mode, history.
 * These cover page loading, the page lists and screen recreation, which the state and threading work will touch.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class PageFlowTest {
    private lateinit var server: TestServer

    @Before
    fun setUp() {
        server = TestServer(
            mapOf(
                "/alpha.html" to TestServer.article("Alpha page"),
                "/beta.html" to TestServer.article("Beta page"),
                "/gamma.html" to TestServer.article("Gamma page"),
            ),
        )
        Browser.start()
    }

    @After
    fun tearDown() {
        Browser.device.setOrientationNatural()
        server.stop()
    }

    private fun waitFor(timeout: Long = 15_000, check: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeout
        while (System.currentTimeMillis() < end) {
            if (check()) return true
            Thread.sleep(200)
        }
        return false
    }

    @Test
    fun openBackAndForward() {
        Browser.open(server.url("/alpha.html"))
        assertTrue("alpha loaded", currentTitleIs("Alpha page"))
        Browser.open(server.url("/beta.html"))
        assertTrue("beta loaded", currentTitleIs("Beta page"))

        Browser.tapDesc(str(R.string.prev_page))
        assertTrue("back to alpha", currentTitleIs("Alpha page"))
        Browser.tapDesc(str(R.string.next_page))
        assertTrue("forward to beta", currentTitleIs("Beta page"))
    }

    /** Holding Back lists the tab's pages; a tap goes straight to one, and Forward goes on from there. */
    @Test
    fun tabHistoryJumpsOverSeveralPages() {
        for ((path, title) in listOf("/alpha.html" to "Alpha page", "/beta.html" to "Beta page", "/gamma.html" to "Gamma page")) {
            Browser.open(server.url(path))
            assertTrue("$title loaded", currentTitleIs(title))
        }
        find(By.desc(str(R.string.prev_page))).longClick()
        assertTrue("the sheet opens", has(By.text(str(R.string.tab_trail))))
        assertTrue("a page in between is listed", has(By.text("Beta page")))
        Browser.tapText("Alpha page")
        assertTrue("straight to the first page", currentTitleIs("Alpha page"))
        Browser.tapDesc(str(R.string.next_page))
        assertTrue("forward goes on from there", currentTitleIs("Beta page"))

        find(By.desc(str(R.string.prev_page))).longClick()
        Browser.tapText("Gamma page")
        assertTrue("a jump ahead", currentTitleIs("Gamma page"))
    }

    @Test
    fun rotationKeepsPageAndTabs() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(currentTitleIs("Alpha page"))
        Browser.menu(str(R.string.new_url))
        assertTrue(Browser.hasTabCount(2))

        Browser.device.setOrientationLeft()
        assertTrue("toolbar after rotation", has(Browser.tabButton, 10_000))
        assertTrue("both tabs after rotation", Browser.hasTabCount(2))
        Browser.device.setOrientationNatural()
        Browser.find(Browser.tabButton, 10_000) // names what is on screen when the toolbar is missing
        assertTrue("both tabs after rotating back", Browser.hasTabCount(2))
    }

    @Test
    fun readerModeShowsArticle() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(currentTitleIs("Alpha page"))
        Browser.tapDesc(str(R.string.reader_mode))
        // the browser's bars are hidden while reading; the reader's own top bar names the site
        val readerSite = By.text("127.0.0.1")
        assertTrue("reader open", has(readerSite, 15_000))
        Browser.device.pressBack()
        assertTrue("reader closed", Browser.device.wait(androidx.test.uiautomator.Until.gone(readerSite), 10_000) == true)
    }

    @Test
    fun historyListsVisitedPages() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(currentTitleIs("Alpha page"))
        Browser.open(server.url("/beta.html"))
        assertTrue(currentTitleIs("Beta page"))

        Browser.menu(str(R.string.history))
        assertTrue("alpha in history", has(By.text("Alpha page"), 10_000))
        assertTrue("beta in history", has(By.text("Beta page")))
        val before = server.requests.count { it == "/alpha.html" }
        find(By.text("Alpha page")).click()
        assertTrue("history entry loads the page again", waitFor { server.requests.count { it == "/alpha.html" } > before })
        assertTrue("and it is the current page", currentTitleIs("Alpha page"))
    }
}
