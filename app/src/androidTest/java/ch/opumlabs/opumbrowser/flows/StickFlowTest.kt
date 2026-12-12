package ch.opumlabs.opumbrowser.flows

import android.graphics.Point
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
 * The scroll stick end to end (2026-12-12): switched on in the settings, a push scrolls the page; in a split it scrolls
 * the half in use and never changes which one that is; in the tab overview it picks a tab and a tap opens it.
 * The pages tell the test server when they scroll.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StickFlowTest {
    private lateinit var server: TestServer

    private fun page(name: String) = TestServer.article(name.replaceFirstChar { it.uppercase() } + " page", 80)
        .replace("</body>", "<script>addEventListener('scroll',function(){if(scrollY>20&&!window.t)window.t=setTimeout(function(){window.t=0;fetch('/$name-moved')},100)})</script></body>")

    @Before
    fun setUp() {
        server = TestServer(mapOf("/alpha.html" to page("alpha"), "/beta.html" to page("beta")))
        Browser.start()
        Browser.menu(str(R.string.setting))
        find(By.desc(str(R.string.search_action))).click()
        find(By.clazz("android.widget.EditText")).text = str(R.string.stick_tabs)
        find(By.text(str(R.string.stick_tabs)).clazz("android.widget.TextView")).click()
        Browser.tapText(str(R.string.stick_sum))
        repeat(4) { if (!has(Browser.tabButton, 1_000)) Browser.device.pressBack() }
        find(Browser.tabButton)
    }

    @After
    fun tearDown() {
        server.stop()
    }

    private val stick get() = find(By.desc(str(R.string.scroll_stick))).visibleCenter

    /** Pushes the knob by [dy] and holds it for a while. */
    private fun push(dy: Int) {
        val from = stick
        val to = Point(from.x, from.y + dy)
        // 5 ms a step: there quickly, then held
        Browser.device.swipe(arrayOf(from, to, to, to, to, to, to), 30)
        Browser.device.waitForIdle()
    }

    private fun moved(name: String) = synchronized(server.requests) { server.requests.count { it == "/$name-moved" } }

    private fun waitMoved(name: String): Boolean {
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < end) { if (moved(name) > 0) return true; Thread.sleep(100) }
        return false
    }

    @Test
    fun aPushScrollsThePage() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        push(150)
        assertTrue("scrolled", waitMoved("alpha"))
    }

    @Test
    fun scrollsOnlyTheHalfInUse() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        Browser.menu(str(R.string.all_actions))
        Browser.tapText(str(R.string.search_actions))
        Browser.device.executeShellCommand("input text split")
        Browser.tapText(str(R.string.split_screen))
        Browser.tapText(str(R.string.split_new_tab))
        assertTrue("divider shows", has(By.desc(str(R.string.split_divider)), 10_000))
        Browser.open(server.url("/beta.html"))
        Thread.sleep(2_000)

        push(150)
        assertTrue("the new half scrolled", waitMoved("beta"))
        assertEquals("the other one did not", 0, moved("alpha"))

        // the upper half in use; the stick lies over the lower one
        val divider = find(By.desc(str(R.string.split_divider))).visibleBounds
        assertTrue("stick over the lower half", stick.y > divider.bottom)
        Browser.device.click(divider.centerX(), divider.top - 200)
        Thread.sleep(2_000)
        val before = moved("beta")
        push(150)
        assertTrue("the upper half scrolled", waitMoved("alpha"))
        assertEquals("the lower one stayed", before, moved("beta"))
    }

    @Test
    fun picksATabAndOpensIt() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        Browser.overview()
        Browser.tapText(str(R.string.new_url))
        Browser.open(server.url("/beta.html"))
        assertTrue(Browser.currentTitleIs("Beta page"))

        Browser.overview()
        Browser.tapDesc(str(R.string.type))
        Browser.tapText(str(R.string.simple_mode))
        Browser.device.waitForIdle()
        // up to the first tab, then open it
        push(-150)
        Thread.sleep(700)
        val at = stick
        Browser.device.click(at.x, at.y)
        assertTrue("overview closed", Browser.device.wait(Until.hasObject(Browser.tabButton), 5_000) == true)
        Thread.sleep(1_500)
        push(150)
        assertTrue("the first tab is open", waitMoved("alpha"))
        assertEquals(0, moved("beta"))
    }
}
