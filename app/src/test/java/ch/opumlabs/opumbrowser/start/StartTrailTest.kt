package ch.opumlabs.opumbrowser.start

import ch.opumlabs.opumbrowser.start.StartTrail.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The start page record against a pretend WebView history: [Web] does what the steps say, the way the WebView does
 * (a new page drops the entries after the one shown, clear keeps only the one shown).
 */
class StartTrailTest {

    private class Web {
        val trail = StartTrail()
        val entries = ArrayList<String>()
        var index = -1

        val shows: String get() = if (trail.shown) "start" else entries[index]

        private fun arrive(byUs: Boolean) = apply(trail.visited(index, entries.size, entries[index] == "marker", byUs), null)

        private fun apply(step: Step, url: String?) {
            when (step) {
                Step.WEB_BACK -> { index--; arrive(true) }
                Step.WEB_FORWARD -> { index++; arrive(true) }
                Step.LOAD -> load(url ?: pending!!)
                Step.HIDE_AND_CLEAR -> { val now = entries[index]; entries.clear(); entries.add(now); index = 0 }
                else -> Unit
            }
        }

        private var pending: String? = null

        /** A page loads in the WebView (from a link in a site, or opened by us). */
        fun load(url: String) {
            while (entries.size > index + 1) entries.removeAt(entries.size - 1)
            entries.add(url)
            index++
            arrive(false)
        }

        fun home() = apply(trail.home(index, entries.size), null)

        /** A favourite tapped on the start page (or an address typed on a site). */
        fun open(url: String) {
            pending = url
            apply(trail.open(index), url)
        }

        fun canBack() = trail.canGoBack(index)
        fun canForward() = trail.canGoForward(index, entries.size)
        fun back() = apply(trail.back(index), null)
        fun forward() = apply(trail.forward(index, entries.size), null)
    }

    @Test
    fun aNewTabShowsTheStartPageAndBackFromTheFirstSiteReturnsToIt() {
        val web = Web()
        web.home()
        assertEquals("start", web.shows)
        assertFalse(web.canBack())
        web.open("a")
        assertEquals("a", web.shows)
        web.load("b")
        web.back()
        assertEquals("a", web.shows)
        assertTrue(web.canBack())
        web.back()
        assertEquals("start", web.shows)
        assertFalse(web.canBack())
        assertTrue(web.canForward())
        web.forward()
        assertEquals("a", web.shows)
        web.forward()
        assertEquals("b", web.shows)
    }

    @Test
    fun homeInTheMiddleCutsTheForwardSitesOnceAPageOpens() {
        val web = Web()
        web.home(); web.open("a"); web.load("b"); web.load("c")
        web.back(); web.back()
        assertEquals("a", web.shows)
        web.home()
        assertEquals("start", web.shows)
        // the sites after "a" were left behind by Home
        assertFalse(web.canForward())
        web.open("d")
        assertEquals("d", web.shows)
        assertEquals(listOf("a", "d"), web.entries)
        web.back()
        assertEquals("start", web.shows)
        web.back()
        assertEquals("a", web.shows)
        web.forward()
        assertEquals("start", web.shows)
        web.forward()
        assertEquals("d", web.shows)
    }

    @Test
    fun openingFromAStartPageReachedByBackReplacesTheSitesAfterIt() {
        val web = Web()
        web.home(); web.open("a"); web.load("b")
        web.home(); web.open("c")
        assertEquals(listOf("a", "b", "c"), web.entries)
        web.back()
        assertEquals("start", web.shows)
        // the WebView still sits on "c": it goes back to "b" first, then opens "d" after it
        web.open("d")
        assertEquals("d", web.shows)
        assertEquals(listOf("a", "b", "d"), web.entries)
        web.back()
        assertEquals("start", web.shows)
        web.back()
        assertEquals("b", web.shows)
    }

    @Test
    fun openingFromTheTabsOwnStartPageOverASiteClearsTheHistory() {
        val web = Web()
        web.home(); web.open("a"); web.load("b")
        web.back(); web.back()
        assertEquals("start", web.shows)
        web.open("c")
        assertEquals("c", web.shows)
        assertEquals(listOf("c"), web.entries)
        web.back()
        assertEquals("start", web.shows)
        assertFalse(web.canBack())
    }

    @Test
    fun aLinkInASiteDropsTheStartPagesAfterIt() {
        val web = Web()
        web.home(); web.open("a")
        web.home(); web.open("b")
        web.back(); web.back()
        assertEquals("a", web.shows)
        assertTrue(web.canForward())
        // a link in "a": the start page and "b" after it are gone, as in any browser
        web.load("c")
        assertEquals(listOf("a", "c"), web.entries)
        web.back()
        assertEquals("a", web.shows)
        web.forward()
        assertEquals("c", web.shows)
        assertFalse(web.canForward())
    }

    @Test
    fun anOldStartPageEntryShowsAsTheStartPage() {
        val web = Web()
        web.entries.addAll(listOf("a", "marker", "b"))
        web.index = 2
        web.trail.restored(2)
        web.back()
        assertEquals("start", web.shows)
        assertTrue(web.trail.onMarkerEntry)
        web.back()
        assertEquals("a", web.shows)
        web.forward()
        assertEquals("start", web.shows)
        web.open("c")
        assertEquals("c", web.shows)
        assertEquals(listOf("a", "marker", "c"), web.entries)
    }

    @Test
    fun theRecordSurvivesASavedTab() {
        val web = Web()
        web.home(); web.open("a"); web.home(); web.open("b")
        val saved = web.trail.save()
        val again = StartTrail()
        again.load(saved)
        again.restored(1)
        assertEquals(setOf(0, 1), again.slots())
        assertEquals(Step.SHOW, again.back(1))
        again.load(intArrayOf(1))
        assertTrue(again.slots().isEmpty())
    }
}
