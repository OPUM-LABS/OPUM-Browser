package ch.opumlabs.opumbrowser.down

import java.net.URI
import java.net.URLDecoder
import java.util.Base64

/** Finds published checksums: in a server's answer, in the text of a page and in checksum files (SHA256SUMS …). */
object ChecksumText {
    private const val MD5 = "MD5"
    private const val SHA1 = "SHA-1"
    private const val SHA512 = "SHA-512"

    /** Hex digits of a checksum → its algorithm. */
    fun algorithmOf(hex: String): String? = when (hex.length) {
        32 -> MD5
        40 -> SHA1
        64 -> DownCheck.SHA256
        128 -> SHA512
        else -> null
    }

    private val HEX = Regex("""(?<![0-9A-Za-z])(?:[0-9a-fA-F]{128}|[0-9a-fA-F]{64}|[0-9a-fA-F]{40}|[0-9a-fA-F]{32})(?![0-9A-Za-z])""")

    /** A checksum pasted by the user, also with "sha256:" before it or the file name behind; null when it is none. */
    fun typed(text: String): Pair<String, String>? {
        val found = HEX.findAll(text).map { it.value.lowercase() }.distinct().toList()
        // none: maybe written in groups, "ba78 16bf …" or "BA:78:16:…"
        val hex = if (found.isEmpty()) text.filterNot { it.isWhitespace() || it == ':' }.lowercase().takeIf { HEX.matches(it) } else found.singleOrNull()
        hex ?: return null
        return (algorithmOf(hex) ?: return null) to hex
    }

    // ---- the server's answer ------------------------------------------------------------------------------------

    /**
     * The checksums a server sends with the file. [whole]: the answer holds the whole file; some headers are about the
     * bytes sent, not about the file.
     */
    fun fromHeaders(whole: Boolean, header: (String) -> String?): List<Checksum> {
        val encoding = header("Content-Encoding")
        if (!encoding.isNullOrEmpty() && !encoding.equals("identity", true)) return emptyList()
        val out = ArrayList<Checksum>()
        fun hex(algorithm: String, value: String?, sure: Boolean = true) {
            val text = value?.trim()?.trim('"')?.lowercase() ?: return
            if (HEX.matches(text) && algorithmOf(text) == algorithm) out.add(Checksum(algorithm, text, sure, false))
        }
        fun base64(algorithm: String, value: String?) {
            val bytes = try { Base64.getDecoder().decode(value?.trim()?.trim(':') ?: return) } catch (_: IllegalArgumentException) { return }
            hex(algorithm, ChecksumMaker.hex(bytes))
        }
        /** `sha-256=…, md5=…` */
        fun list(value: String?) = value?.split(',')?.forEach { entry ->
            val name = entry.substringBefore('=').trim().lowercase()
            val algorithm = when (name) { "md5" -> MD5; "sha", "sha-1" -> SHA1; "sha-256" -> DownCheck.SHA256; "sha-512" -> SHA512; else -> return@forEach }
            base64(algorithm, entry.substringAfter('=', ""))
        }
        list(header("Repr-Digest"))
        list(header("Digest"))
        if (whole) {
            list(header("Content-Digest"))
            base64(MD5, header("Content-MD5"))
        }
        // Google's storage: about the stored file, which can be a packed one
        if (header("x-goog-stored-content-encoding").let { it == null || it.equals("identity", true) }) list(header("x-goog-hash"))
        base64(DownCheck.SHA256, header("x-amz-checksum-sha256"))
        base64(SHA1, header("x-amz-checksum-sha1"))
        hex(DownCheck.SHA256, header("X-Checksum-Sha256"))
        hex(SHA512, header("X-Checksum-Sha512"))
        hex(SHA1, header("X-Checksum-Sha1"))
        hex(MD5, header("X-Checksum-Md5"))
        // many servers use the MD5 as the version mark, but nothing says so: it can only confirm
        hex(MD5, header("ETag"), sure = false)
        return out
    }

    // ---- names --------------------------------------------------------------------------------------------------

    /** The names a file goes by: the last part of its address and the one the server gives. */
    fun namesOf(url: String?, given: String?): List<String> =
        listOfNotNull(given?.trim(), url?.let { lastPart(it) }, url?.let { lastPart(it.substringBefore('?').substringBeforeLast('/')) })
            .filter { it.length in 5..200 && it.indexOf('.') in 1..it.length - 2 && !it.contains('/') }.distinct()

    /** "https://host/a/My%20File.zip?x" → "My File.zip" */
    fun lastPart(url: String): String? {
        val path = url.substringBefore('?').substringBefore('#')
        val part = path.substringAfter("://", path).substringAfter('/', "").substringAfterLast('/')
        return try { URLDecoder.decode(part.replace("+", "%2B"), "UTF-8") } catch (_: IllegalArgumentException) { part }.takeIf { it.isNotEmpty() }
    }

    /** [name] stands in [text] as a whole: "a.zip", but not "a.zip.sig" or "beta.zip". */
    private fun holds(text: String, name: String): Boolean =
        Regex("(?<![\\w.+-])" + Regex.escape(name) + "(?![\\w+-]|\\.\\w)").containsMatchIn(text)

    /** Another file of the same kind is named in [text] too, so it is open whose checksum stands there. */
    private fun othersNamed(text: String, name: String): Boolean {
        val ending = Regex.escape(name.substringAfterLast('.'))
        return Regex("[\\w.+-]+\\.$ending(?![\\w-])", RegexOption.IGNORE_CASE).findAll(text).any { !it.value.trimStart('.', '-').equals(name.substringAfterLast(' '), true) }
    }

    // ---- the page -----------------------------------------------------------------------------------------------

    private val LABELS = mapOf(
        MD5 to Regex("md-?5", RegexOption.IGNORE_CASE),
        SHA1 to Regex("sha-?1(?!\\d)", RegexOption.IGNORE_CASE),
        DownCheck.SHA256 to Regex("sha-?2|checksum|digest|hash", RegexOption.IGNORE_CASE),
        SHA512 to Regex("sha-?512", RegexOption.IGNORE_CASE),
    )

    /** Other kinds of the same length. */
    private val FOREIGN = Regex("sha-?3|blake|b2sum|keccak|sm3|ripemd|sha-?512/256", RegexOption.IGNORE_CASE)

    /**
     * One checksum found on a page. [near]: the pieces of text around it (its line, its table row or box). It is the
     * file's own when one of them names the file and no other file or checksum of this kind.
     */
    fun fromPage(hex: String, near: List<String>, names: List<String>): Checksum? {
        val clean = hex.lowercase()
        val algorithm = algorithmOf(clean) ?: return null
        if (near.any { FOREIGN.containsMatchIn(it) }) return null
        val labelled = near.any { LABELS.getValue(algorithm).containsMatchIn(it) }
        val sure = near.any { text ->
            val alone = HEX.findAll(text).map { it.value.lowercase() }.filter { it.length == clean.length }.toSet().size <= 1
            alone && names.any { name ->
                (labelled && holds(text, name) && !othersNamed(text, name)) || text.lines().any { line -> fromLine(line)?.let { it.first == clean && it.second == name } == true }
            }
        }
        // 32 and 40 digits are also ids and commits
        return if (sure || labelled || clean.length >= 64) Checksum(algorithm, clean, sure, true) else null
    }

    // ---- checksum files -----------------------------------------------------------------------------------------

    private val LINE = Regex("""\\?([0-9a-fA-F]{32,128})(?:\s+[*]?|\s*[*])(\S.*)""")
    private val BSD = Regex("""(MD5|SHA-?1|SHA2?-?256|SHA2?-?512)\s*\((.+)\)\s*=\s*([0-9a-fA-F]{32,128})""", RegexOption.IGNORE_CASE)

    /** `<hash>  <file>` or `SHA256 (<file>) = <hash>`: the hash and the file's name without folders. */
    private fun fromLine(line: String): Pair<String, String>? {
        val text = line.trim()
        val (hex, name) = LINE.matchEntire(text)?.let { it.groupValues[1] to it.groupValues[2] }
            ?: BSD.matchEntire(text)?.let { it.groupValues[3] to it.groupValues[2] } ?: return null
        return if (algorithmOf(hex) == null) null else hex.lowercase() to name.trim().substringAfterLast('/')
    }

    /** The file's checksums in the checksum file [file] (its name) with the content [text]. */
    fun fromFile(file: String, text: String, names: List<String>): List<Checksum> {
        if (text.trimStart().startsWith("<")) return emptyList() // a web page
        val lines = text.lineSequence().take(50_000).toList()
        val named = lines.mapNotNull { fromLine(it) }.filter { it.second in names }.map { it.first }
        // "file.zip.sha256" may hold nothing but the hash
        val alone = if (named.isEmpty() && names.any { file.startsWith("$it.", true) }) lines.map { it.trim() }.filter { it.isNotEmpty() }.singleOrNull()?.takeIf { HEX.matches(it) } else null
        return (named + listOfNotNull(alone?.lowercase())).mapNotNull { hex -> algorithmOf(hex)?.let { Checksum(it, hex, true, true) } }.distinct()
    }

    private val OWN = Regex("""\.(sha-?(1|256|512)|md5)(sums?)?(\.txt)?""", RegexOption.IGNORE_CASE)
    private val LIST = Regex("""(.*[._-])?(sha-?(1|256|512)[._-]?sums?|md5[._-]?sums?|checksums?)([._-](sha-?(1|256|512)|md5))?(\.txt)?""", RegexOption.IGNORE_CASE)

    /**
     * The checksum files among the [links] of a page that can hold the file [names]: its own ("file.zip.sha256") first,
     * then lists. Only from the site of the page or of the file ([sites]: their addresses); two at most.
     */
    fun files(links: List<String>, names: List<String>, sites: List<String>): List<String> {
        val hosts = sites.mapNotNull { host(it) }.toSet()
        val safe = sites.any { it.startsWith("https://", true) }
        fun rank(link: String): Int {
            val last = lastPart(link) ?: return -1
            val own = names.any { last.startsWith(it, true) && OWN.matches(last.substring(it.length)) }
            if (!own && !LIST.matches(last)) return -1
            val kind = when { last.contains("512") -> 1; last.contains("md5", true) -> 3; Regex("sha-?1(?!\\d)", RegexOption.IGNORE_CASE).containsMatchIn(last) -> 2; else -> 0 }
            return (if (own) 0 else 10) + kind
        }
        return links.asSequence().filter { it.startsWith("https://", true) || (!safe && it.startsWith("http://", true)) }
            .filter { host(it) in hosts }.map { it.substringBefore('#') }.distinct()
            .map { it to rank(it) }.filter { it.second >= 0 }.sortedBy { it.second }.map { it.first }.take(2).toList()
    }

    private fun host(url: String): String? = try { URI(url.substringBefore('?').substringBefore('#').replace(" ", "%20")).host?.lowercase()?.removePrefix("www.") } catch (_: java.net.URISyntaxException) { null }
}
