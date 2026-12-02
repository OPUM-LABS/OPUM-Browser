package ch.opumlabs.opumbrowser.down

import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.down.DownParseList.SortM3u8
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import ch.opumlabs.opumbrowser.main.MainUtil.LoopCancelListener
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import org.jsoup.select.Elements
import java.util.Collections
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat

object DownParseDzen {

    @JvmStatic
    fun parsePage(context: Context?, downUrl: String?): ArrayList<M3u8Item?>? {
        var document: Document?
        var last: Int = 0
        var segment: Int = 0
        val urlText = UrlExtract.urlFromText(downUrl)
        if (!urlText.isNullOrEmpty()) {
            try {
                document = Jsoup.connect(urlText).parser(Parser.xmlParser()).get()
            } catch (_: Exception) {
                document = null
            } catch (_: LinkageError) {
                document = null
            } catch (_: OutOfMemoryError) {
                AppIntents.restartLater(context)
                document = null
            }
            if (document != null) {
                try {
                    val elementsByTag = document.getElementsByTag("BaseURL")
                    if (elementsByTag.isNotEmpty()) {
                        var start = 0
                        val element = elementsByTag[0]
                        val baseUrl = element.text()
                        val elementsSelect: Elements? = if (!baseUrl.isNullOrEmpty()) document.select("[mimeType*='video']") else null
                        if (!baseUrl.isNullOrEmpty() && elementsSelect != null && elementsSelect.isNotEmpty()) {
                            val items: ArrayList<M3u8Item?> = ArrayList()
                            var size = elementsSelect.size
                            var index = 0
                            while (index < size) {
                                val adaptation = elementsSelect[index] as Element?
                                index++
                                val representations: Elements? = if (adaptation != null) adaptation.children() else null
                                if (adaptation != null && representations != null && representations.isNotEmpty()) {
                                    val repCount = representations.size
                                    var repIndex = start
                                    while (repIndex < repCount) {
                                        val representation = representations[repIndex] as Element?
                                        repIndex++
                                        if (representation != null) {
                                            try {
                                                var elementsChildren = representation.children()
                                                if (elementsChildren.isNotEmpty()) {
                                                    val videoId = representation.attr("id")
                                                    if (!videoId.isNullOrEmpty()) {
                                                        val widthText = representation.attr("width")
                                                        if (widthText.isNullOrEmpty()) {
                                                        } else {
                                                            val count = size
                                                            val heightText =
                                                                representation.attr("height")
                                                            if (heightText.isNullOrEmpty()) {
                                                                size = count
                                                            } else {
                                                                val segmentCount =
                                                                    elementsChildren.size
                                                                var template: String? = null
                                                                var src: String? = null
                                                                val segmentPos = index
                                                                var segmentIndex = 0
                                                                while (segmentIndex < segmentCount) {
                                                                    val rawSegment: Any? =
                                                                        elementsChildren[segmentIndex]
                                                                    val next = segmentIndex + 1
                                                                    val segments =
                                                                        elementsChildren
                                                                    val segmentNode =
                                                                        rawSegment as Element?
                                                                    if (segmentNode == null) {
                                                                        segment = next
                                                                    } else {
                                                                        segment = next
                                                                        val initTemplate =
                                                                            segmentNode.attr("initialization")
                                                                        if (!initTemplate.isNullOrEmpty()
                                                                        ) {
                                                                            val initUrl =
                                                                                initTemplate.replace(
                                                                                    "\$RepresentationID$",
                                                                                    videoId
                                                                                )
                                                                            if (!initUrl.isNullOrEmpty()
                                                                            ) {
                                                                                val mediaTemplate =
                                                                                    segmentNode.attr(
                                                                                        "media"
                                                                                    )
                                                                                if (!mediaTemplate.isNullOrEmpty()
                                                                                ) {
                                                                                    val mediaUrl =
                                                                                        mediaTemplate.replace(
                                                                                            "\$RepresentationID$",
                                                                                            videoId
                                                                                        )
                                                                                    if (!mediaUrl.isNullOrEmpty()
                                                                                    ) {
                                                                                        src =
                                                                                            mediaUrl
                                                                                        template =
                                                                                            initUrl
                                                                                    }
                                                                                }
                                                                            }
                                                                        }
                                                                    }
                                                                    segmentIndex = segment
                                                                    elementsChildren =
                                                                        segments
                                                                }
                                                                if (!template.isNullOrEmpty() && !src.isNullOrEmpty()
                                                                ) {
                                                                    val videoWidth =
                                                                        TextFormat.parseIntSafe(widthText)
                                                                    val videoHeight =
                                                                        TextFormat.parseIntSafe(heightText)
                                                                    val m3u8Item = M3u8Item()
                                                                    m3u8Item.url = baseUrl
                                                                    m3u8Item.template = template
                                                                    m3u8Item.src = src
                                                                    m3u8Item.label =
                                                                        widthText + "x" + heightText
                                                                    m3u8Item.size = videoWidth * videoHeight
                                                                    items.add(m3u8Item)
                                                                }
                                                                size = count
                                                                index = segmentPos
                                                            }
                                                        }
                                                    }
                                                    start = 0
                                                }
                                            } catch (_: Exception) {
                                                return null
                                            }
                                        }
                                    }
                                }
                            }
                            if (items.isEmpty()) {
                                return null
                            }
                            try {
                                Collections.sort<M3u8Item?>(items, SortM3u8())
                            } catch (e: Exception) {
                                AppLog.skipped("DownParseDzen.parsePage", e)
                            }
                            // audio: the last representation segment with both an init and a media template
                            var audioTemplate: String? = null
                            var audioUrl: String? = null
                            for (audioSet in document.select("[mimeType*='audio']")) {
                                for (audioRep in audioSet.children()) {
                                    val audioId = audioRep.attr("id")
                                    if (audioId.isNullOrEmpty()) continue
                                    for (audioSegment in audioRep.children()) {
                                        val initTemplate = audioSegment.attr("initialization")
                                        val mediaTemplate = audioSegment.attr("media")
                                        if (initTemplate.isNotEmpty() && mediaTemplate.isNotEmpty()) {
                                            audioTemplate = initTemplate.replace("\$RepresentationID$", audioId)
                                            audioUrl = mediaTemplate.replace("\$RepresentationID$", audioId)
                                        }
                                    }
                                }
                            }
                            if (!audioTemplate.isNullOrEmpty() && !audioUrl.isNullOrEmpty()) {
                                for (item in items) {
                                    item?.audioTemplate = audioTemplate
                                    item?.audioUrl = audioUrl
                                }
                            }
                            return items
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DownParseDzen.parsePage", e)
                }
            }
        }
        return null
    }

    @JvmStatic
    fun parseItemText(url: String?): M3u8Item? {
        val itemText = UrlExtract.urlFromText(url)
        val parts = itemText?.split("<,>".toRegex())?.dropLastWhile { it.isEmpty() }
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
     * Segment urls of a Dzen DASH stream: `base + init`, then `base + media` with
     * "$Number$" replaced from the first to the last existing segment.
     */
    @JvmStatic
    fun segmentUrls(
        context: Context?, base: String?, referer: String?, init: String?, media: String?,
        item: DownItem?, cancel: LoopCancelListener?
    ): ArrayList<String?>? {
        if ((item == null && cancel == null) || base.isNullOrEmpty() || init.isNullOrEmpty() || media.isNullOrEmpty()
        ) {
            return null
        }
        var first = -1
        run {
            var probe = 0
            while (probe < 10 && !DownParseDzen.isCancelled(item, cancel)) {
                if (DownParseDzen.segmentExists(context, probe, base, media, referer)) {
                    first = probe
                    break
                }
                probe++
            }
        }
        if (first == -1) {
            return null
        }
        var last = -1
        if (item != null && item.audioStart > 1 && !isCancelled(item, cancel)) {
            val candidate = item.audioStart - 1
            if (DownParseDzen.segmentExists(context, candidate, base, media, referer) && !isCancelled(
                    item,
                    cancel
                ) && !DownParseDzen.segmentExists(context, item.audioStart, base, media, referer)
            ) {
                last = candidate
            }
        }
        if (last == -1) {
            var guess = -1
            if (!isCancelled(item, cancel)) {
                if (DownParseDzen.segmentExists(context, 100, base, media, referer)) {
                    guess = DownParseDzen.probeSegments(context, 100, 50, base, media, referer, item, cancel)
                } else {
                    var probe = 50
                    while (probe > -1 && !isCancelled(item, cancel)) {
                        if (DownParseDzen.segmentExists(context, probe, base, media, referer)) {
                            guess = probe
                            break
                        }
                        probe -= 50
                    }
                }
            }
            last = if (guess == -1) first else guess
            for (step in intArrayOf(20, 10, 5, 2, 1)) {
                last = DownParseDzen.probeSegments(context, last, step, base, media, referer, item, cancel)
            }
        }
        val list: ArrayList<String?> = ArrayList()
        list.add(base + init)
        for (probe in first..last) {
            if (isCancelled(item, cancel)) {
                return null
            }
            list.add(base + media.replace("\$Number$", probe.toString()))
        }
        return list
    }

    @JvmStatic
    fun probeSegments(
        context: Context?,
        last: Int,
        step: Int,
        base: String?,
        media: String,
        referer: String?,
        downItem: DownItem?,
        loopCancelListener: LoopCancelListener?
    ): Int {
        var last = last
        var segment: Int = 0
        do {
            segment = last
            last += step
            if (last >= 100000) {
                break
            }
            if (isCancelled(downItem, loopCancelListener)) {
                return -1
            }
        } while (segmentExists(context, last, base, media, referer))
        return segment
    }

    @JvmStatic
    fun isCancelled(downItem: DownItem?, loopCancelListener: LoopCancelListener?): Boolean {
        if (downItem != null) {
            return downItem.status == DownStatus.CANCELLED
        }
        return loopCancelListener != null && loopCancelListener.isCancelled
    }

    @JvmStatic
    fun segmentExists(context: Context?, segment: Int, base: String?, media: String, referer: String?): Boolean {
        val sb = StringBuilder().append(base)
        sb.append(media.replace("\$Number$", segment.toString()))
        return UrlUtil.isImageUrl(context, sb.toString(), referer)
    }
}
