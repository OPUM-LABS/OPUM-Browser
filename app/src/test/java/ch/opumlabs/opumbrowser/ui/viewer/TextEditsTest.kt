package ch.opumlabs.opumbrowser.ui.viewer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TextEditsTest {
    private val none: (ByteArray) -> String? = { null }

    @Test
    fun codeComesFromTheName() {
        assertEquals(TextEdits.Code.C_LIKE, TextEdits.codeOf("Main.kt"))
        assertEquals(TextEdits.Code.HASH, TextEdits.codeOf("nginx.conf"))
        assertEquals(TextEdits.Code.HASH, TextEdits.codeOf(".bashrc"))
        assertEquals(TextEdits.Code.HASH, TextEdits.codeOf("Dockerfile"))
        assertEquals(TextEdits.Code.MARKUP, TextEdits.codeOf("index.HTML"))
        assertEquals(TextEdits.Code.MARKDOWN, TextEdits.codeOf("README.md"))
        assertEquals(TextEdits.Code.PLAIN, TextEdits.codeOf("notes.txt"))
        assertEquals(TextEdits.Code.PLAIN, TextEdits.codeOf(null))
        assertTrue(TextEdits.isSource("app.py"))
        assertFalse(TextEdits.isSource("notes.md"))
        assertTrue(TextEdits.looksLikeText("hosts"))
        assertTrue(TextEdits.looksLikeText("docker-compose.yml"))
        assertFalse(TextEdits.looksLikeText("photo.jpg"))
        assertFalse(TextEdits.looksLikeText("backup.tar.gz"))
    }

    @Test
    fun coloursCommentsStringsAndNumbers() {
        val text = "val a = \"x // y\" // note\nval b = 42"
        val inks = TextEdits.inks(text, TextEdits.Code.C_LIKE)
        val kinds = inks.map { text.substring(it.start, it.end) to it.kind }
        assertEquals(listOf("\"x // y\"" to InkKind.VALUE, "// note" to InkKind.COMMENT, "42" to InkKind.NAME), kinds)
        // a # inside a word is no comment
        val shell = "echo a#b # done"
        assertEquals(listOf("# done"), TextEdits.inks(shell, TextEdits.Code.HASH).map { shell.substring(it.start, it.end) })
        // an open string or comment runs to the end without failing
        assertEquals(1, TextEdits.inks("/* open", TextEdits.Code.C_LIKE).size)
        assertEquals(1, TextEdits.inks("x = \"open", TextEdits.Code.C_LIKE).size)
    }

    @Test
    fun coloursMarkdown() {
        val text = "# Title\ntext with `code`\n```\nblock\n```\n> quote"
        val kinds = TextEdits.inks(text, TextEdits.Code.MARKDOWN).map { text.substring(it.start, it.end) to it.kind }
        assertEquals(
            listOf("# Title" to InkKind.TAG, "`code`" to InkKind.VALUE, "```" to InkKind.VALUE, "block" to InkKind.VALUE, "```" to InkKind.VALUE, "> quote" to InkKind.COMMENT),
            kinds,
        )
    }

    @Test
    fun linesAreCounted() {
        val text = "a\nbb\n\nccc"
        val breaks = TextEdits.breaks(text)
        assertArrayEquals(intArrayOf(1, 4, 5), breaks)
        assertEquals(1, TextEdits.lineAt(breaks, 0))
        assertEquals(2, TextEdits.lineAt(breaks, 2))
        assertEquals(3, TextEdits.lineAt(breaks, 5))
        assertEquals(4, TextEdits.lineAt(breaks, 6))
        assertEquals(6, TextEdits.lineStart(breaks, 4, text.length))
        assertEquals(text.length, TextEdits.lineStart(breaks, 9, text.length))
    }

    @Test
    fun savesAsTheFileWasStored() {
        val windows = "eins\r\nzwei\r\n".toByteArray()
        val (text, format) = TextEdits.open(windows, none)
        assertEquals("eins\nzwei\n", text)
        assertTrue(format.crlf)
        assertArrayEquals(windows, TextEdits.save(text, format))

        val marked = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "Grüsse".toByteArray()
        val (t2, f2) = TextEdits.open(marked, none)
        assertEquals("Grüsse", t2)
        assertArrayEquals(marked, TextEdits.save(t2, f2))

        val latin = "Grösse".toByteArray(charset("windows-1252"))
        val (t3, f3) = TextEdits.open(latin, none)
        assertEquals("Grösse", t3)
        assertArrayEquals(latin, TextEdits.save(t3, f3))

        val utf16 = byteArrayOf(0xFF.toByte(), 0xFE.toByte()) + "a\nb".toByteArray(Charsets.UTF_16LE)
        val (t4, f4) = TextEdits.open(utf16, none)
        assertEquals("a\nb", t4)
        assertArrayEquals(utf16, TextEdits.save(t4, f4))
        assertTrue(format.exact && f2.exact && f3.exact && f4.exact)
    }

    @Test
    fun bytesThatAreNoTextAreNoticed() {
        // 0x81 has no character in windows-1252, a lone 0xFF is no UTF-8: saving would change them
        val odd = byteArrayOf('a'.code.toByte(), 0x81.toByte(), 0xFF.toByte(), 'b'.code.toByte())
        assertFalse(TextEdits.open(odd) { "windows-1252" }.second.exact)
        val brokenAfterMark = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte(), 'a'.code.toByte(), 0xC3.toByte())
        assertFalse(TextEdits.open(brokenAfterMark, none).second.exact)
    }

    @Test
    fun lineEndsFollowMostLines() {
        val mostlyUnix = "a\nb\nc\r\nd\n".toByteArray()
        val (text, format) = TextEdits.open(mostlyUnix, none)
        assertFalse(format.crlf)
        assertTrue(format.exact)
        assertEquals("a\nb\nc\nd\n", String(TextEdits.save(text, format)))
        // a Windows line pasted into a Windows file: one line end, not "\r\r\n"
        val (t2, f2) = TextEdits.open("x\r\ny\r\n".toByteArray(), none)
        assertTrue(f2.crlf)
        assertEquals("x\r\ny\r\nz\r\n", String(TextEdits.save(t2 + "z\r\n", f2)))
    }
}
