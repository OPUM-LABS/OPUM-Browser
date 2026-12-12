package ch.opumlabs.opumbrowser.flows

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The Discover page (2026-12-12): a switch on a card takes effect in the browser, "Try it" runs there, search finds a card. */
@RunWith(AndroidJUnit4::class)
@LargeTest
class DiscoverFlowTest {
    private fun discover() {
        Browser.menu(str(R.string.setting))
        Browser.tapText(str(R.string.discover))
        find(By.text(str(R.string.discover_one_handed)))
    }

    @Test
    fun aCardsSwitchTurnsTheFeatureOn() {
        Browser.start()
        discover()
        // the first card; its label is a node of its own inside the switch
        find(By.checkable(true).hasDescendant(By.desc(str(R.string.scroll_stick)))).click()
        assertTrue("tick", has(By.desc(str(R.string.discover_in_use))))
        Browser.device.pressBack()
        find(By.text(str(R.string.set_group_basics)))
        Browser.device.pressBack()
        find(Browser.tabButton)
        assertTrue("not on the start page", Browser.device.wait(Until.gone(By.desc(str(R.string.scroll_stick))), 5_000) == true)
        val server = TestServer(mapOf("/alpha.html" to TestServer.article("Alpha page", 80)))
        try {
            Browser.open(server.url("/alpha.html"))
            assertTrue("stick on the page", has(By.desc(str(R.string.scroll_stick)), 20_000))
        } finally {
            server.stop()
        }
    }

    @Test
    fun tryItRunsInTheBrowser() {
        Browser.start()
        Browser.menu(str(R.string.setting))
        find(By.desc(str(R.string.search_action))).click()
        // the card's own sentence: the title is on other pages too
        find(By.clazz("android.widget.EditText")).text = str(R.string.discover_split)
        find(By.text(str(R.string.discover_split)).clazz("android.widget.TextView")).click()
        find(By.text(str(R.string.discover_split)), 10_000)
        // the search scrolled to the card: its button is the first one below the sentence
        Thread.sleep(2_000)
        val below = find(By.text(str(R.string.discover_split))).visibleBounds.bottom
        Browser.device.findObjects(By.text(str(R.string.discover_try))).filter { it.visibleBounds.top >= below - 10 }.minBy { it.visibleBounds.top }.click()
        assertTrue("split sheet", has(By.text(str(R.string.split_pick)), 10_000))
    }
}
