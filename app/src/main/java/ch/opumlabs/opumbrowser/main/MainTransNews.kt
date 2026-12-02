package ch.opumlabs.opumbrowser.main

import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.data.DataNews
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.DataSearch.Companion.instance
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookSearch.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefFloat.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSub.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefVideo.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefZtri.Companion.get
import ch.opumlabs.opumbrowser.view.MyWebSafe
import org.jsoup.Jsoup

class MainTransNews(
    mainActivity: MainActivity?,
    context: Context?,
    viewGroup: ViewGroup?,
    list: MutableList<QuickItem?>?,
    transNewsListener: TransNewsListener?
) {
    var hostActivity: MainActivity? = null
    var appContext: Context? = null
    var newsListener: TransNewsListener? = null
    var parentView: ViewGroup? = null
    var newsItems: MutableList<QuickItem?>? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var jsReady: Boolean = false
    var urlLoading: Boolean = false
    var pendingJs: String? = null
    var observeState: Int = 0
    var observeDone: Boolean = false
    var observeUrl: String? = null
    var baseUrl: String? = null
    var retryPending: Boolean = false
    var retryCount: Int = 0
    var targetCount: Int = 0
    var secretMode: Boolean = false
    var earlyMode: Boolean = false
    var stopped: Boolean = false
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var pendingHtml: String? = null
    var docHtml: String? = null

    private fun createWebTask(): Runnable {
        return Runnable {
            val safe: MyWebSafe?
            if (parentView == null || webSafe != null) {
                return@Runnable
            }
            if (hostActivity != null) {
                safe = MyWebSafe(hostActivity)
                webSafe = safe
            } else {
                if (appContext == null) {
                    return@Runnable
                }
                safe = MyWebSafe(appContext)
                webSafe = safe
            }
            MainApp.resumeWebTimers(appContext, safe)
            webSafe?.setVisibility(View.INVISIBLE)
            parentView?.addView(webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            parentView?.post(countTargetsTask())
        }
    }

    private fun countTargetsTask(): Runnable {
        fun targetCountStep(): Runnable {
            fun targetCountTask(): Runnable {
                fun reportCount() {
                    if (this.webSafe == null) {
                        return
                    }
                    newsListener?.let { transNewsListener ->
                        targetCount = transNewsListener.targetCount()
                    }
                    runInBackground(transScriptTask())
                }
                return Runnable {
                    this.webSafe?.let { webSafe ->
                        urlLoading = true
                        webSafe.addJavascriptInterface(WebAppInterface(), "android")
                        val viewGroup = parentView
                        if (viewGroup == null) {
                            return@Runnable
                        }
                        viewGroup.post { reportCount() }
                    }
                }
            }
            return Runnable {
                this.webSafe?.let { webSafe ->
                    webSafe.setWebViewClient(LocalWebViewClient())
                    val viewGroup = parentView
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post(targetCountTask())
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
                webSafe.overScrollMode = 2
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(targetCountStep())
            }
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun reportFailedTask(): Runnable {
        return Runnable {
            newsListener?.onDone(false)
            retryPending = false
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
            webSafe.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun transScriptTask(): Runnable {
        fun evalTransScriptStep(): Runnable {
            fun transScriptJsTask(): Runnable {
                return Runnable {
                    val pendingJs: String?
                    if (this.webSafe != null) {
                        pendingJs = PageScripts.translateJs(null)
                        this.pendingJs = pendingJs
                        if (!jsReady || this.pendingJs.isNullOrEmpty()) {
                            return@Runnable
                        }
                        val pendingJsNow = this.pendingJs
                        jsReady = false
                        this.pendingJs = null
                        PageScripts.evalJsNow(this.webSafe, pendingJsNow, true)
                    }
                }
            }
            return Runnable {
                val pendingHtml = this.pendingHtml
                this.pendingHtml = null
                if (pendingHtml.isNullOrEmpty()) return@Runnable
                val webSafe = this.webSafe ?: return@Runnable
                StreamUtil.loadHtml(webSafe, baseUrl, pendingHtml)
                runInBackground(transScriptJsTask())
            }
        }
        return Runnable {
            val pendingHtml: String?
            var targetCount: Int
            val list = newsItems
            val size = if (list == null) 0 else list.size
            if (list == null || size == 0) {
                pendingHtml = null
            } else {
                val sb =
                    StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/><style>body{margin:0;}div{margin:0;position:absolute;max-width:100%;height:auto;}p,h1,h2{margin:0;font-size:10px;}</style></head><body>")
                for (index in 0..<size) {
                    val secretMode = this.secretMode
                    this.secretMode = !secretMode
                    val targetCountNow = this.targetCount
                    if (secretMode) {
                        targetCount = targetCountNow + index
                        if (targetCount >= size) {
                            targetCount = targetCountNow - 1
                            this.secretMode = secretMode
                        }
                    } else {
                        targetCount = targetCountNow - index
                        if (targetCount < 0) {
                            targetCount = targetCountNow + 1
                            this.secretMode = secretMode
                        }
                    }
                    this.targetCount = targetCount
                    val quickItem: QuickItem? = if (targetCount >= 0 && targetCount < size) (list[targetCount]) else null
                    if (targetCount >= 0 && targetCount < size && quickItem != null && quickItem.itemKind == 7) {
                        sb.append("<div id='")
                        sb.append(quickItem.newsIndex)
                        sb.append("'><p>")
                        sb.append(quickItem.label)
                        sb.append("</p><h1>")
                        sb.append(quickItem.summary)
                        sb.append("</h1></div>")
                    }
                }
                sb.append("</body></html>")
                pendingHtml = sb.toString()
            }
            this.pendingHtml = pendingHtml
            baseUrl = UrlUtil.httpsUrl("soul_title_", null)
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            webSafe.post(evalTransScriptStep())
        }
    }

    private fun evalLongPressJsTask(outer: MainTransNews, script: String?): Runnable {
        return Runnable {
            PageScripts.evalLongPressJs(outer.webSafe, script)
        }
    }

    internal inner class ReadResultTask : Runnable {

        private fun reportDone() {
            newsListener?.onDone(true)
        }

        private fun readAgainStep(): Runnable {
            return Runnable {
                val webSafe = this@MainTransNews.webSafe
                if (webSafe == null) {
                    return@Runnable
                }
                PageScripts.evalJs(
                    webSafe,
                    "(function(){android.onDocHtml(document.documentElement.innerHTML);})();",
                    false
                )
            }
        }

        private fun reportResultStep(): Runnable {
            return Runnable {
                newsListener?.onDone(false)
                retryPending = false
            }
        }

        /**
         * Reads the translated news HTML ([.y]) back into the news items (div id = item index):
         * m = 1 unchanged / not translated, 2 translated (title and description). Retries up to
         * 5 times while items are still untranslated, then reports completion.
         */
        override fun run() {
            val html = docHtml
            docHtml = null
            stopped = false
            var complete = false
            val base = baseUrl
            try {
                if (!html.isNullOrEmpty() && base != null) {
                    val doc = Jsoup.parse(html, base)
                    DataNews.instance(appContext).newsPick = ZtwoSettings.newsPick.value
                    val divs = doc.select("div")
                    if (divs.isNotEmpty()) {
                        val earlyStop = !earlyMode && retryCount < 5
                        var pending = false
                        for (div in divs) {
                            val index = ColorUtil.parseColorSafe(div.id())
                            val item: QuickItem? =
                                if (index >= 0 && index < (newsItems?.size ?: 0))
                                    newsItems?.get(index)
                                else
                                    null
                            if (item == null || item.itemKind != 7) {
                                continue
                            }
                            div.selectFirst("p")?.let { p ->
                                if (p.selectFirst("font") == null) {
                                    item.transState = 1
                                } else {
                                    val pageUrl = p.text()
                                    if (pageUrl.isNullOrEmpty()) {
                                        item.transState = 1
                                    } else {
                                        val h1 = div.selectFirst("h1")
                                        val title = if (h1 != null) h1.text() else null
                                        if (MainUtil.sameObject(item.label, pageUrl) && MainUtil.sameObject(
                                                item.summary,
                                                title
                                            )
                                        ) {
                                            item.transState = 1
                                        } else {
                                            item.transState = 2
                                            item.transTitle = pageUrl
                                            item.sourceName = title
                                        }
                                    }
                                }
                            }
                            if (item.transState != 2) {
                                pending = true
                                if (earlyStop) {
                                    break
                                }
                            } else {
                                stopped = true
                            }
                        }
                        complete = !pending
                    }
                }
            } catch (_: Exception) {
                complete = false
            } catch (_: LinkageError) {
                complete = false
            } catch (_: OutOfMemoryError) {
                complete = false
            }
            if (!complete) {
                if (earlyMode && stopped) {
                    // First pass produced some translations: show them while retrying.
                    earlyMode = false
                    val webSafe = this@MainTransNews.webSafe ?: return
                    webSafe.post { reportDone() }
                }
                if (retryCount < 5) {
                    retryCount++
                    this@MainTransNews.webSafe?.postDelayed(readAgainStep(), 100L)
                    return
                }
            }
            this@MainTransNews.webSafe?.post(reportResultStep())
        }
    }

    interface TransNewsListener {
        fun onDone(isOk: Boolean)

        fun targetCount(): Int
    }

    private inner class WebAppInterface {

        private fun pageReadyStep(): Runnable {
            fun evalJsTask(): Runnable {
                return Runnable {
                    val webSafe = this@MainTransNews.webSafe
                    if (webSafe == null) {
                        return@Runnable
                    }
                    PageScripts.evalJs(
                        webSafe,
                        "(function(){android.onDocHtml(document.documentElement.innerHTML);})();",
                        false
                    )
                }
            }
            return Runnable {
                val mainTransNews = this@MainTransNews
                if (mainTransNews.observeState != 1) {
                    val observeUrl = mainTransNews.observeUrl
                    mainTransNews.observeUrl = null
                    if (!observeUrl.isNullOrEmpty()) {
                        if (observeUrl.isNullOrEmpty()) {
                            return@Runnable
                        }
                        mainTransNews.runInBackground(evalLongPressJsTask(mainTransNews, observeUrl))
                    } else {
                        if (!mainTransNews.observeDone || mainTransNews.retryPending) {
                            return@Runnable
                        }
                        mainTransNews.retryPending = true
                        mainTransNews.retryCount = 0
                        mainTransNews.webSafe?.postDelayed(evalJsTask(), 100L)
                    }
                }
            }
        }

        @JavascriptInterface
        fun onDocHtml(docHtml: String?) {
            val mainTransNews = this@MainTransNews
            if (mainTransNews.webSafe == null) {
                return
            }
            mainTransNews.docHtml = docHtml
            mainTransNews.runInBackground(mainTransNews.ReadResultTask())
        }

        @JavascriptInterface
        fun onObserDet(innerText: String?, state: Int) {
            val mainTransNews = this@MainTransNews
            if (state == 0) {
                mainTransNews.observeState = 1
            } else {
                mainTransNews.observeState = 3
                mainTransNews.observeDone = state == 2
                if (ZtwoSettings.newsPick.value.isNullOrEmpty()) {
                    ZtwoSettings.edit(mainTransNews.appContext) { set(ZtwoSettings.newsPick, innerText) }
                }
                if (MainUtil.sameObject(mainTransNews.observeUrl, innerText)) {
                    mainTransNews.observeUrl = null
                }
            }
            val viewGroup = mainTransNews.parentView ?: return
            viewGroup.post(pageReadyStep())
        }
    }

    init {
        run init@{
        if (context == null || viewGroup == null) {
            return@init
        }
        this.hostActivity = mainActivity
        this.appContext = context
        this.newsListener = transNewsListener
        this.parentView = viewGroup
        this.newsItems = list
        this.earlyMode = true
        this.observeState = 1
        this.observeUrl = ZtwoSettings.newsPick.value
        viewGroup.post(createWebTask())

        }
    }

    fun loadUrl(pageUrl: String?) {
        if (this.webSafe != null) {
            val isHttp = UrlUtil.isHttpUrl(pageUrl)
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

    fun release() {
        this.webSafe?.let { webSafe ->
            if (pageLoading) {
                pageLoading = false
                webSafe.stopLoading()
            }
            WebData.destroyWebViewNow(this.webSafe)
            this.webSafe = null
        }
        hostActivity = null
        appContext = null
        newsListener = null
        parentView = null
        newsItems = null
        pendingJs = null
        observeUrl = null
        baseUrl = null
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(appContext, runnable)
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val mainTransNews = this@MainTransNews
            if (mainTransNews.webSafe != null) {
                mainTransNews.pageLoading = false
                mainTransNews.loadUrl(url)
                if (!mainTransNews.finishHandled && !url.isNullOrEmpty() && (url != mainTransNews.lastFinishedUrl)) {
                    mainTransNews.finishHandled = true
                    mainTransNews.lastFinishedUrl = url
                    mainTransNews.parentView?.post(mainTransNews.clearCacheTask())
                }
                mainTransNews.jsReady = true
                if (mainTransNews.pendingJs.isNullOrEmpty()) {
                    return
                }
                val pendingJs = mainTransNews.pendingJs
                mainTransNews.jsReady = false
                mainTransNews.pendingJs = null
                PageScripts.evalJsNow(mainTransNews.webSafe, pendingJs, true)
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val mainTransNews = this@MainTransNews
            if (mainTransNews.webSafe == null) {
                return
            }
            mainTransNews.pageLoading = true
            mainTransNews.loadUrl(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val mainTransNews = this@MainTransNews
            mainTransNews.webSafe = null
            WebData.onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = mainTransNews.parentView ?: return true
            viewGroup.post(mainTransNews.reportFailedTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val mainTransNews = this@MainTransNews
            if (mainTransNews.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                mainTransNews.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val mainTransNews = this@MainTransNews
            if (mainTransNews.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    mainTransNews.loadUrl(url)
                }
            }
            return false
        }
    }
}
