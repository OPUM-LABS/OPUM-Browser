package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownSvc.EncItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import ch.opumlabs.opumbrowser.main.MainUtil
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader
import java.util.zip.GZIPInputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat

class DownParseM3u8(var context: Context?) {
    var isMaster: Boolean = false
    var fakeM3u8: Boolean = false
    var hasKey: Boolean = false
    var masterFound: Boolean = false
    var parsed: Boolean = false
    var encKeys: MutableList<EncItem?>? = null
    /** The IV items, one per segment, of the last parsed playlist. */
    var segmentList: ArrayList<EncItem?>? = null
    var keyAbsolute: Boolean = false
    var depth: Int = 0

    internal inner class ParsedTask(val lang: String?,
                                    val referer: String?,
                                    val query: String?,
                                    val downParseListener: DownParseListener
    ) : Runnable {

        internal inner class KeyListener(val downParseListener: DownParseListener,
                                         val referer: String?,
                                         val url: String?,
                                         val query: String?
        ) : DownParseListener {

            internal inner class ParseWithKeyStep(val input: String?,
                                                  val query: String?,
                                                  val listener: DownParseListener
            ) : Runnable {

                private fun keyResultListener(downParseListener: DownParseListener): DownParseListener {
                    return object : DownParseListener {
                        override fun onParsed(list: MutableList<String?>?) {
                            val hasKey = this@DownParseM3u8.hasKey
                            if (hasKey) {
                                downParseListener.onParsed(null)
                            } else {
                                masterFound = isMaster
                                downParseListener.onParsed(list)
                            }
                        }
                    }
                }

                override fun run() {
                    val isApi = MainConst.isApi28
                    parse(input, null, query, keyResultListener(listener))
                }
            }

            override fun onParsed(list: MutableList<String?>?) {
                val downParseListener = this.downParseListener
                try {
                    try {
                        if (this@DownParseM3u8.hasKey) {
                            downParseListener.onParsed(null)
                            return
                        }
                        if (isMaster || referer.isNullOrEmpty()) {
                            downParseListener.onParsed(list)
                            return
                        }
                        if (depth > 50) {
                            downParseListener.onParsed(null)
                            return
                        }
                        val parseWithKeyStep = ParseWithKeyStep(url, query, downParseListener)
                        Background.run(context, parseWithKeyStep)
                    } catch (_: Exception) {
                        downParseListener.onParsed(null)
                    }
                } catch (_: OutOfMemoryError) {
                    downParseListener.onParsed(null)
                } catch (_: StackOverflowError) {
                    downParseListener.onParsed(null)
                }
            }
        }

        override fun run() {
            val downParseListener = this.downParseListener
            val charset = referer
            val lang = this.lang
            val listener = query
            this@DownParseM3u8.parse(lang, charset, listener, KeyListener(downParseListener, charset, lang, listener))
        }
    }

    private fun parsedStep(listener: DownParseListener): DownParseListener {
        return object : DownParseListener {
            override fun onParsed(list: MutableList<String?>?) {
                listener.onParsed(list)
            }
        }
    }

    internal inner class PlaylistParsed(val listener: DownParseListener) :
        DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            listener.onParsed(list)
        }
    }

    internal inner class SegmentsParsed(val listener: DownParseListener) :
        DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            listener.onParsed(list)
        }
    }

    internal inner class MasterParsed(val listener: DownParseListener) :
        DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            listener.onParsed(list)
        }
    }

    internal inner class MediaParsed(val listener: DownParseListener) :
        DownParseListener {
        override fun onParsed(list: MutableList<String?>?) {
            listener.onParsed(list)
        }
    }

    interface DownParseListener {
        fun onParsed(list: MutableList<String?>?)
    }

    /**
     * Downloads and parses playlist `url`. A master playlist continues with its first variant
     * stream; a media playlist yields its segment list (plus init segments), with any AES keys and IVs
     * collected into [.g] / [.h]. Relative URIs are resolved by [.m].
     *
     * @param query query string of the playlist url, re-appended to resolved URIs when needed
     */
    /** The last media playlist read ended with #EXT-X-ENDLIST (a finished video, not a live stream). */
    var endList: Boolean = false

    /** A media playlist without #EXT-X-ENDLIST: a live stream (it would grow forever). */
    var liveList: Boolean = false

    fun parse(url: String?, referer: String?, query: String?, listener: DownParseListener) {
        liveList = false
        hasKey = false
        parsed = false
        encKeys = null
        segmentList = null
        keyAbsolute = false
        if (depth > 50) {
            listener.onParsed(null)
            return
        }
        var lines: ArrayList<String?>?
        try {
            lines = readLines(url, referer)
        } catch (_: OutOfMemoryError) {
            lines = null
        } catch (_: StackOverflowError) {
            lines = null
        }
        if (lines.isNullOrEmpty()) {
            listener.onParsed(null)
            return
        }
        if (!parsed) {
            // Master playlist (no #EXTINF): follow the first variant stream.
            var variant: String? = null
            try {
                var tag: String? = null
                for (line in lines) {
                    if (line.isNullOrEmpty()) {
                        continue
                    }
                    if (line.startsWith("#")) {
                        tag = line
                        continue
                    }
                    if (tag != null && tag.startsWith("#EXT-X-STREAM-INF")
                        && (!DownParseList.attrValue(tag, "RESOLUTION=").isNullOrEmpty()
                            || !DownParseList.attrValue(tag, "QUALITY=").isNullOrEmpty()
                            || !DownParseList.attrValue(tag, "BANDWIDTH=").isNullOrEmpty())
                    ) {
                        val uri: String? = stripSlash(line)
                        if (!uri.isNullOrEmpty()) {
                            variant = uri
                            break
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("DownParseM3u8.parse", e)
            }
            if (variant.isNullOrEmpty()) {
                listener.onParsed(null)
            } else {
                parseSegments(null, url, referer, query, variant, PlaylistParsed(listener))
            }
            return
        }
        // a media playlist: live when it has no end marker
        liveList = !endList
        var segments: ArrayList<String?>? = null
        try {
            var keys: ArrayList<EncItem?>? = null
            var ivs: ArrayList<EncItem?>? = null
            var keyUri: String? = null
            var iv: String? = null
            var lastKey: String? = null
            var lastIv: String? = null
            var lastKeyIndex = 0
            var lastIvIndex = 0
            var firstKey = true
            // 2026-11-20: a set for the duplicate check (was a list scan per segment), and #EXT-X-BYTERANGE support:
            // a ranged segment carries its range on the URL (DownHls.withRange), so pieces of one file stay apart
            val seen = HashSet<String>()
            var pendingRange: Pair<Long, Long>? = null
            val nextOffset = HashMap<String, Long>()
            fun ranged(uri: String, range: Pair<Long, Long>?): String {
                if (range == null) return uri
                val offset = if (range.second >= 0) range.second else nextOffset[uri] ?: 0L
                nextOffset[uri] = offset + range.first
                return DownHls.withRange(uri, offset, range.first)
            }
            for (line in lines) {
                if (line.isNullOrEmpty()) {
                    continue
                }
                if (line.startsWith("#")) {
                    if (line.startsWith("#EXT-X-BYTERANGE:")) {
                        pendingRange = DownHls.parseByteRange(line.substringAfter(':'))
                        continue
                    }
                    val isKey = line.startsWith("#EXT-X-KEY")
                    if (!isKey && !line.startsWith("#EXT-X-MAP")) {
                        continue
                    }
                    val uri: String? = stripSlash(DownParseList.attrValue(line, "URI="))
                    if (uri.isNullOrEmpty()) {
                        continue
                    }
                    if (isKey) {
                        keyUri = uri
                        iv = DownParseList.attrValue(line, "IV=")
                    } else {
                        // Init segment of fragmented mp4 streams goes first in the segment list.
                        if (segments == null) {
                            segments = ArrayList()
                        }
                        val init = ranged(uri, DownHls.parseByteRange(DownParseList.attrValue(line, "BYTERANGE=")))
                        if (seen.add(init)) {
                            segments.add(init)
                        }
                    }
                    continue
                }
                val segment0: String? = stripSlash(line)
                if (segment0.isNullOrEmpty()) {
                    continue
                }
                val segment = ranged(segment0, pendingRange)
                pendingRange = null
                if (segments == null) {
                    segments = ArrayList()
                }
                if (seen.add(segment)) {
                    segments.add(segment)
                }
                if (keyUri.isNullOrEmpty()) {
                    continue
                }
                // One EncItem per segment; repeats point (a) at the index of the item holding the value.
                if (keys == null) {
                    keys = ArrayList()
                }
                val key = EncItem()
                if (MainUtil.sameObject(lastKey, keyUri)) {
                    key.lastKeyIndex = lastKeyIndex
                } else {
                    key.lastKeyIndex = -1
                    key.keyUri = keyUri
                    lastKeyIndex = keys.size
                    if (firstKey) {
                        keyAbsolute = keyUri.startsWith("http")
                        firstKey = false
                    }
                    lastKey = keyUri
                }
                keys.add(key)
                if (ivs == null) {
                    ivs = ArrayList()
                }
                val ivItem = EncItem()
                if (MainUtil.sameObject(lastIv, iv)) {
                    ivItem.lastKeyIndex = lastIvIndex
                } else {
                    ivItem.lastKeyIndex = -1
                    ivItem.keyUri = iv
                    lastIvIndex = ivs.size
                    lastIv = iv
                }
                ivs.add(ivItem)
            }
            encKeys = keys
            segmentList = ivs
        } catch (_: Exception) {
            segments = null
        }
        if (segments.isNullOrEmpty()) {
            listener.onParsed(null)
        } else {
            parseSegments(
                segments,
                url,
                referer,
                query,
                segments[0],
                parsedStep(listener)
            )
        }
    }

    /** A base url that, prefixed to `uri`, gives a reachable url; with [.lastWithQuery].  */
    private fun findBase(
        playlistUrl: String?,
        uri: String?,
        referer: String?,
        query: String?
    ): String? {
        val withQuery: Boolean = needsQuery(uri, query)
        val origin: String? = schemeHost(playlistUrl)
        if (origin.isNullOrEmpty()) {
            return null
        }
        if (playlistUrl == null) {
            return null
        }
        val urlLength = playlistUrl.length
        if (TextFormat.hasChar('/'.code, uri)) {
            // Path-like uri: try bases from the origin downwards.
            var base = origin
            var length = origin.length
            while (length <= urlLength) {
                if (probe(uri, base, referer, query, withQuery)) {
                    return base
                }
                val next: String? = pathPrefix(urlLength, length, playlistUrl)
                if (next.isNullOrEmpty() || next == base) {
                    return null
                }
                base = next
                length = next.length
            }
        } else {
            // Bare file name: try the playlist's folder and its parents.
            var base: String? = fileNameOf(playlistUrl)
            if (base.isNullOrEmpty()) {
                return null
            }
            var length = base.length
            while (length > 0) {
                if (probe(uri, base, referer, query, withQuery)) {
                    return base
                }
                val next: String? = commonPrefix(playlistUrl, urlLength, length, origin)
                if (next.isNullOrEmpty() || next == base) {
                    return null
                }
                base = next
                length = next.length
            }
        }
        return null
    }

    private var lastWithQuery = false


    private fun probe(
        uri: String?,
        base: String?,
        referer: String?,
        query: String?,
        withQuery: Boolean
    ): Boolean {
        if (UrlUtil.isImageUrl(context, joinUrl(uri, base, query, withQuery), referer)) {
            lastWithQuery = withQuery
            return true
        }
        if (withQuery && UrlUtil.isImageUrl(context, joinUrl(uri, base, null, false), referer)) {
            lastWithQuery = false
            return true
        }
        return false
    }

    /**
     * Key items of the last parsed playlist with relative key URIs made absolute (resolved like
     * segments, see [.m]). Returns [.g].
     */
    fun resolveKeys(playlistUrl: String?, referer: String?, query: String): MutableList<EncItem?>? {
        val keys = encKeys
        if (keyAbsolute || keys.isNullOrEmpty()) {
            return keys
        }
        val first = keys[0]
        if (first == null || first.keyUri.isNullOrEmpty()) {
            return keys
        }
        try {
            findBase(playlistUrl, first.keyUri, referer, query)?.let { base ->
                val resolved: MutableList<EncItem?>? = filterItems(keys, lastWithQuery, base, query)
                if (!resolved.isNullOrEmpty()) {
                    encKeys = resolved
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DownParseM3u8.resolveKeys", e)
        }
        return encKeys
    }

    fun readLines(url: String?, referer: String?): ArrayList<String?>? {
        endList = false
        val conn = StreamUtil.openHttpConnection(0, 0, context, url, referer, true) ?: return null
        var lines: ArrayList<String?>? = null
        var inputStream: InputStream? = null
        var gzip: GZIPInputStream? = null
        var reader: InputStreamReader? = null
        var bufferedReader: BufferedReader? = null
        try {
            conn.doInput = true
            conn.connect()
            if (fakeM3u8 && UrlHeaders.isMediaResponse(conn)) {
                hasKey = true
            } else {
                inputStream = conn.inputStream
                isMaster = true
                if ("gzip" == conn.contentEncoding) {
                    gzip = GZIPInputStream(inputStream)
                    reader = InputStreamReader(gzip)
                } else {
                    reader = InputStreamReader(inputStream)
                }
                bufferedReader = BufferedReader(reader)
                while (true) {
                    val line = bufferedReader.readLine()
                    if (line == null) {
                        break
                    }
                    val trimmed = line.trim { it <= ' ' }
                    if (trimmed.isNullOrEmpty()) {
                        continue
                    }
                    if (trimmed.startsWith("#EXT-X-ENDLIST")) {
                        endList = true
                        break
                    }
                    if (trimmed.startsWith("#EXTINF")) {
                        parsed = true
                    }
                    if (lines == null) {
                        lines = ArrayList()
                    }
                    lines.add(trimmed)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DownParseM3u8.readLines", e)
        } catch (_: OutOfMemoryError) {
            AppIntents.restartLater(context)
        }
        val closeables = arrayOf<Closeable?>(bufferedReader, reader, gzip, inputStream)
        for (c in closeables) {
            if (c != null) {
                try {
                    c.close()
                } catch (_: Exception) {
                }
            }
        }
        conn.disconnect()
        return lines
    }

    fun parseMaster(full: String?, referer: String?, query: String?, downParseListener: DownParseListener) {
        isMaster = false
        masterFound = false
        if (depth > 50) {
            downParseListener.onParsed(null)
            return
        }
        val parsedTask: ParsedTask =
            ParsedTask(full, referer, query, downParseListener)
        Background.run(context, parsedTask)
    }

    /**
     * Resolves `uri` (a variant playlist, or the first entry of `segments`) against
     * `playlistUrl` by probing candidate base urls. With segments, the listener gets the whole
     * list made absolute; without, the variant playlist is parsed next via [.k].
     */
    fun parseSegments(
        segments: ArrayList<String?>?,
        playlistUrl: String?,
        referer: String?,
        query: String?,
        uri: String?,
        listener: DownParseListener
    ) {
        depth++
        if (depth > 50 || uri.isNullOrEmpty()) {
            listener.onParsed(null)
            return
        }
        try {
            val withQuery: Boolean = needsQuery(uri, query)
            if (URLUtil.isNetworkUrl(uri)) {
                if (withQuery) {
                    val full: String? = joinUrl(uri, null, query, true)
                    if (UrlUtil.isImageUrl(context, full, referer)) {
                        if (segments != null) {
                            listener.onParsed(absoluteUrls(null, query, segments, true))
                        } else {
                            parseMaster(full, referer, query, SegmentsParsed(listener))
                        }
                        return
                    }
                }
                if (segments != null) {
                    listener.onParsed(segments)
                } else {
                    parseMaster(uri, referer, null, MasterParsed(listener))
                }
                return
            }
            val base = findBase(playlistUrl, uri, referer, query)
            if (base == null) {
                listener.onParsed(null)
                return
            }
            val useQuery = lastWithQuery
            if (segments != null) {
                listener.onParsed(absoluteUrls(base, if (useQuery) query else null, segments, useQuery))
            } else {
                parseMaster(
                    joinUrl(uri, base, query, useQuery),
                    referer,
                    if (useQuery) query else null,
                    MediaParsed(listener)
                )
            }
        } catch (_: Exception) {
            listener.onParsed(null)
        } catch (_: OutOfMemoryError) {
            listener.onParsed(null)
        } catch (_: StackOverflowError) {
            listener.onParsed(null)
        }
    }

    fun release() {
        context = null
        encKeys = null
        segmentList = null
    }

    companion object {
        @JvmStatic
        fun filterItems(list: MutableList<EncItem?>?, lastWithQuery: Boolean, base: String, query: String): MutableList<EncItem?>? {
            var base = base
            if (list == null) {
                return null
            }
            val baseEmpty = base.isNullOrEmpty()
            val it = list.iterator()
            while (it.hasNext()) {
                val encItem = it.next() ?: continue
                val keyUri = encItem.keyUri
                if (!keyUri.isNullOrEmpty()) {
                    val sb = StringBuilder()
                    if (!baseEmpty && !keyUri.startsWith(base)) {
                        base = trimSlash(keyUri, base) ?: base
                        sb.append(base)
                    }
                    sb.append(keyUri)
                    if (lastWithQuery && !keyUri.endsWith(query)) {
                        sb.append(query)
                    }
                    encItem.keyUri = sb.toString()
                }
            }
            return list
        }

        @JvmStatic
        fun pathPrefix(urlLength: Int, length: Int, playlistUrl: String?): String? {
            val index = if (playlistUrl != null && length >= 0) (length + 1) else 0
            val slashIndex = if (playlistUrl != null && length >= 0 && index < urlLength) playlistUrl.indexOf('/', index) else 0
            if (playlistUrl != null && length >= 0 && index < urlLength && slashIndex > 0 && slashIndex <= urlLength) {
                return if (slashIndex == urlLength) playlistUrl else playlistUrl.substring(0, slashIndex)
            }
            return null
        }

        @JvmStatic
        fun absoluteUrls(base: String?, query: String?, urls: ArrayList<String?>, useQuery: Boolean): ArrayList<String?> {
            var base = base
            val baseEmpty = base.isNullOrEmpty()
            val lines: ArrayList<String?> = ArrayList()
            for (url in urls) {
                if (url != null) {
                    val sb = StringBuilder()
                    if (!baseEmpty) {
                        base = trimSlash(url, base)
                        sb.append(base)
                    }
                    sb.append(url)
                    if (useQuery) {
                        sb.append(query)
                    }
                    lines.add(sb.toString())
                }
            }
            return lines
        }

        @JvmStatic
        fun joinUrl(uri: String?, base: String?, query: String?, withQuery: Boolean): String? {
            val baseEmpty = base.isNullOrEmpty()
            val sb = StringBuilder()
            if (!baseEmpty) {
                sb.append(trimSlash(uri, base))
            }
            sb.append(uri)
            if (withQuery) {
                sb.append(query)
            }
            return sb.toString()
        }

        @JvmStatic
        fun fileNameOf(line: String?): String? {
            val length = if (line == null) 0 else line.length
            if (line == null || length == 0) {
                return null
            }
            val queryIndex = line.indexOf('?')
            val lastSlash =
                if (queryIndex <= 0 || queryIndex >= length) line.lastIndexOf('/') else line.lastIndexOf(
                    '/',
                    queryIndex
                )
            if (lastSlash <= 0 || lastSlash > length) {
                return null
            }
            return if (lastSlash == length) line else line.substring(0, lastSlash)
        }

        @JvmStatic
        fun commonPrefix(playlistUrl: String?, urlLength: Int, length: Int, origin: String?): String? {
            val prefixEnd = if (origin.isNullOrEmpty() || length <= origin.length || playlistUrl == null || length <= 0) 0 else (length - 1)
            val lastSlash = if (origin.isNullOrEmpty() || length <= origin.length || playlistUrl == null || length <= 0 || prefixEnd > urlLength) 0 else playlistUrl.lastIndexOf('/', prefixEnd)
            if (origin.isNullOrEmpty() || length <= origin.length || playlistUrl == null || length <= 0 || prefixEnd > urlLength || lastSlash <= 0 || lastSlash > urlLength) {
                return null
            }
            if (lastSlash <= origin.length) {
                return origin
            }
            return if (lastSlash == urlLength) playlistUrl else playlistUrl.substring(0, lastSlash)
        }

        @JvmStatic
        fun schemeHost(playlistUrl: String?): String? {
            val length = if (playlistUrl != null) playlistUrl.length else 0
            val schemeIndex = if (playlistUrl != null && length != 0) playlistUrl.indexOf("://") else 0
            val index = if (playlistUrl != null && length != 0 && schemeIndex > 0) (schemeIndex + 3) else 0
            if (playlistUrl != null && length != 0 && schemeIndex > 0 && index <= length) {
                return if (index == length) playlistUrl else playlistUrl.substring(0, index)
            }
            return null
        }

        @JvmStatic
        fun parseItemText(url: String?): M3u8Item? {
            val itemText = UrlExtract.urlFromText(url)
            val parts = itemText?.split("<,>".toRegex())?.dropLastWhile { it.isEmpty() }
            if (parts == null || parts.size != 3) return null
            val newUrl = parts[0]
            val src = parts[1]
            val audioPart = parts[2]
            val audioUrl = if ("isNull" == audioPart) null else audioPart
            val m3u8Item = M3u8Item()
            m3u8Item.url = newUrl
            m3u8Item.src = src
            m3u8Item.audioUrl = audioUrl
            return m3u8Item
        }

        @JvmStatic
        fun queryOf(url: String?): String? {
            val queryIndex = if (!url.isNullOrEmpty()) url.indexOf('?') else 0
            if (!url.isNullOrEmpty() && queryIndex > 0 && queryIndex < url.length) {
                return url.substring(queryIndex)
            }
            return null
        }

        @JvmStatic
        fun trimSlash(keyUri: String?, base: String?): String? {
            if (base.isNullOrEmpty()) {
                return base
            }
            if (base.endsWith("/")) {
                if (!keyUri.isNullOrEmpty() && keyUri.startsWith("/")) {
                    return base.let { s -> s.substring(0, s.length - 1) }
                }
            } else if (keyUri.isNullOrEmpty() || !keyUri.startsWith("/")) {
                return base + "/"
            }
            return base
        }

        private fun stripSlash(uri: String?): String? {
            if (uri != null && uri.startsWith("/")) {
                return uri.substring(1)
            }
            return uri
        }

        /** Whether the query string should be appended to `uri` (it has none of its own).  */
        private fun needsQuery(uri: String?, query: String?): Boolean {
            return !query.isNullOrEmpty() && (uri.isNullOrEmpty() || uri.indexOf('?') == -1)
        }
    }
}
