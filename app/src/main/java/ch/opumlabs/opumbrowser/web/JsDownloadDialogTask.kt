package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.stripExtension
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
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
import ch.opumlabs.opumbrowser.main.UrlUtil.absoluteUrl
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.FileNames.guessDownloadName
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import org.jsoup.Jsoup
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.web.WebViewActivity.SortName
import android.webkit.URLUtil
import org.jsoup.nodes.Document
import org.jsoup.select.Elements
import java.lang.Exception
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.UrlUtil

/**
 * Opens the download sheet for what a page's script found, for [BrowserJsInterface].
 */
internal class JsDownloadDialogTask(private val js: BrowserJsInterface) : Runnable {

    internal inner class ImageResultsStep : Runnable {
        override fun run() {
            val webViewActivity = js.wa
            val imageResults = webViewActivity.bridgeState.imageResults
            webViewActivity.bridgeState.imageResults = null
            if (imageResults.isNullOrEmpty()) {
                showToast(js.wa, AppR.string.no_down_video)
                return
            }
            val downListItem = imageResults[0]
            if (downListItem == null) {
                showToast(js.wa, AppR.string.no_down_video)
                return
            }
            val url = downListItem.url
            val activity = js.wa
            activity.pageState.downloadItems = imageResults
            activity.bridgeState.downloadFromBridge = false
            activity.openDownloadDialog(url, null, "video/*", 0L, 5, null)
        }
    }

    /**
     * Collects the page's video urls (<video src> then <source type=video/ *></source>, blob: and YouTube skipped,
     * relative urls resolved) from the html wa.Og, names them from the file name (text after the last '_'),
     * sorts by name and picks a poster (wa.Pg or the web view's poster for the url). Mode Qg 0 opens them
     * directly; otherwise they become MP4 download items for ImageResultsStep.
    </video> */
    override fun run() {
        val activity = js.wa
        val html = activity.bridgeState.fansHtml
        var poster = activity.bridgeState.fansPoster
        val mode = activity.bridgeState.fansMode
        activity.bridgeState.fansHtml = null
        activity.bridgeState.fansPoster = null
        var result: ArrayList<DownListItem?>? = null
        var doc: Document?
        try {
            doc = html?.let { Jsoup.parse(it) }
        } catch (_: Exception) {
            doc = null
        }
        if (doc != null) {
            val base = UrlUtil.hostOf(activity.pageState.pageUrl, true)
            val urls = ArrayList<String?>()
            try {
                addVideos(urls, doc.select("video"), base, false)
            } catch (e: Exception) {
                AppLog.skipped("BrowserJsInterface.run", e)
            }
            try {
                addVideos(urls, doc.select("source"), base, true)
            } catch (e: Exception) {
                AppLog.skipped("BrowserJsInterface.run", e)
            }
            val items = ArrayList<ChildItem>()
            if (urls.isNotEmpty()) {
                if (poster.isNullOrEmpty()) {
                    try {
                        for (url in urls) {
                            val page = activity.currentPage
                            val found = page?.videoPoster(page.videoIndex(url))
                            if (!found.isNullOrEmpty()) {
                                poster = found
                                break
                            }
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("WebViewActivityDialogsHandlers.run", e)
                    }
                }
                for (url in urls) {
                    if (url.isNullOrEmpty()) {
                        continue
                    }
                    var name = stripExtension(guessDownloadName(url, null, "video/*", false))
                    if (name == null || name.isEmpty()) {
                        continue
                    }
                    val under = name.lastIndexOf('_')
                    if (under > 0 && under + 1 < name.length) {
                        name = name.substring(under + 1)
                    }
                    val item = ChildItem()
                    item.path = url
                    item.name = name
                    items.add(item)
                }
            }
            if (items.isNotEmpty()) {
                try {
                    items.sortWith(WebViewActivity.SortName())
                } catch (e: Exception) {
                    AppLog.skipped("BrowserJsInterface.run", e)
                }
                if (mode == 0) {
                    val list: ArrayList<String?> = ArrayList<String?>()
                    for (item in items) {
                        list.add(item.path)
                    }
                    activity.pageVideo.findPageVideos(null, null, poster, list)
                } else {
                    result = ArrayList()
                    for (index in items.indices) {
                        val item = items[index]
                        val down = DownListItem(index, item.name, "MP4")
                        down.url = item.path
                        down.thumb = poster
                        result.add(down)
                    }
                }
            }
        }
        if (mode == 0) {
            return
        }
        activity.bridgeState.imageResults = result
        if (activity.mainHandler != null) {
            activity.mainHandler?.post(ImageResultsStep())
        }
    }

    private fun addVideos(
        urls: ArrayList<String?>,
        elements: Elements?,
        base: String?,
        typed: Boolean
    ) {
        if (elements == null) {
            return
        }
        for (element in elements) {
            if (typed) {
                val type = element.attr("type")
                if (type.isNullOrEmpty() || !type.startsWith("video")) {
                    continue
                }
            }
            var src = element.attr("src")
            if (src.isNullOrEmpty() || src.startsWith("blob:") || src.contains("youtube.com")) {
                continue
            }
            if (!URLUtil.isNetworkUrl(src)) {
                src = absoluteUrl(src, base) ?: continue
                if (!URLUtil.isNetworkUrl(src)) {
                    continue
                }
            }
            if (!urls.contains(src)) {
                urls.add(src)
            }
        }
    }
}
