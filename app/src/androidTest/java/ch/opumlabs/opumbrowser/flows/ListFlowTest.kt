package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.currentTitleIs
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Saved lists end to end: a bookmark survives a restart and opens its page. (The start page's favourites are child
 * views of the page's WebView, which accessibility, and so UiAutomator, does not see; they have no test here.)
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class ListFlowTest {
    private lateinit var server: TestServer

    @Before
    fun setUp() {
        server = TestServer(mapOf("/alpha.html" to TestServer.article("Alpha page")))
        Browser.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun bookmarkSurvivesRestartAndOpens() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(currentTitleIs("Alpha page"))
        Browser.tapDesc(str(R.string.add_book))
        Browser.tapText(str(R.string.save))

        // a fresh start of the browser reads the bookmark back from the database
        Browser.start()
        Browser.tapDesc(str(R.string.bookmark))
        assertTrue("bookmark listed after restart", has(By.text("Alpha page"), 10_000))
        val before = server.requests.count { it == "/alpha.html" }
        find(By.text("Alpha page")).click()
        val end = System.currentTimeMillis() + 15_000
        while (server.requests.count { it == "/alpha.html" } <= before && System.currentTimeMillis() < end) Thread.sleep(200)
        assertTrue("bookmark opens the page", server.requests.count { it == "/alpha.html" } > before)
    }
}
