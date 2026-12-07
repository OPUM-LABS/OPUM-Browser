package ch.opumlabs.opumbrowser.ssh

/**
 * The SSH key row's keys and their order (2026-12-06, owner: "rearrange / change the keys like the menu configurator"):
 * up to [MAX_ROWS] rows of keys; the first one or two ([shown]) are always there, the others open with the row's arrow.
 * Built-in keys have fixed ids ([BUILT_IN]); the user's own keys ([OwnKey], a label that types a text) have ids from
 * [OWN_FIRST]. Kept as text in `MainSettings.sshKeyRows` ("1,2,3;21,22" = rows split by `;`) and `sshOwnKeys`.
 */
object SshKeyRowLayout {
    const val MAX_ROWS = 5
    const val MAX_SHOWN = 2
    const val OWN_FIRST = 1000
    private const val MAX_KEYS = 60
    private const val MAX_OWN = 40

    /** The tray's groups, in its order. */
    const val GROUP_KEYS = 0
    const val GROUP_MOVE = 1
    const val GROUP_FN = 2
    const val GROUP_SIGNS = 3
    const val GROUP_CTRL = 4

    /** What a key sends; [code] is an Android key code, a byte, a character or a Ctrl letter, by [kind]. */
    enum class Kind { ESC, CTRL, ALT, TAB, SHIFT_TAB, ENTER, KEYBOARD, PASTE, KEY_CODE, CHAR, CTRL_LETTER }

    /** A built-in key: [label] as shown on the key, [kind] and [code] what it sends. */
    class Key(val id: Int, val label: String, val group: Int, val kind: Kind, val code: Int = 0)

    /** The signs a phone keyboard hides, in the tray's order ('|', '~', '/' and '-' were the old row's). */
    const val SIGNS = "|~/-_\\:;'\"`\$&*<>{}[]=#!?@%^"
    private const val SIGN_FIRST = 40
    private const val FN_FIRST = 21
    private const val CTRL_FIRST = 80
    private const val CTRL_LETTERS = "CDZLRAEUW"

    // Android key codes (android.view.KeyEvent), here as numbers so this stays plain Kotlin
    private const val DPAD_UP = 19
    private const val DPAD_DOWN = 20
    private const val DPAD_LEFT = 21
    private const val DPAD_RIGHT = 22
    private const val PAGE_UP = 92
    private const val PAGE_DOWN = 93
    private const val FORWARD_DEL = 112
    private const val MOVE_HOME = 122
    private const val MOVE_END = 123
    private const val INSERT = 124
    private const val F1 = 131

    val BUILT_IN: List<Key> = buildList {
        add(Key(1, "Esc", GROUP_KEYS, Kind.ESC))
        add(Key(2, "Ctrl", GROUP_KEYS, Kind.CTRL))
        add(Key(3, "Alt", GROUP_KEYS, Kind.ALT))
        add(Key(4, "Tab", GROUP_KEYS, Kind.TAB))
        add(Key(5, "⇧Tab", GROUP_KEYS, Kind.SHIFT_TAB))
        add(Key(6, "⏎", GROUP_KEYS, Kind.ENTER))
        add(Key(7, "⌨", GROUP_KEYS, Kind.KEYBOARD))
        add(Key(8, "Paste", GROUP_KEYS, Kind.PASTE))
        add(Key(10, "←", GROUP_MOVE, Kind.KEY_CODE, DPAD_LEFT))
        add(Key(11, "↑", GROUP_MOVE, Kind.KEY_CODE, DPAD_UP))
        add(Key(12, "↓", GROUP_MOVE, Kind.KEY_CODE, DPAD_DOWN))
        add(Key(13, "→", GROUP_MOVE, Kind.KEY_CODE, DPAD_RIGHT))
        add(Key(14, "Home", GROUP_MOVE, Kind.KEY_CODE, MOVE_HOME))
        add(Key(15, "End", GROUP_MOVE, Kind.KEY_CODE, MOVE_END))
        add(Key(16, "PgUp", GROUP_MOVE, Kind.KEY_CODE, PAGE_UP))
        add(Key(17, "PgDn", GROUP_MOVE, Kind.KEY_CODE, PAGE_DOWN))
        add(Key(18, "Ins", GROUP_MOVE, Kind.KEY_CODE, INSERT))
        add(Key(19, "Del", GROUP_MOVE, Kind.KEY_CODE, FORWARD_DEL))
        for (n in 0 until 12) add(Key(FN_FIRST + n, "F${n + 1}", GROUP_FN, Kind.KEY_CODE, F1 + n))
        SIGNS.forEachIndexed { i, c -> add(Key(SIGN_FIRST + i, c.toString(), GROUP_SIGNS, Kind.CHAR, c.code)) }
        CTRL_LETTERS.forEachIndexed { i, c -> add(Key(CTRL_FIRST + i, "^$c", GROUP_CTRL, Kind.CTRL_LETTER, c.code - 'A'.code + 1)) }
    }

    private val byId = BUILT_IN.associateBy { it.id }

    fun key(id: Int): Key? = byId[id]

    /** The row as it was before it could be changed, and a second row (behind the arrow) with the keys most asked for. */
    val DEFAULT: List<List<Int>> = listOf(
        listOf(1, 2, 3, 4, 10, 11, 12, 13, 40, 41, 42, 43, 14, 15, 16, 17, 8),
        listOf(21, 22, 23, 24, 25, 26, 27, 28, 29, 30, 31, 32, 18, 19, 5, 80, 81, 82),
    )

    /** One of the user's own keys: [label] on the key, [text] typed, [enter] presses Enter after it. */
    data class OwnKey(val id: Int, val label: String, val text: String, val enter: Boolean)

    /** The rows of [text] ([DEFAULT] when empty): unknown keys (and own keys not in [own]) left out, empty rows dropped. */
    fun parse(text: String?, own: List<OwnKey>): List<List<Int>> {
        if (text.isNullOrBlank()) return DEFAULT
        val owned = own.map { it.id }.toSet()
        val seen = HashSet<Int>()
        val rows = text.split(';').map { row ->
            row.split(',').mapNotNull { it.trim().toIntOrNull() }
                .filter { (byId.containsKey(it) || it in owned) && seen.add(it) }
        }.filter { it.isNotEmpty() }.take(MAX_ROWS)
        return rows.map { it.take(MAX_KEYS) }
    }

    fun format(rows: List<List<Int>>): String =
        rows.filter { it.isNotEmpty() }.take(MAX_ROWS).joinToString(";") { it.joinToString(",") }

    /** How many rows are always shown: 1 or 2, and not more than there are. */
    fun shown(setting: Int, rows: Int): Int = setting.coerceIn(1, MAX_SHOWN).coerceAtMost(rows.coerceAtLeast(1))

    // ---- own keys: records split by RS, fields by US (neither can be typed into the form)

    private const val RS = '\u001E'
    private const val US = '\u001F'

    fun parseOwn(text: String?): List<OwnKey> {
        if (text.isNullOrEmpty()) return emptyList()
        return text.split(RS).mapNotNull { record ->
            val f = record.split(US)
            val id = f.getOrNull(0)?.toIntOrNull() ?: return@mapNotNull null
            if (id < OWN_FIRST || f.size < 4) return@mapNotNull null
            OwnKey(id, f[1], f[2], f[3] == "1")
        }.distinctBy { it.id }.take(MAX_OWN)
    }

    fun formatOwn(keys: List<OwnKey>): String = keys.take(MAX_OWN).joinToString(RS.toString()) {
        listOf(it.id.toString(), clean(it.label), clean(it.text), if (it.enter) "1" else "0").joinToString(US.toString())
    }

    /** Takes out the two separators (and other control characters but tab and new line). */
    fun clean(s: String): String = s.filter { it == '\t' || it == '\n' || it >= ' ' }

    fun nextOwnId(keys: List<OwnKey>): Int = (keys.maxOfOrNull { it.id } ?: (OWN_FIRST - 1)) + 1

    /** What an own key types: its text (new lines as Enter) and Enter when asked. */
    fun bytesOf(key: OwnKey): ByteArray = (key.text.replace("\n", "\r") + if (key.enter) "\r" else "").toByteArray(Charsets.UTF_8)

    fun canAddOwn(keys: List<OwnKey>): Boolean = keys.size < MAX_OWN
}
