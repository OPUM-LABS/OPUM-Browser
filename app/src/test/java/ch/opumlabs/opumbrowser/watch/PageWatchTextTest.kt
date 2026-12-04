package ch.opumlabs.opumbrowser.watch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageWatchTextTest {
    private val page = """
        <html><head><title>Shop</title><style>.x{}</style></head><body>
        <nav>Home  |  Shop</nav>
        <div class="price">CHF <b>129.90</b></div>
        <ul id="news"><li>First</li><li>Second</li></ul>
        <script>var t = Date.now();</script>
        </body></html>
    """.trimIndent()

    @Test
    fun wholePageLinesWithoutScripts() {
        val lines = PageWatchText.extract(page, "https://shop.example/", null)!!
        assertEquals(listOf("Home | Shop", "CHF 129.90", "First", "Second"), lines)
    }

    @Test
    fun selectorPicksThePart() {
        assertEquals(listOf("CHF 129.90"), PageWatchText.extract(page, "https://shop.example/", "div.price"))
        assertEquals(listOf("First", "Second"), PageWatchText.extract(page, "https://shop.example/", "ul#news > li"))
    }

    @Test
    fun missingPartIsNull() {
        assertNull(PageWatchText.extract(page, "https://shop.example/", "div.gone"))
        assertNull(PageWatchText.extract(page, "https://shop.example/", "div[[bad"))
    }

    @Test
    fun summaryShowsNewLinesThenRemovedOnes() {
        assertEquals("Third", PageWatchText.summary("First\nSecond", "First\nSecond\nThird"))
        assertEquals("− Second", PageWatchText.summary("First\nSecond", "First"))
        assertEquals("", PageWatchText.summary("First\nSecond", "Second\nFirst"))
        assertNull(PageWatchText.summary("First", "First"))
    }

    @Test
    fun summaryIsCut() {
        val long = "x".repeat(500)
        val summary = PageWatchText.summary("a", long, max = 50)!!
        assertEquals(50, summary.length)
        assertTrue(summary.endsWith("…"))
    }

    @Test
    fun hashFollowsText() {
        assertEquals(PageWatchText.hash("a\nb"), PageWatchText.hash("a\nb"))
        assertNotEquals(PageWatchText.hash("a\nb"), PageWatchText.hash("a\nc"))
    }

    @Test
    fun joinCutsAtLineEnd() {
        val lines = List(5000) { "line number $it" }
        val text = PageWatchText.join(lines)
        assertTrue(text.length <= PageWatchText.MAX_TEXT)
        assertTrue(text.endsWith(lines[text.split('\n').size - 1]))
    }

    @Test
    fun dueByInterval() {
        val now = 10L * 24 * 3600_000
        fun item(checked: Long, paused: Boolean = false) = PageWatchItem(
            1, "https://a.example/", "A", null, 60, false, false, false, paused, checked, 0, false, null, 0, 0,
        )
        assertTrue(PageWatchText.due(item(0), now))
        assertTrue(PageWatchText.due(item(now - 58 * 60_000), now))
        assertFalse(PageWatchText.due(item(now - 30 * 60_000), now))
        assertFalse(PageWatchText.due(item(0, paused = true), now))
    }
}
