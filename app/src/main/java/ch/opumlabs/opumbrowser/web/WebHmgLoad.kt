package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.cached
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.cached
import ch.opumlabs.opumbrowser.main.WebData.applyZoomSettings
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.UrlSites.isHmgUrl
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
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.data.DataTrans.Companion.instance
import ch.opumlabs.opumbrowser.data.DataNews.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookPms.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPass.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSync.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefWeb.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookRecent.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookAds.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookOver.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookPop.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.cached
import ch.opumlabs.opumbrowser.db.book.DbBookLink.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookJava.Companion.cached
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
import android.webkit.JavascriptInterface
import ch.opumlabs.opumbrowser.main.MainActivity
import ch.opumlabs.opumbrowser.data.DataUrl
import android.webkit.WebViewClient
import android.webkit.WebResourceError
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.web.WebHmgTask
import android.util.SparseIntArray
import ch.opumlabs.opumbrowser.web.WebHmgLoad
import ch.opumlabs.opumbrowser.web.WebHmgTask.HmgTaskListener
import android.content.Context
import android.graphics.Bitmap
import android.webkit.URLUtil
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.WebData

class WebHmgLoad : WebLoadWrap {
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
    var hmgTask: WebHmgTask? = null
    var urlLoading: Boolean = false
    var triedPositions: SparseIntArray? = null
    var stopped: Boolean = false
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
            if (stopped) {
                stopped = false
                startLoad(pageUrl)
            }
        }
    }

    private fun loadImageStart() {
        startLoad(pageUrl)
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
            if (stopped) return@Runnable
            val webHmgTask = hmgTask ?: return@Runnable
            webHmgTask.readPage()
        }
    }

    private fun showImagesStart() {
        startLoad(pageUrl)
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onViewHtml(href: String?, innerHTML: String?) {
            val webNest = this@WebHmgLoad.webNest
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
        this.hmgTask = WebHmgTask(this.appContext, this.webNest, hmgTaskResult())
        this.parentView?.post(loadPageTask())
    }

    override fun release() {
        hmgTask?.let { webHmgTask ->
            webHmgTask.release()
            hmgTask = null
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
        if (stopped || loading || hmgTask == null || webNest == null) {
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
        if (triedBefore(index)) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        urls.set(index, index.toString() + ".webp")
        val pageUrl = thumbs[index]
        if (!URLUtil.isNetworkUrl(pageUrl)) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        this.pageUrl = pageUrl
        imagePos = index
        webNest?.postDelayed(Runnable { loadImageStart() }, 200L)
    }

    override fun onViewHtml(position: Int, url: String?) {
        if (!this.loading || hmgTask == null || webNest == null || imagePos == position) {
            return
        }
        if (!URLUtil.isNetworkUrl(url)) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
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
        if (position < 0 || position >= size) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        val pageUrl = urls[position]
        if (URLUtil.isNetworkUrl(pageUrl)) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onImage(position, pageUrl)
                return
            }
            return
        }
        if (triedBefore(position)) {
            loadListener?.let { emgLoadListener ->
                emgLoadListener.onDone()
                return
            }
            return
        }
        if (imagePos != position) {
            stopped = true
            this.pageUrl = url
            imagePos = position
            val page = webNest ?: return
            val loading = page.loading
            if (loading) {
                page.stopLoading()
            }
            hmgTask?.cancel()
            page.postDelayed(startLoadTask(), if (loading) 800L else 200L)
        }
    }

    fun loadUrl(pageUrl: String?) {
        if (webNest != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    webNest?.let { page ->
                        page.post(removeJsBridgeTask())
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
            val page = webNest ?: return
            page.post(addJsBridgeTask())
        }
    }

    fun triedBefore(current: Int): Boolean {
        val sparseIntArray = this.triedPositions
        if (sparseIntArray == null) {
            val triedPositions = SparseIntArray()
            this.triedPositions = triedPositions
            triedPositions.put(current, 1)
            return false
        }
        val tries = sparseIntArray.get(current, -1)
        if (tries == -1) {
            this.triedPositions?.put(current, 1)
            return false
        }
        if (tries >= 10) {
            return true
        }
        this.triedPositions?.put(current, tries + 1)
        return false
    }

    /** [urls]: image url per page (network url once known), [thumbs]: page url per index; [imagePos]: the index of the page just read. */
    fun showImages(urls: ArrayList<String?>?, thumbs: ArrayList<String?>?, imagePos: Int) {
        if (stopped) {
            return
        }
        if (webNest == null) {
            loading = false
            return
        }
        if (urls.isNullOrEmpty()) {
            if (!stopped && webNest != null) {
                webNest?.postDelayed(readPageTask(), 200L)
            }
            return
        }
        var current = this.imagePos
        if (current < 0) {
            this.imagePos = imagePos
            current = imagePos
        }
        if (thumbs.isNullOrEmpty() || thumbs.size != urls.size) {
            stop()
            return
        }
        val size = thumbs.size
        if (imagePos >= 0 && imagePos < size) {
            this.imagePos = imagePos
            val url = urls[imagePos]
            if (URLUtil.isNetworkUrl(url) && loadListener != null) {
                loadListener?.onImage(imagePos, url)
            }
            current = imagePos
        }
        val following = imagePos + 1
        if (following >= 0 && following < size) {
            val url = urls[following]
            if (URLUtil.isNetworkUrl(url) && loadListener != null) {
                loadListener?.onImage(following, url)
            }
        }
        var done = 0
        for (o in urls) {
            if (URLUtil.isNetworkUrl(o)) {
                done++
            }
        }
        if (done == size) {
            loading = false
            loadListener?.onFailed()
            return
        }
        // Next page (forward or backward) with a page url and no image yet.
        var next = -1
        val total = thumbs.size
        if (total == urls.size) {
            val start = if (current >= 0 && current < total) current else 0
            var pos = start
            for (step in 0..<total) {
                pos = if (forward) (pos + 1) % total else ((pos - 1) + total) % total
                if (pos == start || pos < 0 || pos >= total) {
                    break
                }
                if (URLUtil.isNetworkUrl(thumbs[pos]) && !URLUtil.isNetworkUrl(
                        urls[pos]
                    )
                ) {
                    next = pos
                    break
                }
            }
        }
        if (next == -1) {
            stop()
            return
        }
        val page = if (next < size) thumbs[next] else null
        if (URLUtil.isNetworkUrl(page)) {
            pageUrl = page
            this.imagePos = next
            current = next
        }
        if (triedBefore(current)) {
            // Image already cached: mark it and continue without loading the page.
            urls.set(current, "https://" + current + ".webp")
            showImages(urls, thumbs, current)
            return
        }
        webNest?.postDelayed(Runnable { showImagesStart() }, 200L)
    }

    private fun stop() {
        loading = false
        loadListener?.onDone()
    }

    fun startLoad(pageUrl: String?) {
        if (stopped) {
            return
        }
        val webNest = this.webNest
        if (webNest == null) {
            loading = false
        } else {
            pendingUrl = null
            webNest.openUrl(pageUrl, null)
        }
    }

    private fun hmgTaskResult(): HmgTaskListener {
        return object : HmgTaskListener {
            override fun onLoading() {
            }

            override fun onResult(urls: ArrayList<String?>?, thumbs: ArrayList<String?>?, position: Int) {
                if (hmgTask == null) {
                    return
                }
                showImages(urls, thumbs, position)
            }

            override fun onFailed() {
            }
        }
    }

    private inner class LocalWebViewClient : WebViewClient() {

        private fun restartLoad() {
            val webHmgLoad = this@WebHmgLoad
            if (webHmgLoad.stopped) {
                webHmgLoad.stopped = false
                webHmgLoad.startLoad(webHmgLoad.pageUrl)
            }
        }

        private fun retryLoadStep(): Runnable {
            return Runnable {
                val webHmgLoad = this@WebHmgLoad
                webHmgLoad.startLoad(webHmgLoad.pageUrl)
            }
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            val webHmgLoad = this@WebHmgLoad
            val webNest = webHmgLoad.webNest
            if (webNest == null) {
                webHmgLoad.loading = false
                return
            }
            webNest.setWebLoading(false)
            webHmgLoad.loadUrl(url)
            if (!webHmgLoad.finishHandled && !url.isNullOrEmpty() && (url != webHmgLoad.lastFinishedUrl)) {
                webHmgLoad.finishHandled = true
                webHmgLoad.lastFinishedUrl = url
                webHmgLoad.parentView?.post(webHmgLoad.clearCacheTask())
            }
            var page: String? = null
            if (webHmgLoad.stopped) {
                webHmgLoad.pendingUrl = null
                webNest.postDelayed(Runnable { restartLoad() }, 200L)
                return
            }
            if (!UrlSites.isHmgUrl(url)) {
                webHmgLoad.pendingUrl = null
                val loadCount = webHmgLoad.loadCount
                if (loadCount < 3) {
                    webHmgLoad.loadCount = loadCount + 1
                    webNest.postDelayed(retryLoadStep(), 400L)
                    return
                }
                var imagePos = webHmgLoad.imagePos
                val context = webHmgLoad.appContext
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
                        index = if (webHmgLoad.forward) (index + 1) % size else ((index - 1) + size) % size
                        if (index == imagePos || index < 0 || index >= size) {
                            break
                        }
                        val entry = thumbs[index]
                        if (URLUtil.isNetworkUrl(entry)) {
                            page = entry
                            break
                        }
                    }
                }
                if (page == null) {
                    webHmgLoad.loading = false
                    webHmgLoad.loadListener?.let { emgLoadListener ->
                        emgLoadListener.onDone()
                        return
                    }
                    return
                }
            }
            webHmgLoad.loadCount = 0
            if (MainUtil.sameObject(webHmgLoad.pendingUrl, url)) {
                return
            }
            webHmgLoad.pendingUrl = url
            if (webHmgLoad.stopped) return
            val webPage = webHmgLoad.webNest ?: return
            webPage.postDelayed(webHmgLoad.readPageTask(), 200L)
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webHmgLoad = this@WebHmgLoad
            val webNest = webHmgLoad.webNest ?: return
            webNest.setWebLoading(true)
            webHmgLoad.loadUrl(url)
        }

        override fun onReceivedError(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?,
            webResourceError: WebResourceError?
        ) {
            super.onReceivedError(webView, webResourceRequest, webResourceError)
            if (webResourceError == null) return
            val webHmgTask = this@WebHmgLoad.hmgTask ?: return
            webHmgTask.checkNetError(webResourceError.errorCode)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webHmgLoad = this@WebHmgLoad
            webHmgLoad.webNest = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webHmgLoad.parentView ?: return true
            viewGroup.post(webHmgLoad.reportDoneTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webHmgLoad = this@WebHmgLoad
            if (webHmgLoad.webNest != null && webResourceRequest != null && webResourceRequest.url != null) {
                webHmgLoad.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webHmgLoad = this@WebHmgLoad
            if (webHmgLoad.webNest != null && webResourceRequest != null && webResourceRequest.url != null) {
                val pageUrl = webResourceRequest.url.toString()
                if (!pageUrl.isNullOrEmpty()) {
                    webHmgLoad.loadUrl(pageUrl)
                    if (UrlSites.isHmgUrl(pageUrl)) {
                        webHmgLoad.startLoad(pageUrl)
                    }
                }
            }
            return true
        }
    }
}
