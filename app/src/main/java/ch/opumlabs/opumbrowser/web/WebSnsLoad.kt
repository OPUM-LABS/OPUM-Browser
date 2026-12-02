package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.pref.store.PdfSettings
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.applyZoomSettings
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.StreamUtil.parseJson
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.PageScripts.snsJs2
import ch.opumlabs.opumbrowser.main.PageScripts.evalJsNow
import ch.opumlabs.opumbrowser.main.PageScripts.snsUrl
import ch.opumlabs.opumbrowser.main.PageScripts.snsJs1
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
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.JavascriptInterface
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.web.WebSnsLoad.SnsLoadListener
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.web.WebSnsTask
import ch.opumlabs.opumbrowser.web.WebSnsTwit
import ch.opumlabs.opumbrowser.web.WebSnsInsta
import ch.opumlabs.opumbrowser.web.WebSnsLoad
import ch.opumlabs.opumbrowser.web.WebSnsTask.SnsTaskListener
import org.json.JSONArray
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import android.webkit.ValueCallback
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.webkit.URLUtil
import java.lang.Exception
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.WebData

class WebSnsLoad(
    mainActivity: android.app.Activity?,
    viewGroup: ViewGroup?,
    webNestView: WebNestView?,
    mediaUrl: String?,
    requestId: Int,
    snsType: Int,
    instaMode: Int,
    snsLoadListener: SnsLoadListener?
) {
    var storyJson: String? = null
    var docHtml: String? = null
    var hostActivity: android.app.Activity? = null
    var appContext: Context? = null
    var loadListener: SnsLoadListener? = null
    var parentView: ViewGroup? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var requestId: Int = 0
    var snsType: Int = 0
    var mediaUrl: String? = null
    var siteKind: Int = 0
    var pageUrl: String? = null
    var jsPart1: String? = null
    var jsPart2: String? = null
    var webNest: WebNestView? = null
    var instaMode: Int = 0
    var storyPending: Boolean = false
    var loading: Boolean = false
    var retryPosted: Boolean = false
    var retryCount: Int = 0
    var snsTask: WebSnsTask? = null
    var twitLoad: WebSnsTwit? = null
    var instaLoad: WebSnsInsta? = null
    var urlLoading: Boolean = false
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var storyFound: Boolean = false
    val storyTimeout: Runnable = Runnable { startCheckNow() }
    val docHtmlRunnable: Runnable = Runnable { docHtml() }

    private fun startLoadTask(): Runnable {
        return Runnable {
            if (snsType != 1) {
                startWeb()
                return@Runnable
            }
            if (instaMode == 1) {
                storyPending = true
                startWeb()
                return@Runnable
            }
            val viewGroup: ViewGroup? = if (loading && instaLoad == null) parentView else null
            if (loading && instaLoad == null && viewGroup != null) {
                val mainActivity = hostActivity
                val mediaUrl = this.mediaUrl
                val instaListener = InstaTaskListener()
                val webSnsInsta = WebSnsInsta()
                if (mainActivity != null) {
                    webSnsInsta.hostActivity = mainActivity
                    webSnsInsta.appContext = mainActivity.applicationContext
                    webSnsInsta.taskListener = instaListener
                    webSnsInsta.parentView = viewGroup
                    webSnsInsta.pageUrl = mediaUrl
                    viewGroup.post(webSnsInsta.createWebTask())
                }
                instaLoad = webSnsInsta
            }
        }
    }

    internal inner class InstaTaskListener : SnsTaskListener {

        private fun releaseInsta() {
            instaLoad?.let { webSnsInsta ->
                webSnsInsta.release()
                instaLoad = null
            }
            if (instaMode == 2) {
                if (!loading) return
                val page = webNest ?: return
                page.evaluateJavascript(
                    "(function(){var vds=document.querySelectorAll(\"video\");if(vds&&(vds.length>0)){for(var i=0;i<vds.length;i++){if(!vds[i].paused){return vds[i].src;}}}return null;})();",
                    pageItemsCallback()
                )
                return
            }
            loadListener?.onStart()
            startWeb()
        }

        override fun onResult(downListItems: ArrayList<DownListItem?>?) {
            if (!downListItems.isNullOrEmpty()) {
                deliver(downListItems)
                return
            }
            val viewGroup = parentView ?: return
            viewGroup.post { releaseInsta() }
        }
    }

    private fun storyDataTask(): Runnable {
        fun startCheckNow() {
            if (storyPending) {
                storyPending = false
                startCheck()
            }
        }
        return Runnable {
            val json = storyJson
            storyJson = null
            if (parentView == null) {
                return@Runnable
            }
            var list: ArrayList<DownListItem?>? = null
            if (!json.isNullOrEmpty()) {
                try {
                    val root = parseJson(json)
                    val items: JSONArray? = if (root != null) WebSnsTask.findMediaArray(root) else null
                    if (items != null) {
                        val length = items.length()
                        var index = 1
                        var found: ArrayList<DownListItem?>? = null
                        try {
                            for (k in 0..<length) {
                                val item = items.getJSONObject(k)
                                if (item == null) {
                                    continue
                                }
                                var video: String?
                                var thumb: String?
                                try {
                                    video = item.getJSONArray("video_versions").getJSONObject(0)
                                        .getString("url")
                                    try {
                                        thumb = item.getJSONObject("image_versions2")
                                            .getJSONArray("candidates").getJSONObject(0)
                                            .getString("url")
                                    } catch (_: Exception) {
                                        thumb = null
                                    }
                                } catch (_: Exception) {
                                    video = null
                                    thumb = null
                                }
                                if (video.isNullOrEmpty()) {
                                    continue
                                }
                                val label =
                                    if (index == 1) "Insta Story" else "Insta Story " + index
                                val entry = DownListItem(index, label, "MP4")
                                entry.url = video
                                entry.thumb = thumb
                                if (found == null) {
                                    found = ArrayList()
                                }
                                found.add(entry)
                                index++
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("WebSnsLoad.startCheckNow", e)
                        }
                        list = found
                    }
                } catch (_: Exception) {
                    list = null
                }
            }
            if (!list.isNullOrEmpty()) {
                deliver(list)
                return@Runnable
            }
            storyFound = false
            parentView?.post { startCheckNow() }
        }
    }

    private fun startCheckNow() {
        if (storyFound || !storyPending) {
            return
        }
        storyPending = false
        startCheck()
    }

    private fun pageItemsCallback(): ValueCallback<String> {
        fun startWebNow() {
            startWeb()
        }
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                val text = stripQuotes(value)
                var downListItems: ArrayList<DownListItem?>? = null
                if (URLUtil.isNetworkUrl(text)) {
                    val items: ArrayList<DownListItem?> = ArrayList()
                    val downListItem = DownListItem(0, null, "MP4")
                    downListItem.url = text
                    items.add(downListItem)
                    downListItems = items
                }
                if (!downListItems.isNullOrEmpty()) {
                    deliver(downListItems)
                    return
                }
                val viewGroup = parentView ?: return
                viewGroup.post { startWebNow() }
            }
        }
    }

    private fun loadDocHtml() {
        val docHtml = this.docHtml
        this.docHtml = null
        if (docHtml.isNullOrEmpty()) return
        val webSafe = this.webSafe ?: return
        var webSnsTask = snsTask
        if (webSnsTask == null) {
            val snsType = this.snsType
            val deliverListener = deliverListener()
            webSnsTask = WebSnsTask()
            webSnsTask.snsMode = snsType
            webSnsTask.taskListener = deliverListener
            snsTask = webSnsTask
        }
        val context = appContext
        val url = webSafe.url
        webSnsTask.load(context, url, docHtml)
    }

    private fun deliverListener(): SnsTaskListener {
        return object : SnsTaskListener {
            override fun onResult(downListItems: ArrayList<DownListItem?>?) {
                if (!downListItems.isNullOrEmpty()) {
                    deliver(downListItems)
                    return
                }
                if (webSafe != null) {
                    webSafe?.removeCallbacks(docHtmlRunnable)
                    webSafe?.postDelayed(docHtmlRunnable, 1000L)
                }
            }
        }
    }

    private fun docHtml() {
        if (loading) {
            evalJs(
                webSafe,
                "(function(){android.onDocHtml(document.body.innerHTML);})();",
                false
            )
        }
    }

    private fun retryLoadTask(): Runnable {
        fun retryLoadStep(): Runnable {
            fun prepareRetryStep(): Runnable {
                fun startCheckLater() {
                    startCheck()
                }
                return Runnable {
                    this.webSafe?.let { webSafe ->
                        urlLoading = true
                        webSafe.addJavascriptInterface(WebAppInterface(), "android")
                        val viewGroup = parentView
                        if (viewGroup == null) {
                            return@Runnable
                        }
                        viewGroup.post { startCheckLater() }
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
                    viewGroup.post(prepareRetryStep())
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
                viewGroup.post(retryLoadStep())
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
            webSafe.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun reportErrorTask(): Runnable {
        return Runnable {
            loadListener?.onError(snsType)
        }
    }

    private fun checkValueNow() {
        checkValue()
    }

    private fun checkValueCallback(): ValueCallback<String> {
        fun retryCheck() {
            val retryCount = this.retryCount + 1
            this.retryCount = retryCount
            if (retryCount <= 10) {
                checkValue()
                return
            }
            loadListener?.onError(snsType)
        }
        fun injectJsPart() {
            if (this.webSafe != null) {
                if (jsPart2.isNullOrEmpty()) {
                    jsPart2 = snsJs2(siteKind)
                }
                evalJsNow(this.webSafe, jsPart2, true)
                val runnable = docHtmlRunnable
                this.webSafe?.let { webSafe ->
                    webSafe.removeCallbacks(runnable)
                    webSafe.postDelayed(runnable, 1000L)
                }
            }
        }
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                val valueText = value
                val mediaUrl = this@WebSnsLoad.mediaUrl
                if (mediaUrl.isNullOrEmpty()) {
                    return
                }
                if (valueText.isNullOrEmpty() || !valueText.contains(mediaUrl)) {
                    val webSafe = this@WebSnsLoad.webSafe ?: return
                    webSafe.postDelayed(Runnable { retryCheck() }, 400L)
                    return
                }
                retryCount = 0
                val webSafe = this@WebSnsLoad.webSafe
                webSafe?.postDelayed(Runnable { injectJsPart() }, 400L)
            }
        }
    }

    internal inner class ReleaseStep : SnsTaskListener {

        private fun releaseTwit() {
            twitLoad?.let { webSnsTwit ->
                webSnsTwit.release()
                twitLoad = null
            }
            startWeb()
        }

        override fun onResult(downListItems: ArrayList<DownListItem?>?) {
            if (!downListItems.isNullOrEmpty()) {
                deliver(downListItems)
                return
            }
            val viewGroup = parentView ?: return
            viewGroup.post { releaseTwit() }
        }
    }

    interface SnsLoadListener {
        fun onStart()

        fun onResult(pickIndex: Int, downListItems: ArrayList<DownListItem?>?)

        fun onError(errorType: Int)
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onDocHtml(docHtml: String?) {
            val webSnsLoad = this@WebSnsLoad
            webSnsLoad.docHtml = docHtml
            val viewGroup = webSnsLoad.parentView ?: return
            viewGroup.post { webSnsLoad.loadDocHtml() }
        }

        @JavascriptInterface
        fun onStoryData(storyJson: String?) {
            val webSnsLoad = this@WebSnsLoad
            val runnable = webSnsLoad.storyTimeout
            val viewGroup = webSnsLoad.parentView ?: return
            viewGroup.removeCallbacks(runnable)
            if (storyJson.isNullOrEmpty()) {
                webSnsLoad.storyFound = false
                viewGroup.postDelayed(runnable, 5000L)
            } else {
                webSnsLoad.storyFound = true
                webSnsLoad.storyJson = storyJson
                Background.run(webSnsLoad.appContext, webSnsLoad.storyDataTask())
            }
        }
    }

     /**
     * source: 0 Twitter (WebSnsTwit helper), 1 another WebView page (webNestView, with its mode), else a URL
     * loaded in a hidden WebView.
     */
    init {
        run init@{
        if (mainActivity == null || viewGroup == null) {
            return@init
        }
        this.hostActivity = mainActivity
        this.appContext = mainActivity.applicationContext
        this.loadListener = snsLoadListener
        this.parentView = viewGroup
        this.requestId = requestId
        this.snsType = snsType
        this.mediaUrl = mediaUrl
        this.loading = true
        this.retryPosted = false
        this.retryCount = 0
        if (snsType == 0) {
            this.siteKind = 2
            if (this.twitLoad != null) {
                return@init
            }
            val twit = WebSnsTwit()
            val host = this.hostActivity
            if (host != null) {
                twit.hostActivity = host
                twit.appContext = host.applicationContext
                twit.taskListener = ReleaseStep()
                twit.parentView = viewGroup
                twit.pageUrl = mediaUrl
                // the X request keys: the API path, the two request kinds, the auth header
                twit.matchKey1 = "/graphql/"
                twit.matchKey2 = "/TweetResultByRestId?"
                twit.matchKey3 = "/TweetDetail?"
                twit.matchKey4 = "Bearer"
                twit.parentView?.post(twit.createWebTask())
            }
            this.twitLoad = twit
            return@init
        }
        if (snsType == 1) {
            this.siteKind = 1
            this.webNest = webNestView
            this.instaMode = instaMode
        } else {
            this.siteKind = 0
        }
        viewGroup.post(startLoadTask())

        }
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

    fun startWeb() {
        if (hostActivity == null || parentView == null || webSafe != null) {
            return
        }
        val startUrl = snsUrl(siteKind)
        pageUrl = startUrl
        if (!URLUtil.isNetworkUrl(startUrl)) {
            deliver(null)
            return
        }
        if (PdfSettings.debugMode.value) {
            WebView.setWebContentsDebuggingEnabled(false)
        }
        val safe = MyWebSafe(hostActivity)
        webSafe = safe
        MainApp.resumeWebTimers(appContext, safe)
        webSafe?.setVisibility(View.INVISIBLE)
        parentView?.addView(webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        parentView?.post(retryLoadTask())
    }

    fun startCheck() {
        val webSafe = this.webSafe ?: return
        loading = true
        retryPosted = false
        retryCount = 0
        if (storyPending) {
            webSafe.loadUrl(mediaUrl ?: return)
        } else {
            webSafe.loadUrl(pageUrl ?: return)
        }
    }

    fun checkValue() {
        val webSafe = webSafe ?: return
        if (jsPart1.isNullOrEmpty()) {
            jsPart1 = snsJs1(siteKind)
        }
        webSafe.evaluateJavascript(
            jsPart1 + mediaUrl + "';return ele.value;}else{return 0;}})();",
            checkValueCallback()
        )
    }

    fun deliver(downListItems: ArrayList<DownListItem?>?) {
        if (loading) {
            loading = false
            retryPosted = false
            retryCount = 0
            loadListener?.onResult(requestId, downListItems)
        }
    }

    private inner class LocalWebViewClient : WebViewClient() {

        private fun pageFinishedStep(): Runnable {
            return Runnable {
                val webSnsLoad = this@WebSnsLoad
                val webSafe = webSnsLoad.webSafe
                if (webSafe != null) {
                    if (webSnsLoad.storyPending) {
                        if (webSnsLoad.loading) {
                            evalJs(
                                webSafe,
                                "(function(){var vds=document.querySelectorAll(\"script[type='application/json']\");var txt=null;if(vds&&(vds.length>0)){for(var i=0;i<vds.length;i++){if(vds[i].innerText.includes('.mp4')){txt=vds[i].innerText;break;}}}android.onStoryData(txt);})();",
                                false
                            )
                            return@Runnable
                        }
                        return@Runnable
                    }
                    val viewGroup = webSnsLoad.parentView
                    if (viewGroup == null || webSnsLoad.retryPosted) {
                        return@Runnable
                    }
                    webSnsLoad.retryPosted = true
                    webSnsLoad.retryCount = 0
                    viewGroup.postDelayed(Runnable { webSnsLoad.checkValueNow() }, 400L)
                }
            }
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            val webSnsLoad = this@WebSnsLoad
            if (webSnsLoad.webSafe != null) {
                webSnsLoad.pageLoading = false
                webSnsLoad.loadUrl(url)
                if (!webSnsLoad.finishHandled && !url.isNullOrEmpty() && (url != webSnsLoad.lastFinishedUrl)) {
                    webSnsLoad.finishHandled = true
                    webSnsLoad.lastFinishedUrl = url
                    webSnsLoad.parentView?.post(webSnsLoad.clearCacheTask())
                }
                webSnsLoad.webSafe?.let { webSafe ->
                    evalJsNow(
                        webSafe,
                        JsAssets.text("hide_ads_basic"),
                        true
                    )
                }
                val viewGroup = webSnsLoad.parentView ?: return
                viewGroup.post(pageFinishedStep())
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webSnsLoad = this@WebSnsLoad
            if (webSnsLoad.webSafe != null) {
                webSnsLoad.pageLoading = true
                webSnsLoad.loadUrl(url)
                val webSafe = webSnsLoad.webSafe ?: return
                evalJsNow(
                    webSafe,
                    JsAssets.text("hide_ads_basic"),
                    true
                )
            }
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webSnsLoad = this@WebSnsLoad
            webSnsLoad.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webSnsLoad.parentView ?: return true
            viewGroup.post(webSnsLoad.reportErrorTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webSnsLoad = this@WebSnsLoad
            if (webSnsLoad.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                webSnsLoad.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webSnsLoad = this@WebSnsLoad
            if (webSnsLoad.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    webSnsLoad.loadUrl(url)
                    webSnsLoad.webSafe?.loadUrl(url)
                }
            }
            return true
        }
    }
}
