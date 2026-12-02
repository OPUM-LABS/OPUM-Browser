package ch.opumlabs.opumbrowser.quick

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.JsAssets
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import java.util.ArrayList
import android.content.Context
import android.graphics.Bitmap
import android.os.Handler
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.TextFormat.indexOfWord
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.view.MyWebSafe

import java.util.Collections
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.FileNames

class QuickNewsGoogle(rfcDates: Boolean) : QuickNews(rfcDates) {
    var listTitles: String? = null
    var listLinks: String? = null
    var listImages: String? = null
    var listDates: String? = null
    var dataJson: String? = null
    var cachedList: MutableList<QuickAdapter.QuickItem?>? = null
    var resultList: MutableList<QuickAdapter.QuickItem?>? = null
    var scanPos: Int = 0
    var hostActivity: MainActivity? = null
    var parentView: ViewGroup? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var urlLoading: Boolean = false
    var pageFinished: Boolean = false
    var progressDone: Boolean = false
    var retryCount: Int = 0
    var foundNew: Boolean = false
    var fewAccepted: Boolean = false
    var newsItems: ArrayList<QuickAdapter.QuickItem?>? = null
    var hasImages: Boolean = false
    var lastDate: String? = null
    var lastTime: Long = 0
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var listIds: String? = null

    private fun createWebTask(): Runnable {
        return Runnable {
            if (hostActivity == null || parentView == null || this.webSafe != null) {
                return@Runnable
            }
            val webSafe = MyWebSafe(hostActivity)
            this.webSafe = webSafe
            MainApp.resumeWebTimers(appContext, webSafe)
            this.webSafe?.setVisibility(View.INVISIBLE)
            parentView?.addView(this.webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            mainHandler?.post(loadNewsTask())
        }
    }

    private fun deliverCached() {
        val list = cachedList
        cachedList = null
        newsListener?.onTranslated(list)
    }

    private fun queryLater() {
        if (webSafe == null) {
            return
        }
        runInBackground { queryItemsTask() }
    }

    private fun deliverResult() {
        val list = resultList
        resultList = null
        val newsListListener = newsListener ?: return
        newsListListener.onList(list, newsItems != null)
        newsListener = null
    }

    private fun loadNewsTask(): Runnable {
        fun loadNewsStep(): Runnable {
            fun loadUrlTask(): Runnable {
                fun loadFeed() {
                    val webSafe = this.webSafe ?: return
                    webSafe.loadUrl(feedUrl ?: return)
                }
                return Runnable {
                    this.webSafe?.let { webSafe ->
                        urlLoading = true
                        webSafe.addJavascriptInterface(
                            WebAppInterface(),
                            "android"
                        )
                        val handler = mainHandler
                        if (handler == null) {
                            return@Runnable
                        }
                        handler.post { loadFeed() }
                    }
                }
            }
            return Runnable {
                this.webSafe?.let { webSafe ->
                    webSafe.setWebViewClient(LocalWebViewClient())
                    webSafe.webChromeClient = LocalChromeClient()
                    val handler = mainHandler
                    if (handler == null) {
                        return@Runnable
                    }
                    handler.post(loadUrlTask())
                }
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
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptEnabled = true
                MainApp.setAcceptCookies(appContext, false)
                webSafe.overScrollMode = 2
                val handler = mainHandler
                if (handler == null) {
                    return@Runnable
                }
                handler.post(loadNewsStep())
            }
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun deliverEmpty() {
        val newsListListener = newsListener ?: return
        newsListListener.onList(null, false)
        newsListener = null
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
            webSafe.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun queryItemsTask() {
        val quickNewsGoogle = this
        val webSafe = quickNewsGoogle.webSafe
        if (webSafe == null) {
            return
        }
        if (quickNewsGoogle.newsItems != null) {
            evalJs(
                webSafe,
                JsAssets.text("news_google_data"),
                true
            )
        } else {
            evalJs(
                webSafe,
                JsAssets.text("news_google_list"),
                true
            )
        }
    }

    private fun makeItemsTask() {
        val ids = listIds
        val titles = listTitles
        val links = listLinks
        val images = listImages
        val dates = listDates
        listIds = null
        listTitles = null
        listLinks = null
        listImages = null
        listDates = null
        foundNew = false
        newsItems = null
        var items: ArrayList<QuickAdapter.QuickItem?>? = null
        if (!ids.isNullOrEmpty() && titles != null && links != null && images != null && dates != null) {
            try {
                val array: Array<String?> =
                    ids.split("!@!".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                val kinds: Array<String?> =
                    titles.split("!@!".toRegex()).dropLastWhile { it.isEmpty() }
                        .toTypedArray()
                val linkArray: Array<String?> =
                    links.split("!@!".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                val imageArray: Array<String?> =
                    images.split("!@!".toRegex()).dropLastWhile { it.isEmpty() }
                        .toTypedArray()
                val dateArray: Array<String?> =
                    dates.split("!@!".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                val count = array.size
                if (count != 0 && kinds.size == count && linkArray.size == count && imageArray.size == count && dateArray.size == count) {
                    val cached = DataNews.instance(appContext).items
                    for (k in 0..<count) {
                        if (appContext == null) {
                            items = null
                            break
                        }
                        val item = makeItem(array[k], kinds[k], linkArray[k], imageArray[k], dateArray[k], (cached)) ?: continue
                        if (items == null) {
                            items = ArrayList()
                        }
                        items.add(item)
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("QuickNewsGoogle.makeItemsTask", e)
            }
        }
        if (!foundNew) {
            // Nothing new.
            if (items.isNullOrEmpty()) {
                deliverList(null)
            } else if (items.size >= 10 || fewAccepted) {
                deliverList(sortedNew(items))
            } else {
                fewAccepted = true
                retryCount--
                deliverList(null)
            }
            return
        }
        if (items.isNullOrEmpty()) {
            deliverList(null)
            return
        }
        newsItems = items
        retryCount = 0
        if (webSafe != null) {
            runInBackground { queryItemsTask() }
        }
        var copy: ArrayList<QuickAdapter.QuickItem?>? = ArrayList()
        for (obj in items) {
            if (appContext == null) {
                copy = null
                break
            }
            if (obj != null) {
                copy?.add(obj)
            }
        }
        cachedList = sortedNew(copy)
        if (mainHandler != null) {
            mainHandler?.post { deliverCached() }
        }
    }

    internal inner class LocateTask : Runnable {
        /**
         * Finds each scraped article ([newsItems]) in the page's embedded data ([dataJson]) and takes from its section the article's
         * own link ([QuickItem.color]) and a picture ([QuickItem.imageUrl]).
         */
        override fun run() {
            val data = dataJson
            dataJson = null
            val items = newsItems
            if (!items.isNullOrEmpty() && !data.isNullOrEmpty()) {
                try {
                    if (locate(this@QuickNewsGoogle, items, data)) enrich(this@QuickNewsGoogle, items, data)
                } catch (e: Exception) {
                    AppLog.skipped("QuickNewsGoogle.run", e)
                }
            }
            if (!hasImages) deliverList(null) else deliverList(sortedList(items))
        }

        /** Marks where each article sits in [data] ([QuickItem.blockStart] … [QuickItem.keyEnd]); true if any was found. */
        private fun locate(news: QuickNewsGoogle, items: ArrayList<QuickAdapter.QuickItem?>, data: String): Boolean {
            var found = false
            var from = 0
            for (entry in items) {
                if (news.appContext == null) return false
                val item = entry ?: continue
                // the last part of the article's Google News link, else its title as it is escaped in the data
                var key = linkKey(item.link)
                var at = find(data, key, from)
                if (at < 0) {
                    key = escapeJs(item.label)
                    at = find(data, key, from)
                }
                if (at < 0 || key == null) continue
                item.blockStart = at
                item.keyEnd = at + key.length
                from = item.keyEnd
                found = true
            }
            return found
        }

        /** [key] in [data] from [from] on, else before it; −1 if missing. */
        private fun find(data: String, key: String?, from: Int): Int {
            if (key.isNullOrEmpty()) return -1
            val at = data.indexOf(key, from)
            if (at >= 0 || from <= 0) return at
            return TextFormat.indexOfWord(data, 0, from, key)
        }

        /** The part of [link] after its last '/' and before '?'. */
        private fun linkKey(link: String?): String? {
            if (link.isNullOrEmpty()) return null
            val slash = link.lastIndexOf('/')
            if (slash == -1) return null
            val q = link.lastIndexOf('?')
            val end = if (q != -1) q else link.length
            return if (slash + 1 < end) link.substring(slash + 1, end) else null
        }

        /** Fills link and picture of each located article from its section of [data]. */
        private fun enrich(news: QuickNewsGoogle, items: ArrayList<QuickAdapter.QuickItem?>, data: String) {
            try {
                Collections.sort<QuickItem?>((items as MutableList<QuickItem?>), SortPos())
            } catch (e: Exception) {
                AppLog.skipped("QuickNewsGoogle.enrich", e)
            }
            for (idx in items.indices) {
                if (news.appContext == null) return
                val item = items[idx] ?: continue
                val start = item.keyEnd
                if (start == 0) continue
                // the section runs to the next located article, or to the end of the data
                val next = items.getOrNull(idx + 1)
                val end = if (next != null && next.blockStart > start) next.blockStart else data.length
                if (item.imageUrl.isNullOrEmpty()) {
                    item.imageUrl = quotedUrlAround(data, imageDot(data, start, end))
                    if (!item.imageUrl.isNullOrEmpty()) news.hasImages = true
                }
                if (item.path.isNullOrEmpty()) {
                    item.path = news.findUrl(start, end, data, item.imageUrl, false)
                    if (item.path.isNullOrEmpty()) continue
                    news.hasImages = true
                }
                if (item.imageUrl.isNullOrEmpty()) {
                    item.imageUrl = news.findUrl(start, end, data, item.path, true)
                    if (item.imageUrl.isNullOrEmpty()) item.imageUrl = item.thumbUrl
                    if (item.imageUrl.isNullOrEmpty()) item.imageUrl = quotedUrlAround(data, TextFormat.indexOfWord(data, start, end, "favicon"))
                }
                if (!item.imageUrl.isNullOrEmpty()) news.hasImages = true
            }
        }

        /** Index of the first '.' in [from, to) that starts an image extension ("jpg", "png", …), or −1. */
        private fun imageDot(data: String, from: Int, to: Int): Int {
            var pos = from
            while (pos + 1 < to) {
                if (data[pos] == '.' && TLD_PARTS.any { it != null && data.startsWith(it, pos + 1) }) return pos
                pos++
            }
            return -1
        }

        /** The quoted "http… URL that contains position [at] (unescaped), or null. */
        private fun quotedUrlAround(data: String, at: Int): String? {
            if (at < 5) return null
            val open = data.lastIndexOf("\"http", at)
            if (open < 0) return null
            val close = data.indexOf("\"", at)
            return if (close > open + 1) FileNames.unescapeJavaText(data.substring(open + 1, close)) else null
        }
    }

    private inner class LocalChromeClient : WebChromeClient() {
        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            val quickNewsGoogle = this@QuickNewsGoogle
            if (newProgress == 100) {
                quickNewsGoogle.progressDone = true
            }
            quickNewsGoogle.newsListener?.onProgress(newProgress)
        }
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onLoadData(dataJson: String?) {
            val dataJsonEmpty = dataJson.isNullOrEmpty()
            val quickNewsGoogle = this@QuickNewsGoogle
            if (dataJsonEmpty) {
                quickNewsGoogle.deliverList(null)
            } else {
                quickNewsGoogle.dataJson = dataJson
                quickNewsGoogle.runInBackground(quickNewsGoogle.LocateTask())
            }
        }

        @JavascriptInterface
        fun onLoadList(listIds: String?, listTitles: String?, listLinks: String?, listImages: String?, listDates: String?) {
            val listIdsEmpty = listIds.isNullOrEmpty()
            val quickNewsGoogle = this@QuickNewsGoogle
            if (listIdsEmpty) {
                quickNewsGoogle.deliverList(null)
                return
            }
            quickNewsGoogle.listIds = listIds
            quickNewsGoogle.listTitles = listTitles
            quickNewsGoogle.listLinks = listLinks
            quickNewsGoogle.listImages = listImages
            quickNewsGoogle.listDates = listDates
            quickNewsGoogle.runInBackground { quickNewsGoogle.makeItemsTask() }
        }
    }

    override fun start(
        context: Context?,
        handler: Handler?,
        url: String?,
        newsListListener: NewsListListener?
    ) {
        super.start(context, handler, url, newsListListener)
        val mainHandler = this.mainHandler ?: return
        mainHandler.post(createWebTask())
    }

    override fun release() {
        MainApp.applyCookieSetting(appContext)
        super.release()
        this.webSafe?.let { webSafe ->
            if (pageLoading) {
                pageLoading = false
                webSafe.stopLoading()
            }
            destroyWebViewNow(this.webSafe)
            this.webSafe = null
        }
        hostActivity = null
        parentView = null
        newsItems = null
        lastDate = null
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

    fun deliverList(list: MutableList<QuickAdapter.QuickItem?>?) {
        var list = list
        if (list.isNullOrEmpty()) {
            val retryCount = this.retryCount
            if (retryCount < 20) {
                if (progressDone) {
                    this.retryCount = retryCount + 1
                }
                mainHandler?.let { handler ->
                    handler.postDelayed(Runnable { queryLater() }, 200L)
                    return
                }
                return
            }
            list = sortedList(newsItems)
        }
        resultList = list
        val handler = mainHandler ?: return
        handler.post { deliverResult() }
    }

    fun sortedList(quickItems: ArrayList<QuickAdapter.QuickItem?>?): MutableList<QuickAdapter.QuickItem?>? {
        if (quickItems.isNullOrEmpty()) {
            return QuickNews.withHeader(null)
        }
        try {
            Collections.sort<QuickItem?>((quickItems as MutableList<QuickAdapter.QuickItem?>), SortNews())
        } catch (e: Exception) {
            AppLog.skipped("QuickNewsGoogle.sortedList", e)
        }
        val withHeader: MutableList<QuickAdapter.QuickItem?> = QuickNews.withHeader(quickItems)
        val list = DataNews.instance(appContext).items
        val size = if (list != null) withHeader.size else 0
        if (list != null && size != 0 && size == list.size) {
            for (index in 0..<size) {
                if (appContext == null) {
                    return null
                }
                val entry = list[index]
                val quickItem: QuickItem? = if (entry != null) (withHeader[index]) else null
                if (entry != null && quickItem != null) {
                    if (!quickItem.path.isNullOrEmpty()) {
                        entry.path = quickItem.path
                        entry.link = null
                    }
                    entry.imageUrl = quickItem.imageUrl
                }
            }
        }
        return list
    }

    fun sortedNew(quickItems: ArrayList<QuickAdapter.QuickItem?>?): MutableList<QuickAdapter.QuickItem?> {
        if (!quickItems.isNullOrEmpty()) {
            try {
                Collections.sort<QuickItem?>((quickItems as MutableList<QuickAdapter.QuickItem?>), SortNews())
            } catch (e: Exception) {
                AppLog.skipped("QuickNewsGoogle.sortedNew", e)
            }
        }
        val withHeader: MutableList<QuickAdapter.QuickItem?> = QuickNews.withHeader(quickItems)
        ch.opumlabs.opumbrowser.glide.ThumbLoader.stopAll()
        DataNews.instance(appContext).setItems(withHeader)
        return withHeader
    }

    /**
     * News item for one scraped article. Articles already in `cached` (same id) are copied
     * from there; new ones get a sortable time (digits of the ISO date, or a running counter when
     * missing) and set [.r].
     */
    fun makeItem(
        id: String?,
        title: String?,
        link: String?,
        image: String?,
        date: String?,
        cached: MutableList<QuickAdapter.QuickItem?>?
    ): QuickItem? {
        var image = image
        var date = date
        if (id.isNullOrEmpty() || title.isNullOrEmpty() || link.isNullOrEmpty()) {
            return null
        }
        if (cached != null) {
            for (old in cached) {
                if (old != null && id == old.label) {
                    val item = QuickItem()
                    item.itemKind = 7
                    item.label = id
                    item.summary = title
                    item.path = old.path
                    item.link = old.link
                    item.imageUrl = old.imageUrl
                    item.thumbUrl = old.thumbUrl
                    item.sourceHtml = old.sourceHtml
                    item.time = old.time
                    return item
                }
            }
        }
        if ("na" == image) {
            image = null
        }
        if ("na" == date) {
            date = null
        }
        var time: Long = 0
        if (!date.isNullOrEmpty()) {
            date = date.replace("-", ".").replace("T", " ").replace("Z", "")
            if (!date.isNullOrEmpty()) {
                try {
                    time = date.replace("[^0-9]".toRegex(), "").toLong()
                } catch (_: Exception) {
                    time = 0
                }
            }
        }
        if (time == 0L) {
            time = ++lastTime
            date = lastDate
        } else {
            lastDate = date
            lastTime = time
        }
        foundNew = true
        val item = QuickItem()
        item.itemKind = 7
        item.label = id
        item.summary = title
        item.link = link
        item.thumbUrl = image
        item.sourceHtml = date
        item.time = time
        return item
    }

    fun findUrl(scanPos: Int, end: Int, html: String, imageUrl: String?, decode: Boolean): String? {
        var scanPos = scanPos
        var foundUrl: String?
        var urlStart: Int = 0
        this.scanPos = scanPos
        var url: String? = null
        while (scanPos < end) {
            val httpIndex = indexOfWord(html, scanPos, end, "\"http")
            val quoteEnd = if (httpIndex < 0) 0 else html.indexOf("\"", httpIndex + 5)
            if (httpIndex < 0 || quoteEnd <= ((httpIndex + 1).also { urlStart = it })) {
                foundUrl = null
            } else {
                this.scanPos = quoteEnd
                foundUrl = FileNames.unescapeJavaText(html.substring(urlStart, quoteEnd))
            }
            if (foundUrl.isNullOrEmpty()) {
                break
            }
            var found = false
            if (decode) {
                val length = foundUrl.length
                if (length >= 8 && (foundUrl != imageUrl) && !foundUrl.contains("/faviconV2?")) {
                    // Accept if the URL mentions "image"/"img"; otherwise reject if it mentions "article"/"amp".
                    var index = 7
                    var isImage = false
                    while (index < length) {
                        val next = index + 1
                        if (next == length) {
                            break
                        }
                        val cCharAt = foundUrl[index]
                        if (cCharAt == 'i' || cCharAt == 'I') {
                            if (foundUrl.startsWith("mage", next) || foundUrl.startsWith("mg", next)) {
                                isImage = true
                                break
                            }
                        } else if (!found && ((cCharAt == 'a' || cCharAt == 'A') && (foundUrl.startsWith(
                                "rticle",
                                next
                            ) || foundUrl.startsWith("mp", next)))
                        ) {
                            found = true
                        }
                        index = next
                    }
                    found = isImage || !found
                }
                if (found) {
                    return foundUrl
                }
            } else if (foundUrl.startsWith("https://lh3.googleusercontent.com")) {
                url = foundUrl
            } else {
                if (!foundUrl.isNullOrEmpty() && foundUrl != imageUrl) {
                    found = !foundUrl.contains("/faviconV2?")
                }
                if (found) {
                    return foundUrl
                }
            }
            val scanPosNow = this.scanPos
            if (scanPosNow <= scanPos) {
                return url
            }
            scanPos = scanPosNow
        }
        return url
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val quickNewsGoogle = this@QuickNewsGoogle
            if (quickNewsGoogle.webSafe != null) {
                quickNewsGoogle.pageLoading = false
                quickNewsGoogle.loadUrl(url)
                if (!quickNewsGoogle.finishHandled && !url.isNullOrEmpty() && (url != quickNewsGoogle.lastFinishedUrl)) {
                    quickNewsGoogle.finishHandled = true
                    quickNewsGoogle.lastFinishedUrl = url
                    quickNewsGoogle.mainHandler?.post(quickNewsGoogle.clearCacheTask())
                }
                if (quickNewsGoogle.pageFinished) {
                    return
                }
                quickNewsGoogle.pageFinished = true
                quickNewsGoogle.retryCount = 0
                if (quickNewsGoogle.webSafe == null) {
                    return
                }
                quickNewsGoogle.runInBackground { quickNewsGoogle.queryItemsTask() }
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val quickNewsGoogle = this@QuickNewsGoogle
            if (quickNewsGoogle.webSafe == null) {
                return
            }
            quickNewsGoogle.pageLoading = true
            quickNewsGoogle.loadUrl(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val quickNewsGoogle = this@QuickNewsGoogle
            quickNewsGoogle.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val handler = quickNewsGoogle.mainHandler ?: return true
            handler.post { quickNewsGoogle.deliverEmpty() }
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val quickNewsGoogle = this@QuickNewsGoogle
            if (quickNewsGoogle.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                quickNewsGoogle.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val quickNewsGoogle = this@QuickNewsGoogle
            if (quickNewsGoogle.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    quickNewsGoogle.loadUrl(url)
                }
            }
            return false
        }
    }

    companion object {
        val TLD_PARTS: Array<String?> =
            arrayOf<String?>("jpg", "jpeg", "webp", "png", "gif", "JPG", "WEBP", "PNG", "GIF")

        @JvmStatic
        fun escapeJs(label: String?): String? {
            if (label == null) {
                return null
            }
            return label.replace("\\", "\\\\").replace("\"", "\\\"").replace("&", "\\u0026")
                .replace("=", "\\u003d").replace(">", "\\u003e")
        }
    }
}
