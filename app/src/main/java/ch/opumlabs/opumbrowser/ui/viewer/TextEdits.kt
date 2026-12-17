package ch.opumlabs.opumbrowser.ui.viewer

/**
 * The text editor's sums (2026-12-17), kept apart from the screen so they can be tested: which colours a file gets,
 * line numbers, line ends and character sets kept as the file had them.
 */
object TextEdits {

    /** How a file is coloured, from its name. */
    enum class Code { PLAIN, MARKUP, MARKDOWN, C_LIKE, HASH, SQL }

    private val C_LIKE = setOf(
        "kt", "kts", "java", "js", "mjs", "cjs", "ts", "tsx", "jsx", "json", "jsonc", "c", "h", "cpp", "hpp", "cc", "cs",
        "go", "rs", "swift", "dart", "gradle", "css", "scss", "less", "php", "groovy", "scala",
    )
    private val HASH = setOf(
        "py", "sh", "bash", "zsh", "fish", "rb", "pl", "yaml", "yml", "toml", "conf", "cfg", "ini", "properties", "env",
        "r", "ps1", "mk", "dockerfile", "gitignore", "service", "nginx",
    )
    private val MARKUP = setOf("htm", "html", "xhtml", "xml", "svg", "rss", "opml", "plist", "vue")
    private val MARKDOWN = setOf("md", "markdown", "mdown")

    /** Text files the SFTP Files screen offers to edit, besides any file without a dot or a small one. */
    private val TEXT = C_LIKE + HASH + MARKUP + MARKDOWN + setOf("txt", "text", "log", "csv", "tsv", "sql", "srt", "vtt", "cfg", "list", "rules")

    fun extension(name: String?): String {
        val base = name?.substringAfterLast('/').orEmpty()
        if (base.equals("Dockerfile", true) || base.equals("Makefile", true)) return base.lowercase()
        if (base.startsWith('.') && base.indexOf('.', 1) < 0) return base.substring(1).lowercase()
        return base.substringAfterLast('.', "").lowercase()
    }

    fun codeOf(name: String?): Code = when (val ext = extension(name)) {
        in MARKUP -> Code.MARKUP
        in MARKDOWN -> Code.MARKDOWN
        in C_LIKE -> Code.C_LIKE
        in HASH, "makefile" -> Code.HASH
        "sql" -> Code.SQL
        // a dot file (.bashrc, .gitignore) holds settings with # comments
        else -> name.orEmpty().substringAfterLast('/').let { if (it.startsWith('.') && it.indexOf('.', 1) < 0) Code.HASH else Code.PLAIN }
    }

    /** True for a file that is shown in a fixed-width font with line numbers: anything but plain text and Markdown. */
    fun isSource(name: String?): Boolean = codeOf(name).let { it != Code.PLAIN && it != Code.MARKDOWN }

    /** A file on a server that is likely text: a known text name, or a name without a dot (README, config files). */
    fun looksLikeText(name: String): Boolean {
        val ext = extension(name)
        return ext in TEXT || ext.isEmpty() || !name.contains('.') || ext == "makefile" || ext == "dockerfile"
    }

    /** The coloured pieces of [text], in order; plain text and Markdown without code have none. */
    fun inks(text: CharSequence, code: Code): List<Ink> = when (code) {
        Code.PLAIN -> emptyList()
        Code.MARKUP -> HtmlInk.of(text.toString())
        Code.MARKDOWN -> markdown(text)
        Code.C_LIKE -> source(text, line = "//", block = true, hash = false)
        Code.HASH -> source(text, line = "#", block = false, hash = true)
        Code.SQL -> source(text, line = "--", block = true, hash = false)
    }

    /** Comments, strings and numbers of program text. */
    private fun source(text: CharSequence, line: String, block: Boolean, hash: Boolean): List<Ink> {
        val inks = ArrayList<Ink>()
        var i = 0
        val n = text.length
        fun lineEnd(from: Int): Int {
            var at = from
            while (at < n && text[at] != '\n') at++
            return at
        }
        while (i < n) {
            val c = text[i]
            when {
                startsWith(text, i, line) && (!hash || i == 0 || !text[i - 1].isLetterOrDigit() && text[i - 1] != '$') -> {
                    val end = lineEnd(i)
                    inks.add(Ink(i, end, InkKind.COMMENT))
                    i = end
                }
                block && startsWith(text, i, "/*") -> {
                    val close = indexOf(text, "*/", i + 2).let { if (it < 0) n else it + 2 }
                    inks.add(Ink(i, close, InkKind.COMMENT))
                    i = close
                }
                c == '"' || c == '\'' || c == '`' -> {
                    var at = i + 1
                    while (at < n && text[at] != c && (text[at] != '\n' || c == '`')) {
                        if (text[at] == '\\') at++
                        at++
                    }
                    val end = (at + 1).coerceAtMost(n)
                    inks.add(Ink(i, end, InkKind.VALUE))
                    i = end
                }
                c.isDigit() && (i == 0 || !text[i - 1].isLetterOrDigit() && text[i - 1] != '_') -> {
                    var at = i + 1
                    while (at < n && (text[at].isLetterOrDigit() || text[at] == '.' || text[at] == '_')) at++
                    inks.add(Ink(i, at, InkKind.NAME))
                    i = at
                }
                else -> i++
            }
        }
        return inks
    }

    /** Headings, quotes and code in Markdown. */
    private fun markdown(text: CharSequence): List<Ink> {
        val inks = ArrayList<Ink>()
        var start = 0
        var fence = false
        val n = text.length
        while (start <= n) {
            var end = start
            while (end < n && text[end] != '\n') end++
            val trimmed = text.subSequence(start, end).trimStart()
            when {
                trimmed.startsWith("```") || trimmed.startsWith("~~~") -> { inks.add(Ink(start, end, InkKind.VALUE)); fence = !fence }
                fence -> if (end > start) inks.add(Ink(start, end, InkKind.VALUE))
                trimmed.startsWith("#") -> inks.add(Ink(start, end, InkKind.TAG))
                trimmed.startsWith(">") -> inks.add(Ink(start, end, InkKind.COMMENT))
                else -> {
                    var at = start
                    while (at < end) {
                        if (text[at] == '`') {
                            var close = at + 1
                            while (close < end && text[close] != '`') close++
                            if (close < end) { inks.add(Ink(at, close + 1, InkKind.VALUE)); at = close + 1; continue }
                        }
                        at++
                    }
                }
            }
            start = end + 1
        }
        return inks
    }

    private fun startsWith(text: CharSequence, at: Int, prefix: String): Boolean {
        if (at + prefix.length > text.length) return false
        for (k in prefix.indices) if (text[at + k] != prefix[k]) return false
        return true
    }

    private fun indexOf(text: CharSequence, what: String, from: Int): Int {
        var at = from
        while (at + what.length <= text.length) {
            if (startsWith(text, at, what)) return at
            at++
        }
        return -1
    }

    // ---- lines ----

    /** Where each line break of [text] is. */
    fun breaks(text: CharSequence): IntArray {
        var count = 0
        for (i in 0 until text.length) if (text[i] == '\n') count++
        val out = IntArray(count)
        var k = 0
        for (i in 0 until text.length) if (text[i] == '\n') out[k++] = i
        return out
    }

    /** The line (from 1) that character [offset] is on, with [breaks] from [breaks]. */
    fun lineAt(breaks: IntArray, offset: Int): Int {
        val found = breaks.binarySearch(offset)
        return (if (found >= 0) found else -found - 1) + 1
    }

    /** The first character of line [number] (from 1); the end of the text past the last line. */
    fun lineStart(breaks: IntArray, number: Int, length: Int): Int = when {
        number <= 1 -> 0
        number - 2 < breaks.size -> breaks[number - 2] + 1
        else -> length
    }

    // ---- what the file was like ----

    /**
     * How a file was stored: its line ends and character set; saved the same way. [exact] is false when the bytes did not
     * all turn into text (not valid in that character set): saving would change them.
     */
    data class Format(val crlf: Boolean, val charset: java.nio.charset.Charset, val bom: Boolean, val exact: Boolean = true)

    /** [bytes] as text with "\n" line ends, and how they were stored. */
    fun open(bytes: ByteArray, guess: (ByteArray) -> String?): Pair<String, Format> {
        val utf8 = java.nio.charset.StandardCharsets.UTF_8
        val bom = bytes.size >= 3 && bytes[0] == 0xEF.toByte() && bytes[1] == 0xBB.toByte() && bytes[2] == 0xBF.toByte()
        val charset = when {
            bytes.size >= 2 && bytes[0] == 0xFF.toByte() && bytes[1] == 0xFE.toByte() -> java.nio.charset.StandardCharsets.UTF_16LE
            bytes.size >= 2 && bytes[0] == 0xFE.toByte() && bytes[1] == 0xFF.toByte() -> java.nio.charset.StandardCharsets.UTF_16BE
            bom || isUtf8(bytes) -> utf8
            else -> guess(bytes)?.let { runCatching { java.nio.charset.Charset.forName(it) }.getOrNull() } ?: java.nio.charset.Charset.forName("windows-1252")
        }
        val text = TextRows.decode(bytes, { charset.name() })
        // the line end most lines have (a mostly-LF file with one CRLF stays LF)
        val crlfs = count(text, "\r\n")
        val crlf = crlfs > 0 && crlfs * 2 >= count(text, "\n")
        val format = Format(crlf, charset, bom || charset != utf8 && charset.name().startsWith("UTF-16"))
        val exact = bytes(text, format).contentEquals(bytes)
        return text.replace("\r\n", "\n") to format.copy(exact = exact)
    }

    /** [text] as the file stores it. */
    fun save(text: String, format: Format): ByteArray {
        // "\r\n" pasted into the text becomes one line end, not "\r\r\n"
        val lines = text.replace("\r\n", "\n")
        return bytes(if (format.crlf) lines.replace("\n", "\r\n") else lines, format)
    }

    private fun count(text: String, part: String): Int {
        var n = 0
        var at = text.indexOf(part)
        while (at >= 0) { n++; at = text.indexOf(part, at + part.length) }
        return n
    }

    /** [body] as it is, in the file's character set with its mark. */
    private fun bytes(body: String, format: Format): ByteArray {
        val bytes = body.toByteArray(format.charset)
        val mark = when {
            !format.bom -> ByteArray(0)
            format.charset == java.nio.charset.StandardCharsets.UTF_8 -> byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
            format.charset == java.nio.charset.StandardCharsets.UTF_16LE -> byteArrayOf(0xFF.toByte(), 0xFE.toByte())
            format.charset == java.nio.charset.StandardCharsets.UTF_16BE -> byteArrayOf(0xFE.toByte(), 0xFF.toByte())
            else -> ByteArray(0)
        }
        return mark + bytes
    }

    private fun isUtf8(bytes: ByteArray): Boolean = try {
        java.nio.charset.StandardCharsets.UTF_8.newDecoder()
            .onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
            .onUnmappableCharacter(java.nio.charset.CodingErrorAction.REPORT)
            .decode(java.nio.ByteBuffer.wrap(bytes))
        true
    } catch (_: java.nio.charset.CharacterCodingException) {
        false
    }
}
