package ch.opumlabs.opumbrowser.readlater

import ch.opumlabs.opumbrowser.web.ReaderExtract
import org.json.JSONObject
import java.net.URI
import java.util.Locale

/** One article on the read-later list; its text is read on its own ([ReadLater.article]). */
data class ReadLaterItem(
    val id: Long,
    val url: String,
    val title: String,
    val site: String,
    val excerpt: String?,
    val image: String?,
    val added: Long,
    /** When it was read, 0 while unread. */
    val read: Long,
    /** How far it was read, 0–100. */
    val progress: Int,
    /** The article's text is stored (else only the address, fetched when opened). */
    val stored: Boolean,
) {
    val isRead: Boolean get() = read > 0
}

/** The read-later list's plain parts, without the database (unit-tested). */
object ReadLaterText {
    // the lead picture's head tags (built once; they were built for every tag)
    private val META_TAG = Regex("<meta[^>]+>", RegexOption.IGNORE_CASE)
    private val IMAGE_NAME = Regex("""(property|name)\s*=\s*["'](og:image|twitter:image)["']""", RegexOption.IGNORE_CASE)
    private val CONTENT = Regex("""content\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)

    /** Article HTML kept per entry (characters): a row must fit Android's 2 MB cursor window, even in 3-byte scripts. */
    const val MAX_CONTENT = 500_000
    const val MAX_HEAD = 20_000

    /** Progress from which an article counts as read. */
    const val READ_AT = 95

    /** The same article under another spelling of its address: no #part, no "/" at the end, host in lower case, http = https. */
    fun key(url: String): String {
        val trimmed = url.trim()
        return try {
            val uri = URI(trimmed)
            val host = uri.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return trimmed.substringBefore('#')
            val path = (uri.rawPath ?: "").trimEnd('/')
            val query = uri.rawQuery?.let { "?$it" } ?: ""
            host + (if (uri.port > 0 && uri.port != 80 && uri.port != 443) ":${uri.port}" else "") + path + query
        } catch (_: Exception) {
            trimmed.substringBefore('#').trimEnd('/')
        }
    }

    /** The site's name for the list: its host without "www.". */
    fun site(url: String): String = try {
        URI(url.trim()).host?.removePrefix("www.") ?: url
    } catch (_: Exception) {
        url
    }

    /** [html] cut to [max] characters, at the start of a tag when one is near, so the reader gets whole paragraphs. */
    fun cut(html: String, max: Int = MAX_CONTENT): String {
        if (html.length <= max) return html
        val tag = html.lastIndexOf('<', max)
        return html.substring(0, if (tag > max / 2) tag else max)
    }

    /** The article's lead picture from the page's head tags (og:image / twitter:image), or null. */
    fun image(head: String?): String? {
        if (head.isNullOrEmpty()) return null
        for (tag in META_TAG.findAll(head)) {
            val t = tag.value
            if (!IMAGE_NAME.containsMatchIn(t)) continue
            val content = CONTENT.find(t)?.groupValues?.get(1)
            if (!content.isNullOrBlank() && content.startsWith("http")) return content.replace("&amp;", "&")
        }
        return null
    }

    /** The article as stored: JSON of the reader's [ReaderExtract.Result], text cut to fit. */
    fun toJson(result: ReaderExtract.Result): String = JSONObject()
        .put("title", result.title ?: JSONObject.NULL)
        .put("byline", result.byline ?: JSONObject.NULL)
        .put("excerpt", result.excerpt ?: JSONObject.NULL)
        .put("dir", result.dir ?: JSONObject.NULL)
        .put("lang", result.lang ?: JSONObject.NULL)
        .put("content", cut(result.content))
        .put("head", cut(result.head, MAX_HEAD))
        .toString()

    fun fromJson(text: String?): ReaderExtract.Result? {
        if (text.isNullOrEmpty()) return null
        return try {
            val o = JSONObject(text)
            fun str(key: String): String? = if (o.isNull(key)) null else o.optString(key).ifBlank { null }
            val content = str("content") ?: return null
            ReaderExtract.Result(str("title"), str("byline"), str("excerpt"), str("dir"), str("lang"), content, str("head") ?: "")
        } catch (_: Exception) {
            null
        }
    }

    /** The list's order: unread first, newest added first; then the read ones, last read first. */
    fun sorted(items: List<ReadLaterItem>): List<ReadLaterItem> =
        items.filter { !it.isRead }.sortedByDescending { it.added } + items.filter { it.isRead }.sortedByDescending { it.read }
}
