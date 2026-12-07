package ch.opumlabs.opumbrowser.ssh

/**
 * The terminal's colour schemes (2026-12-07, owner: "default = follow the app theme, custom = keep custom"): a fixed
 * scheme keeps its colours in light and dark mode. Kept as its [id] in `MainSettings.sshColors` ("" = follow the app
 * theme, see `ui.ssh.SshColors`). The colours are the schemes' published values (all under free licences).
 */
class TerminalTheme(
    val id: String,
    /** The scheme's own name; null = [ID_CLASSIC], whose name is a string of the app. */
    val name: String?,
    val foreground: Int,
    val background: Int,
    val cursor: Int,
    /** The 16 basic colours: black, red, green, yellow, blue, magenta, cyan, white, then their bright forms. */
    val ansi: IntArray,
)

object TerminalThemes {
    const val FOLLOW_APP = ""
    const val ID_CLASSIC = "classic"

    private fun c(vararg rgb: Long): IntArray = rgb.map { (0xFF000000 or it).toInt() }.toIntArray()
    private fun t(id: String, name: String?, fg: Long, bg: Long, cursor: Long, ansi: IntArray) =
        TerminalTheme(id, name, c(fg)[0], c(bg)[0], c(cursor)[0], ansi)

    private val SOLARIZED = c(
        0x073642, 0xdc322f, 0x859900, 0xb58900, 0x268bd2, 0xd33682, 0x2aa198, 0xeee8d5,
        0x002b36, 0xcb4b16, 0x586e75, 0x657b83, 0x839496, 0x6c71c4, 0x93a1a1, 0xfdf6e3,
    )

    /** In the picker's order. */
    val ALL: List<TerminalTheme> = listOf(
        t(
            ID_CLASSIC, null, 0xd3d7cf, 0x000000, 0xd3d7cf, c(
                0x2e3436, 0xcc0000, 0x4e9a06, 0xc4a000, 0x3465a4, 0x75507b, 0x06989a, 0xd3d7cf,
                0x555753, 0xef2929, 0x8ae234, 0xfce94f, 0x729fcf, 0xad7fa8, 0x34e2e2, 0xeeeeec,
            ),
        ),
        t("solarized_dark", "Solarized Dark", 0x839496, 0x002b36, 0x93a1a1, SOLARIZED),
        t("solarized_light", "Solarized Light", 0x657b83, 0xfdf6e3, 0x586e75, SOLARIZED),
        t(
            "gruvbox_dark", "Gruvbox Dark", 0xebdbb2, 0x282828, 0xebdbb2, c(
                0x282828, 0xcc241d, 0x98971a, 0xd79921, 0x458588, 0xb16286, 0x689d6a, 0xa89984,
                0x928374, 0xfb4934, 0xb8bb26, 0xfabd2f, 0x83a598, 0xd3869b, 0x8ec07c, 0xebdbb2,
            ),
        ),
        t(
            "gruvbox_light", "Gruvbox Light", 0x3c3836, 0xfbf1c7, 0x3c3836, c(
                0xfbf1c7, 0xcc241d, 0x98971a, 0xd79921, 0x458588, 0xb16286, 0x689d6a, 0x7c6f64,
                0x928374, 0x9d0006, 0x79740e, 0xb57614, 0x076678, 0x8f3f71, 0x427b58, 0x3c3836,
            ),
        ),
        t(
            "dracula", "Dracula", 0xf8f8f2, 0x282a36, 0xf8f8f2, c(
                0x21222c, 0xff5555, 0x50fa7b, 0xf1fa8c, 0xbd93f9, 0xff79c6, 0x8be9fd, 0xf8f8f2,
                0x6272a4, 0xff6e6e, 0x69ff94, 0xffffa5, 0xd6acff, 0xff92df, 0xa4ffff, 0xffffff,
            ),
        ),
        t(
            "nord", "Nord", 0xd8dee9, 0x2e3440, 0xd8dee9, c(
                0x3b4252, 0xbf616a, 0xa3be8c, 0xebcb8b, 0x81a1c1, 0xb48ead, 0x88c0d0, 0xe5e9f0,
                0x4c566a, 0xbf616a, 0xa3be8c, 0xebcb8b, 0x81a1c1, 0xb48ead, 0x8fbcbb, 0xeceff4,
            ),
        ),
        t(
            "one_dark", "One Dark", 0xabb2bf, 0x282c34, 0x528bff, c(
                0x282c34, 0xe06c75, 0x98c379, 0xe5c07b, 0x61afef, 0xc678dd, 0x56b6c2, 0xabb2bf,
                0x5c6370, 0xe06c75, 0x98c379, 0xe5c07b, 0x61afef, 0xc678dd, 0x56b6c2, 0xffffff,
            ),
        ),
    )

    /** The scheme [id] names, or null = follow the app theme (also for an id this version does not know). */
    fun of(id: String?): TerminalTheme? = if (id.isNullOrEmpty()) null else ALL.firstOrNull { it.id == id }
}
