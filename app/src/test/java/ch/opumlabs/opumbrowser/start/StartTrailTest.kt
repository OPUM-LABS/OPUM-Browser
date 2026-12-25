package ch.opumlabs.opumbrowser.start

import ch.opumlabs.opumbrowser.start.StartTrail.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
                Step.WEB_JUMP -> { index += trail.jumpBy; arrive(true) }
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

        val places get() = trail.places(index, entries.size)
        val now get() = trail.placeNow(index)
        fun jump(place: StartTrail.Place) = apply(trail.jump(place, index, entries.size), null)
        fun name(place: StartTrail.Place) = if (place.start) "start" else entries[place.at]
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

    /** The database keeps the record as text: after a restart Back still meets the start page in the middle. */
    @Test
    fun theRecordSurvivesTheDatabase() {
        val web = Web()
        web.home(); web.open("a"); web.home(); web.open("b")
        val again = StartTrail()
        again.load(StartTrail.fromText(StartTrail.toText(web.trail.save())))
        again.restored(1)
        assertEquals(web.places, again.places(1, 2))
        assertEquals(Step.SHOW, again.back(1))
        assertNull(StartTrail.toText(StartTrail().save()))
        for (broken in listOf(null, "", "null", "1", "-1,x,2")) assertNull(StartTrail.fromText(broken))
    }

    @Test
    fun aTabsPlacesInOrder() {
        val web = Web()
        web.home(); web.open("a"); web.load("b"); web.home(); web.open("c")
        assertEquals(listOf("start", "a", "b", "start", "c"), web.places.map { web.name(it) })
        assertEquals("c", web.name(web.now))
        web.back()
        assertEquals("start", web.name(web.now))
        assertEquals("the pages ahead stay in the list", 5, web.places.size)
    }

    @Test
    fun jumpsOverSeveralPagesAndStartPages() {
        val web = Web()
        web.home(); web.open("a"); web.load("b"); web.home(); web.open("c"); web.load("d")
        web.jump(web.places[1])
        assertEquals("a", web.shows)
        web.forward()
        assertEquals("b", web.shows)
        web.jump(web.places.last())
        assertEquals("d", web.shows)
        web.jump(web.places[3])
        assertEquals("start", web.shows)
        web.back()
        assertEquals("b", web.shows)
        web.jump(web.places[0])
        assertEquals("start", web.shows)
        assertFalse(web.canBack())
    }

    @Test
    fun homeInTheMiddleLeavesOutThePagesBehindIt() {
        val web = Web()
        web.home(); web.open("a"); web.load("b"); web.load("c")
        web.back(); web.back()
        web.home()
        assertEquals(listOf("start", "a", "start"), web.places.map { web.name(it) })
    }

    @Test
    fun jumpsToAndFromAnOldStartPageEntry() {
        val web = Web()
        web.entries.addAll(listOf("a", "marker", "b"))
        web.index = 2
        web.trail.restored(2)
        web.jump(web.places[1])
        assertTrue(web.trail.onMarkerEntry)
        web.jump(web.places[0])
        assertEquals("a", web.shows)
        web.jump(web.places[2])
        assertEquals("b", web.shows)
    }

    /** Whatever was done in a tab: a jump ends where as many steps of Back or Forward would, and the list says so. */
    @Test
    fun aJumpIsTheSameAsWalkingThere() {
        fun play(seed: Int): Web {
            val random = java.util.Random(seed.toLong())
            val web = Web()
            web.home()
            repeat(4 + random.nextInt(14)) { n ->
                when (random.nextInt(6)) {
                    0, 1 -> if (web.trail.shown) web.open("p$n") else web.load("p$n")
                    2 -> web.home()
                    3, 4 -> if (web.canBack()) web.back()
                    else -> if (web.canForward()) web.forward()
                }
            }
            return web
        }
        for (seed in 0 until 600) {
            val places = play(seed).places
            val from = places.indexOf(play(seed).now)
            assertTrue("seed $seed: the place shown is in the list", from >= 0)
            for (to in places.indices) {
                val walked = play(seed)
                repeat(from - to) { assertTrue(walked.canBack()); walked.back() }
                repeat(to - from) { assertTrue("seed $seed $from>$to", walked.canForward()); walked.forward() }
                val jumped = play(seed)
                jumped.jump(places[to])
                assertEquals("seed $seed $from>$to", walked.shows, jumped.shows)
                assertEquals("seed $seed $from>$to place", places[to], jumped.now)
                // and it goes on from there in both directions
                assertEquals("seed $seed $from>$to back", walked.canBack(), jumped.canBack())
                assertEquals("seed $seed $from>$to forward", walked.canForward(), jumped.canForward())
                if (walked.canForward()) { walked.forward(); jumped.forward(); assertEquals("seed $seed on", walked.shows, jumped.shows) }
            }
        }
    }
}
