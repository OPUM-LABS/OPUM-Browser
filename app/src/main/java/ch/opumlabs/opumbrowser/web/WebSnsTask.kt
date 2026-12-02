package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import ch.opumlabs.opumbrowser.async.running
import android.content.Context
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.TextFormat.hasChar
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.ColorUtil.parseColorSafe
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import org.jsoup.Jsoup
import ch.opumlabs.opumbrowser.web.WebSnsTask
import ch.opumlabs.opumbrowser.web.WebSnsTask.SnsTaskListener
import org.json.JSONObject
import org.json.JSONArray
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import android.webkit.URLUtil
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.parser.Parser
import java.lang.Exception
import java.net.URLDecoder
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat

class WebSnsTask {
    var snsMode: Int = 0
    var taskListener: SnsTaskListener? = null
    private var loadJob: Job? = null
    private val scope = ownerScope()

    /** True while a parse runs (the parsers stop early once it is cancelled). */
    private val loading: Boolean get() = loadJob.running

    /** Parses [html] (page [baseUrl]) for the video variants in the background, then hands them to [taskListener]. */
    fun load(context: Context?, baseUrl: String?, html: String?) {
        cancel()
        loadJob = scope.launch {
            val links = offMain(context, "WebSnsTask.load") { parseLinks(baseUrl, html) }
            taskListener?.onResult(links)
        }
    }

    /** Stops a running parse (no result). */
    fun cancel() {
        loadJob?.cancel()
        loadJob = null
    }

    private fun parseLinks(baseUrl: String?, html: String?): ArrayList<DownListItem?>? {
        if (html == null || baseUrl == null) return null
        try {
            val document = Jsoup.parse(html, baseUrl)
            return when (snsMode) {
                0 -> parseInsta(document)
                1 -> parseTwitter(document)
                else -> parseVideoLinks(document)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebSnsTask.parseLinks", e)
        } catch (_: LinkageError) {
        } catch (e: OutOfMemoryError) {
            AppLog.skipped("WebSnsTask.parseLinks", e)
        }
        return null
    }

    interface SnsTaskListener {
        /** The scraped video variants (null or empty when nothing was found).  */
        fun onResult(downListItems: ArrayList<DownListItem?>?)
    }

    class SortSize : Comparator<DownListItem?> {
        override fun compare(downListItem: DownListItem?, other: DownListItem?): Int {
            var quality: Int = 0
            val left = downListItem
            val right = other
            if (left == null) {
                return if (right == null) 0 else 1
            }
            val index = if (right == null) 0 else left.quality
            if (right == null || index < (right.quality.also { quality = it })) {
                return -1
            }
            return if (index > quality) 1 else 0
        }
    }

    /**
     * Download-helper pages: ".mp4" links. Mode (this.a) 2 lists every link; 3 returns the HD link (else SD, else the
     * last one); 4 the SD link (else HD, else the last one).
     */
    fun parseVideoLinks(document: Document?): ArrayList<DownListItem?>? {
        val mode = snsMode
        if (document == null || !loading) {
            return null
        }
        var list: ArrayList<DownListItem?>? = null
        try {
            val links = document.select("a[href*='.mp4']")
            var url: String? = null
            var hd: String? = null
            var sd: String? = null
            var index = 0
            if (links.isNotEmpty()) {
                for (link in links) {
                    if (!loading) {
                        return null
                    }
                    val href = link.attr("href")
                    if (href.isNullOrEmpty()) {
                        continue
                    }
                    url = href
                    if (url.endsWith("&dl=1") && url.length > 5) {
                        val trimmed = url.substring(0, url.length - 5)
                        if (!trimmed.isNullOrEmpty()) {
                            url = trimmed
                        }
                    }
                    val title = link.attr("title")
                    var label: String? = null
                    if (!title.isNullOrEmpty()) {
                        if (title.contains("HD")) {
                            hd = url
                            if (mode == 3) {
                                break
                            }
                            label = "HD"
                        } else if (title.contains("SD")) {
                            sd = url
                            if (mode == 4) {
                                break
                            }
                            label = "SD"
                        }
                    }
                    if (mode == 2) {
                        if (label.isNullOrEmpty()) {
                            label = "" + index
                        }
                        val item = DownListItem(index, label, "MP4")
                        item.url = url
                        if (list == null) {
                            list = ArrayList()
                        }
                        list.add(item)
                        index++
                    }
                }
            }
            if (!loading) {
                return null
            }
            val pick: String?
            val pickLabel: String?
            if (mode == 3) {
                pick = if (!hd.isNullOrEmpty()) hd else if (!sd.isNullOrEmpty()) sd else url
                pickLabel = "HD"
            } else if (mode == 4) {
                pick = if (!sd.isNullOrEmpty()) sd else if (!hd.isNullOrEmpty()) hd else url
                pickLabel = "SD"
            } else {
                return list
            }
            if (pick.isNullOrEmpty()) {
                return list
            }
            val item = DownListItem(0, pickLabel, "MP4")
            item.url = pick
            if (list == null) {
                list = ArrayList()
            }
            list.add(item)
            return list
        } catch (_: Exception) {
            return list
        }
    }

    fun parseTwitter(document: Document?): ArrayList<DownListItem?>? {
        if (document == null || !loading) return null
        return try {
            // the video link, or else the video element's source
            var videoUrl: String? = document.selectFirst("a[href*='.mp4']")?.let {
                if (!loading) return null
                it.attr("href")
            }
            if (videoUrl.isNullOrEmpty()) {
                document.selectFirst("source[src*='.mp4']")?.let { source ->
                    if (!loading) return null
                    videoUrl = source.attr("src")
                }
            }
            if (videoUrl.isNullOrEmpty()) return null

            // without the "download" flag
            val plainUrl = if (videoUrl.length > 5) videoUrl.removeSuffix("&dl=1") else videoUrl
            val item = DownListItem(0, "Video", "MP4")
            // indown wraps the real address: unwrap it
            val host = UrlUtil.hostOf(plainUrl, true)
            val start = if (host != null && host.contains("indown")) plainUrl.indexOf("http", 10) else -1
            item.url = if (start >= 10) {
                try {
                    URLDecoder.decode(plainUrl.substring(start), "UTF-8")
                } catch (_: Exception) {
                    plainUrl
                }
            } else {
                plainUrl
            }
            arrayListOf<DownListItem?>(item)
        } catch (_: Exception) {
            null
        }
    }

    fun parseInsta(document: Document?): ArrayList<DownListItem?>? {
        var downItems: ArrayList<DownListItem?>?
        var title: String?
        var quality: Int
        var found: ArrayList<DownListItem?>? = null
        title = null
        var newThumb: String? = null
        if (document != null && loading) {
            try {
                val elementsSelect = document.select("a[href*='.mp4']")
                var newIndex = 0
                if (elementsSelect.isEmpty()) {
                    downItems = null
                } else {
                    val size = elementsSelect.size
                    downItems = null
                    var best = 0
                    var index = 0
                    while (index < size) {
                        try {
                            val rawElement = elementsSelect[index]
                            index++
                            val element = rawElement as Element?
                            if (loading) {
                                if (element != null) {
                                    val linkHref = element.attr("href")
                                    if (!linkHref.isNullOrEmpty()) {
                                        val linked: DownListItem? = itemFromPath(linkHref)
                                        if (linked != null) {
                                            title = linked.title
                                            quality = linked.quality
                                        } else {
                                            title = null
                                            quality = best
                                        }
                                        val downListItem = DownListItem(best, title, "MP4")
                                        downListItem.url = linkHref
                                        downListItem.quality = quality
                                        if (downItems == null) {
                                            downItems = ArrayList()
                                        }
                                        downItems.add(downListItem)
                                        best++
                                    }
                                }
                            }
                        } catch (_: Exception) {
                            found = downItems
                            return found
                        }
                    }
                }
                if (loading) {
                    if (downItems.isNullOrEmpty()) {
                        return downItems
                    }
                    val images = document.select("img[src*='http']")
                    if (images.isNotEmpty()) {
                        val size = images.size
                        var thumb: String? = null
                        var index = 0
                        while (index < size) {
                            val element = images[index] as Element?
                            index++
                            if (loading) {
                                if (element != null) {
                                    for (attribute in element.attributes()) {
                                        val value = attribute.value
                                        if (URLUtil.isNetworkUrl(value) && (value.contains(".jpg") || value.contains(
                                                ".png"
                                            ))
                                        ) {
                                            thumb = value
                                            break
                                        }
                                    }
                                }
                            }
                        }
                        if (loading) {
                            newThumb = thumb
                        }
                    }
                    try {
                        Collections.sort<DownListItem?>(downItems, SortSize())
                    } catch (e: Exception) {
                        AppLog.skipped("WebSnsTask.parseInsta", e)
                    }
                    val size = downItems.size
                    var index = 0
                    while (index < size) {
                        val downItem = downItems[index]
                        index++
                        if (downItem != null) {
                            downItem.index = newIndex
                            if (downItem.title.isNullOrEmpty()) {
                                downItem.title = "" + newIndex
                            }
                            downItem.thumb = newThumb
                            newIndex++
                        }
                    }
                    return downItems
                }
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTask.parseInsta", e)
            }
        }
        return null
    }

    companion object {
        @JvmStatic
        fun flattenArray(array: JSONArray?): JSONArray? {
            if (array == null) {
                return null
            }
            val length = array.length()
            for (index in 0..<length) {
                try {
                    try {
                        (findMediaArray(array.getJSONObject(index)))?.let { nestedMedia ->
                            return nestedMedia
                        }
                    } catch (_: Exception) {
                        (flattenArray(array.getJSONArray(index)))?.let { flattened ->
                            return flattened
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebSnsTask.flattenArray", e)
                }
            }
            return null
        }

        @JvmStatic
        fun findMediaArray(json: JSONObject?): JSONArray? {
            var child: JSONObject?
            var childArray: JSONArray?
            if (json == null) {
                return null
            }
            try {
                val itKeys = json.keys() ?: return null
                while (itKeys.hasNext()) {
                    val next = itKeys.next()
                    try {
                        child = json.getJSONObject(next)
                    } catch (_: Exception) {
                        child = null
                    }
                    if (child == null) {
                        try {
                            childArray = json.getJSONArray(next)
                        } catch (_: Exception) {
                            childArray = null
                        }
                        if (childArray == null) {
                            continue
                        } else {
                            if ("items" == next) {
                                return childArray
                            }
                            flattenArray(childArray)?.let { flat ->
                                return flat
                            }
                        }
                    } else {
                        if ("items" == next) {
                            return null
                        }
                        findMediaArray(child)?.let { found ->
                            return found
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTask.findMediaArray", e)
            }
            return null
        }

        /** Instagram item `index`: MP4 variants and DASH variants, plus the smallest .jpg as thumbnail.  */
        @JvmStatic
        fun mediaItems(items: JSONArray, index: Int): ArrayList<DownListItem?>? {
            var list: ArrayList<DownListItem?>?
            try {
                val mp: ArrayList<DownListItem?>? = mp4Items(items, index)
                val dash: ArrayList<DownListItem?>? = dashItems(items, index)
                if (mp == null) {
                    list = dash
                } else if (dash.isNullOrEmpty()) {
                    list = mp
                } else if (mp.size == 1) {
                    // a single MP4 gets the best DASH quality label; the DASH list is what gets returned
                    (mp[0] as DownListItem).title = (dash[dash.size - 1] as DownListItem).title
                    list = dash
                } else {
                    mp.addAll(dash)
                    list = mp
                }
            } catch (_: Exception) {
                list = null
            }
            if (list.isNullOrEmpty()) {
                return null
            }
            var thumb: String? = null
            try {
                val candidates = items.getJSONObject(index).getJSONObject("image_versions2")
                    .getJSONArray("candidates")
                val length = candidates.length()
                var bestArea = 0
                for (k in 0..<length) {
                    var candidate: JSONObject?
                    try {
                        candidate = candidates.getJSONObject(k)
                    } catch (_: Exception) {
                        candidate = null
                    }
                    if (candidate == null) {
                        continue
                    }
                    var width: Int
                    var height: Int
                    try {
                        width = candidate.getInt("width")
                    } catch (_: Exception) {
                        width = 0
                    }
                    try {
                        height = candidate.getInt("height")
                    } catch (_: Exception) {
                        height = 0
                    }
                    val area = if (width > 0 && height > 0) width * height else 0
                    if (area == 0 || (bestArea != 0 && area >= bestArea)) {
                        continue
                    }
                    var url: String?
                    try {
                        url = candidate.getString("url")
                    } catch (_: Exception) {
                        url = null
                    }
                    if (URLUtil.isNetworkUrl(url) && url?.contains(".jpg") == true) {
                        thumb = url
                        bestArea = area
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTask.mediaItems", e)
            }
            if (URLUtil.isNetworkUrl(thumb)) {
                for (item in list) {
                    item?.thumb = thumb
                }
            }
            return list
        }

        @JvmStatic
        fun mp4Items(items: JSONArray, indexValue: Int): ArrayList<DownListItem?>? {
            var versions: JSONArray?
            var found: ArrayList<DownListItem?>?
            var version: JSONObject?
            var videoUrl: String?
            var videoWidth: Int
            var videoHeight: Int
            var title: String?
            var quality: Int
            try {
                versions = items.getJSONObject(indexValue).getJSONArray("video_versions")
            } catch (_: Exception) {
                versions = null
            }
            if (versions != null) {
                try {
                    val length = versions.length()
                    found = null
                    var best = 0
                    for (i in 0..<length) {
                        try {
                            version = versions.getJSONObject(i)
                        } catch (_: Exception) {
                            version = null
                        }
                        if (version != null) {
                            try {
                                videoUrl = version.getString("url")
                            } catch (_: Exception) {
                                videoUrl = null
                            }
                            try {
                                if (URLUtil.isNetworkUrl(videoUrl) && videoUrl?.contains(".mp4") == true) {
                                    try {
                                        videoWidth = version.getInt("width")
                                    } catch (_: Exception) {
                                        videoWidth = 0
                                    }
                                    try {
                                        videoHeight = version.getInt("height")
                                    } catch (_: Exception) {
                                        videoHeight = 0
                                    }
                                    if (videoWidth <= 0 || videoHeight <= 0) {
                                        title = null
                                        quality = best
                                    } else {
                                        title = videoWidth.toString() + "x" + videoHeight
                                        var dup = false
                                        if (!found.isNullOrEmpty()) {
                                            try {
                                                val size = found.size
                                                for (index in 0..<size) {
                                                    val downListItem =
                                                        found[index]
                                                    if (downListItem != null && title == downListItem.title) {
                                                        dup = true
                                                        break
                                                    }
                                                }
                                            } catch (e: Exception) {
                                                AppLog.skipped("WebSnsTask.mp4Items", e)
                                            }
                                        }
                                        if (dup) {
                                            continue
                                        }
                                        quality = videoWidth * videoHeight
                                    }
                                    val item = DownListItem(best, title, "MP4")
                                    item.url = videoUrl
                                    item.quality = quality
                                    if (found == null) {
                                        found = ArrayList()
                                    }
                                    found.add(item)
                                    best++
                                }
                            } catch (e: Exception) {
                                AppLog.skipped("WebSnsTask.mp4Items", e)
                            }
                        }
                    }
                } catch (_: Exception) {
                    found = null
                }
                if (!found.isNullOrEmpty()) {
                    try {
                        Collections.sort<DownListItem?>(found, SortSize())
                    } catch (e: Exception) {
                        AppLog.skipped("WebSnsTask.mp4Items", e)
                    }
                    return found
                }
            }
            return null
        }

        /**
         * Instagram item `indexValue`: video variants from its DASH manifest (labelled by FBQualityLabel, e.g. "720p");
         * each needs the separate audio track merged in.
         */
        @JvmStatic
        fun dashItems(items: JSONArray, indexValue: Int): ArrayList<DownListItem?>? {
            var manifest: String?
            try {
                manifest = items.getJSONObject(indexValue).getString("video_dash_manifest")
            } catch (_: Exception) {
                try {
                    manifest =
                        items.getJSONObject(indexValue).getJSONArray("carousel_media").getJSONObject(0)
                            .getString("video_dash_manifest")
                } catch (_: Exception) {
                    manifest = null
                }
            }
            if (manifest.isNullOrEmpty()) {
                return null
            }
            var doc: Document?
            try {
                doc = Jsoup.parse(manifest, Parser.xmlParser())
            } catch (_: OutOfMemoryError) {
                doc = null
            } catch (_: LinkageError) {
                doc = null
            } catch (_: Exception) {
                doc = null
            }
            if (doc == null) {
                return null
            }
            var videos: ArrayList<DownListItem?>? = null
            var audioUrl: String? = null
            try {
                val reps = doc.select("[mimeType*='mp4']")
                if (reps.isEmpty()) {
                    return null
                }
                var index = 0
                for (rep in reps) {
                    val children = rep.children()
                    if (children.isEmpty()) {
                        continue
                    }
                    val audio = "audio/mp4" == rep.attr("mimeType")
                    var label: String? = null
                    var quality = 0
                    if (!audio) {
                        label = rep.attr("FBQualityLabel")
                        if (label.length < 2) {
                            continue
                        }
                        quality = parseIntSafe(label.substring(0, label.length - 1))
                    }
                    for (child in children) {
                        if ("BaseURL" != child.tagName()) {
                            continue
                        }
                        var url = child.html()
                        if (url.isNullOrEmpty()) {
                            continue
                        }
                        url = url.replace("amp;", "")
                        if (url.isNullOrEmpty()) {
                            continue
                        }
                        if (audio) {
                            audioUrl = url
                        } else {
                            val item = DownListItem(index, label, "MP4")
                            item.url = url
                            item.quality = quality
                            item.isHidden = true
                            if (videos == null) {
                                videos = ArrayList()
                            }
                            videos.add(item)
                            index++
                        }
                        break
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTask.dashItems", e)
            }
            if (videos.isNullOrEmpty()) {
                return null
            }
            if (!audioUrl.isNullOrEmpty()) {
                for (video in videos) {
                    val item = video
                    if (item != null && item.isHidden) {
                        item.isHidden = false
                        item.audioUrl = audioUrl
                    }
                }
            }
            try {
                Collections.sort<DownListItem?>(videos, SortSize())
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTask.dashItems", e)
            }
            return videos
        }

        @JvmStatic
        fun itemFromPath(link: String?): DownListItem? {
            val pathParts = link?.split("/".toRegex())?.dropLastWhile { it.isEmpty() }
            if (pathParts.isNullOrEmpty()) return null
            for (length in pathParts.indices.reversed()) {
                val title = pathParts[length]
                val titleColor = if (!title.isNullOrEmpty() && TextFormat.hasChar(120, title)) parseColorSafe(
                        title.replace(
                            "x",
                            ""
                        )
                    ) else 0
                if (!title.isNullOrEmpty() && TextFormat.hasChar(120, title) && titleColor != -1) {
                    val downListItem = DownListItem()
                    downListItem.title = title
                    downListItem.quality = titleColor
                    return downListItem
                }
            }
            return null
        }
    }
}
