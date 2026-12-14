package ch.opumlabs.opumbrowser.ui.viewer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

/** Line numbers and the indent of a new line in the script editor. */
class CodeEditTest {
    @Test
    fun findsWhereLinesStart() {
        assertArrayEquals(intArrayOf(0), CodeEdit.lineStarts(""))
        assertArrayEquals(intArrayOf(0, 2, 3, 6), CodeEdit.lineStarts("a\n\nbc\n"))
    }

    @Test
    fun newLinesKeepTheIndent() {
        val text = "if (x) {\n  \tcall();\nend"
        assertEquals("", CodeEdit.indentBefore(text, 8))
        assertEquals("  \t", CodeEdit.indentBefore(text, 19))
        // in the middle of the indent: only what is before the cursor
        assertEquals(" ", CodeEdit.indentBefore(text, 10))
        assertEquals("", CodeEdit.indentBefore(text, text.length))
    }
}
