package ch.opumlabs.opumbrowser.watch

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.nodes.TextNode
import org.jsoup.select.NodeTraversor
import org.jsoup.select.NodeVisitor
import java.security.MessageDigest

/** One watched page. [selector]: the part watched (CSS), or null for the whole page. Times are epoch ms, 0 = never. */
data class PageWatchItem(
    val id: Long,
    val url: String,
    val title: String,
    val selector: String?,
    /** How often it is checked, in minutes. */
    val interval: Int,
    /** Load it with its scripts in a hidden page (for pages that build their text with scripts). */
    val scripts: Boolean,
    /** Send the site's cookies of its workspace (for pages behind a login). */
    val cookies: Boolean,
    /** Check only on Wi-Fi (an unmetered network). */
    val wifiOnly: Boolean,
    val paused: Boolean,
    val checked: Long,
    val changed: Long,
    /** The last change was not looked at yet. */
    val unseen: Boolean,
    /** What the last change was ([PageWatchText.summary]), for the list and the notification. */
    val summary: String?,
    /** The last check failed ([PageWatchText.ERROR_NETWORK] …), 0 when it worked. */
    val error: Int,
    val added: Long,
    /** The workspace it belongs to (its number as text). */
    val secret: String = "",
    /** Track the first number of the watched part (a price) instead of any text change. */
    val number: Boolean = false,
    /** With [number]: tell only when the number is at or below this; null tells every change of it. */
    val target: Double? = null,
)

/** One line of the "What changed" view ([PageWatchText.diff]). */
data class DiffLine(val kind: Int, val text: String) {
    companion object {
        const val SAME = 0
        const val ADDED = 1
        const val REMOVED = 2
        /** Unchanged lines left out ([text] is their count). */
        const val GAP = 3
    }
}

/** The page watcher's plain parts, without Android (unit-tested). */
object PageWatchText {
    /** The intervals offered, in minutes: every hour, every 6 hours, daily. */
    val INTERVALS = intArrayOf(60, 360, 1440)
    const val DEFAULT_INTERVAL = 360

    /** Text kept per page (characters): enough to tell what changed, small enough for the database. */
    const val MAX_TEXT = 60_000
    /** Page bytes read at most. */
    const val MAX_BYTES = 4_000_000L

    const val ERROR_NETWORK = 1
    const val ERROR_HTTP = 2
    /** The watched part is no longer on the page. */
    const val ERROR_GONE = 3

    /** A check is due a few minutes early, so a job that Android runs a little before the hour still catches it. */
    private const val EARLY_MS = 5 * 60_000L

    fun due(item: PageWatchItem, now: Long): Boolean =
        !item.paused && (item.checked <= 0L || now - item.checked >= item.interval * 60_000L - EARLY_MS)

    /** The page's text as lines, from [html]: the part [selector] picks (all its matches), or the whole body. Null when the part is not there. */
    fun extract(html: String, url: String, selector: String?): List<String>? = extract(Jsoup.parse(html, url), selector)

    /** As above, from a parsed page [doc]. */
    fun extract(doc: org.jsoup.nodes.Document, selector: String?): List<String>? {
        doc.select("script, style, noscript, template, svg, iframe").remove()
        val roots: List<Element> = if (selector.isNullOrBlank()) {
            listOf(doc.body())
        } else {
            val found = try { doc.select(selector) } catch (_: Exception) { return null }
            if (found.isEmpty()) return null
            found
        }
        val out = ArrayList<String>()
        for (root in roots) out.addAll(lines(root))
        return out
    }

    private val BLOCKS = setOf(
        "p", "div", "li", "ul", "ol", "dl", "dt", "dd", "tr", "td", "th", "table", "section", "article", "header", "footer",
        "main", "aside", "nav", "h1", "h2", "h3", "h4", "h5", "h6", "pre", "blockquote", "figure", "figcaption", "form",
        "label", "option", "br", "hr",
    )

    /** The text of [root] cut into lines at block elements, spaces collapsed, empty lines left out. */
    fun lines(root: Element): List<String> {
        val sb = StringBuilder()
        NodeTraversor.traverse(object : NodeVisitor {
            override fun head(node: Node, depth: Int) {
                when {
                    node is TextNode -> sb.append(node.text())
                    node is Element && node.normalName() in BLOCKS -> sb.append('\n')
                }
            }

            override fun tail(node: Node, depth: Int) {
                if (node is Element && node.normalName() in BLOCKS) sb.append('\n')
            }
        }, root)
        return sb.split('\n').map { it.replace(SPACES, " ").trim() }.filter { it.isNotEmpty() }
    }

    private val SPACES = Regex("[\\s\\u00A0]+")

    /** The lines as one stored text, cut to [MAX_TEXT] at a line end. */
    fun join(lines: List<String>): String {
        val text = lines.joinToString("\n")
        if (text.length <= MAX_TEXT) return text
        val cut = text.lastIndexOf('\n', MAX_TEXT)
        return text.substring(0, if (cut > 0) cut else MAX_TEXT)
    }

    fun hash(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * What changed from [old] to [new] (stored texts): the first new lines (those not in the old text), else the first
     * lines that went, marked "−". At most [max] characters; "" when only the order of the lines moved, null when nothing
     * changed.
     */
    fun summary(old: String, new: String, max: Int = 300): String? {
        val before = old.split('\n').filter { it.isNotEmpty() }
        val after = new.split('\n').filter { it.isNotEmpty() }
        val beforeSet = before.toHashSet()
        val afterSet = after.toHashSet()
        val added = after.filter { it !in beforeSet }.distinct()
        val removed = before.filter { it !in afterSet }.distinct()
        val shown = when {
            added.isNotEmpty() -> added.take(3)
            removed.isNotEmpty() -> removed.take(3).map { "− $it" }
            else -> return if (before != after) "" else null
        }
        val text = shown.joinToString("\n")
        return if (text.length <= max) text else text.substring(0, max - 1).trimEnd() + "…"
    }

    /** A number in text: digits with thousands marks (' ’ space . ,) and a decimal point or comma. */
    private val NUMBER = Regex("\\d(?:[\\d'’\\u00A0\\u202F .,]*\\d)?")

    /**
     * The first number in [text] (a price such as "CHF 1'299.90", "1.299,90 €", "$1,299" or "89.–"), or null. A single
     * "." or "," with three digits after it is a thousands mark, with one or two a decimal mark; with both, the last one
     * is the decimal mark.
     */
    fun number(text: String?): Double? {
        if (text.isNullOrEmpty()) return null
        for (match in NUMBER.findAll(text)) {
            parseNumber(match.value)?.let { return it }
        }
        return null
    }

    private fun parseNumber(raw: String): Double? {
        // a space only joins digit groups of three ("1 299"), else it ends the number ("2 items")
        var s = raw
        val spaced = Regex("^(\\d{1,3})((?:[ \\u00A0\\u202F]\\d{3})+)(?!\\d)")
        s = spaced.find(s)?.let { m -> s.replaceFirst(m.value, m.value.filter { it.isDigit() }) } ?: s
        s = s.substringBefore(' ').substringBefore('\u00A0').substringBefore('\u202F')
        s = s.replace("'", "").replace("’", "")
        val dot = s.lastIndexOf('.')
        val comma = s.lastIndexOf(',')
        val normal = when {
            dot >= 0 && comma >= 0 -> {
                val decimal = if (dot > comma) '.' else ','
                val thousands = if (decimal == '.') ',' else '.'
                s.replace(thousands.toString(), "").replace(decimal, '.')
            }
            dot >= 0 || comma >= 0 -> {
                val mark = if (dot >= 0) '.' else ','
                val parts = s.split(mark)
                if (parts.size == 2 && parts[1].length in 1..2) parts[0] + "." + parts[1]
                else if (parts.drop(1).all { it.length == 3 }) parts.joinToString("")
                else parts[0]
            }
            else -> s
        }
        return normal.toDoubleOrNull()
    }

    /** [value] for showing: no ".0", at most two decimals. */
    fun formatNumber(value: Double): String {
        val rounded = Math.round(value * 100) / 100.0
        return if (rounded == Math.floor(rounded) && kotlin.math.abs(rounded) < 1e15) rounded.toLong().toString()
        else java.lang.String.format(java.util.Locale.ROOT, "%.2f", rounded).trimEnd('0').trimEnd('.')
    }

    /** "100 → 89": the tracked number's change. */
    fun numberChange(old: Double?, new: Double): String =
        if (old == null) formatNumber(new) else formatNumber(old) + " → " + formatNumber(new)

    /** Whether a tracked number [value] is worth telling: any change without [target], else at or below it. */
    fun tells(value: Double, target: Double?): Boolean = target == null || value <= target

    /** Lines compared at most (old × new) before falling back to "which lines are new / gone". */
    private const val MAX_CELLS = 1_500_000

    /**
     * The lines of [old] and [new] (stored texts) as one list: unchanged, removed and added, in page order (a longest
     * common sequence; for very long texts, the lines found in only one of them). Unchanged runs keep [context] lines
     * next to a change and become one [DiffLine.GAP] otherwise.
     */
    fun diff(old: String, new: String, context: Int = 1): List<DiffLine> {
        val a = old.split('\n').filter { it.isNotEmpty() }
        val b = new.split('\n').filter { it.isNotEmpty() }
        var start = 0
        while (start < a.size && start < b.size && a[start] == b[start]) start++
        var endA = a.size
        var endB = b.size
        while (endA > start && endB > start && a[endA - 1] == b[endB - 1]) { endA--; endB-- }
        val raw = ArrayList<DiffLine>()
        for (i in 0 until start) raw.add(DiffLine(DiffLine.SAME, a[i]))
        val midA = a.subList(start, endA)
        val midB = b.subList(start, endB)
        if (midA.size.toLong() * midB.size <= MAX_CELLS) {
            raw.addAll(lcs(midA, midB))
        } else {
            val inB = midB.toHashSet()
            val inA = midA.toHashSet()
            midA.filter { it !in inB }.forEach { raw.add(DiffLine(DiffLine.REMOVED, it)) }
            midB.forEach { raw.add(DiffLine(if (it in inA) DiffLine.SAME else DiffLine.ADDED, it)) }
        }
        for (i in endA until a.size) raw.add(DiffLine(DiffLine.SAME, a[i]))
        return collapse(raw, context)
    }

    private fun lcs(a: List<String>, b: List<String>): List<DiffLine> {
        val n = a.size
        val m = b.size
        // lengths of the common sequence of a[i..] and b[j..]
        val len = Array(n + 1) { IntArray(m + 1) }
        for (i in n - 1 downTo 0) for (j in m - 1 downTo 0) {
            len[i][j] = if (a[i] == b[j]) len[i + 1][j + 1] + 1 else maxOf(len[i + 1][j], len[i][j + 1])
        }
        val out = ArrayList<DiffLine>(n + m)
        var i = 0
        var j = 0
        while (i < n && j < m) {
            when {
                a[i] == b[j] -> { out.add(DiffLine(DiffLine.SAME, a[i])); i++; j++ }
                len[i + 1][j] >= len[i][j + 1] -> { out.add(DiffLine(DiffLine.REMOVED, a[i])); i++ }
                else -> { out.add(DiffLine(DiffLine.ADDED, b[j])); j++ }
            }
        }
        while (i < n) out.add(DiffLine(DiffLine.REMOVED, a[i++]))
        while (j < m) out.add(DiffLine(DiffLine.ADDED, b[j++]))
        return out
    }

    private fun collapse(lines: List<DiffLine>, context: Int): List<DiffLine> {
        val keep = BooleanArray(lines.size)
        lines.forEachIndexed { index, line ->
            if (line.kind != DiffLine.SAME) {
                for (k in maxOf(0, index - context)..minOf(lines.size - 1, index + context)) keep[k] = true
            }
        }
        val out = ArrayList<DiffLine>()
        var skipped = 0
        lines.forEachIndexed { index, line ->
            if (keep[index]) {
                if (skipped > 0) { out.add(DiffLine(DiffLine.GAP, skipped.toString())); skipped = 0 }
                out.add(line)
            } else {
                skipped++
            }
        }
        if (skipped > 0) out.add(DiffLine(DiffLine.GAP, skipped.toString()))
        return out
    }

    /** The page's name for the list when it has no title: its host without "www.". */
    fun site(url: String): String = try {
        java.net.URI(url.trim()).host?.removePrefix("www.") ?: url
    } catch (_: Exception) {
        url
    }
}
