package ch.opumlabs.opumbrowser.flows

import android.graphics.Point
import android.os.SystemClock
import android.view.InputDevice
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.flows.Browser.find
import ch.opumlabs.opumbrowser.flows.Browser.has
import ch.opumlabs.opumbrowser.flows.Browser.str
import ch.opumlabs.opumbrowser.web.WebViewActivity
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The scroll stick end to end (2026-12-12): switched on in the settings, a push scrolls the page; in a split it scrolls
 * the half in use and never changes which one that is; in the tab overview it picks a tab and a tap opens it; a tap and
 * then a push zooms, as a double tap on the page does. The pages tell the test server when they scroll or zoom.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class StickFlowTest {
    private lateinit var server: TestServer

    private fun page(name: String) = TestServer.article(name.replaceFirstChar { it.uppercase() } + " page", 80)
        .replace("</body>", "<script>addEventListener('scroll',function(){if(scrollY>20&&!window.t)window.t=setTimeout(function(){window.t=0;fetch('/$name-moved')},100)});var z=0;visualViewport.addEventListener('resize',function(){var l=visualViewport.scale>1.3?1:visualViewport.scale<1.05?0:z;if(l!=z){z=l;fetch(z?'/$name-larger':'/$name-normal')}})</script></body>")

    /** Larger than the screen both ways; tells when it was scrolled both ways. */
    private val wide = "<!doctype html><html><head><title>Wide page</title><meta name=viewport content='width=device-width,initial-scale=1,minimum-scale=1'></head>" +
        "<body><div style='width:4000px;height:6000px;background:linear-gradient(135deg,#fff,#48c)'></div><script>addEventListener('scroll',function(){" +
        "if(scrollX>20&&scrollY>20&&!window.t){window.t=1;fetch('/wide-slanted')}})</script></body></html>"

    @Before
    fun setUp() {
        server = TestServer(mapOf("/alpha.html" to page("alpha"), "/beta.html" to page("beta"), "/wide.html" to wide))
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

    /** Pushes the knob by [dy] (and [dx]) and holds it for a while. */
    private fun push(dy: Int, from: Point = stick, dx: Int = 0) {
        val to = Point(from.x + dx, from.y + dy)
        // 5 ms a step: there quickly, then held
        Browser.device.swipe(arrayOf(from, to, to, to, to, to, to), 30)
        Browser.device.waitForIdle()
    }

    private fun told(what: String) = synchronized(server.requests) { server.requests.count { it == "/$what" } }

    private fun moved(name: String) = told("$name-moved")

    private fun waitTold(what: String): Boolean {
        val end = System.currentTimeMillis() + 5_000
        while (System.currentTimeMillis() < end) { if (told(what) > 0) return true; Thread.sleep(100) }
        return false
    }

    private fun waitMoved(name: String) = waitTold("$name-moved")

    /** Two taps with set times: on a busy device two clicks can come too far apart to count as a double tap. */
    private fun doubleTap(x: Int, y: Int) {
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val start = SystemClock.uptimeMillis()
        for (tap in longArrayOf(0L, 120L)) for ((action, after) in listOf(MotionEvent.ACTION_DOWN to 0L, MotionEvent.ACTION_UP to 40L)) {
            SystemClock.sleep((start + tap + after - SystemClock.uptimeMillis()).coerceAtLeast(0L))
            val event = MotionEvent.obtain(start + tap, start + tap + after, action, x.toFloat(), y.toFloat(), 0)
            event.source = InputDevice.SOURCE_TOUCHSCREEN
            ui.injectInputEvent(event, true)
            event.recycle()
        }
    }

    @Test
    fun aPushScrollsThePage() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        push(150)
        assertTrue("scrolled", waitMoved("alpha"))
    }

    @Test
    fun aSlantedPushGoesBothWays() {
        Browser.open(server.url("/wide.html"))
        assertTrue(Browser.currentTitleIs("Wide page"))
        push(150, dx = 60)
        assertTrue("scrolled both ways", waitTold("wide-slanted"))
    }

    @Test
    fun aTapAndAPushZoomAndTwoTapsGoBack() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        Thread.sleep(1_000)
        val at = stick
        Browser.device.click(at.x, at.y)
        // at once: looking the stick up again may take longer than a tap waits for the push
        push(-150, at)
        assertTrue("larger", waitTold("alpha-larger"))
        Thread.sleep(700)
        doubleTap(at.x, at.y)
        assertTrue("back to normal", waitTold("alpha-normal"))
    }

    @Test
    fun aDoubleTapOnThePageZooms() {
        Browser.open(server.url("/beta.html"))
        assertTrue(Browser.currentTitleIs("Beta page"))
        Thread.sleep(1_000)
        val x = Browser.device.displayWidth / 3
        val y = Browser.device.displayHeight / 2
        doubleTap(x, y)
        assertTrue("larger", waitTold("beta-larger"))
        Thread.sleep(700)
        doubleTap(x, y)
        assertTrue("back to normal", waitTold("beta-normal"))
    }

    /** How far the article in the reader is scrolled. */
    private fun articleAt(): Int {
        var at = 0
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            val browser = ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED).filterIsInstance<WebViewActivity>().first()
            at = browser.dialogsState.viewReadDialog?.page?.scrollY ?: -1
        }
        return at
    }

    @Test
    fun scrollsTheArticleInReaderMode() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        Browser.tapDesc(str(R.string.reader_mode))
        assertTrue("reader open", has(By.text("127.0.0.1"), 15_000))
        Thread.sleep(1_500)
        push(150)
        assertTrue("the article scrolled", articleAt() > 100)
        assertEquals("the page behind it did not", 0, moved("alpha"))
        // a tap: back to the start
        val at = stick
        Browser.device.click(at.x, at.y)
        Thread.sleep(2_500)
        assertEquals("at the start again", 0, articleAt())
    }

    @Test
    fun scrollsOnlyTheHalfInUse() {
        Browser.open(server.url("/alpha.html"))
        assertTrue(Browser.currentTitleIs("Alpha page"))
        Browser.menu(str(R.string.all_actions))
        Browser.tapText(str(R.string.search_actions))
        find(By.clazz("android.widget.EditText").focused(true)).text = "split"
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
