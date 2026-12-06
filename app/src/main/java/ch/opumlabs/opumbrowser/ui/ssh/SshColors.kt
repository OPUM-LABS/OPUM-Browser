package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ssh.term.TerminalColors

/**
 * The terminal's colours from the app theme (2026-12-06): background and text from the theme's surface, the cursor in
 * its main colour, and a 16-colour ANSI palette made for a light or a dark background (bright colours on a light
 * background would be hard to read).
 */
object SshColors {
    private val DARK = longArrayOf(
        0xFF3B3F45, 0xFFEF5350, 0xFF8BC34A, 0xFFFFCA28, 0xFF64B5F6, 0xFFCE93D8, 0xFF4DD0E1, 0xFFD0D0D0,
        0xFF6B7078, 0xFFFF7A7A, 0xFFAEE571, 0xFFFFE082, 0xFF90CAF9, 0xFFE1BEE7, 0xFF80DEEA, 0xFFFFFFFF,
    )
    private val LIGHT = longArrayOf(
        0xFF1E1E1E, 0xFFC62828, 0xFF2E7D32, 0xFF9A6700, 0xFF1565C0, 0xFF8E24AA, 0xFF00838F, 0xFF8A8A8A,
        0xFF616161, 0xFFE53935, 0xFF43A047, 0xFFB58900, 0xFF1E88E5, 0xFFAB47BC, 0xFF0097A7, 0xFF5A5A5A,
    )

    /** The ANSI palette for a [dark] or light background, as ARGB ints. */
    fun ansi(dark: Boolean): IntArray = (if (dark) DARK else LIGHT).map { it.toInt() }.toIntArray()

    private var applied: List<Int>? = null

    /** Sets the terminal colours for [scheme]; open sessions take them over at once. */
    fun apply(scheme: ColorScheme, dark: Boolean) {
        val fg = scheme.onSurface.toArgb()
        val bg = scheme.surface.toArgb()
        val cursor = scheme.primary.toArgb()
        val key = listOf(fg, bg, cursor, if (dark) 1 else 0)
        if (key == applied) return
        applied = key
        TerminalColors.COLOR_SCHEME.applyTheme(fg, bg, cursor, ansi(dark))
        for (c in SshSessions.list.value) c.terminal.getEmulator()?.mColors?.reset()
    }
}
