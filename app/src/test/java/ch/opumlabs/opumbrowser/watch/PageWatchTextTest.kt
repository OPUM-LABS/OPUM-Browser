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

    @Test
    fun numberReadsPricesInTheirLocalForms() {
        assertEquals(129.9, PageWatchText.number("CHF 129.90")!!, 0.0001)
        assertEquals(1299.9, PageWatchText.number("CHF 1'299.90")!!, 0.0001)
        assertEquals(1299.9, PageWatchText.number("1.299,90 €")!!, 0.0001)
        assertEquals(1299.0, PageWatchText.number("$1,299")!!, 0.0001)
        assertEquals(1299.5, PageWatchText.number("1 299,50 €")!!, 0.0001)
        assertEquals(89.0, PageWatchText.number("Price: 89.– CHF")!!, 0.0001)
        assertEquals(1.5, PageWatchText.number("1,5 kg")!!, 0.0001)
        assertEquals(2.0, PageWatchText.number("2 items for 30")!!, 0.0001)
        assertNull(PageWatchText.number("no number here"))
        assertNull(PageWatchText.number(null))
    }

    @Test
    fun numbersAreShownShortAndTellsHonoursTheTarget() {
        assertEquals("89", PageWatchText.formatNumber(89.0))
        assertEquals("89.5", PageWatchText.formatNumber(89.50))
        assertEquals("1299.99", PageWatchText.formatNumber(1299.989))
        assertEquals("100 → 89", PageWatchText.numberChange(100.0, 89.0))
        assertEquals("89", PageWatchText.numberChange(null, 89.0))
        assertTrue(PageWatchText.tells(120.0, null))
        assertTrue(PageWatchText.tells(90.0, 90.0))
        assertTrue(PageWatchText.tells(80.0, 90.0))
        assertFalse(PageWatchText.tells(95.0, 90.0))
    }

    @Test
    fun diffMarksAddedAndRemovedLinesAndFoldsTheRest() {
        val old = listOf("Title", "a", "b", "c", "Price: 100", "d", "e", "f").joinToString("\n")
        val new = listOf("Title", "a", "b", "c", "Price: 89", "d", "e", "f", "New line").joinToString("\n")
        val lines = PageWatchText.diff(old, new)
        val kinds = lines.map { it.kind }
        assertEquals(
            listOf(DiffLine.GAP, DiffLine.SAME, DiffLine.REMOVED, DiffLine.ADDED, DiffLine.SAME, DiffLine.GAP, DiffLine.SAME, DiffLine.ADDED),
            kinds,
        )
        assertEquals("3", lines[0].text)
        assertEquals("Price: 100", lines[2].text)
        assertEquals("Price: 89", lines[3].text)
        assertEquals("1", lines[5].text)
        assertEquals("New line", lines[7].text)
    }

    @Test
    fun diffOfTheSameTextIsOneGap() {
        val text = "a\nb\nc"
        val lines = PageWatchText.diff(text, text)
        assertEquals(1, lines.size)
        assertEquals(DiffLine.GAP, lines[0].kind)
        assertEquals("3", lines[0].text)
    }
}
