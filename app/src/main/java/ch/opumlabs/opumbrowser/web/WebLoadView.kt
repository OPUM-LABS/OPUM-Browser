package ch.opumlabs.opumbrowser.web

import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.main.WebData.applyZoomSettings
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebLoadTask
import ch.opumlabs.opumbrowser.web.WebLoadView
import android.webkit.WebChromeClient
import android.graphics.Bitmap
import ch.opumlabs.opumbrowser.main.WebData

class WebLoadView(webViewActivity: WebViewActivity?, viewGroup: ViewGroup?, pageUrl: String?) {
    var parentView: ViewGroup? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var pageUrl: String? = null
    var urlLoading: Boolean = false
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null

    private fun createWebTask(): Runnable {
        fun setClientStep(): Runnable {
            fun applySettingsStep(): Runnable {
                fun startLoadStep(): Runnable {
                    return Runnable {
                        val webSafe = this.webSafe
                        val url = pageUrl
                        if (webSafe == null || url == null) {
                            return@Runnable
                        }
                        webSafe.loadUrl(url)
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
                        viewGroup.post(startLoadStep())
                    }
                }
            }
            return Runnable {
                this.webSafe?.let { webSafe ->
                    webSafe.setWebViewClient(LocalWebViewClient())
                    this.webSafe?.setWebChromeClient(LocalChromeClient())
                    val viewGroup = parentView
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post(applySettingsStep())
                }
            }
        }
        return Runnable {
            this.webSafe?.let { webSafe ->
                applyZoomSettings(webSafe, true)
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(setClientStep())
            }
        }
    }

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val safe = webSafe
            if (safe == null) {
                return@Runnable
            }
            urlLoading = false
            safe.removeJavascriptInterface("android")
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

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun failedTask() {
        val webLoadTask: WebLoadTask = WebLoadTask.instance()
        if (webLoadTask.loadWeb != null) {
            webLoadTask.loadState = 2
            webLoadTask.taskListener?.onFailed()
        }
    }

    private inner class LocalChromeClient : WebChromeClient() {
        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            if (this@WebLoadView.webSafe == null) {
                return
            }
            WebLoadTask.instance().onProgress(newProgress)
        }
    }

    private inner class WebAppInterface {
        var bridgeText: String? = null

        private fun bridgeText() {
            val bridgeText = this.bridgeText
            this.bridgeText = null
            WebLoadTask.instance().extractImages(bridgeText)
        }

        @JavascriptInterface
        fun onLoadHtml(innerHTML: String?) {
            bridgeText = innerHTML
            val viewGroup = parentView ?: return
            viewGroup.post { bridgeText() }
        }
    }

    init {
        run init@{
        if (webViewActivity == null || viewGroup == null) {
            return@init
        }
        this.parentView = viewGroup
        this.pageUrl = pageUrl
        val safe = MyWebSafe(webViewActivity)
        this.webSafe = safe
        MainApp.resumeWebTimers(webViewActivity, safe)
        this.webSafe?.setVisibility(View.INVISIBLE)
        this.parentView?.addView(this.webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        val task: WebLoadTask = WebLoadTask.instance()
        val webSafe = this.webSafe
        task.started = true
        task.loadWeb = webSafe
        task.taskListener = null
        task.loadState = 0
        task.netError = false
        this.parentView?.post(createWebTask())

        }
    }

    fun loadUrl(pageUrl: String?) {
        if (webSafe != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    webSafe?.let { safe ->
                        safe.post(removeJsBridgeTask())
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
            val safe = webSafe ?: return
            safe.post(addJsBridgeTask())
        }
    }

    fun release() {
        val webLoadTask: WebLoadTask = WebLoadTask.instance()
        webLoadTask.netError = false
        webLoadTask.stopImages()
        webLoadTask.started = false
        webLoadTask.loadWeb = null
        webLoadTask.taskListener = null
        webLoadTask.loadState = 0
        webLoadTask.netError = false
        pageUrl = null
        this.webSafe?.let { webSafe ->
            if (pageLoading) {
                pageLoading = false
                webSafe.stopLoading()
            }
            destroyWebViewNow(this.webSafe)
            this.webSafe = null
        }
        parentView = null
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val webLoadView = this@WebLoadView
            if (webLoadView.webSafe != null) {
                webLoadView.pageLoading = false
                webLoadView.loadUrl(url)
                if (!webLoadView.finishHandled && !url.isNullOrEmpty() && (url != webLoadView.lastFinishedUrl)) {
                    webLoadView.finishHandled = true
                    webLoadView.lastFinishedUrl = url
                    webLoadView.parentView?.post(webLoadView.clearCacheTask())
                }
                webLoadView.pageUrl = url
                val webLoadTask: WebLoadTask = WebLoadTask.instance()
                if (webLoadTask.loadWeb != null) {
                    webLoadTask.loadState = 2
                    webLoadTask.taskListener?.onStopped()
                }
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webLoadView = this@WebLoadView
            if (webLoadView.webSafe == null) {
                return
            }
            webLoadView.pageLoading = true
            webLoadView.loadUrl(url)
            webLoadView.pageUrl = url
            WebLoadTask.instance().onProgress(0)
        }

        override fun onReceivedError(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?,
            webResourceError: WebResourceError?
        ) {
            super.onReceivedError(webView, webResourceRequest, webResourceError)
            if (webResourceError == null) {
                return
            }
            WebLoadTask.instance().checkNetError(webResourceError.errorCode)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webLoadView = this@WebLoadView
            webLoadView.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webLoadView.parentView ?: return true
            viewGroup.post { failedTask() }
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webLoadView = this@WebLoadView
            if (webLoadView.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                webLoadView.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webLoadView = this@WebLoadView
            if (webLoadView.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    webLoadView.loadUrl(url)
                    webLoadView.webSafe?.loadUrl(url)
                }
            }
            return true
        }
    }
}
