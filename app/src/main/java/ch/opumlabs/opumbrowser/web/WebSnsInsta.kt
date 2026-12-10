package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.WebData.destroyWebViewNow
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.StreamUtil.parseJson
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.MainUtil.instaAid
import ch.opumlabs.opumbrowser.main.MainUtil.instaMid1
import ch.opumlabs.opumbrowser.main.MainUtil.instaMid2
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
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.web.WebSnsTask
import ch.opumlabs.opumbrowser.web.WebSnsInsta
import ch.opumlabs.opumbrowser.web.WebSnsLoad
import ch.opumlabs.opumbrowser.web.WebSnsTask.SnsTaskListener
import org.json.JSONArray
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import java.lang.Exception
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.WebData

@Suppress("deprecation")
class WebSnsInsta {
    var hostActivity: android.app.Activity? = null
    var appContext: Context? = null
    var taskListener: SnsTaskListener? = null
    var parentView: ViewGroup? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var pageUrl: String? = null
    var urlLoading: Boolean = false
    var pageReady: Boolean = false
    var checkPending: Boolean = false
    var checkAgain: Boolean = false
    var destroyed: Boolean = false
    var idKey1: String? = null
    var idKey2: String? = null
    var idKey3: String? = null
    var scriptId1: String? = null
    var scriptId2: String? = null
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var instaJson: String? = null
    var docHtml: String? = null

    fun createWebTask(): Runnable {
        return Runnable {
            val host = hostActivity
            if (host == null || parentView == null || this.webSafe != null) {
                return@Runnable
            }
            val webSafe = MyWebSafe(host)
            this.webSafe = webSafe
            MainApp.resumeWebTimers(appContext, webSafe)
            this.webSafe?.setVisibility(View.INVISIBLE)
            parentView?.addView(this.webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            parentView?.post(loadInstaTask())
        }
    }

    private fun loadInstaTask(): Runnable {
        fun loadInstaStep(): Runnable {
            fun prepareWebStep(): Runnable {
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
                settings.domStorageEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = true
                settings.javaScriptEnabled = true
                settings.databaseEnabled = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                MainApp.setAcceptCookies(appContext, true)
                MainApp.setThirdPartyCookies(appContext, webSafe, true)
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(loadInstaStep())
            }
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
                (snsTaskListener as WebSnsLoad.InstaTaskListener).onResult(null)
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

    private fun parseJson() {
        var itemList: JSONArray?
        var itemJson: JSONArray?
        val instaJson = this.instaJson
        var downListItems: ArrayList<DownListItem?>? = null
        this.instaJson = null
        if (webSafe != null) {
            if (!instaJson.isNullOrEmpty()) {
                try {
                    parseJson(instaJson)?.let { json ->
                        try {
                            itemList = json.getJSONArray("items")
                        } catch (_: Exception) {
                            itemList = null
                        }
                        if (itemList != null) {
                            val length = itemList.length()
                            var newIndex = 0
                            var items: ArrayList<DownListItem?>? = null
                            for (i in 0..<length) {
                                try {
                                    itemJson = itemList.getJSONObject(i)
                                        .getJSONArray("carousel_media")
                                } catch (_: Exception) {
                                    itemJson = null
                                }
                                if (itemJson != null) {
                                    try {
                                        val itemJsonSize = itemJson.length()
                                        for (index in 0..<itemJsonSize) {
                                            val downListItems: ArrayList<DownListItem?>? =
                                                WebSnsTask.mediaItems(itemJson, index)
                                            if (!downListItems.isNullOrEmpty()) {
                                                if (items == null) {
                                                    items = ArrayList()
                                                }
                                                items.addAll(downListItems)
                                            }
                                        }
                                    } catch (e: Exception) {
                                        AppLog.skipped("WebSnsInsta.parseJson", e)
                                    }
                                } else {
                                    val downListItems: ArrayList<DownListItem?>? =
                                        WebSnsTask.mediaItems(itemList, i)
                                    if (!downListItems.isNullOrEmpty()) {
                                        if (items == null) {
                                            items = ArrayList()
                                        }
                                        items.addAll(downListItems)
                                    }
                                }
                            }
                            if (!items.isNullOrEmpty()) {
                                val size = items.size
                                var index = 0
                                while (index < size) {
                                    val downListItem = items[index]
                                    index++
                                    if (downListItem != null) {
                                        downListItem.index = newIndex
                                        if (downListItem.title.isNullOrEmpty()) {
                                            downListItem.title = "" + newIndex
                                        }
                                        newIndex++
                                    }
                                }
                                downListItems = items
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebSnsInsta.parseJson", e)
                }
            }
            taskListener?.let { snsTaskListener ->
                (snsTaskListener as WebSnsLoad.InstaTaskListener).onResult(downListItems)
            }
        }
    }

    private fun evalJsTask(): Runnable {
        return Runnable {
            val webSafe: MyWebSafe? = if (!destroyed) this.webSafe else null
            if (!destroyed && webSafe != null) {
                evalJs(
                    webSafe,
                    "(function(){try{android.onDocHtml(document.documentElement.innerHTML);}catch(e){android.onDocHtml(null);}})();",
                    false
                )
            } else {
                checkPending = false
                checkAgain = false
            }
        }
    }

    internal inner class ScheduleCheckTask : Runnable {

        private fun scheduleCheckNow() {
            scheduleCheck()
        }

        /**
         * With the page HTML: find the media id (via the native key strings) and the app id, then run the
         * native JS request template in the hidden WebView. On failure retry once after 400 ms, else report nothing.
         */
        override fun run() {
            val html = docHtml
            docHtml = null
            if (!html.isNullOrEmpty() && findIds(this@WebSnsInsta, html)) {
                destroyed = true
                checkPending = false
                checkAgain = false
                evalJs(webSafe, infoScript(scriptId1, scriptId2), true)
                return
            }
            if (destroyed || webSafe == null) {
                checkPending = false
                checkAgain = false
                return
            }
            checkPending = false
            if (!checkAgain) {
                if (pageReady && taskListener != null) {
                    (taskListener as WebSnsLoad.InstaTaskListener).onResult(null)
                }
                return
            }
            checkAgain = false
            webSafe?.postDelayed(Runnable { scheduleCheckNow() }, 400L)
        }

        /** Fills insta.q (media id) and insta.p (app id); false when either cannot be found.  */
        private fun findIds(insta: WebSnsInsta, html: String): Boolean {
            if (insta.scriptId2.isNullOrEmpty()) {
                var mediaId: String? = null
                if (insta.idKey2.isNullOrEmpty()) {
                    insta.idKey2 = nativeKey(1)
                }
                if (!insta.idKey2.isNullOrEmpty()) {
                    mediaId = valueAfter(html, insta.idKey2)
                    if (mediaId.isNullOrEmpty()) {
                        if (insta.idKey3.isNullOrEmpty()) {
                            insta.idKey3 = nativeKey(2)
                        }
                        mediaId = if (insta.idKey3.isNullOrEmpty()) null else valueAfter(html, insta.idKey3)
                    }
                }
                insta.scriptId2 = mediaId
                if (mediaId.isNullOrEmpty()) {
                    return false
                }
            }
            if (insta.scriptId1.isNullOrEmpty()) {
                val app = MainApp.from(insta.hostActivity)
                insta.scriptId1 = if (app != null) app.instaAppId else null
                if (insta.scriptId1.isNullOrEmpty()) {
                    if (insta.idKey1.isNullOrEmpty()) {
                        insta.idKey1 = nativeKey(0)
                    }
                    var appId: String? = null
                    if (!insta.idKey1.isNullOrEmpty()) {
                        val index = html.indexOf(insta.idKey1 + "\":\"")
                        if (index != -1) {
                            // the original skips a fixed 14 characters (key + '":"')
                            val start = index + 14
                            val end = html.indexOf('"', start)
                            if (end > start) {
                                appId = html.substring(start, end)
                            }
                        }
                    }
                    insta.scriptId1 = appId
                    if (appId.isNullOrEmpty()) {
                        return false
                    }
                    val mainApp = MainApp.from(insta.hostActivity)
                    mainApp?.instaAppId = appId
                }
            }
            return true
        }

        /** Key strings: 0 app-id header, 1/2 media-id keys. */
        private fun nativeKey(which: Int): String = when (which) {
            0 -> instaAid
            1 -> instaMid1
            else -> instaMid2
        }

        /** assets/js/insta_info.js for [mediaId], sent with the app id [appId]. */
        private fun infoScript(appId: String?, mediaId: String?): String =
            JsAssets.fill("insta_info", "appId" to appId.orEmpty(), "mediaId" to mediaId.orEmpty())
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onDocHtml(docHtml: String?) {
            val webSnsInsta = this@WebSnsInsta
            webSnsInsta.docHtml = docHtml
            val mainActivity = webSnsInsta.hostActivity ?: return
            Background.run(mainActivity, webSnsInsta.ScheduleCheckTask())
        }

        @JavascriptInterface
        fun onInstaData(instaJson: String?) {
            val webSnsInsta = this@WebSnsInsta
            if (webSnsInsta.webSafe != null) {
                if (instaJson.isNullOrEmpty()) {
                    webSnsInsta.taskListener?.let { snsTaskListener ->
                        (snsTaskListener as WebSnsLoad.InstaTaskListener).onResult(null)
                        return
                    }
                    return
                }
                webSnsInsta.instaJson = instaJson
                val mainActivity = webSnsInsta.hostActivity ?: return
                Background.run(mainActivity) { webSnsInsta.parseJson() }
            }
        }
    }

    fun scheduleCheck() {
        val webSafe: MyWebSafe? = this.webSafe
        if (destroyed || webSafe == null) {
            checkPending = false
            checkAgain = false
        } else if (checkPending) {
            checkAgain = true
        } else {
            checkPending = true
            webSafe.post(evalJsTask())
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
        idKey1 = null
        idKey2 = null
        idKey3 = null
        scriptId1 = null
        scriptId2 = null
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun doUpdateVisitedHistory(webView: WebView?, url: String?, isReload: Boolean) {
            this@WebSnsInsta.scheduleCheck()
        }

        override fun onPageFinished(webView: WebView?, url: String?) {
            val webSnsInsta = this@WebSnsInsta
            if (webSnsInsta.webSafe == null) {
                return
            }
            webSnsInsta.pageLoading = false
            webSnsInsta.loadUrl(url)
            if (!webSnsInsta.finishHandled && !url.isNullOrEmpty() && (url != webSnsInsta.lastFinishedUrl)) {
                webSnsInsta.finishHandled = true
                webSnsInsta.lastFinishedUrl = url
                webSnsInsta.parentView?.post(webSnsInsta.clearCacheTask())
            }
            webSnsInsta.pageReady = true
            webSnsInsta.scheduleCheck()
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webSnsInsta = this@WebSnsInsta
            if (webSnsInsta.webSafe == null) {
                return
            }
            webSnsInsta.pageLoading = true
            webSnsInsta.loadUrl(url)
            webSnsInsta.scheduleCheck()
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webSnsInsta = this@WebSnsInsta
            webSnsInsta.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webSnsInsta.parentView ?: return true
            viewGroup.post(webSnsInsta.reportResultTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webSnsInsta = this@WebSnsInsta
            if (webSnsInsta.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                webSnsInsta.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webSnsInsta = this@WebSnsInsta
            if (webSnsInsta.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    webSnsInsta.loadUrl(url)
                }
            }
            return false
        }
    }

    companion object {
        @JvmStatic
        fun valueAfter(html: String?, idKey: String?): String? {
            var valueStart: Int = 0
            val length = if (html == null || idKey == null) 0 else idKey.length
            val keyIndex = if (html == null || idKey == null || length == 0) 0 else html.indexOf(idKey)
            val valueEnd = if (html == null || idKey == null || length == 0 || keyIndex == -1) 0 else html.indexOf(
                    '"',
                    ((keyIndex + length).also { valueStart = it })
                )
            if (html == null || idKey == null || length == 0 || keyIndex == -1 || valueEnd <= valueStart) {
                return null
            }
            return html.substring(valueStart, valueEnd)
        }
    }
}
