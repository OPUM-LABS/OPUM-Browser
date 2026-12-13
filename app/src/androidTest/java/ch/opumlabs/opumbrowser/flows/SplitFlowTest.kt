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
        server = TestServer(mapOf("/alpha.html" to TestServer.article("Alpha page")))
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
}
