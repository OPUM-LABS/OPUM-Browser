package ch.opumlabs.opumbrowser.down

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.web.WebProfiles
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

/** Looks at the addresses of the media list: reads playlists, asks for the size of files. */
object StreamProbe {
    /** The list waits this long; what has not answered by then is shown as before, by its name. */
    private const val WAIT_MS = 3_500L
    private const val CONNECT_MS = 3_000
    private const val READ_MS = 3_000
    private const val MAX_ADDRESSES = 30
    private const val MAX_PLAYLIST = 3_000_000

    /** Every address that answered in time. Streams inside a master playlist are looked at too (its length is there). */
    suspend fun look(context: Context, scope: CoroutineScope, addresses: List<String>, page: String?): Map<String, StreamInfo> {
        val found = ConcurrentHashMap<String, StreamInfo>()
        val workers = Dispatchers.IO.limitedParallelism(6)
        val first = addresses.filter { plain(it) != null }.distinct().take(MAX_ADDRESSES)
        // the requests run in [scope]: a slow one must not hold the list back when the time is up
        val jobs = first.map { address ->
            scope.launch(workers) {
                val info = ask(context, address, page) ?: return@launch
                found[address] = info
                val inner = info.variants.firstOrNull()?.url ?: return@launch
                if (first.none { plain(it) == inner }) ask(context, inner, page)?.let { found[inner] = it }
            }
        }
        withTimeoutOrNull(WAIT_MS) { jobs.joinAll() }
        jobs.forEach { it.cancel() }
        return HashMap(found)
    }

    /** The web address of an entry; null for the kinds that need their own reader ("tsfile:", "kakao1:", ...). */
    private fun plain(address: String): String? =
        address.removePrefix("m3fake:").takeIf { (it.startsWith("https://") || it.startsWith("http://")) && !it.contains("<,>") }

    private fun ask(context: Context, address: String, page: String?): StreamInfo? {
        val url = plain(address) ?: return null
        val playlist = address.startsWith("m3fake:") || url.substringBefore('?').contains(".m3u8", true) || url.contains(".m3u8?", true)
        var connection: HttpURLConnection? = null
        return try {
            val open = URL(url).openConnection() as HttpURLConnection
            connection = open
            open.connectTimeout = CONNECT_MS
            open.readTimeout = READ_MS
            open.setRequestProperty("User-Agent", WebData.userAgentPref())
            open.setRequestProperty("Accept", "*/*")
            open.setRequestProperty("Accept-Encoding", if (playlist) "gzip, identity" else "identity")
            if (!page.isNullOrEmpty()) {
                open.setRequestProperty("Referer", page)
                MainApp.from(context)?.hostCacheValue(url)?.takeIf { it.isNotEmpty() }?.let { open.setRequestProperty("Origin", it) }
            }
            // only the cookies of the address' own site
            WebProfiles.cookieManager()?.getCookie(url)?.takeIf { it.isNotEmpty() }?.let { open.setRequestProperty("Cookie", it) }
            if (!playlist) open.setRequestProperty("Range", "bytes=0-0")
            if (open.responseCode !in 200..299) return null
            val type = open.contentType?.lowercase().orEmpty()
            val media = !type.contains("mpegurl") && (type.startsWith("video") || type.startsWith("audio"))
            if (!playlist || media) {
                val total = open.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: open.contentLengthLong
                if (total > 1) StreamInfo(size = total) else null
            } else {
                val stream = if (open.contentEncoding == "gzip") GZIPInputStream(open.inputStream) else open.inputStream
                // the address after redirects: the entries of a playlist are relative to it
                val text = stream.use { text(it) } ?: return null
                StreamInfo.parse(text, open.url.toString()) ?: if (address.startsWith("m3fake:")) StreamInfo(nothing = true) else null
            }
        } catch (_: Exception) {
            null
        } finally {
            connection?.disconnect()
        }
    }

    private fun text(input: InputStream): String? {
        val bytes = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(16_384)
        while (true) {
            val count = input.read(buffer)
            if (count < 0) break
            bytes.write(buffer, 0, count)
            if (bytes.size() > MAX_PLAYLIST) return null
        }
        return bytes.toString("UTF-8")
    }
}
