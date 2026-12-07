package ch.opumlabs.opumbrowser.ui.ssh

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.toArgb
import ch.opumlabs.opumbrowser.ssh.SshSessions
import ch.opumlabs.opumbrowser.ssh.TerminalThemes
import ch.opumlabs.opumbrowser.ssh.term.TerminalColors

/**
 * The terminal's colours from the app theme (2026-12-06): background and text from the theme's surface, the cursor in
 * its main colour, and a 16-colour ANSI palette made for a light or a dark background (bright colours on a light
 * background would be hard to read). Or a fixed scheme of [TerminalThemes] (2026-12-07), the same in light and dark mode.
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

    /** The app theme's terminal colours: text, background, cursor and the 16 basic colours. */
    fun fromApp(scheme: ColorScheme, dark: Boolean) =
        Colors(scheme.onSurface.toArgb(), scheme.surface.toArgb(), scheme.primary.toArgb(), ansi(dark))

    /** The colours [themeId] stands for ("" = the app theme's, [fromApp]). */
    fun of(themeId: String, scheme: ColorScheme, dark: Boolean): Colors =
        TerminalThemes.of(themeId)?.let { Colors(it.foreground, it.background, it.cursor, it.ansi) } ?: fromApp(scheme, dark)

    class Colors(val foreground: Int, val background: Int, val cursor: Int, val ansi: IntArray)

    /** Sets the terminal colours for [themeId] (or [scheme] when it follows the app); open sessions take them over at once. */
    fun apply(themeId: String, scheme: ColorScheme, dark: Boolean) {
        val c = of(themeId, scheme, dark)
        val key = listOf(c.foreground, c.background, c.cursor) + c.ansi.toList()
        if (key == applied) return
        applied = key
        TerminalColors.COLOR_SCHEME.applyTheme(c.foreground, c.background, c.cursor, c.ansi)
        for (c in SshSessions.list.value) c.terminal.getEmulator()?.mColors?.reset()
    }
}
