package ch.opumlabs.opumbrowser.down

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.security.MessageDigest

/**
 * What tells one version of a file on a server from another: its ETag and its date. Kept from the first answer of a
 * download and compared with every later one, so pieces of two versions are never joined.
 */
data class ServerMark(val host: String, val tag: String?, val date: Long) {

    /** True when [next] is surely another version. Unknown (another server, no marks) counts as the same. */
    fun differs(next: ServerMark): Boolean {
        if (host != next.host) return false // mirrors behind one address give the same file marks of their own
        val sameDate = date != 0L && date == next.date
        if (tag != null && next.tag != null) return tag != next.tag && !sameDate
        return date != 0L && next.date != 0L && !sameDate
    }

    companion object {
        /** A date this close to the answer may stand for a file still being written, or for "now" on a made page. */
        private const val FRESH_MS = 60_000L

        fun of(host: String, etag: String?, modified: Long, answered: Long): ServerMark {
            val tag = etag?.trim()?.removePrefix("W/")?.takeIf { it.length > 2 }
            val date = if (modified > 0 && answered > 0 && answered - modified >= FRESH_MS) modified else 0L
            return ServerMark(host, tag, date)
        }

        fun of(conn: HttpURLConnection): ServerMark =
            of(conn.url.authority.orEmpty().lowercase(), conn.getHeaderField("ETag"), conn.lastModified, conn.date)
    }
}

/** "bytes 100-199/1000" of a partial answer; [total] is -1 when the server does not say. */
data class ContentRange(val start: Long, val end: Long, val total: Long) {
    companion object {
        private val FORM = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""", RegexOption.IGNORE_CASE)

        /** The size in the `bytes` answer to a refused range, which holds nothing else, or -1. */
        fun sizeOnly(value: String?): Long =
            value?.trim()?.takeIf { it.startsWith("bytes", true) }?.substringAfter("*/", "")?.toLongOrNull() ?: -1L

        fun parse(value: String?): ContentRange? {
            val found = FORM.matchEntire(value?.trim() ?: return null) ?: return null
            val (start, end, total) = found.destructured
            return ContentRange(start.toLongOrNull() ?: return null, end.toLongOrNull() ?: return null, total.toLongOrNull() ?: -1L)
        }
    }
}

/**
 * A published checksum. [sure]: it belongs to this very file, so a difference is worth a warning; the others can only
 * confirm. [published]: from the page or a checksum file, not from the server's answer to the download.
 */
data class Checksum(val algorithm: String, val hex: String, val sure: Boolean, val published: Boolean)

/** Everything one download knows about its file being the right one; saved with the download as [encode]. */
class DownCheck {
    private var mark: ServerMark? = null
    private val sums = LinkedHashSet<Checksum>()

    /** The names the file goes by at its source (address, server), to find it in a checksum file. */
    var names: List<String> = emptyList()

    /** Checksum files the page links to ([ChecksumText.files]). */
    var files: List<String> = emptyList()

    /** SHA-256 of the saved file. */
    @Volatile var sha256: String? = null
    @Volatile var result: Int = NONE

    /** Takes the mark of the first answer; false when a later one is of another version. [isNew]: worth saving. */
    @Synchronized
    fun accept(next: ServerMark, isNew: () -> Unit): Boolean {
        val known = mark
        if (known == null) {
            mark = next
            isNew()
            return true
        }
        return !known.differs(next)
    }

    /** The download starts from its first byte: what the server said about the old one is void. */
    @Synchronized
    fun restart() {
        mark = null
        sha256 = null
        result = NONE
        sums.removeAll { !it.published }
    }

    @Synchronized
    fun add(more: Collection<Checksum>) {
        for (sum in more) if (sums.size < MAX_SUMS) sums.add(sum)
    }

    /** A sure, published checksum is known: no need to ask for the checksum files. */
    @Synchronized
    fun hasPublished(): Boolean = sums.any { it.sure && it.published }

    @Synchronized
    fun hasAny(): Boolean = sums.isNotEmpty()

    /** The kinds to calculate while the file is saved: SHA-256 always, the others only to compare. */
    @Synchronized
    fun algorithms(): Set<String> = sums.mapTo(linkedSetOf(SHA256)) { it.algorithm }

    /** The file is saved; [made]: its checksums by algorithm. */
    @Synchronized
    fun finish(made: Map<String, String>) {
        sha256 = made[SHA256]
        result = judge(sums, made)
    }

    @Synchronized
    fun encode(): String = JSONObject().apply {
        mark?.let { put("host", it.host); put("tag", it.tag ?: ""); put("date", it.date) }
        if (sums.isNotEmpty()) put("sums", JSONArray(sums.map { sum -> listOf(sum.algorithm, sum.hex, if (sum.sure) 1 else 0, if (sum.published) 1 else 0).joinToString(" ") }))
        if (names.isNotEmpty()) put("names", JSONArray(names))
        if (files.isNotEmpty()) put("files", JSONArray(files))
        sha256?.let { put("sha256", it) }
        if (result != NONE) put("result", result)
    }.toString()

    companion object {
        const val SHA256 = "SHA-256"

        /** Nothing to compare with; matches; differs; differs and the user keeps the file. */
        const val NONE = 0
        const val MATCHES = 1
        const val DIFFERS = 2
        const val KEPT = 3

        private const val MAX_SUMS = 300

        fun decode(text: String?): DownCheck {
            val check = DownCheck()
            if (text.isNullOrEmpty()) return check
            try {
                val json = JSONObject(text)
                if (json.has("host")) check.mark = ServerMark(json.getString("host"), json.optString("tag").ifEmpty { null }, json.optLong("date"))
                for (line in strings(json, "sums")) {
                    val part = line.split(' ')
                    if (part.size == 4) check.sums.add(Checksum(part[0], part[1], part[2] == "1", part[3] == "1"))
                }
                check.names = strings(json, "names")
                check.files = strings(json, "files")
                check.sha256 = json.optString("sha256").ifEmpty { null }
                check.result = json.optInt("result")
            } catch (_: org.json.JSONException) {
                return DownCheck()
            }
            return check
        }

        private fun strings(json: JSONObject, key: String): List<String> {
            val list = json.optJSONArray(key) ?: return emptyList()
            return (0 until list.length()).map { list.optString(it) }
        }

        /**
         * A published checksum that surely is this file's decides first, then the server's own. Two different ones for the
         * same algorithm say nothing about which is right: they can only confirm.
         */
        fun judge(sums: Collection<Checksum>, made: Map<String, String>): Int {
            val known = sums.filter { made[it.algorithm] != null }
            fun fits(sum: Checksum) = made[sum.algorithm] == sum.hex
            for (published in listOf(true, false)) {
                val sure = known.filter { it.sure && it.published == published }.groupBy { it.algorithm }.values
                if (sure.any { same -> same.size == 1 && !fits(same.first()) }) return DIFFERS
            }
            return if (known.any(::fits)) MATCHES else NONE
        }
    }
}

/** Calculates several checksums of one stream. */
class ChecksumMaker(algorithms: Collection<String>) {
    private val digests = algorithms.associateWith { MessageDigest.getInstance(it) }

    fun update(bytes: ByteArray, count: Int) = digests.values.forEach { it.update(bytes, 0, count) }

    /** The results in lower-case hex, by algorithm. Once only. */
    fun finish(): Map<String, String> = digests.mapValues { (_, digest) -> hex(digest.digest()) }

    companion object {
        fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it) }
    }
}
