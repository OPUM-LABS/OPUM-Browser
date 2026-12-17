package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.MainDownSvc.EncItem

/**
 * Reads the lines of a media playlist into its segment list (init segments of #EXT-X-MAP included) and, for each
 * entry of that list, the AES-128 key and IV it uses. The rules follow RFC 8216: a segment uses the latest
 * #EXT-X-KEY, METHOD=NONE ends encryption, and without an IV attribute the IV is the segment's media sequence
 * number. [Parsed.keys] / [Parsed.ivs] line up with [Parsed.segments] one to one, so the saver can look a key up
 * by the segment's index; an entry is null for a clear segment.
 */
object HlsMedia {
    class Parsed(
        val segments: ArrayList<String?>,
        /** Null when no segment is encrypted. Entries sharing a key point at the entry that fetches it. */
        val keys: ArrayList<EncItem?>?,
        /** Null when no segment is encrypted; else each encrypted entry holds its 16 IV bytes in `fetched`. */
        val ivs: ArrayList<EncItem?>?,
        val keyAbsolute: Boolean,
    )

    @JvmStatic
    fun parse(lines: List<String?>): Parsed {
        val segments = ArrayList<String?>()
        val keys = ArrayList<EncItem?>()
        val ivs = ArrayList<EncItem?>()
        var anyKey = false
        var keyAbsolute = false
        // a set for the duplicate check, and #EXT-X-BYTERANGE: a ranged segment carries its range on the URL
        // (DownHls.withRange), so pieces of one file stay apart
        val seen = HashSet<String>()
        var pendingRange: Pair<Long, Long>? = null
        val nextOffset = HashMap<String, Long>()
        // key URI -> index of the entry that fetches and caches it
        val holder = HashMap<String, Int>()
        var keyUri: String? = null
        var iv: ByteArray? = null
        var sequence = 0L

        fun ranged(uri: String, range: Pair<Long, Long>?): String {
            if (range == null) return uri
            val offset = if (range.second >= 0) range.second else nextOffset[uri] ?: 0L
            nextOffset[uri] = offset + range.first
            return DownHls.withRange(uri, offset, range.first)
        }

        fun add(entry: String, seq: Long) {
            // key and IV entries are added together with the segment, so the lists never shift
            if (!seen.add(entry)) return
            segments.add(entry)
            val uri = keyUri
            if (uri == null) {
                keys.add(null)
                ivs.add(null)
                return
            }
            val key = EncItem()
            val at = holder[uri]
            if (at == null) {
                key.lastKeyIndex = -1
                key.keyUri = uri
                if (!anyKey) keyAbsolute = uri.startsWith("http")
                holder[uri] = keys.size
            } else {
                key.lastKeyIndex = at
            }
            anyKey = true
            keys.add(key)
            val ivItem = EncItem()
            ivItem.lastKeyIndex = ivs.size
            ivItem.fetched = iv ?: sequenceIv(seq)
            ivs.add(ivItem)
        }

        for (line in lines) {
            if (line.isNullOrEmpty()) continue
            if (line.startsWith("#")) {
                when {
                    line.startsWith("#EXT-X-MEDIA-SEQUENCE:") ->
                        sequence = line.substringAfter(':').trim().toLongOrNull() ?: 0L
                    line.startsWith("#EXT-X-BYTERANGE:") ->
                        pendingRange = DownHls.parseByteRange(line.substringAfter(':'))
                    line.startsWith("#EXT-X-KEY:") -> {
                        val method = attr(line, "METHOD")
                        val uri = stripSlash(attr(line, "URI"))
                        // only whole-segment AES-128 can be decrypted here; NONE (or SAMPLE-AES) ends it
                        if ((method == null || method == "AES-128") && !uri.isNullOrEmpty()) {
                            keyUri = uri
                            iv = ivBytes(attr(line, "IV"))
                        } else {
                            keyUri = null
                            iv = null
                        }
                    }
                    line.startsWith("#EXT-X-MAP:") -> {
                        val uri = stripSlash(attr(line, "URI"))
                        if (!uri.isNullOrEmpty()) {
                            // init segment goes first; it uses the key in force, like the segment after it
                            add(ranged(uri, DownHls.parseByteRange(attr(line, "BYTERANGE"))), sequence)
                        }
                    }
                }
                continue
            }
            val uri = stripSlash(line)
            if (uri.isNullOrEmpty()) continue
            val segment = ranged(uri, pendingRange)
            pendingRange = null
            add(segment, sequence)
            // every segment line has its own sequence number, a dropped duplicate too
            sequence++
        }
        return Parsed(
            segments,
            if (anyKey) keys else null,
            if (anyKey) ivs else null,
            keyAbsolute,
        )
    }

    /** The IV of a segment without an IV attribute: its media sequence number, 128-bit big-endian. */
    @JvmStatic
    fun sequenceIv(sequence: Long): ByteArray {
        val iv = ByteArray(16)
        for (i in 0 until 8) {
            iv[15 - i] = (sequence ushr (8 * i)).toByte()
        }
        return iv
    }

    /** IV attribute "0x…" as 16 bytes (shorter values padded at the front); null when missing or not hex. */
    @JvmStatic
    fun ivBytes(value: String?): ByteArray? {
        var hex = value?.trim() ?: return null
        if (hex.startsWith("0x") || hex.startsWith("0X")) hex = hex.substring(2)
        if (hex.isEmpty() || hex.length > 32 || hex.any { Character.digit(it, 16) < 0 }) return null
        hex = hex.padStart(32, '0')
        return ByteArray(16) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    /** Value of attribute [name] in a tag's attribute list; quoted values may hold commas. */
    @JvmStatic
    fun attr(line: String, name: String): String? {
        var i = line.indexOf(':') + 1
        if (i <= 0) return null
        while (i < line.length) {
            val eq = line.indexOf('=', i)
            if (eq < 0) return null
            val key = line.substring(i, eq).trim()
            val value: String
            val next: Int
            if (eq + 1 < line.length && line[eq + 1] == '"') {
                val close = line.indexOf('"', eq + 2).let { if (it < 0) line.length else it }
                value = line.substring(eq + 2, close)
                next = line.indexOf(',', close)
            } else {
                next = line.indexOf(',', eq + 1)
                value = line.substring(eq + 1, if (next < 0) line.length else next).trim()
            }
            if (key == name) return value
            if (next < 0) return null
            i = next + 1
        }
        return null
    }

    private fun stripSlash(uri: String?): String? =
        if (uri != null && uri.startsWith("/")) uri.substring(1) else uri
}
