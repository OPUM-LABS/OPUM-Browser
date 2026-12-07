package ch.opumlabs.opumbrowser.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TerminalThemesTest {
    @Test
    fun schemes() {
        // "" follows the app theme; an id of a newer version too
        assertNull(TerminalThemes.of(TerminalThemes.FOLLOW_APP))
        assertNull(TerminalThemes.of(null))
        assertNull(TerminalThemes.of("not_a_scheme"))
        assertEquals("Nord", TerminalThemes.of("nord")?.name)
        assertEquals(TerminalThemes.ALL.size, TerminalThemes.ALL.map { it.id }.toSet().size)
        for (t in TerminalThemes.ALL) {
            assertEquals(t.id, 16, t.ansi.size)
            // opaque colours, and text that differs from its ground
            for (c in t.ansi + intArrayOf(t.foreground, t.background, t.cursor)) assertEquals(t.id, 0xFF, c ushr 24)
            assertNotEquals(t.id, t.foreground, t.background)
        }
    }
}
