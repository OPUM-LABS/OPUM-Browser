package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import java.util.ArrayList
import android.content.Context
import android.webkit.URLUtil
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.down.DownParseDzen
import ch.opumlabs.opumbrowser.down.DownParseList.SortM3u8
import ch.opumlabs.opumbrowser.down.DownParseVimeo.loadConfig
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.M3u8Item
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.UrlUtil.urlDecode
import ch.opumlabs.opumbrowser.main.ColorUtil.parseColorSafe
import ch.opumlabs.opumbrowser.main.UrlUtil.absoluteUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.main.UrlExtract.urlFromText
import ch.opumlabs.opumbrowser.main.MainUtil.faceUrl
import ch.opumlabs.opumbrowser.main.WebData.defaultUserAgent
import ch.opumlabs.opumbrowser.main.AppIntents.restartLater
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.WebData

/**
 * Background lookup of a video source's downloadable variants for [DialogDownUrl].
 */
internal class DownUrlVariants(private val dialog: DialogDownUrl) : Runnable {
    /**
     * Background lookup of the downloadable variants of a video source, by source type
     * ([.n1]): HLS playlists, Embedly/Reddit embeds (DASH), DASH manifests, Dzen and Vimeo.
     * Fills [.A1] (or uses the page's face items [.B1]), builds the dialog list
     * [.G1] and posts [PickItemTask] to show it.
     */
    override fun run() {
        if (!dialog.nodesBuilt) {
            return
        }
        if (dialog.loadState == 2) {
            // Page url: look for a playlist url in the page source.
            val pageUrl = dialog.downUrl
            val referer = dialog.referer
            if (pageUrl != null && referer != null) try {
                val page = Jsoup.connect(pageUrl).referrer(referer).userAgent(WebData.defaultUserAgent(dialog.appCtx)).get()
                val found: String? = DialogDownUrl.m3u8Base(page.html())
                if (URLUtil.isNetworkUrl(found)) {
                    dialog.downType = 1
                    dialog.downUrl = found
                    dialog.parseM3u8List()
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogDownUrl.errorReportClick", e)
            } catch (_: LinkageError) {
            } catch (e: OutOfMemoryError) {
                AppLog.skipped("DialogDownUrl.errorReportClick", e)
            }
        } else if (dialog.downType == 1) {
            dialog.parseM3u8List()
        } else if (dialog.downType == 3) {
            dialog.m3u8Items = embedVariants(dialog, dialog.downUrl)
        } else if (dialog.downType == 5) {
            dialog.m3u8Items = dashTemplateVariants(dialog.appCtx, urlFromText(dialog.downUrl))
        } else if (dialog.downType == 7) {
            dialog.m3u8Items = DownParseDzen.parsePage(dialog.appCtx, dialog.downUrl)
        } else if (dialog.downType == 9) {
            dialog.m3u8Items = vimeoVariants(loadConfig(dialog.appCtx, dialog.downUrl, dialog.referer))
        }
        val rows = ArrayList<DownListItem?>()
        dialog.downItemList = rows
        val listener = dialog.urlListener ?: return
        val web = listener.currentWeb()
        val done: MutableList<String?>? = web?.media?.downloaded
        val failed: MutableList<String?>? = web?.media?.downFail
        val downType = dialog.downType
        if (downType == 1 || downType == 3 || downType == 5 || downType == 7 || downType == 9) {
            val m3u8Items = dialog.m3u8Items
            if (m3u8Items != null) {
                for (index in m3u8Items.indices) {
                    val item = m3u8Items[index] ?: continue
                    val row = DownListItem(index, item.label, "MP4")
                    markState(row, DialogDownUrl.joinUrl(dialog.downUrl, item.label), done, failed)
                    rows.add(row)
                }
            }
        } else if (dialog.faceItems != null) {
            val faceItems = dialog.faceItems ?: return
            for (index in faceItems.indices) {
                val face = faceItems[index] ?: continue
                val label = face.label
                val faceUrl = face.url
                val streamed = ("HD" == label || "SD" == label) && !faceUrl.isNullOrEmpty() && !faceUrl.startsWith("http")
                val row = DownListItem(index, label, if (streamed) "HDSD" else "MP4")
                row.isHidden = face.isHidden
                markState(row, DialogDownUrl.joinUrl(dialog.downUrl, label), done, failed)
                rows.add(row)
            }
        }
        if (dialog.nodesBuilt) {
            dialog.loadCover.post { dialog.pickItemTask() }
        }
    }

    /** Marks a row as failed (2) or already downloaded (1).  */
    private fun markState(
        row: DownListItem?,
        key: String?,
        done: MutableList<String?>?,
        failed: MutableList<String?>?
    ) {
        if (row == null) {
            return
        }
        if (failed != null && failed.contains(key)) {
            row.checkState = 2
        } else if (done != null && done.contains(key)) {
            row.checkState = 1
        }
    }

    /** Embedly (direct video src) and Reddit (DASH manifest) embeds. Marks YouTube embeds.  */
    private fun embedVariants(dialogDownUrl: DialogDownUrl?, url: String?): ArrayList<M3u8Item?>? {
        if (url.isNullOrEmpty()) {
            return null
        }
        if (url.startsWith("https://cdn.embedly.com/widgets/media.html")) {
            val src = embedlyVideoSrc(url)
            if (src.isNullOrEmpty()) {
                return null
            }
            if (src == "youtube.com") {
                dialogDownUrl?.embedLoaded = true
                return null
            }
            val list: ArrayList<M3u8Item?> = ArrayList()
            val item = M3u8Item()
            item.src = src
            list.add(item)
            return list
        }
        var manifest = url
        if (url.startsWith("https://www.redditmedia.com/mediaembed/")) {
            manifest = redditManifest(url)
            if (manifest.isNullOrEmpty()) {
                return null
            }
            if (manifest == "youtube.com") {
                dialogDownUrl?.embedLoaded = true
                return null
            }
        }
        return dashBaseUrlVariants(dialogDownUrl?.appCtx, manifest)
    }

    /** First usable <video src> of the page embedded by an Embedly widget, or "youtube.com". </video> */
    private fun embedlyVideoSrc(widgetUrl: String?): String? {
        val query = urlDecode(widgetUrl)
        if (query.isNullOrEmpty()) {
            return null
        }
        val at = query.indexOf("&url=https")
        val start = at + 10
        if (at == -1 || start >= query.length) {
            return null
        }
        val end = query.indexOf('&', start)
        if (end <= start) {
            return null
        }
        val pageUrl = query.substring(at + 5, end)
        if (pageUrl.isNullOrEmpty()) {
            return null
        }
        val page: Document
        try {
            page = Jsoup.connect(pageUrl).get()
        } catch (_: Exception) {
            return null
        } catch (_: LinkageError) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
        var youtube = false
        try {
            var host: String? = null
            for (video in page.select("video")) {
                var src = video.attr("src")
                if (src.isNullOrEmpty() || src.startsWith("blob:")) {
                    continue
                }
                if (src.contains("youtube.com")) {
                    youtube = true
                    continue
                }
                if (!URLUtil.isNetworkUrl(src)) {
                    if (host == null) {
                        host = hostOf(pageUrl, true)
                    }
                    if (host.isNullOrEmpty()) {
                        continue
                    }
                    src = absoluteUrl(src, host) ?: continue
                    if (!URLUtil.isNetworkUrl(src)) {
                        continue
                    }
                }
                return src
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogDownUrl.embedlyVideoSrc", e)
        }
        return if (youtube) "youtube.com" else null
    }

    /** DASH manifest url referenced anywhere in a Reddit media embed, or "youtube.com".  */
    private fun redditManifest(embedUrl: String?): String? {
        if (embedUrl == null) {
            return null
        }
        val page: Document
        try {
            page = Jsoup.connect(embedUrl).get()
        } catch (_: Exception) {
            return null
        } catch (_: LinkageError) {
            return null
        } catch (_: OutOfMemoryError) {
            return null
        }
        var youtube = false
        try {
            for (element in page.allElements) {
                for (attribute in element.attributes()) {
                    val value = attribute.value
                    if (!URLUtil.isNetworkUrl(value)) {
                        continue
                    }
                    if (value.contains("DASHPlaylist.mpd")) {
                        return value
                    }
                    if (value.contains("youtube.com")) {
                        youtube = true
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogDownUrl.redditManifest", e)
        }
        return if (youtube) "youtube.com" else null
    }

    private fun loadXml(context: Context?, url: String?): Document? {
        if (url == null) {
            return null
        }
        try {
            return Jsoup.connect(url).parser(Parser.xmlParser()).get()
        } catch (_: Exception) {
            return null
        } catch (_: LinkageError) {
            return null
        } catch (_: OutOfMemoryError) {
            AppIntents.restartLater(context)
            return null
        }
    }

    /** Video representations of a Reddit-style DASH manifest (BaseURL files) with the audio track.  */
    private fun dashBaseUrlVariants(context: Context?, manifest: String?): ArrayList<M3u8Item?>? {
        if (manifest.isNullOrEmpty()) {
            return null
        }
        val at = manifest.indexOf("DASHPlaylist.mpd")
        val slash = if (at == -1) -1 else manifest.lastIndexOf('/', at)
        if (slash == -1) {
            return null
        }
        val base = manifest.substring(0, slash + 1)
        val doc = loadXml(context, manifest) ?: return null
        try {
            val videos = doc.select("[contentType=video]")
            if (videos.isEmpty()) {
                return null
            }
            val list: ArrayList<M3u8Item?> = ArrayList()
            for (set in videos) {
                for (rep in set.children()) {
                    if (rep.children().isEmpty()) {
                        continue
                    }
                    val width = rep.attr("width")
                    val height = rep.attr("height")
                    if (width.isNullOrEmpty() || height.isNullOrEmpty()) {
                        continue
                    }
                    var file: String? = null
                    for (child in rep.children()) {
                        if ("BaseURL" == child.tagName() && !child.html().isNullOrEmpty()) {
                            file = child.html()
                            break
                        }
                    }
                    if (!file.isNullOrEmpty()) {
                        val item = M3u8Item()
                        item.src = base + file
                        item.label = width + "x" + height
                        item.size = parseIntSafe(width) * parseIntSafe(height)
                        list.add(item)
                    }
                }
            }
            if (list.isEmpty()) {
                // No sizes in the manifest: take them from file names like "DASH_720.mp4".
                for (set in videos) {
                    for (baseUrl in set.getElementsByTag("BaseURL")) {
                        val file = baseUrl.html()
                        if (file.isNullOrEmpty()) {
                            continue
                        }
                        var label: String? = null
                        var size = 0
                        val under = file.indexOf('_')
                        val dot = file.lastIndexOf('.')
                        if (under > 0 && dot > under + 1) {
                            val part = file.substring(under + 1, dot)
                            val value = parseColorSafe(part)
                            if (value != -1) {
                                label = part
                                size = value
                            }
                        }
                        val item = M3u8Item()
                        item.src = base + file
                        item.label = label
                        item.size = size
                        list.add(item)
                    }
                }
            }
            if (list.isEmpty()) {
                return null
            }
            try {
                list.sortWith(SortM3u8())
            } catch (e: Exception) {
                AppLog.skipped("DialogDownUrl.dashBaseUrlVariants", e)
            }
            var audio: String? = null
            for (set in doc.select("[contentType=audio]")) {
                for (baseUrl in set.getElementsByTag("BaseURL")) {
                    if (!baseUrl.html().isNullOrEmpty()) {
                        audio = baseUrl.html()
                        break
                    }
                }
                if (audio != null) {
                    break
                }
            }
            if (!audio.isNullOrEmpty()) {
                for (obj in list) {
                    (obj as M3u8Item).audioUrl = base + audio
                }
            }
            return list
        } catch (_: Exception) {
            return null
        }
    }

    /** Video representations of a SegmentTemplate DASH manifest (init segment and media template).  */
    private fun dashTemplateVariants(context: Context?, manifest: String?): ArrayList<M3u8Item?>? {
        if (manifest.isNullOrEmpty()) {
            return null
        }
        val doc = loadXml(context, manifest) ?: return null
        try {
            val protection = doc.getElementsByTag("ContentProtection")
            if (protection.isNotEmpty()) {
                return null // DRM
            }
            val videos = doc.select("[contentType=video]")
            if (videos.isEmpty()) {
                return null
            }
            val list: ArrayList<M3u8Item?> = ArrayList()
            for (set in videos) {
                for (rep in set.children()) {
                    if (rep.children().isEmpty()) {
                        continue
                    }
                    val width = rep.attr("width")
                    val height = rep.attr("height")
                    if (width.isNullOrEmpty() || height.isNullOrEmpty()) {
                        continue
                    }
                    val template = segmentTemplate(rep)
                    if (template == null) {
                        continue
                    }
                    val item = M3u8Item()
                    item.template = template[0]
                    item.src = template[1]
                    item.label = width + "x" + height
                    item.size = parseIntSafe(width) * parseIntSafe(height)
                    list.add(item)
                }
            }
            if (list.isEmpty()) {
                return null
            }
            try {
                list.sortWith(SortM3u8())
            } catch (e: Exception) {
                AppLog.skipped("DialogDownUrl.dashTemplateVariants", e)
            }
            var audio: Array<String?>? = null
            for (set in doc.select("[contentType=audio]")) {
                for (rep in set.children()) {
                    val template = segmentTemplate(rep) ?: continue
                    audio = template
                }
            }
            if (audio != null) {
                for (entry in list) {
                    val item = entry as M3u8Item
                    item.audioTemplate = audio[0]
                    item.audioUrl = audio[1]
                }
            }
            return list
        } catch (_: Exception) {
            return null
        }
    }

    /** {initialization, media} of the last SegmentTemplate child of `rep`, or null.  */
    private fun segmentTemplate(rep: Element?): Array<String?>? {
        var found: Array<String?>? = null
        if (rep == null) {
            return null
        }
        for (child in rep.children()) {
            val init = child.attr("initialization")
            var media = child.attr("media")
            if (init.isNullOrEmpty() || media.isNullOrEmpty()) {
                continue
            }
            media = media.replace("\$Number", "").replace("$", "")
            if (!media.isNullOrEmpty()) {
                found = arrayOf<String?>(init, media)
            }
        }
        return found
    }

    /** Vimeo player config: one entry per video rendition (base url and id).  */
    private fun vimeoVariants(config: JsonObject?): ArrayList<M3u8Item?>? {
        if (config == null) {
            return null
        }
        try {
            val clip = config["clip_id"]
            val baseUrl = config["base_url"]
            if (clip == null || clip.asString.isNullOrEmpty() || baseUrl == null) {
                return null
            }
            val base = baseUrl.asString
            val videos = config["video"] as JsonArray?
            if (base.isNullOrEmpty() || !base.startsWith("../") || videos == null || videos.size() == 0) {
                return null
            }
            val list: ArrayList<M3u8Item?> = ArrayList()
            for (index in 0 until videos.size()) {
                try {
                    val video = videos[index] as JsonObject? ?: continue
                    val id = video["id"]
                    if (id == null || id.asString.isNullOrEmpty()) {
                        continue
                    }
                    val videoBase = video["base_url"]
                    val width = video["width"]
                    val height = video["height"]
                    val init = video["init_segment"]
                    val segments = video["segments"] as JsonArray?
                    if (videoBase == null || videoBase.asString.isNullOrEmpty() || width == null || width.asInt <= 0 || height == null || height.asInt <= 0 || init == null || init.asString.isNullOrEmpty()
                        || segments == null || segments.size() == 0
                    ) {
                        continue
                    }
                    val item = M3u8Item()
                    item.base = base
                    item.src = id.asString
                    item.label = width.asInt.toString() + "x" + height.asInt
                    item.size = width.asInt * height.asInt
                    list.add(item)
                } catch (e: Exception) {
                    AppLog.skipped("DialogDownUrl.vimeoVariants", e)
                }
            }
            if (list.isEmpty()) {
                return null
            }
            try {
                list.sortWith(SortM3u8())
            } catch (e: Exception) {
                AppLog.skipped("DialogDownUrl.vimeoVariants", e)
            }
            return list
        } catch (_: Exception) {
            return null
        }
    }
}
