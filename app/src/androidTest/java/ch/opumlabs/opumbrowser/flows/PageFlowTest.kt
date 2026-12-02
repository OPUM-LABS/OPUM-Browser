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
import java.util.regex.Pattern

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
        assertTrue("both tabs after rotating back", Browser.hasTabCount(2))
    }

    @Test
    fun readerModeShowsArticle() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(currentTitleIs("Alpha page"))
        Browser.tapDesc(str(R.string.reader_mode))
        // the address bar says "Reader mode" while the reader is open
        val readerAddress = By.desc(Pattern.compile("(?=.*${Pattern.quote(str(R.string.address_bar))})(?=.*${Pattern.quote(str(R.string.reader_mode))}).*", Pattern.DOTALL))
        assertTrue("reader open", has(readerAddress, 15_000))
        Browser.tapDesc(str(R.string.reader_mode))
        assertTrue("reader closed", Browser.device.wait(androidx.test.uiautomator.Until.gone(readerAddress), 10_000) == true)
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
