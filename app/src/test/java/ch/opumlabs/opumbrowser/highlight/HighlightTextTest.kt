package ch.opumlabs.opumbrowser.highlight

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HighlightTextTest {

    private fun h(id: Long, quote: String, prefix: String = "", suffix: String = "", color: Int = 0, note: String? = null) =
        Highlight(id, "https://example.com/a", "A", quote, prefix, suffix, color, note, id, false)

    @Test
    fun foldsSpacesLikeJavaScript() {
        assertEquals("a b c", HighlightText.fold("  a \n\t b  c  "))
    }

    @Test
    fun anchorKeepsFoldedTextAndContext() {
        val a = HighlightText.anchor(" the  quick\nfox ", "x".repeat(200) + " before ", " after " + "y".repeat(200))!!
        assertEquals("the quick fox", a.first)
        assertEquals(HighlightText.CONTEXT, a.second.length)
        assertTrue(a.second.endsWith("x before"))
        assertTrue(a.third.startsWith("after y"))
        assertNull(HighlightText.anchor(" \n ", "a", "b"))
    }

    @Test
    fun findsAcrossOtherLineBreaksAndGivesOriginalIndices() {
        val page = "Intro\n\n  The quick\n   brown fox jumps.  End"
        val range = HighlightText.find(HighlightText.folded(page), h(1, "quick brown fox"))!!
        assertEquals("quick\n   brown fox", page.substring(range.first, range.last + 1))
    }

    @Test
    fun contextPicksTheRightOneOfEqualPassages() {
        val page = "Price: 10 francs. Later on. Price: 10 francs. The end."
        val second = HighlightText.find(HighlightText.folded(page), h(1, "10 francs", prefix = "Later on. Price:", suffix = ". The end"))!!
        assertEquals(page.lastIndexOf("10 francs"), second.first)
        val first = HighlightText.find(HighlightText.folded(page), h(2, "10 francs", prefix = "", suffix = ". Later"))!!
        assertEquals(page.indexOf("10 francs"), first.first)
    }

    @Test
    fun caseOnlyWhenNoExactMatch() {
        val page = "HELLO world. hello World."
        val r = HighlightText.find(HighlightText.folded(page), h(1, "hello World"))!!
        assertEquals(page.indexOf("hello World"), r.first)
        val r2 = HighlightText.find(HighlightText.folded("nothing here, HELLO WORLD"), h(2, "hello world"))!!
        assertEquals(14, r2.first)
        assertNull(HighlightText.find(HighlightText.folded("gone"), h(3, "hello world")))
    }

    @Test
    fun placeSkipsOverlapsAndReportsMissing() {
        val text = "one two three four five"
        val (places, missing) = HighlightText.place(text, listOf(h(1, "two three"), h(2, "three four"), h(3, "six"), h(4, "five", color = 9, note = "n")))
        assertEquals(listOf(1L, 4L), places.map { it.id })
        assertEquals(listOf(3L), missing)
        assertEquals(text.indexOf("five"), places[1].start)
        assertEquals(text.length, places[1].end)
        assertEquals(HighlightText.COLORS - 1, places[1].color)
        assertEquals("[[1,4,13,0,0],[4,19,23,3,1]]", HighlightText.placesJson(places))
    }

    @Test
    fun markdownGroupsByPage() {
        val md = HighlightText.markdown(listOf(h(1, "first", note = "my note"), h(2, "second")))
        assertEquals("## A\nhttps://example.com/a\n\n> first\n\nmy note\n\n> second\n", md)
    }
}
