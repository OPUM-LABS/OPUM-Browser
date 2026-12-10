package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.StreamUtil.uriFileName
import ch.opumlabs.opumbrowser.main.AppIntents.openWithCookies
import ch.opumlabs.opumbrowser.main.AppIntents.restartLater
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.insert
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
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.view.ViewGroup
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.web.WebSnsTask
import ch.opumlabs.opumbrowser.web.WebSnsTwit
import ch.opumlabs.opumbrowser.web.WebSnsLoad
import ch.opumlabs.opumbrowser.web.WebSnsTask.SnsTaskListener
import org.json.JSONObject
import org.json.JSONArray
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import org.json.JSONException
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.webkit.URLUtil
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import java.util.Collections
import java.util.Comparator
import kotlin.math.min
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.WebData

@Suppress("deprecation")
class WebSnsTwit {
    var hostActivity: android.app.Activity? = null
    var appContext: Context? = null
    var taskListener: SnsTaskListener? = null
    var parentView: ViewGroup? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var pageUrl: String? = null
    var matchKey1: String? = null
    var matchKey2: String? = null
    var matchKey3: String? = null
    var matchKey4: String? = null
    var urlLoading: Boolean = false
    var intercepted: Boolean = false
    var jsonText: String? = null
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var tweetOnly: Boolean = false
    var wantedTweetId: String? = null
    var mediaPath: String? = null
    var lastPath: String? = null
    var lastIndex: String? = null
    var itemCount: Int = 0
    var urlSeen: Boolean = false
    var mediaSeen: Boolean = false
    /** Per item, the media links found for it. */
    var mediaItems: ArrayList<ArrayList<String?>?>? = null
    var thumbItems: ArrayList<String?>? = null

    fun createWebTask(): Runnable {
        return Runnable {
            if (hostActivity == null || parentView == null || this.webSafe != null) {
                return@Runnable
            }
            val webSafe = MyWebSafe(hostActivity)
            this.webSafe = webSafe
            MainApp.resumeWebTimers(appContext, webSafe)
            this.webSafe?.setVisibility(View.INVISIBLE)
            parentView?.addView(this.webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            parentView?.post(loadPageTask())
        }
    }

    private fun loadPageTask(): Runnable {
        fun loadPageStep(): Runnable {
            fun prepareWebStep(): Runnable {
                fun startLoadStep(): Runnable {
                    return Runnable {
                        val webSafe = this.webSafe
                        if (webSafe == null) {
                            return@Runnable
                        }
                        webSafe.loadUrl(pageUrl ?: return@Runnable)
                    }
                }
                return Runnable {
                    this.webSafe?.let { webSafe ->
                        urlLoading = true
                    }
                    val viewGroup = parentView
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post(startLoadStep())
                }
            }
            return Runnable {
                this.webSafe?.setWebViewClient(LocalWebViewClient())
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(prepareWebStep())
            }
        }
        return Runnable {
            this.webSafe?.let { webSafe ->
                val settings = webSafe.settings
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.domStorageEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = true
                settings.javaScriptEnabled = true
                settings.databaseEnabled = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                MainApp.setAcceptCookies(appContext, true)
                MainApp.setThirdPartyCookies(appContext, webSafe, true)
            }
            val viewGroup = parentView
            if (viewGroup == null) {
                return@Runnable
            }
            viewGroup.post(loadPageStep())
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun reportResultTask(): Runnable {
        return Runnable {
            taskListener?.let { snsTaskListener ->
                (snsTaskListener as WebSnsLoad.ReleaseStep).onResult(null)
            }
        }
    }

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            urlLoading = false
            webSafe.removeJavascriptInterface("android")
        }
    }

    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            urlLoading = true
        }
    }

    private fun parseTweetTask(): Runnable {
        fun notifyDone(tw: WebSnsTwit, list: ArrayList<DownListItem?>?) {
            if (tw.taskListener != null) {
                (tw.taskListener as WebSnsLoad.ReleaseStep).onResult(list)
            }
        }
        return Runnable {
            val json = jsonText
            jsonText = null
            if (webSafe == null) {
                return@Runnable
            }
            var tweetId: String? = null
            val url = pageUrl
            if (url != null && url.isNotEmpty()) {
                val slash = url.lastIndexOf('/')
                if (slash > 0 && slash + 1 < url.length) {
                    tweetId = url.substring(slash + 1)
                }
            }
            var result: ArrayList<DownListItem?>? = null
            if (!tweetId.isNullOrEmpty() && !json.isNullOrEmpty()) {
                tweetOnly = true
                wantedTweetId = tweetId
                mediaPath = null
                lastPath = null
                lastIndex = null
                itemCount = 0
                urlSeen = false
                mediaSeen = false
                mediaItems = null
                thumbItems = null
                try {
                    val root = JSONObject(json)
                    visitNode(null, root, false, "", "", null)
                    tweetOnly = false
                    wantedTweetId = null
                    urlSeen = false
                    mediaSeen = false
                    val media = mediaPath
                    val last = lastPath
                    if (media.isNullOrEmpty()) {
                        if (mediaItems == null) {
                            lastPath = null
                            lastIndex = null
                            mediaItems = null
                            thumbItems = null
                            notifyDone(this, null)
                            return@Runnable
                        }
                    } else if (mediaItems == null || last.isNullOrEmpty() || !last.startsWith(media)) {
                        lastPath = null
                        lastIndex = null
                        itemCount = 0
                        mediaItems = null
                        thumbItems = null
                        visitNode(null, root, false, "", "", null)
                    }
                } catch (e: JSONException) {
                    AppLog.skipped("WebSnsTwit.notifyDone", e)
                }
                var list: ArrayList<DownListItem?>? = null
                val groups = mediaItems
                if (groups != null) {
                    try {
                        var group = 0
                        var idx = 0
                        for (o in groups) {
                            for (link in o ?: continue) {
                                val info: DownListItem? = WebSnsTask.itemFromPath(link)
                                val label = if (info != null) info.title else null
                                val size = if (info != null) info.quality else idx
                                val item = DownListItem(idx, label, "MP4")
                                item.group = group
                                item.url = link
                                item.quality = size
                                var thumb: String? = null
                                val thumbs = thumbItems
                                if (thumbs != null && thumbs.isNotEmpty()) {
                                    try {
                                        thumb = thumbs[min(group, thumbs.size - 1)]
                                    } catch (e: Exception) {
                                        AppLog.skipped("WebSnsTwit.notifyDone", e)
                                    }
                                }
                                item.thumb = thumb
                                if (list == null) {
                                    list = ArrayList<DownListItem?>()
                                }
                                list.add(item)
                                idx++
                            }
                            group++
                        }
                        if (!list.isNullOrEmpty()) {
                            try {
                                Collections.sort<DownListItem?>(list, SortTwit())
                            } catch (e: Exception) {
                                AppLog.skipped("WebSnsTwit.notifyDone", e)
                            }
                            val count = list.size
                            var prevGroup = 0
                            for (index in 0..<count) {
                                val item = list[index]
                                if (item == null) {
                                    continue
                                }
                                item.index = index
                                if (item.title.isNullOrEmpty()) {
                                    item.title = StreamUtil.uriFileName(null, item.url)
                                    if (item.title.isNullOrEmpty()) {
                                        item.title = "" + index
                                    }
                                }
                                if (prevGroup != item.group) {
                                    prevGroup = item.group
                                }
                            }
                        } else {
                            list = null
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("WebSnsTwit.notifyDone", e)
                    }
                }
                tweetOnly = false
                wantedTweetId = null
                mediaPath = null
                lastPath = null
                lastIndex = null
                mediaItems = null
                thumbItems = null
                result = list
            }
            notifyDone(this, result)
        }
    }

    class SortTwit : Comparator<DownListItem?> {
        override fun compare(downListItem: DownListItem?, other: DownListItem?): Int {
            var group: Int = 0
            val left = downListItem
            val right = other
            if (left == null) {
                return if (right == null) 0 else 1
            }
            val index = if (right == null) 0 else left.group
            if (right == null || index < (right.group.also { group = it })) {
                return -1
            }
            if (index > group) {
                return 1
            }
            val quality = left.quality
            val qualityNow = right.quality
            if (quality < qualityNow) {
                return -1
            }
            return if (quality > qualityNow) 1 else 0
        }
    }

    /**
     * Walks the JSON tree depth first; path is the parent's path and step this node's own segment ("/O:key", "/A:i").
     * For the keys of interest ("rest_id" in the first pass, "url", "media_url_https") the node is rendered as a short
     * text and handed to [matchItem]. Returns true to stop the walk.
     */
    fun visitNode(
        key: Any?,
        value: Any?,
        hasNext: Boolean,
        path: String,
        step: String?,
        keyName: String?
    ): Boolean {
        val media = mediaPath
        if (!tweetOnly && media != null && !path.startsWith(media) && (mediaItems != null || thumbItems != null)) {
            return true
        }
        val isObj = value is JSONObject
        val nonEmpty = (isObj && value.length() != 0)
                || (value is JSONArray && value.length() != 0)
        var nodeKind = 0
        if (keyName != null) {
            if (tweetOnly && "rest_id" == keyName) {
                nodeKind = 1
            } else if (!urlSeen && "url" == keyName) {
                nodeKind = 2
            } else if (!mediaSeen && "media_url_https" == keyName) {
                nodeKind = 3
            }
        }
        if (nodeKind != 0) {
            val sb = StringBuilder()
            if (key is String) {
                sb.append("\"").append(key).append("\": ")
            }
            if (isObj) {
                sb.append("{")
                if (!nonEmpty) {
                    sb.append(toJson(value, hasNext))
                }
            } else if (value is JSONArray) {
                sb.append("[")
                if (!nonEmpty) {
                    sb.append(toJson(value, hasNext))
                }
            } else if (value != null) {
                if (value is String) {
                    sb.append("\"").append(value).append("\"")
                } else {
                    sb.append(value)
                }
                if (hasNext) {
                    sb.append(",")
                }
                sb.insert(0, "    ")
            }
            if (matchItem(nodeKind, path, sb.toString())) {
                return true
            }
        }
        if (!nonEmpty) {
            return false
        }
        val childPath = path + step
        if (isObj) {
            val node = value
            val it = node.keys()
            while (it.hasNext()) {
                val childKey = it.next()
                try {
                    if (visitNode(childKey, node[childKey], it.hasNext(), childPath, "/O:" + childKey, childKey)) {
                        return true
                    }
                } catch (e: JSONException) {
                    AppLog.skipped("WebSnsTwit.visitNode", e)
                }
            }
        } else {
            val arr = value as JSONArray
            val len = arr.length()
            for (i in 0..<len) {
                try {
                    if (visitNode(i, arr[i], i + 1 < len, childPath, "/A:" + i, null)) {
                        return true
                    }
                } catch (e: JSONException) {
                    AppLog.skipped("WebSnsTwit.visitNode", e)
                }
            }
        }
        return nodeKind != 0 && matchItem(nodeKind, path, toJson(value, hasNext))
    }

    fun loadUrl(pageUrl: String?) {
        if (this.webSafe != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    this.webSafe?.let { webSafe ->
                        webSafe.post(removeJsBridgeTask())
                        return
                    }
                    return
                }
                return
            }
            if (urlLoading) {
                return
            }
            this.urlLoading = true
            val webSafe = this.webSafe ?: return
            webSafe.post(addJsBridgeTask())
        }
    }

    /**
     * Handles one rendered node. kind 1 (first pass): the node holding the tweet id marks the tweet path (s). kind 2:
     * a video variant url (".mp4"), grouped by its media index. kind 3: a thumbnail, padded so the
     * index matches the group. Returns true when the walk can stop (a repeat was seen after the other list filled).
     */
    fun matchItem(nodeKind: Int, path: String, valueText: String?): Boolean {
        if (valueText.isNullOrEmpty()) {
            return false
        }
        if (tweetOnly && nodeKind == 1) {
            if (!valueText.contains(wantedTweetId ?: return false)) {
                return false
            }
            mediaPath = path
            return true
        }
        val media = mediaPath
        try {
            if (media.isNullOrEmpty() || path.startsWith(media)) {
                collect(nodeKind, path, valueText)
            }
        } catch (e: Exception) {
            AppLog.skipped("WebSnsTwit.matchItem", e)
        }
        if (tweetOnly) {
            return false
        }
        return (mediaSeen && mediaItems != null) || (urlSeen && thumbItems != null)
    }

    private fun collect(nodeKind: Int, path: String?, text: String) {
        var prefix: String? = null
        if (!path.isNullOrEmpty()) {
            val at = path.indexOf("media/A:")
            if (at != -1) {
                prefix = path.substring(0, at + 8)
            }
        }
        if (prefix.isNullOrEmpty()) {
            return
        }
        if (!lastPath.isNullOrEmpty() && prefix != lastPath) {
            return
        }
        var index: String? = null
        try {
            val start = prefix.length
            if (path == null) {
                return
            }
            val end = path.indexOf('/', start)
            index = path.substring(start, if (end == -1) path.length else end)
        } catch (e: Exception) {
            AppLog.skipped("WebSnsTwit.collect", e)
        }
        if (index.isNullOrEmpty()) {
            return
        }
        val newItem = !lastIndex.isNullOrEmpty() && index != lastIndex
        lastPath = prefix
        lastIndex = index
        var link: String? = null
        try {
            val from = text.indexOf("https://")
            if (from != -1) {
                val to = text.indexOf('"', from + 8)
                if (to != -1) {
                    var found = text.substring(from, to)
                    if (!found.isNullOrEmpty()) {
                        while (found.endsWith("\\") && found.length > 1) {
                            found = found.substring(0, found.length - 1)
                        }
                        link = found
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebSnsTwit.collect", e)
        }
        if (link == null || !URLUtil.isNetworkUrl(link)) {
            return
        }
        if (nodeKind == 2 && !link.contains(".mp4")) {
            return
        }
        if (newItem) {
            itemCount++
        }
        if (nodeKind == 3) {
            val thumbs = thumbItems ?: ArrayList<String?>().also { thumbItems = it }
            if (thumbs.contains(link)) {
                mediaSeen = true
                return
            }
            while (thumbs.size < itemCount) {
                thumbs.add("")
            }
            thumbs.add(link)
            return
        }
        val media = mediaItems ?: ArrayList<ArrayList<String?>?>().also { mediaItems = it }
        for (o in media) {
            for (u in o ?: continue) {
                if (!u.isNullOrEmpty() && link == u) {
                    urlSeen = true
                    return
                }
            }
        }
        while (media.size < itemCount + 1) {
            media.add(ArrayList())
        }
        val bucket = media[itemCount]
        bucket?.add(link)
    }

    fun release() {
        this.webSafe?.let { webSafe ->
            if (pageLoading) {
                pageLoading = false
                webSafe.stopLoading()
            }
            destroyWebViewNow(this.webSafe)
            this.webSafe = null
        }
        MainApp.applyCookieSetting(appContext)
        hostActivity = null
        appContext = null
        taskListener = null
        parentView = null
        pageUrl = null
        matchKey1 = null
        matchKey2 = null
        matchKey3 = null
        matchKey4 = null
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val webSnsTwit = this@WebSnsTwit
            if (webSnsTwit.webSafe != null) {
                webSnsTwit.pageLoading = false
                webSnsTwit.loadUrl(url)
                if (webSnsTwit.finishHandled || url.isNullOrEmpty() || url == webSnsTwit.lastFinishedUrl) {
                    return
                }
                webSnsTwit.finishHandled = true
                webSnsTwit.lastFinishedUrl = url
                webSnsTwit.parentView?.post(webSnsTwit.clearCacheTask())
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webSnsTwit = this@WebSnsTwit
            if (webSnsTwit.webSafe == null) {
                return
            }
            webSnsTwit.pageLoading = true
            webSnsTwit.loadUrl(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webSnsTwit = this@WebSnsTwit
            webSnsTwit.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webSnsTwit.parentView ?: return true
            viewGroup.post(webSnsTwit.reportResultTask())
            return true
        }

        /**
         * Watches for the tweet-detail API call (url and authorization header matching the native key strings),
         * fetches it once with the same headers, hands the JSON to ParseTweetTask and blanks the page's own request.
         */
        override fun shouldInterceptRequest(
            webView: WebView?,
            request: WebResourceRequest?
        ): WebResourceResponse? {
            val tw = this@WebSnsTwit
            if (tw.webSafe == null || request == null || request.url == null) {
                return null
            }
            val url = request.url.toString()
            tw.loadUrl(url)
            val key1 = tw.matchKey1
            val key2 = tw.matchKey2
            val key3 = tw.matchKey3
            val key4 = tw.matchKey4
            if (tw.intercepted || url.isNullOrEmpty() || key1.isNullOrEmpty() || key2.isNullOrEmpty()
                || key3.isNullOrEmpty() || key4.isNullOrEmpty() || !url.contains(key1) || !(url.contains(
                    key2
                ) || url.contains(key3))
            ) {
                return null
            }
            val headers = request.requestHeaders ?: return null
            var authorized = false
            for (name in headers.keys) {
                val value = headers[name]
                if (!value.isNullOrEmpty() && value.startsWith(key4)) {
                    authorized = true
                    break
                }
            }
            if (!authorized) {
                return null
            }
            tw.intercepted = true
            var body: String? = null
            var `in`: InputStream? = null
            var reader: InputStreamReader? = null
            var buffered: BufferedReader? = null
            var sb: StringBuilder? = null
            try {
                `in` = openWithCookies(tw.appContext, url, tw.pageUrl, request.requestHeaders)
                if (`in` != null) {
                    reader = InputStreamReader(`in`)
                    buffered = BufferedReader(reader)
                    sb = StringBuilder()
                    for (rawLine in buffered.lineSequence()) {
                        val line = rawLine.trim { it <= ' ' }
                        if (line.isNotEmpty()) {
                            sb.append(line)
                            sb.append('\n')
                        }
                    }
                }
            } catch (_: OutOfMemoryError) {
                AppIntents.restartLater(tw.appContext)
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTwit.shouldInterceptRequest", e)
            }
            try {
                buffered?.close()
            } catch (_: Exception) {
            }
            try {
                reader?.close()
            } catch (_: Exception) {
            }
            try {
                if (`in` != null) {
                    `in`.close()
                }
            } catch (e: Exception) {
                AppLog.skipped("WebSnsTwit.shouldInterceptRequest", e)
            }
            if (sb != null) {
                body = sb.toString()
            }
            if (tw.webSafe == null) {
                return null
            }
            if (body.isNullOrEmpty()) {
                if (tw.taskListener != null) {
                    (tw.taskListener as WebSnsLoad.ReleaseStep).onResult(null)
                }
                return null
            }
            tw.jsonText = body
            tw.parentView?.post(tw.parseTweetTask())
            return WebResourceResponse(
                "text/plain",
                "UTF-8",
                ByteArrayInputStream("".toByteArray())
            )
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webSnsTwit = this@WebSnsTwit
            if (webSnsTwit.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    webSnsTwit.loadUrl(url)
                }
            }
            return false
        }
    }

    companion object {
        @JvmStatic
        fun toJson(node: Any?, hasNext: Boolean): String? {
            val sb = StringBuilder()
            if (node is JSONObject) {
                sb.append("}")
            } else {
                if (node !is JSONArray) {
                    return null
                }
                sb.append("]")
            }
            if (hasNext) {
                sb.append(",")
            }
            return sb.toString()
        }
    }
}
