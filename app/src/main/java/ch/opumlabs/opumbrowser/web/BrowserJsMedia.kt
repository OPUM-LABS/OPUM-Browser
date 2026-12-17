package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOf
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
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
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.getValue
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.web.WebViewActivity
import android.webkit.URLUtil
import java.lang.Exception
import java.lang.StringBuilder
import java.net.URLDecoder
import java.util.ArrayList
import java.util.Scanner
import ch.opumlabs.opumbrowser.web.WebViewActivity.Companion.extractSourceUrl
import ch.opumlabs.opumbrowser.main.UrlUtil

// Video and media finding helpers of [BrowserJsInterface] (the JavaScript bridge methods stay in the class).

internal fun BrowserJsInterface.openSnsUrl(snsUrl: String?) {
    val webViewActivity = wa
    var snsLink = snsUrl
    if (snsLink.isNullOrEmpty()) {
        showToast(webViewActivity, AppR.string.no_down_video)
        return
    }
    if (snsLink.isNullOrEmpty()) {
        snsLink = null
    } else if (snsLink.endsWith("/liked_by/")) {
        val length = snsLink.length - 10
        if (length > 0) {
            val trimmed = snsLink.substring(0, length)
            val lastSlash = if (trimmed.isNullOrEmpty()) 0 else trimmed.lastIndexOf('/')
            val prevSlash = if (trimmed.isNullOrEmpty() || lastSlash <= 0) 0 else trimmed.lastIndexOf(
                    "/p",
                    lastSlash
                )
            if (trimmed.isNullOrEmpty() || lastSlash <= 0 || prevSlash <= 0 || prevSlash != lastSlash - 2) {
                snsLink = null
            } else {
                val head = trimmed.substring(0, prevSlash)
                if (head.isNullOrEmpty()) {
                    snsLink = null
                } else {
                    val tail = trimmed.substring(lastSlash)
                    if (tail.isNullOrEmpty()) {
                        snsLink = null
                    } else {
                        snsLink = "$head/reel$tail"
                    }
                }
            }
        } else {
            snsLink = null
        }
    } else if (snsLink.isNullOrEmpty()) {
        snsLink = null
    } else if (!URLUtil.isNetworkUrl(snsLink) && snsLink.indexOf("/reel/") > 0) {
        val sb = StringBuilder()
        if (snsLink.startsWith("/")) {
            sb.append("https://www.instagram.com")
        } else {
            sb.append("https://www.instagram.com/")
        }
        sb.append(snsLink)
        snsLink = sb.toString()
    }
    if (!URLUtil.isNetworkUrl(snsLink)) {
        snsLink = webViewActivity.pageState.pageUrl
    }
    webViewActivity.openDownloadDialog(snsLink, null, "video/*", 0L, 5, null)
}

internal fun BrowserJsInterface.findPageVideos(vidDe2Url: String?, poster: String?) {
    val pageHost: String?
    val webViewActivity = wa
    var vidDe2Poster = poster
    val currentPage = webViewActivity.currentPage ?: return
    if (currentPage.media.hasDummyVideo) {
        try {
            val urls = currentPage.media.videoUrls
            if (!urls.isNullOrEmpty()) {
                var videoUrls: ArrayList<String?>? = null
                for (selector in urls) {
                    if (selector != null && selector != "vid_dummy") {
                        if (videoUrls == null) {
                            videoUrls = ArrayList()
                        }
                        videoUrls.add(selector)
                    }
                }
                currentPage.media.videoUrls = videoUrls
                currentPage.media.hasDummyVideo = false
            }
        } catch (e: Exception) {
            AppLog.skipped("WebViewActivityDialogsHandlers.findPageVideos", e)
        }
    }
    pageHost = UrlUtil.hostOf(webViewActivity.pageState.pageUrl, true)
    if (URLUtil.isNetworkUrl(vidDe2Url) && (pageHost == null || pageHost.length + 1 < (vidDe2Url?.length ?: 0))) {
        if (!URLUtil.isNetworkUrl(vidDe2Poster)) {
            vidDe2Poster = null
        }
        webViewActivity.bridgeState.snsFixUrl = null
        webViewActivity.pageVideo.findPageVideos(vidDe2Url, null, vidDe2Poster, null)
    }
    webViewActivity.dialogsState.videoListDialog?.checkScan()
}

internal fun BrowserJsInterface.showEmptyVideoList() {
    val dialogVideoList = wa.dialogsState.videoListDialog
    if (dialogVideoList == null || dialogVideoList.liveOrNull == null) {
        return
    }
    dialogVideoList.applyBusy(false)
    dialogVideoList.showEmpty()
}

internal fun BrowserJsInterface.parseMediaDefinitions(vidDe3Text: String?, vidDe3Kind: Int) {
    var found: ArrayList<String?>?
    var poster: String?
    var posterText: String?
    val webViewActivity = wa
    if (webViewActivity.currentPage != null) {
        if (vidDe3Kind == 1) {
            try {
                val scanner = Scanner(vidDe3Text)
                while (scanner.hasNextLine() && !webViewActivity.parseMediaDefinitions(scanner.nextLine())) {
                }
                scanner.close()
            } catch (e: Exception) {
                AppLog.skipped("WebViewActivityDialogsHandlers.parseMediaDefinitions", e)
            }
        } else if (vidDe3Kind == 2 && !vidDe3Text.isNullOrEmpty()) {
            try {
                val entries =
                    vidDe3Text.split("!@!").dropLastWhile { it.isEmpty() }
                        .toTypedArray()
                if (entries.isNotEmpty()) {
                    found = null
                    poster = null
                    posterText = null
                    for (entry in entries) {
                        try {
                            if (URLUtil.isNetworkUrl(entry)) {
                                if (entry.endsWith(".jpg")) {
                                    poster = entry
                                } else {
                                    if (entry.endsWith(".gif")) {
                                        posterText = entry
                                    }
                                    if (found == null) {
                                        found = ArrayList<String?>()
                                    }
                                    if (!found.contains(entry)) {
                                        found.add(entry)
                                    }
                                    webViewActivity.bridgeState.snsFixUrl = null
                                }
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebViewActivityDialogsHandlers.parseMediaDefinitions", e)
                        }
                    }
                    if (!found.isNullOrEmpty()) {
                        webViewActivity.bridgeState.videoQualitiesFound = true
                        if (poster.isNullOrEmpty()) {
                            poster = posterText
                        }
                        webViewActivity.currentPage?.media?.resetMedia(null)
                        webViewActivity.pageVideo.findPageVideos(null, null, poster, found)
                    }
                }
            } catch (_: Exception) {
                found = null
                poster = null
                posterText = null
            }
        }
        webViewActivity.dialogsState.videoListDialog?.checkScan()
    }
}

internal fun BrowserJsInterface.noteVideoSourceTask(pstMatch: String?, pstPoster: String?, pstPosterUrl: String?) {
    val webViewActivity = wa
    webViewActivity.currentPage?.noteVideoSource(pstMatch, pstPoster, pstPosterUrl)
}

internal fun BrowserJsInterface.notePhVideoSourceTask(phPstPoster: String?, phPosterUrl: String?, phPstMatch: String?) {
    var index: Int = 0
    val webViewActivity = wa
    if (webViewActivity.currentPage != null) {
        if (URLUtil.isNetworkUrl(phPosterUrl)) {
            webViewActivity.currentPage?.noteVideoSource(phPstPoster, phPosterUrl, null)
        } else {
            val dataSrcIndex = if (phPstMatch.isNullOrEmpty()) 0 else phPstMatch.indexOf("data-src")
            val urlStart = if (phPstMatch.isNullOrEmpty() || dataSrcIndex <= 0) 0 else phPstMatch.indexOf("http", dataSrcIndex + 8)
            val urlEnd = if (phPstMatch.isNullOrEmpty() || dataSrcIndex <= 0 || urlStart <= 0) 0 else phPstMatch.indexOf(
                    '"',
                    ((urlStart + 4).also { index = it })
                )
            if (phPstMatch.isNullOrEmpty() || dataSrcIndex <= 0 || urlStart <= 0 || urlEnd <= index) {
                return
            }
            webViewActivity.currentPage?.noteVideoSource(phPstPoster, phPstMatch.substring(urlStart, urlEnd), null)
        }
    }
}

internal fun BrowserJsInterface.youTubeImageTask(foundUrl: String?): Runnable {
    fun youTubeImage(youTubeUrl: String?, imageUrl: String?) {
        if (youTubeUrl.isNullOrEmpty()) {
            showToast(wa, AppR.string.no_down_video)
            return
        }
        if (!imageUrl.isNullOrEmpty()) {
            wa.openDownloadDialog(imageUrl, null, "image/*", 0L, 4, null)
            return
        }
        if (youTubeUrl.contains("youtube.com")) {
            showToast(wa, AppR.string.video_down_guide_3)
            return
        }
        val host = UrlUtil.hostOf(youTubeUrl, true)
        if (host.isNullOrEmpty() || !host.endsWith("redgifs.com")) {
            wa.openDownloadDialog(youTubeUrl, null, "video/*", 0L, 5, null)
        } else if (!ZtwoSettings.addPage.value) {
            wa.addTabInGroup(null, youTubeUrl, true, null)
        } else {
            val activity = wa
            activity.openInNextPage(youTubeUrl, activity.pageState.pageUrl, false)
        }
    }
    return Runnable {
        var videoUrl: String?
        val webViewActivity = wa
        var snsUrl = foundUrl
        var imageUrl: String? = null
        if (snsUrl.isNullOrEmpty()) {
            videoUrl = null
        } else {
            val unquoted = snsUrl.replace("&quot;", "\"")
            if (!unquoted.isNullOrEmpty()) {
                snsUrl = unquoted
            }
            val sources =
                snsUrl.split("<source").dropLastWhile { it.isEmpty() }.toTypedArray()
            videoUrl = null
            if (sources.isNotEmpty()) {
                videoUrl = WebViewActivity.extractSourceUrl(sources, "application/vnd.apple.mpegURL")
                if (videoUrl == null) {
                    videoUrl = WebViewActivity.extractSourceUrl(sources, "application/dash+xml")
                }
            }
            val httpStart = if (videoUrl == null) snsUrl.indexOf("http") else 0
            val quoteEnd = if (videoUrl == null && httpStart != -1) snsUrl.indexOf(
                    '"',
                    httpStart + 4
                ) else 0
            if (videoUrl == null && httpStart != -1 && quoteEnd != -1) {
                val rawUrl = snsUrl.substring(httpStart, quoteEnd)
                if (!rawUrl.isNullOrEmpty()) {
                    videoUrl = rawUrl.replace("amp;", "")
                }
            }
        }
        val gfycatAt = if (!videoUrl.isNullOrEmpty() && !videoUrl.isNullOrEmpty()) videoUrl.lastIndexOf(
                "thumbs.gfycat.com"
            ) else 0
        val imageStart = if (!videoUrl.isNullOrEmpty() && !videoUrl.isNullOrEmpty() && gfycatAt != -1) videoUrl.lastIndexOf(
                "http",
                gfycatAt
            ) else 0
        val imageEnd = if (!videoUrl.isNullOrEmpty() && !videoUrl.isNullOrEmpty() && gfycatAt != -1 && imageStart != -1) videoUrl.lastIndexOf(".gif") else 0
        if (!videoUrl.isNullOrEmpty() && !videoUrl.isNullOrEmpty() && gfycatAt != -1 && imageStart != -1 && imageEnd > imageStart) {
            val index = imageEnd + 4
            imageUrl = if (index < videoUrl.length) videoUrl.substring(
                imageStart,
                index
            ) else videoUrl.substring(imageStart)
            try {
                imageUrl = URLDecoder.decode(imageUrl, "UTF-8")
            } catch (e: Exception) {
                AppLog.skipped("BrowserJsInterface.youTubeImage", e)
            }
        }
        val handler = webViewActivity.mainHandler
        if (handler == null) {
            return@Runnable
        }
        handler.post { youTubeImage(videoUrl, imageUrl) }
    }
}

internal fun BrowserJsInterface.findSnsVideos(snsUrl: String?) {
    val webViewActivity = wa
    webViewActivity.pageVideo.findPageVideos(snsUrl, null, null, null)
}

internal fun BrowserJsInterface.snsNoVideoToast() {
    showToast(wa, AppR.string.no_down_video)
}

internal fun BrowserJsInterface.parseSnsVideoJson(snsUrl: String?) {
    val webViewActivity = wa
    webViewActivity.pageVideo.parseVideoJson(0, snsUrl)
}

internal fun BrowserJsInterface.faceNoVideoToast() {
    showToast(wa, AppR.string.no_down_video)
}

internal fun BrowserJsInterface.parseVideoJson() {
    val webViewActivity = wa
    val faceJson = webViewActivity.bridgeState.faceJson
    val faceKind = webViewActivity.bridgeState.faceKind
    webViewActivity.bridgeState.faceJson = null
    webViewActivity.pageVideo.parseVideoJson(faceKind, faceJson)
}
