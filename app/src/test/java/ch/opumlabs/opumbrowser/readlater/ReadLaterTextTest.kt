package ch.opumlabs.opumbrowser.readlater

import ch.opumlabs.opumbrowser.web.ReaderExtract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ReadLaterTextTest {

    @Test
    fun oneArticleUnderOneKey() {
        val k = ReadLaterText.key("https://www.Example.com/news/story/#comments")
        assertEquals(k, ReadLaterText.key("http://example.com/news/story"))
        assertEquals(k, ReadLaterText.key("  https://example.com/news/story/  "))
        // another page or query is another article
        assertNotEquals(k, ReadLaterText.key("https://example.com/news/other"))
        assertNotEquals(ReadLaterText.key("https://example.com/a?id=1"), ReadLaterText.key("https://example.com/a?id=2"))
    }

    @Test
    fun siteName() {
        assertEquals("spiegel.de", ReadLaterText.site("https://www.spiegel.de/politik/x"))
        assertEquals("de.wikipedia.org", ReadLaterText.site("https://de.wikipedia.org/wiki/Bern"))
    }

    @Test
    fun longArticlesAreCutAtATag() {
        val html = "<p>" + "a".repeat(600) + "</p><p>" + "b".repeat(600) + "</p>"
        val cut = ReadLaterText.cut(html, 1000)
        assertTrue(cut.length <= 1000)
        assertTrue(cut.endsWith("</p>") || cut.endsWith("a"))
        assertEquals("<p>short</p>", ReadLaterText.cut("<p>short</p>", 1000))
    }

    @Test
    fun leadPictureFromTheHead() {
        val head = """<title>x</title><meta name="description" content="d"><meta property="og:image" content="https://img.example/a.jpg?w=1&amp;h=2">"""
        assertEquals("https://img.example/a.jpg?w=1&h=2", ReadLaterText.image(head))
        assertNull(ReadLaterText.image("<meta property=\"og:title\" content=\"t\">"))
        assertNull(ReadLaterText.image(null))
    }

    @Test
    fun articleRoundTrip() {
        val result = ReaderExtract.Result("Bern", null, "The capital", "ltr", "de", "<div><p>Bern is the capital.</p></div>", "<title>Bern</title>")
        val back = ReadLaterText.fromJson(ReadLaterText.toJson(result))!!
        assertEquals("Bern", back.title)
        assertNull(back.byline)
        assertEquals("de", back.lang)
        assertEquals(result.content, back.content)
        assertEquals(result.head, back.head)
        assertNull(ReadLaterText.fromJson("{\"title\":\"no content\"}"))
        assertNull(ReadLaterText.fromJson("not json"))
    }

    @Test
    fun unreadFirstThenRead() {
        fun item(id: Long, added: Long, read: Long) = ReadLaterItem(id, "u$id", "t", "s", null, null, added, read, 0, true)
        val sorted = ReadLaterText.sorted(listOf(item(1, 10, 0), item(2, 30, 50), item(3, 20, 0), item(4, 5, 90)))
        assertEquals(listOf(3L, 1L, 4L, 2L), sorted.map { it.id })
    }
}
