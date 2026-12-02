package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.UrlHeaders
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import java.io.BufferedReader
import java.io.Closeable
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Collections
import java.util.zip.GZIPInputStream
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

class DownParseList {
    var parsing: Boolean = false
    var hasStreams: Boolean = false
    var fakeM3u8: Boolean = false
    var cancelled: Boolean = false
    var masterFound: Boolean = false

    class SortM3u8 : Comparator<M3u8Item?> {
        override fun compare(first: M3u8Item?, second: M3u8Item?): Int {
            val m3u8Item = first
            val other = second
            if (m3u8Item == null) {
                return if (other == null) 0 else 1
            }
            val index = if (other == null) 0 else m3u8Item.size
            if (other == null || index < other.size) {
                return -1
            }
            return if (index > other.size) 1 else 0
        }
    }

    fun parse(context: Context?, charset: String?, source: String?): ArrayList<M3u8Item?>? {
        var lines: ArrayList<String?>?
        cancelled = false
        try {
            lines = readLines(context, charset, source)
        } catch (_: OutOfMemoryError) {
            lines = null
        }
        if (lines.isNullOrEmpty() || !parsing) {
            return null
        }
        // Video variants (#EXT-X-STREAM-INF followed by a URI line).
        var m3u8Items: ArrayList<M3u8Item?>? = null
        try {
            var line: String? = null
            var usedNames: ArrayList<String?>? = null
            val size = lines.size
            var index = 0
            while (index < size) {
                var rawLine = lines[index]
                index++
                if (!parsing) {
                    break
                }
                if (rawLine.isNullOrEmpty()) {
                    continue
                }
                if (rawLine.startsWith("#")) {
                    line = rawLine
                    continue
                }
                if (line.isNullOrEmpty() || !line.startsWith("#EXT-X-STREAM-INF")) {
                    continue
                }
                var resolution: String? = attrValue(line, "RESOLUTION=")
                if (resolution.isNullOrEmpty()) {
                    resolution = attrValue(line, "QUALITY=")
                    if (resolution.isNullOrEmpty()) {
                        resolution = attrValue(line, "BANDWIDTH=")
                        if (resolution.isNullOrEmpty()) {
                            continue
                        }
                    }
                }
                if (rawLine.startsWith("/")) {
                    rawLine = rawLine.substring(1)
                }
                if (rawLine.isNullOrEmpty()) {
                    continue
                }
                if (Companion.containsUri(m3u8Items, rawLine, false)) {
                    continue
                }
                var uniqueResolution = FileNames.uniqueName(usedNames, resolution)
                if (uniqueResolution.isNullOrEmpty()) {
                    uniqueResolution = resolution
                }
                if (usedNames == null) {
                    usedNames = ArrayList()
                }
                usedNames.add(uniqueResolution)
                val m3u8Item = M3u8Item()
                m3u8Item.src = rawLine
                m3u8Item.label = uniqueResolution
                m3u8Item.size = Companion.resolutionOf(resolution, uniqueResolution)
                m3u8Item.base = attrValue(line, "AUDIO=")
                if (m3u8Items == null) {
                    m3u8Items = ArrayList()
                }
                m3u8Items.add(m3u8Item)
            }
        } catch (e: Exception) {
            AppLog.skipped("DownParseList.parse", e)
        }
        if (m3u8Items.isNullOrEmpty()) {
            return null
        }
        try {
            Collections.sort<M3u8Item?>(m3u8Items, SortM3u8())
        } catch (e: Exception) {
            AppLog.skipped("DownParseList.parse", e)
        }
        if (!parsing) {
            return null
        }
        // Alternate audio renditions (#EXT-X-MEDIA:TYPE=AUDIO,...,URI="...").
        var seenUris: ArrayList<M3u8Item?>? = null
        try {
            val size = lines.size
            var index = 0
            while (index < size) {
                val mediaLine = lines[index]
                index++
                if (!parsing) {
                    break
                }
                if (mediaLine.isNullOrEmpty() || !mediaLine.startsWith("#EXT-X-MEDIA") || !mediaLine.contains(
                        "TYPE=AUDIO"
                    )
                ) {
                    continue
                }
                var mediaUri: String? = attrValue(mediaLine, "URI=")
                if (mediaUri.isNullOrEmpty()) {
                    continue
                }
                if (mediaUri.startsWith("/")) {
                    mediaUri = mediaUri.substring(1)
                }
                if (mediaUri.isNullOrEmpty() || Companion.containsUri(seenUris, mediaUri, true)) {
                    continue
                }
                val m3u8Item = M3u8Item()
                m3u8Item.audioUrl = mediaUri
                m3u8Item.base = attrValue(mediaLine, "GROUP-ID=")
                if (seenUris == null) {
                    seenUris = ArrayList()
                }
                seenUris.add(m3u8Item)
            }
        } catch (e: Exception) {
            AppLog.skipped("DownParseList.parse", e)
        }
        if (!seenUris.isNullOrEmpty()) {
            val first = seenUris[0]
            val audioUrl = if (first != null) first.audioUrl else null
            val sizeNow = m3u8Items.size
            for (i in 0..<sizeNow) {
                val video = m3u8Items[i]
                if (video == null) {
                    continue
                }
                video.audioUrl = audioUrl
                if (video.base.isNullOrEmpty()) {
                    continue
                }
                val size = seenUris.size
                for (index in 0..<size) {
                    val audio = seenUris[index]
                    if (audio != null && video.base == audio.base) {
                        video.audioUrl = audio.audioUrl
                        break
                    }
                }
            }
        }
        return m3u8Items
    }

    /** Downloads a master playlist; returns its non-empty lines, or null if it turns out to be a media playlist.  */
    fun readLines(context: Context?, charset: String?, source: String?): ArrayList<String?>? {
        val conn = StreamUtil.openHttpConnection(0, 0, context, charset, source, true) ?: return null
        var lines: ArrayList<String?>? = null
        var inputStream: InputStream? = null
        var gzip: GZIPInputStream? = null
        var reader: InputStreamReader? = null
        var bufferedReader: BufferedReader? = null
        try {
            conn.doInput = true
            conn.connect()
            if (fakeM3u8 && UrlHeaders.isMediaResponse(conn)) {
                cancelled = true
            } else {
                inputStream = conn.inputStream
                hasStreams = true
                if ("gzip" == conn.contentEncoding) {
                    gzip = GZIPInputStream(inputStream)
                    reader = InputStreamReader(gzip)
                } else {
                    reader = InputStreamReader(inputStream)
                }
                bufferedReader = BufferedReader(reader)
                try {
                    while (true) {
                        val line = bufferedReader.readLine()
                        if (line == null) {
                            break
                        }
                        if (!parsing) {
                            lines = null
                            break
                        }
                        val trimmed = line.trim { it <= ' ' }
                        if (trimmed.isNullOrEmpty()) {
                            continue
                        }
                        if (trimmed.startsWith("#EXTINF")) {
                            lines = null
                            break
                        }
                        if (lines == null) {
                            lines = ArrayList()
                        }
                        lines.add(trimmed)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DownParseList.readLines", e)
                }
            }
        } catch (_: Exception) {
            lines = null
        } catch (_: OutOfMemoryError) {
            AppIntents.restartLater(context)
            lines = null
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

    fun parseUrl(context: Context?, downUrl: String?, source: String?): ArrayList<M3u8Item?>? {
        if (!downUrl.isNullOrEmpty() && downUrl.startsWith("m3fake:")) {
            fakeM3u8 = true
        }
        val listUrl = UrlExtract.urlFromText(downUrl)
        if (!listUrl.isNullOrEmpty()) {
            parsing = true
            hasStreams = false
            masterFound = false
            val parsed = parse(context, listUrl, source)
            if (!cancelled) {
                if (hasStreams || source.isNullOrEmpty()) {
                    return parsed
                }
                if (parsing) {
                    val isApi = MainConst.isApi28
                    val items = parse(context, listUrl, null)
                    if (!cancelled) {
                        masterFound = hasStreams
                        return items
                    }
                }
            }
        }
        return null
    }

    companion object {
        @JvmStatic
        fun resolutionOf(line: String?, key: String): Int {
            if (line.isNullOrEmpty()) {
                return 0
            }
            val pixels = TextFormat.parseIntSafe(line.replace("x", ""))
            if (key.length > line.length) {
                val rest = key.substring(line.length)
                if (!rest.isNullOrEmpty()) {
                    return TextFormat.parseIntSafe(
                        rest.replace(" (", "").replace(")", "").trim { it <= ' ' }) + pixels
                }
            }
            return pixels
        }

        @JvmStatic
        fun attrValue(line: String?, key: String): String? {
            val keyIndex = if (line.isNullOrEmpty()) 0 else line.indexOf(key)
            val length = if (line.isNullOrEmpty() || keyIndex == -1) 0 else (key.length + keyIndex)
            if (line.isNullOrEmpty() || keyIndex == -1 || length >= line.length) {
                return null
            }
            val commaIndex = line.indexOf(',', length)
            return TextFormat.stripQuotes(
                if (commaIndex <= length || commaIndex > line.length) line.substring(
                    length
                ) else line.substring(length, commaIndex)
            )
        }

        private fun containsUri(list: ArrayList<M3u8Item?>?, uri: String, audio: Boolean): Boolean {
            if (list.isNullOrEmpty()) {
                return false
            }
            val size = list.size
            for (index in 0..<size) {
                val item = list[index]
                if (item != null && uri == if (audio) item.audioUrl else item.src) {
                    return true
                }
            }
            return false
        }
    }
}
