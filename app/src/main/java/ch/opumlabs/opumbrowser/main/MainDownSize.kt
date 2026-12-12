package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.dialog.DialogDownSize.DownSizeListener
import ch.opumlabs.opumbrowser.main.MainUtil.LoopCancelListener
import java.util.ArrayList
import android.content.Context
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.down.DownParseDzen
import ch.opumlabs.opumbrowser.down.DownParseDzen.segmentUrls
import ch.opumlabs.opumbrowser.down.DownParseKakao
import ch.opumlabs.opumbrowser.down.DownHls
import ch.opumlabs.opumbrowser.down.DownParseKakao.parseItemText
import ch.opumlabs.opumbrowser.down.DownParseKakao.segmentUrls
import ch.opumlabs.opumbrowser.down.DownParseM3u8
import ch.opumlabs.opumbrowser.down.DownParseM3u8.Companion.parseItemText
import ch.opumlabs.opumbrowser.down.DownParseM3u8.Companion.queryOf
import ch.opumlabs.opumbrowser.down.DownParseM3u8.DownParseListener
import ch.opumlabs.opumbrowser.down.DownParseReddit
import ch.opumlabs.opumbrowser.down.DownParseReddit.parseRedditItem
import ch.opumlabs.opumbrowser.down.DownParseTsfile.findSegments
import ch.opumlabs.opumbrowser.down.DownParseVimeo.vimeoItem
import ch.opumlabs.opumbrowser.down.DownParseVimeo.vimeoSegments
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import java.net.HttpURLConnection

class MainDownSize {
    var appContext: Context? = null
    var running: Boolean = false
    var connection: HttpURLConnection? = null

    internal inner class SizeForwarder(downSizeListener: DownSizeListener) : DownSizeListener {
        val downSizeListener: DownSizeListener

        init {
            this.downSizeListener = downSizeListener
        }

        override fun onSize(size: Long) {
            downSizeListener.onSize(size)
        }
    }

    private fun disconnectTask(): Runnable {
        return Runnable {
            connection?.let { httpURLConnection ->
                httpURLConnection.disconnect()
                connection = null
            }
        }
    }

    internal inner class ReleaseStep(
        mainDownSize: MainDownSize,
        val downParseM3u8: DownParseM3u8,
        val downItem: DownItem, downSizeListener: DownSizeListener
    ) : DownParseListener {
        val downSizeListener: DownSizeListener
        val mainDownSize: MainDownSize

        init {
            this.downSizeListener = downSizeListener
            this.mainDownSize = mainDownSize
        }

        override fun onParsed(list: MutableList<String?>?) {
            val downSizeListener: DownSizeListener = this.downSizeListener
            val mainDownSize = this.mainDownSize
            val downParseM3u = downParseM3u8
            val downItem = this.downItem
            if ((!list.isNullOrEmpty()) || !downParseM3u.fakeM3u8) {
                if (downParseM3u.masterFound) {
                    val isApi = MainConst.isApi28
                    downItem.referer = null
                }
                downParseM3u.release()
                mainDownSize.m3u8Size(downItem, null, list, downSizeListener)
                return
            }
            downParseM3u.release()
            val urlText = UrlExtract.urlFromText(downItem.url)
            downItem.url = urlText
            downItem.urlType = 0
            (downSizeListener as SizeForwarder).onSize(mainDownSize.headSize(urlText, downItem.referer))
        }
    }

    internal inner class MasterSizeStep(
        mainDownSize: MainDownSize,
        val downParseM3u8: DownParseM3u8,
        val downItem: DownItem,
        val m3u8Item: M3u8Item?, downSizeListener: DownSizeListener
    ) : DownParseListener {
        val downSizeListener: DownSizeListener
        val mainDownSize: MainDownSize

        init {
            this.downSizeListener = downSizeListener
            this.mainDownSize = mainDownSize
        }

        override fun onParsed(list: MutableList<String?>?) {
            val downParseM3u = downParseM3u8
            val masterFound = downParseM3u.masterFound
            val downItem = this.downItem
            if (masterFound) {
                val isApi = MainConst.isApi28
                downItem.referer = null
            }
            downParseM3u.release()
            mainDownSize.m3u8Size(downItem, m3u8Item, list, downSizeListener)
        }
    }

    internal inner class StopWhenIdle : LoopCancelListener {
        override val isCancelled: Boolean
            get() = !this@MainDownSize.running
    }

    internal inner class SegmentsSizeStep(
        mainDownSize: MainDownSize,
        val parser: DownParseM3u8,
        val downItem: DownItem,
        val items: MutableList<String?>?, downSizeListener: DownSizeListener
    ) : DownParseListener {
        val downSizeListener: DownSizeListener
        val mainDownSize: MainDownSize

        init {
            this.downSizeListener = downSizeListener
            this.mainDownSize = mainDownSize
        }

        override fun onParsed(list: MutableList<String?>?) {
            parser.release()
            mainDownSize.segmentsSize(downItem, items, list, downSizeListener)
        }
    }

    fun start(context: Context?, downUrl: String?, referer: String?, downSizeListener: DownSizeListener) {
        if (downUrl.isNullOrEmpty()) {
            downSizeListener.onSize(0L)
            return
        }
        appContext = context
        running = true
        val item = DownItem()
        item.url = downUrl
        item.referer = referer
        val type: Int = MainDownSvc.urlType(downUrl)
        item.urlType = type
        if (type == 0) {
            downSizeListener.onSize(headSize(item.url, item.referer))
            return
        }
        if (type == 15) {
            // Separate video and audio streams: the size is the sum of both.
            var total: Long = 0
            if (!item.url.isNullOrEmpty() && running) {
                val video = headSize(UrlExtract.urlFromText(item.url), item.referer)
                if (running) {
                    val sum = headSize(UrlUtil.mixUrlOf(item.url), item.referer) + video
                    if (running) {
                        total = sum
                    }
                }
            }
            downSizeListener.onSize(total)
            return
        }
        if (type == 14 || type == 13) {
            downSizeListener.onSize(0L)
            return
        }
        val listener: SizeForwarder = SizeForwarder(downSizeListener)
        if (item.url.isNullOrEmpty()) {
            listener.onSize(0L)
            return
        }
        if (type == 1) {
            val url = UrlExtract.urlFromText(item.url)
            val base = DownParseM3u8.queryOf(url)
            val parser = DownParseM3u8(appContext)
            parser.fakeM3u8 = item.url?.startsWith("m3fake:") == true
            parser.parseMaster(url, item.referer, base, ReleaseStep(this, parser, item, listener))
            return
        }
        if (type == 2) {
            val m3u8 = DownParseM3u8.parseItemText(item.url)
            if (m3u8 == null) {
                m3u8Size(item, null, null, listener)
                return
            }
            val base = DownParseM3u8.queryOf(m3u8.url)
            val parser = DownParseM3u8(appContext)
            parser.parseSegments(
                null,
                m3u8.url,
                item.referer,
                base,
                m3u8.src,
                MasterSizeStep(this, parser, item, m3u8, listener)
            )
            return
        }
        var m3u8: M3u8Item? = null
        var list: MutableList<String?>? = null
        if (type == 4) {
            m3u8 = DownParseReddit.parseRedditItem(item.url)
            if (m3u8 != null) {
                list = DownParseReddit.redditSegments(m3u8.src)
            }
        } else if (type == 6) {
            m3u8 = DownParseKakao.parseItemText(item.url)
            if (m3u8 != null) {
                list =
                    DownParseKakao.segmentUrls(appContext, m3u8.url, item.referer, m3u8.template, m3u8.src, null, StopWhenIdle())
            }
        } else if (type == 8) {
            m3u8 = DownParseDzen.parseItemText(item.url)
            if (m3u8 != null) {
                list = (DownParseDzen.segmentUrls(
                    appContext,
                    m3u8.url,
                    item.referer,
                    m3u8.template,
                    m3u8.src,
                    null,
                    StopWhenIdle()
                ))
            }
        } else if (type == 10) {
            m3u8 = vimeoItem(appContext, item.url, item.referer)
            if (m3u8 != null) {
                list = vimeoSegments(m3u8.vimeoJson, m3u8.base, m3u8.src, false)
            }
        } else if (type == 11) {
            list = findSegments(appContext, item.url, item.referer, null, false, StopWhenIdle())
        } else if (type == 12) {
            list = findSegments(appContext, item.url, item.referer, null, true, StopWhenIdle())
        }
        m3u8Size(item, m3u8, list, listener)
    }

    fun headSize(url: String?, referer: String?): Long {
        if (url.isNullOrEmpty() || !running) return 0L
        val asked = askSize(url, referer, true)
        // some servers refuse or leave out the size when only asked for the head
        return if (asked > 0 || !running) asked else askSize(url, referer, false)
    }

    /** The size the server names: for the head alone ([head]), or with the first byte of the file. */
    private fun askSize(url: String, referer: String?, head: Boolean): Long {
        val conn = StreamUtil.openHeadConnection(appContext, url, referer, 0, 0, false, WebData.userAgentPref(), head) ?: return 0L
        connection = conn
        var size = 0L
        try {
            conn.doInput = true
            if (!head) conn.setRequestProperty("Range", "bytes=0-0")
            conn.connect()
            // An HTML page is not the file itself.
            if (conn.responseCode in 200..299 && conn.contentType?.startsWith("text/html") != true) {
                size = conn.getHeaderField("Content-Range")?.substringAfterLast('/')?.toLongOrNull() ?: conn.contentLengthLong
            }
        } catch (_: Exception) {
            size = 0
        }
        conn.disconnect()
        connection = null
        return if (running) size.coerceAtLeast(0) else 0L
    }

    fun m3u8Size(
        downItem: DownItem?,
        m3u8Item: M3u8Item?,
        list: MutableList<String?>?,
        downSizeListener: DownSizeListener
    ) {
        if (downItem == null) {
            return
        }
        if (downItem.url.isNullOrEmpty()) {
            (downSizeListener as SizeForwarder).onSize(0L)
            return
        }
        if ((if (list != null) list.size else 0) == 0) {
            (downSizeListener as SizeForwarder).onSize(0L)
            return
        }
        if (!running) {
            (downSizeListener as SizeForwarder).onSize(0L)
            return
        }
        val urlType = downItem.urlType
        var segments: ArrayList<String?>? = null
        if (urlType == 2) {
            if (m3u8Item != null && !m3u8Item.audioUrl.isNullOrEmpty()) {
                val query = DownParseM3u8.queryOf(m3u8Item.url)
                val downParseM3u = DownParseM3u8(appContext)
                downParseM3u.parseSegments(
                    null,
                    m3u8Item.url,
                    downItem.referer,
                    query,
                    m3u8Item.audioUrl,
                    SegmentsSizeStep(
                        this,
                        downParseM3u,
                        downItem,
                        list,
                        downSizeListener
                    )
                )
                return
            }
        } else if (urlType == 4) {
            if (m3u8Item != null) {
                segments = DownParseReddit.redditSegments(m3u8Item.audioUrl)
            }
        } else if (urlType == 6) {
            if (m3u8Item != null) {
                segments = (DownParseKakao.segmentUrls(
                    appContext,
                    m3u8Item.url,
                    downItem.referer,
                    m3u8Item.audioTemplate,
                    m3u8Item.audioUrl,
                    downItem,
                    StopWhenIdle()
                ))
            }
        } else if (urlType == 8) {
            if (m3u8Item != null) {
                segments = (DownParseDzen.segmentUrls(
                    appContext,
                    m3u8Item.url,
                    downItem.referer,
                    m3u8Item.audioTemplate,
                    m3u8Item.audioUrl,
                    downItem,
                    StopWhenIdle()
                ))
            }
        } else if (urlType == 10 && m3u8Item != null) {
            segments = vimeoSegments(m3u8Item.vimeoJson, m3u8Item.base, null, true)
        }
        segmentsSize(downItem, list, segments, downSizeListener)
    }

    /**
     * All pieces of a stream together. Pieces cut out of one file name their length (exact); of the others a few spread
     * over the stream are asked for, since quiet and busy scenes differ a lot.
     */
    private fun listSize(list: List<String?>?, referer: String?): Long {
        if (list.isNullOrEmpty()) return 0
        var known = 0L
        val rest = ArrayList<String?>()
        for (piece in list) {
            val length = DownHls.rangeLength(piece)
            if (length > 0) known += length else rest.add(piece)
        }
        if (rest.isEmpty()) return known
        val sizes = samplePlaces(rest.size).map { headSize(rest[it], referer) }.filter { it > 0 }
        return if (!running || sizes.isEmpty()) 0 else known + sizes.sum() / sizes.size * rest.size
    }

    fun segmentsSize(
        downItem: DownItem,
        list: MutableList<String?>?,
        segments: MutableList<String?>?,
        downSizeListener: DownSizeListener
    ) {
        if (downItem.url.isNullOrEmpty()) {
            (downSizeListener as SizeForwarder).onSize(0L)
            return
        }
        val size = if (list != null) list.size else 0
        if (size == 0) {
            (downSizeListener as SizeForwarder).onSize(0L)
            return
        }
        if (!running) {
            (downSizeListener as SizeForwarder).onSize(0L)
            return
        }
        var estimatedSize = listSize(list, downItem.referer)
        if (estimatedSize > 0 && !segments.isNullOrEmpty()) estimatedSize += listSize(segments, downItem.referer)
        if (running) {
            (downSizeListener as SizeForwarder).onSize(estimatedSize)
        } else {
            (downSizeListener as SizeForwarder).onSize(0L)
        }
    }

    fun stop() {
        val context = appContext
        appContext = null
        running = false
        if (connection == null) {
            return
        }
        Background.run(context, disconnectTask())
    }

    companion object {
        /** Up to four places spread evenly over [count] pieces (not the first and last, which are often short). */
        internal fun samplePlaces(count: Int): List<Int> {
            val places = minOf(count, 4)
            return (0 until places).map { (2 * it + 1) * count / (2 * places) }
        }
    }
}
