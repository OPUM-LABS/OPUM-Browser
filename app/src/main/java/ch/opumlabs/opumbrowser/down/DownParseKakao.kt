package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.UrlExtract
import android.content.Context
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import ch.opumlabs.opumbrowser.main.MainUtil.LoopCancelListener
import java.util.Locale
import ch.opumlabs.opumbrowser.main.UrlUtil

object DownParseKakao {
    @JvmStatic
    fun parseItemText(url: String?): M3u8Item? {
        val urlText = UrlExtract.urlFromText(url)
        val parts = urlText?.split("<,>".toRegex())?.dropLastWhile { it.isEmpty() }
        if (parts == null || parts.size != 5) return null
        val newUrl = parts[0]
        val template = parts[1]
        val src = parts[2]
        var audioTemplate: String? = parts[3]
        val audioPart = parts[4]
        if ("isNull" == audioTemplate) {
            audioTemplate = null
        }
        val audioUrl = if ("isNull" == audioPart) null else audioPart
        val m3u8Item = M3u8Item()
        m3u8Item.url = newUrl
        m3u8Item.template = template
        m3u8Item.src = src
        m3u8Item.audioTemplate = audioTemplate
        m3u8Item.audioUrl = audioUrl
        return m3u8Item
    }

    /**
     * Segment urls of a Kakao DASH stream: the init segment (`init`) followed by the media
     * template (`media`, numbered) from the first to the last existing segment, all relative
     * to the manifest's folder and carrying the manifest's query string.
     */
    @JvmStatic
    fun segmentUrls(
        context: Context?, manifest: String?, referer: String?, init: String?, media: String?,
        item: DownItem?, cancel: LoopCancelListener?
    ): ArrayList<String?>? {
        val mpd = if ((item == null && cancel == null) || manifest.isNullOrEmpty() || init.isNullOrEmpty() || media.isNullOrEmpty()) 0 else manifest.indexOf(".mpd")
        val slash = if ((item == null && cancel == null) || manifest.isNullOrEmpty() || init.isNullOrEmpty() || media.isNullOrEmpty() || mpd <= 0) 0 else manifest.lastIndexOf(
                '/',
                mpd - 1
            )
        if ((item == null && cancel == null) || manifest.isNullOrEmpty() || init.isNullOrEmpty() || media.isNullOrEmpty() || mpd <= 0 || slash == -1) {
            return null
        }
        val base = manifest.substring(0, slash + 1)
        var query: String? = null
        val afterMpd = mpd + 4
        val q = if (afterMpd < manifest.length) manifest.lastIndexOf('?', afterMpd) else 0
        if (afterMpd < manifest.length && q != -1) {
            query = manifest.substring(q)
        }
        var first = -1
        run {
            var probe = 0
            while (probe < 10 && !DownParseKakao.isCancelled(item, cancel)) {
                if (DownParseKakao.segmentExists(context, probe, base, media, query, referer)) {
                    first = probe
                    break
                }
                probe++
            }
        }
        if (first == -1) {
            return null
        }
        var last = DownParseKakao.knownLast(context, base, media, query, referer, item, cancel)
        if (last == -1 && !isCancelled(item, cancel)) {
            var guess: Int = 0
            if (DownParseKakao.segmentExists(context, 100, base, media, query, referer)) {
                guess =
                    DownParseKakao.probeSegments(context, 100, 50, base, media, query, referer, item, cancel)
            } else {
                guess = -1
                var probe = 50
                while (probe > -1 && !isCancelled(item, cancel)) {
                    if (DownParseKakao.segmentExists(context, probe, base, media, query, referer)) {
                        guess = probe
                        break
                    }
                    probe -= 50
                }
            }
            last = if (guess == -1) first else guess
            for (step in intArrayOf(20, 10, 5, 2, 1)) {
                last = DownParseKakao.probeSegments(
                    context,
                    last,
                    step,
                    base,
                    media,
                    query,
                    referer,
                    item,
                    cancel
                )
            }
        }
        val list: ArrayList<String?> = ArrayList()
        list.add(base + init + (if (query.isNullOrEmpty()) "" else query))
        for (probe in first..last) {
            if (!isCancelled(item, cancel)) {
                list.add(DownParseKakao.segmentUrl(probe, base, media, query))
            }
        }
        return list
    }

    /** item.w - 1 when the playlist's segment count is confirmed (that segment exists, the next doesn't).  */
    private fun knownLast(
        context: Context?, base: String, media: String, query: String?, referer: String?,
        item: DownItem?, cancel: LoopCancelListener?
    ): Int {
        if (item == null || item.audioStart <= 1 || isCancelled(item, cancel)) {
            return -1
        }
        val last = item.audioStart - 1
        if (segmentExists(context, last, base, media, query, referer) && !isCancelled(item, cancel) && !segmentExists(
                context,
                item.audioStart,
                base,
                media,
                query,
                referer
            )
        ) {
            return last
        }
        return -1
    }

    @JvmStatic
    fun probeSegments(
        context: Context?,
        last: Int,
        step: Int,
        base: String,
        media: String,
        query: String?,
        referer: String?,
        downItem: DownItem?,
        loopCancelListener: LoopCancelListener?
    ): Int {
        var context = context
        var last = last
        var base = base
        var media = media
        var query = query
        var referer = referer
        var index = last + step
        while (index < 100000) {
            if (!isCancelled(downItem, loopCancelListener)) {
                if (!segmentExists(context, index, base, media, query, referer)) {
                    break
                }
                last = index
                index += step
            } else {
                return -1
            }
        }
        return last
    }

    @JvmStatic
    fun segmentUrl(last: Int, prefix: String, format: String, suffix: String?): String {
        val sb = StringBuilder(prefix)
        sb.append(String.format(Locale.US, format, last))
        if (!suffix.isNullOrEmpty()) {
            sb.append(suffix)
        }
        return sb.toString()
    }

    @JvmStatic
    fun isCancelled(downItem: DownItem?, loopCancelListener: LoopCancelListener?): Boolean {
        if (downItem != null) {
            return downItem.status == DownStatus.CANCELLED
        }
        return loopCancelListener != null && loopCancelListener.isCancelled
    }

    @JvmStatic
    fun segmentExists(
        context: Context?,
        last: Int,
        base: String,
        media: String,
        query: String?,
        referer: String?
    ): Boolean {
        return UrlUtil.isImageUrl(context, segmentUrl(last, base, media, query), referer)
    }
}
