package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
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

/** Find in page: open the bar from the menu, count the matches, step through them, close it with back. */
@RunWith(AndroidJUnit4::class)
@LargeTest
class FindFlowTest {
    private lateinit var server: TestServer

    @Before
    fun setUp() {
        server = TestServer(
            mapOf(
                "/fruit.html" to "<!doctype html><html><head><title>Fruit page</title></head><body>" +
                    "<p>apple one</p><p>pear</p><p>apple two</p><p>plum</p><p>apple three</p></body></html>",
            ),
        )
        Browser.start()
    }

    @After
    fun tearDown() {
        server.stop()
    }

    @Test
    fun findCountsAndStepsThroughMatches() {
        Browser.open(server.url("/fruit.html"))
        assertTrue(currentTitleIs("Fruit page"))

        Browser.menu(str(R.string.find_word))
        find(By.clazz("android.widget.EditText"))
        Browser.device.executeShellCommand("input text apple")
        assertTrue("three matches, first selected", has(By.text("1 / 3"), 10_000))

        Browser.tapDesc(str(R.string.move_down))
        assertTrue("next match", has(By.text("2 / 3")))
        Browser.tapDesc(str(R.string.move_up))
        assertTrue("previous match", has(By.text("1 / 3")))

        // back closes the keyboard first, then the bar
        val counter = By.textEndsWith(" / 3")
        val end = System.currentTimeMillis() + 10_000
        while (Browser.device.hasObject(counter) && System.currentTimeMillis() < end) {
            Browser.device.pressBack()
            Browser.device.wait(Until.gone(counter), 1_500)
        }
        assertTrue("bar closed", !Browser.device.hasObject(counter))
        assertTrue("still on the page", has(Browser.tabButton))
    }
}
