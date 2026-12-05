package ch.opumlabs.opumbrowser.main

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem
import ch.opumlabs.opumbrowser.pref.store.AlbumSettings
import ch.opumlabs.opumbrowser.dialog.ResultListener
import java.util.ArrayList
import android.content.Context
import android.graphics.Bitmap
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefAlbum
import ch.opumlabs.opumbrowser.pref.PrefAlbum.Companion.saveTrans
import ch.opumlabs.opumbrowser.view.MyWebSafe
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.select.Elements

class MainTransText(
    mainActivity: MainActivity?,
    context: Context?,
    viewGroup: ViewGroup?,
    readItems: ArrayList<ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem?>?,
    targetCount: Int,
    baseUrl: String?,
    setDeskListener: ResultListener?
) {
    var hostActivity: MainActivity? = null
    var appContext: Context? = null
    var deskListener: ResultListener? = null
    var parentView: ViewGroup? = null
    var textItems: ArrayList<ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem?>? = null
    var targetCount: Int = 0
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
            var targetCount = this.targetCount
            if (targetCount <= 0) {
                targetCount = -2
            }
            parentView?.addView(webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, targetCount))
            parentView?.post(loadTextTask())
        }
    }

    private fun loadTextTask(): Runnable {
        fun loadTextStep(): Runnable {
            fun prepareWebStep(): Runnable {
                fun runTransScriptStep(): Runnable {
                    return Runnable {
                        if (webSafe == null) {
                            return@Runnable
                        }
                        runInBackground(transScriptTask())
                    }
                }
                return Runnable {
                    this.webSafe?.let { webSafe ->
                        urlLoading = true
                        webSafe.addJavascriptInterface(WebAppInterface(), "android")
                        val viewGroup = parentView
                        if (viewGroup == null) {
                            return@Runnable
                        }
                        viewGroup.post(runTransScriptStep())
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
                    viewGroup.post(prepareWebStep())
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
                viewGroup.post(loadTextStep())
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
            deskListener?.onChanged(false)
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
            val textItems = this.textItems
            if (textItems.isNullOrEmpty()) {
                pendingHtml = null
            } else {
                val sb =
                    StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/><style>body{margin:0;}div{margin:0;position:absolute;max-width:100%;height:auto;}p{margin:0;font-size:10px;}</style></head><body>")
                val size = textItems.size
                var index = 0
                while (index < size) {
                    val readItem: ReadItem? = textItems[index]
                    index++
                    if (readItem != null) {
                        sb.append("<div id='")
                        sb.append(readItem.index)
                        sb.append("'><p>")
                        sb.append(readItem.articleTitle)
                        sb.append("</p></div>")
                    }
                }
                sb.append("</body></html>")
                pendingHtml = sb.toString()
            }
            this.pendingHtml = pendingHtml
            if (baseUrl.isNullOrEmpty()) {
                baseUrl = UrlUtil.httpsUrl("opum_trans_", null)
            }
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            webSafe.post(evalTransScriptStep())
        }
    }

    private fun evalLongPressJsTask(outer: MainTransText, script: String?): Runnable {
        return Runnable {
            PageScripts.evalLongPressJs(outer.webSafe, script)
        }
    }

    internal inner class ReadResultTask : Runnable {

        private fun readAgainStep(): Runnable {
            return Runnable {
                val webSafe = this@MainTransText.webSafe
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

        private fun reportResultStep(outer: ReadResultTask?, deskMode: Boolean): Runnable {
            return Runnable {
                deskListener?.onChanged(deskMode)
                retryPending = false
            }
        }

        override fun run() {
            var document: Document?
            val docHtml = this@MainTransText.docHtml
            this@MainTransText.docHtml = null
            var isRetry = false
            val base = baseUrl
            try {
                if (!docHtml.isNullOrEmpty() && base != null) {
                    document = Jsoup.parse(docHtml, base)
                    val elementsSelect: Elements? = document.select("div")
                    if (elementsSelect != null && elementsSelect.isNotEmpty()) {
                        val canRetry = this@MainTransText.retryCount < 5
                        val size = elementsSelect.size
                        for (element in elementsSelect) {
                            val color = ColorUtil.parseColorSafe(element.id())
                            val textItems = this@MainTransText.textItems
                            val readItem: ReadItem? =
                                if (textItems == null || color < 0 || color >= textItems.size) null else textItems[color]
                            if (readItem == null) {
                                continue
                            } else {
                                element.selectFirst("p")?.let { elementSelectFirst ->
                                    readItem.transText = elementSelectFirst.text()
                                    if (elementSelectFirst.selectFirst("font") == null) {
                                        readItem.mediaKind = 1
                                    } else {
                                        readItem.mediaKind = 2
                                    }
                                }
                                if (readItem.mediaKind != 2) {
                                    isRetry = true
                                    if (canRetry) {
                                        break
                                    }
                                } else {
                                    continue
                                }
                            }
                        }
                        isRetry = !isRetry
                    }
                }
            } catch (_: Exception) {
                document = null
            } catch (_: LinkageError) {
                document = null
            } catch (_: OutOfMemoryError) {
                document = null
            }
            val retryCount = if (isRetry) 0 else this@MainTransText.retryCount
            if (isRetry || retryCount >= 5) {
                val webSafe = this@MainTransText.webSafe ?: return
                webSafe.post(reportResultStep(this, isRetry))
                return
            }
            this@MainTransText.retryCount = retryCount + 1
            val webSafe = this@MainTransText.webSafe
            webSafe?.postDelayed(readAgainStep(), 100L)
        }
    }

    private inner class WebAppInterface {

        private fun pageReadyStep(): Runnable {
            fun evalJsTask(): Runnable {
                return Runnable {
                    val webSafe = this@MainTransText.webSafe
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
                val mainTransText = this@MainTransText
                if (mainTransText.observeState != 1) {
                    val observeUrl = mainTransText.observeUrl
                    mainTransText.observeUrl = null
                    if (!observeUrl.isNullOrEmpty()) {
                        if (observeUrl.isNullOrEmpty()) {
                            return@Runnable
                        }
                        mainTransText.runInBackground(evalLongPressJsTask(mainTransText, observeUrl))
                    } else {
                        if (!mainTransText.observeDone || mainTransText.retryPending) {
                            return@Runnable
                        }
                        mainTransText.retryPending = true
                        mainTransText.retryCount = 0
                        mainTransText.webSafe?.postDelayed(evalJsTask(), 100L)
                    }
                }
            }
        }

        @JavascriptInterface
        fun onDocHtml(docHtml: String?) {
            val mainTransText = this@MainTransText
            if (mainTransText.webSafe == null) {
                return
            }
            mainTransText.docHtml = docHtml
            mainTransText.runInBackground(mainTransText.ReadResultTask())
        }

        @JavascriptInterface
        fun onObserDet(innerText: String?, state: Int) {
            val mainTransText = this@MainTransText
            if (state == 0) {
                mainTransText.observeState = 1
            } else {
                mainTransText.observeState = 3
                mainTransText.observeDone = state == 2
                if (AlbumSettings.transPick.value.isNullOrEmpty()) {
                    AlbumSettings.editLocal { set(AlbumSettings.transPick, innerText) }
                    AlbumSettings.editLocal { set(AlbumSettings.transCode, "") }
                    PrefAlbum.saveTrans(mainTransText.appContext)
                }
                if (MainUtil.sameObject(mainTransText.observeUrl, innerText)) {
                    mainTransText.observeUrl = null
                }
            }
            val viewGroup = mainTransText.parentView ?: return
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
        this.deskListener = setDeskListener
        this.parentView = viewGroup
        this.textItems = readItems
        this.targetCount = targetCount
        this.baseUrl = baseUrl
        this.observeState = 1
        this.observeUrl = AlbumSettings.transPick.value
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
        deskListener = null
        parentView = null
        textItems = null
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
            val mainTransText = this@MainTransText
            if (mainTransText.webSafe != null) {
                mainTransText.pageLoading = false
                mainTransText.loadUrl(url)
                if (!mainTransText.finishHandled && !url.isNullOrEmpty() && (url != mainTransText.lastFinishedUrl)) {
                    mainTransText.finishHandled = true
                    mainTransText.lastFinishedUrl = url
                    mainTransText.parentView?.post(mainTransText.clearCacheTask())
                }
                mainTransText.jsReady = true
                if (mainTransText.pendingJs.isNullOrEmpty()) {
                    return
                }
                val pendingJs = mainTransText.pendingJs
                mainTransText.jsReady = false
                mainTransText.pendingJs = null
                PageScripts.evalJsNow(mainTransText.webSafe, pendingJs, true)
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val mainTransText = this@MainTransText
            if (mainTransText.webSafe == null) {
                return
            }
            mainTransText.pageLoading = true
            mainTransText.loadUrl(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val mainTransText = this@MainTransText
            mainTransText.webSafe = null
            WebData.onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = mainTransText.parentView ?: return true
            viewGroup.post(mainTransText.reportFailedTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val mainTransText = this@MainTransText
            if (mainTransText.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                mainTransText.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val mainTransText = this@MainTransText
            if (mainTransText.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    mainTransText.loadUrl(url)
                }
            }
            return false
        }
    }
}
