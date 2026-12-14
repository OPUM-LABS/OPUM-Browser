package ch.opumlabs.opumbrowser.ui.viewer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Cutting a text into rows, finding, reading aloud, character sets and the colours of a page's source. */
class TextRowsTest {
    private fun rows(text: String) = TextRows.split(text).map { text.substring(it.start, it.end) }

    @Test fun everyKindOfLineBreak() {
        assertEquals(listOf("a", "b", "", "c"), rows("a\r\nb\n\nc\n"))
        assertEquals(listOf("a", "b"), rows("a\rb"))
        assertEquals(listOf(""), rows(""))
        assertEquals(listOf(1, 2, 3, 4), TextRows.split("a\r\nb\n\nc\n").map { it.number })
    }

    @Test fun aParagraphStaysWholeAndOnlyAHugeLineIsShownInParts() {
        val paragraph = "word ".repeat(250)
        assertEquals(1, rows(paragraph).size)
        val huge = "One sentence here. ".repeat(400) + "\nnext"
        val parts = TextRows.split(huge)
        assertTrue(parts.size > 4)
        assertTrue(parts.all { it.end - it.start <= TextRows.ROW_MAX })
        assertEquals(huge.replace("\n", ""), rows(huge).joinToString(""))
        assertEquals(1, parts.count { it.first && it.number == 1 })
        assertEquals(2, parts.last().number)
        assertTrue(huge.substring(parts[0].start, parts[0].end).endsWith(". "))
    }

    @Test fun anEmojiIsNotCutInHalf() {
        val text = "😀".repeat(TextRows.ROW_MAX)
        for (row in TextRows.split(text)) if (row.end > row.start) assertFalse(text[row.end - 1].isHighSurrogate())
    }

    @Test fun rowOfACharacter() {
        val rows = TextRows.split("ab\ncd\nef")
        assertEquals(listOf(0, 0, 0, 1, 1, 1, 2, 2), (0..7).map { TextRows.rowAt(rows, it) })
        assertEquals(2, TextRows.rowAt(rows, 99))
    }

    @Test fun findingIgnoresCase() {
        assertArrayEquals(intArrayOf(0, 4, 8), TextRows.find("Das das DAS", "das"))
        assertEquals(0, TextRows.find("text", "").size)
        assertEquals(2, TextRows.find("aaaa", "aa").size)
    }

    @Test fun readingAloudGoesOnSentenceBySentence() {
        val text = "First one. Second, longer!\n\nThird"
        val pieces = ArrayList<String>()
        var at = TextRows.speech(text, 0)
        while (at != null) { pieces.add(text.substring(at.first, at.last + 1)); at = TextRows.speech(text, at.last + 1) }
        assertEquals(listOf("First one.", "Second, longer!", "Third"), pieces)
        assertEquals(0, TextRows.speechBefore(text, text.indexOf("Second")))
        assertEquals(text.indexOf("Second"), TextRows.speechBefore(text, text.indexOf("Third")))
        assertEquals(0, TextRows.speechBefore(text, 0))
        assertNull(TextRows.speech(text, text.length))
    }

    @Test fun characterSets() {
        val none: (ByteArray) -> String? = { null }
        assertEquals("Größe", TextRows.decode("Größe".toByteArray(), none))
        assertEquals("Größe", TextRows.decode("Größe".toByteArray(charset("windows-1252")), none))
        assertEquals("Größe", TextRows.decode(byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "Größe".toByteArray(Charsets.UTF_16LE), none))
        assertEquals("a", TextRows.decode(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 'a'.code.toByte()), none))
        assertEquals("Привет", TextRows.decode("Привет".toByteArray(charset("windows-1251"))) { "windows-1251" })
        assertEquals("ä", TextRows.decode("ä".toByteArray(charset("windows-1252"))) { "no such set" })
    }

    @Test fun coloursOfASource() {
        val text = "<!-- x --><a href=\"u\" id=b>t</a><script>if (a<b) \"c\"</script><br/>"
        val inks = HtmlInk.of(text)
        fun of(kind: InkKind) = inks.filter { it.kind == kind }.map { text.substring(it.start, it.end) }
        assertEquals(listOf("<!-- x -->"), of(InkKind.COMMENT))
        assertEquals(listOf("href", "id"), of(InkKind.NAME))
        assertEquals(listOf("\"u\"", "b"), of(InkKind.VALUE))
        assertEquals(listOf("<a", ">", "</a", ">", "<script", ">", "</script", ">", "<br", "/>"), of(InkKind.TAG))
        assertEquals(listOf("<a"), HtmlInk.inside(inks, 10, 12).map { text.substring(it.start, it.end) })
        // broken source must not stop it
        for (broken in listOf("<", "<a", "<a href=", "<a href=\"", "<!--", "<script>", "a < b")) HtmlInk.of(broken)
    }
}
