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
)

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

    /** The page's name for the list when it has no title: its host without "www.". */
    fun site(url: String): String = try {
        java.net.URI(url.trim()).host?.removePrefix("www.") ?: url
    } catch (_: Exception) {
        url
    }
}
