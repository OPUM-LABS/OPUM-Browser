package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.main.WebData.applyZoomSettings
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlSites.isEmgUrl
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isHmgPath
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.data.book.DataBookOver.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTab.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbTabThumb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookIcon.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTmem.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookTrans.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.data.DataAlbum.Companion.instance
import ch.opumlabs.opumbrowser.data.DataPdf.Companion.instance
import ch.opumlabs.opumbrowser.data.DataCmp.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import ch.opumlabs.opumbrowser.web.WebLoadWrap
import ch.opumlabs.opumbrowser.web.WebLoadWrap.EmgLoadListener
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebEmgTask
import ch.opumlabs.opumbrowser.web.WebEmgLoad
import android.webkit.JavascriptInterface
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.web.WebEmgTask.EmgTaskListener
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import android.webkit.RenderProcessGoneDetail
import android.content.Context
import android.graphics.Bitmap
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.WebData

class WebEmgLoad : WebLoadWrap {
    constructor() : super()

    var appContext: Context? = null
    var loadListener: EmgLoadListener? = null
    var parentView: ViewGroup? = null
    var webNest: WebNestView? = null
    var pageUrl: String? = null
    var imagePos: Int = 0
    var forward: Boolean = false
    var pendingUrl: String? = null
    var loadCount: Int = 0
    var loading: Boolean = false
    var emgTask: WebEmgTask? = null
    var urlLoading: Boolean = false
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null

    fun createWebTask(): Runnable {
        fun setClientStep(): Runnable {
            fun applySettingsStep(): Runnable {
                fun startLoadStep(): Runnable {
                    return Runnable {
                        startLoad(pageUrl)
                    }
                }
                return Runnable {
                    this.webNest?.let { webNest ->
                        urlLoading = true
                        webNest.addJavascriptInterface(WebAppInterface(), "android")
                        val viewGroup = parentView
                        if (viewGroup == null) {
                            return@Runnable
                        }
                        viewGroup.post(startLoadStep())
                    }
                }
            }
            return Runnable {
                this.webNest?.let { webNest ->
                    webNest.setWebViewClient(LocalWebViewClient())
                    val viewGroup = parentView
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post(applySettingsStep())
                }
            }
        }
        return Runnable {
            this.webNest?.let { webNest ->
                applyZoomSettings(webNest, false)
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(setClientStep())
            }
        }
    }

    private fun startLoadTask(): Runnable {
        return Runnable {
            startLoad(pageUrl)
        }
    }

    private fun loadPageTask(): Runnable {
        fun loadPageStep(): Runnable {
            fun preparePageStep(): Runnable {
                fun startPageLoadStep(): Runnable {
                    return Runnable {
                        startLoad(pageUrl)
                    }
                }
                return Runnable {
                    val webNest = this.webNest
                    if (webNest == null) {
                        loading = false
                        return@Runnable
                    }
                    urlLoading = true
                    webNest.addJavascriptInterface(WebAppInterface(), "android")
                    val viewGroup = parentView
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post(startPageLoadStep())
                }
            }
            return Runnable {
                val webNest = this.webNest
                if (webNest == null) {
                    loading = false
                    return@Runnable
                }
                webNest.setWebViewClient(LocalWebViewClient())
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(preparePageStep())
            }
        }
        return Runnable {
            val webNest = this.webNest
            if (webNest == null) {
                loading = false
                return@Runnable
            }
            applyZoomSettings(webNest, false)
            val viewGroup = parentView
            if (viewGroup == null) {
                return@Runnable
            }
            viewGroup.post(loadPageStep())
        }
    }

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val webNest = this.webNest
            if (webNest == null) {
                return@Runnable
            }
            urlLoading = false
            webNest.removeJavascriptInterface("android")
        }
    }

    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val webNest = this.webNest
            if (webNest == null) {
                return@Runnable
            }
            urlLoading = true
            webNest.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webNest)
            finishHandled = false
        }
    }

    private fun reportDoneTask(): Runnable {
        return Runnable {
            loading = false
            loadListener?.onDone()
        }
    }

    private fun readPageTask(): Runnable {
        return Runnable {
            val webEmgTask = emgTask
            if (webEmgTask == null) {
                return@Runnable
            }
            webEmgTask.readPage()
        }
    }

    private fun startLoadOnResult() {
        startLoad(pageUrl)
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onViewHtml(href: String?, innerHTML: String?) {
            val webNest = this@WebEmgLoad.webNest
            webNest?.notifyHtml(href, innerHTML)
        }
    }

    constructor(
        mainActivity: MainActivity?,
        viewGroup: ViewGroup?,
        pageUrl: String?,
        imagePos: Int,
        forward: Boolean,
        emgLoadListener: EmgLoadListener?
    ) {
        if (mainActivity == null || viewGroup == null) {
            return
        }
        this.appContext = mainActivity.applicationContext
        this.loadListener = emgLoadListener
        this.parentView = viewGroup
        this.pageUrl = pageUrl
        this.imagePos = imagePos
        this.forward = forward
        this.loading = true
        val webNestView = WebNestView(mainActivity)
        this.webNest = webNestView
        webNestView.setNoAutofill(true)
        this.webNest?.setVisibility(View.INVISIBLE)
        this.parentView?.addView(this.webNest, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        this.emgTask = WebEmgTask(this.appContext, this.webNest, emgTaskResult())
        this.parentView?.post(loadPageTask())
    }

    override fun release() {
        emgTask?.let { webEmgTask ->
            webEmgTask.release()
            emgTask = null
        }
        appContext = null
        loadListener = null
        pageUrl = null
        pendingUrl = null
        this.webNest?.let { webNest ->
            destroyWebViewNow(webNest)
            this.webNest = null
        }
        parentView = null
    }

    override fun loadImage(index: Int) {
        if (loading || emgTask == null || webNest == null) {
            return
        }
        val urls: ArrayList<String?>? = DataUrl.instance(appContext).urls
        if (urls.isNullOrEmpty()) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        val thumbs: ArrayList<String?>? = DataUrl.instance(appContext).thumbUrls
        if (thumbs.isNullOrEmpty()) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        val size = thumbs.size
        if (size != urls.size) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        if (index < 0 || index >= size) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        urls.set(index, index.toString() + ".jpg")
        val pageUrl = thumbs[index] as String
        if (!UrlSites.isEmgUrl(pageUrl)) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        this.pageUrl = pageUrl
        imagePos = index
        webNest?.postDelayed(startLoadTask(), 200L)
    }

    fun loadUrl(pageUrl: String?) {
        if (this.webNest != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    this.webNest?.let { webNest ->
                        webNest.post(removeJsBridgeTask())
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
            val webNest = this.webNest ?: return
            webNest.post(addJsBridgeTask())
        }
    }

    fun startLoad(pageUrl: String?) {
        val webNest = this.webNest
        if (webNest == null) {
            loading = false
        } else {
            pendingUrl = null
            webNest.openUrl(pageUrl, null)
        }
    }

    private fun emgTaskResult(): EmgTaskListener {
        fun stop(load: WebEmgLoad) {
            load.loading = false
            load.loadListener?.onDone()
        }
        return object : EmgTaskListener {
            override fun onLoading() {
            }

            override fun onResult(links: ArrayList<String?>?, position: Int, count: Int, title: String?) {
                if (emgTask == null) {
                    return
                }
                val webNest = this@WebEmgLoad.webNest
                if (webNest == null) {
                    loading = false
                    return
                }
                if (links.isNullOrEmpty() || title.isNullOrEmpty()) {
                    webNest.postDelayed(readPageTask(), 200L)
                    return
                }
                var current = imagePos
                if (current < 0) {
                    imagePos = position
                    current = position
                }
                // urls: resolved image per page; pages: page url per index.
                val urls: ArrayList<String?>? = DataUrl.instance(appContext).urls
                val pages: ArrayList<String?>? = DataUrl.instance(appContext).thumbUrls
                if (urls.isNullOrEmpty() || pages.isNullOrEmpty() || pages.size != urls.size) {
                    stop(this@WebEmgLoad)
                    return
                }
                val size = pages.size
                if (position >= 0 && position < size) {
                    imagePos = position
                    if (UrlSites.isHmgPath(title)) {
                        urls.set(position, title)
                        loadListener?.onImage(position, title)
                    }
                    current = position
                }
                var done = 0
                for (entry in urls) {
                    if (entry != null && UrlSites.isHmgPath(entry)) {
                        done++
                    }
                }
                if (done == size) {
                    loading = false
                    loadListener?.onFailed()
                    return
                }
                // Page links found on this page end in "-<number>": remember them for those pages.
                for (link in links) {
                    if (link.isNullOrEmpty()) {
                        continue
                    }
                    val dash = link.lastIndexOf('-')
                    if (dash == -1 || dash + 1 >= link.length) {
                        continue
                    }
                    val page = parseIntSafe(link.substring(dash + 1)) - 1
                    if (page != position && page >= 0 && page < size) {
                        pages.set(page, link)
                    }
                }
                // Next page (forward or backward) with a known link and no image yet.
                var next = -1
                val total = pages.size
                if (total == urls.size) {
                    val start = if (current < 0 || current >= total) 0 else current
                    var startNow = start
                    for (step in 0..<total) {
                        startNow = if (forward) (startNow + 1) % total else ((startNow - 1) + total) % total
                        if (startNow == start || startNow < 0 || startNow >= total) {
                            break
                        }
                        val urlAt = urls[startNow]
                        if (UrlSites.isEmgUrl(pages[startNow]) && urlAt != null && !UrlSites.isHmgPath(urlAt)) {
                            next = startNow
                            break
                        }
                    }
                }
                if (next == -1) {
                    stop(this@WebEmgLoad)
                    return
                }
                val page = if (next < size) pages[next] else null
                if (UrlSites.isEmgUrl(page)) {
                    pageUrl = page
                    imagePos = next
                }
                this@WebEmgLoad.webNest?.postDelayed(Runnable { startLoadOnResult() }, 200L)
            }

            override fun onFailed() {
            }
        }
    }

    private inner class LocalWebViewClient : WebViewClient() {

        private fun retryLoadStep(): Runnable {
            return Runnable {
                val webEmgLoad = this@WebEmgLoad
                webEmgLoad.startLoad(webEmgLoad.pageUrl)
            }
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            val webEmgLoad = this@WebEmgLoad
            val webPage = webEmgLoad.webNest
            if (webPage == null) {
                webEmgLoad.loading = false
                return
            }
            webPage.setWebLoading(false)
            webEmgLoad.loadUrl(url)
            if (!webEmgLoad.finishHandled && !url.isNullOrEmpty() && (url != webEmgLoad.lastFinishedUrl)) {
                webEmgLoad.finishHandled = true
                webEmgLoad.lastFinishedUrl = url
                webEmgLoad.parentView?.post(webEmgLoad.clearCacheTask())
            }
            if (!UrlSites.isEmgUrl(url)) {
                var pageText: String? = null
                webEmgLoad.pendingUrl = null
                val loadCount = webEmgLoad.loadCount
                if (loadCount < 3) {
                    webEmgLoad.loadCount = loadCount + 1
                    webPage.postDelayed(retryLoadStep(), 400L)
                    return
                }
                var imagePos = webEmgLoad.imagePos
                val context = webEmgLoad.appContext
                val thumbs: ArrayList<String?>? = if (context != null) DataUrl.instance(context).thumbUrls else null
                if (context != null && !thumbs.isNullOrEmpty()) {
                    val size = thumbs.size
                    if (imagePos < 0 || imagePos >= size) {
                        imagePos = 0
                    }
                    var index = imagePos
                    var itemIndex = 0
                    while (itemIndex < size) {
                        itemIndex++
                        index = if (webEmgLoad.forward) (index + 1) % size else ((index - 1) + size) % size
                        if (index == imagePos || index < 0 || index >= size) {
                            break
                        }
                        val page = thumbs[index] as String
                        if (UrlSites.isEmgUrl(page)) {
                            pageText = page
                            break
                        }
                    }
                }
                if (pageText == null) {
                    webEmgLoad.loading = false
                    webEmgLoad.loadListener?.let { emgLoadListener ->
                        emgLoadListener.onDone()
                        return
                    }
                    return
                }
            }
            webEmgLoad.loadCount = 0
            if (MainUtil.sameObject(webEmgLoad.pendingUrl, url)) {
                return
            }
            webEmgLoad.pendingUrl = url
            webEmgLoad.webNest?.postDelayed(webEmgLoad.readPageTask(), 200L)
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webEmgLoad = this@WebEmgLoad
            val page = webEmgLoad.webNest ?: return
            page.setWebLoading(true)
            webEmgLoad.loadUrl(url)
        }

        override fun onReceivedError(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?,
            webResourceError: WebResourceError?
        ) {
            super.onReceivedError(webView, webResourceRequest, webResourceError)
            if (webResourceError == null) return
            val webEmgTask = this@WebEmgLoad.emgTask ?: return
            webEmgTask.checkNetError(webResourceError.errorCode)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webEmgLoad = this@WebEmgLoad
            webEmgLoad.webNest = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webEmgLoad.parentView ?: return true
            viewGroup.post(webEmgLoad.reportDoneTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webEmgLoad = this@WebEmgLoad
            if (webEmgLoad.webNest != null && webResourceRequest != null && webResourceRequest.url != null) {
                webEmgLoad.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webEmgLoad = this@WebEmgLoad
            if (webEmgLoad.webNest != null && webResourceRequest != null && webResourceRequest.url != null) {
                val pageUrl = webResourceRequest.url.toString()
                if (!pageUrl.isNullOrEmpty()) {
                    webEmgLoad.loadUrl(pageUrl)
                    if (UrlSites.isEmgUrl(pageUrl)) {
                        webEmgLoad.startLoad(pageUrl)
                    }
                }
            }
            return true
        }
    }
}
