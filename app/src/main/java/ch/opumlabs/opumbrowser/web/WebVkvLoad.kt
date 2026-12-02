package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.AppLog
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.WebData.applyZoomSettings
import ch.opumlabs.opumbrowser.main.WebData.clearWebCache
import ch.opumlabs.opumbrowser.main.UrlUtil.isHttpUrl
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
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
import android.webkit.JavascriptInterface
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.web.WebSnsLoad.SnsLoadListener
import ch.opumlabs.opumbrowser.view.MyWebSafe
import ch.opumlabs.opumbrowser.main.MainDownAdapter.DownListItem
import ch.opumlabs.opumbrowser.web.WebSnsTask.SortSize
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebVkvLoad
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import android.content.Context
import android.graphics.Bitmap
import android.webkit.URLUtil
import com.google.gson.JsonParser
import java.lang.Exception
import java.util.ArrayList
import java.util.Collections
import ch.opumlabs.opumbrowser.main.WebData

class WebVkvLoad(
    webViewActivity: WebViewActivity?,
    viewGroup: ViewGroup?,
    pageUrl: String?,
    snsLoadListener: SnsLoadListener?
) {
    var hostActivity: WebViewActivity? = null
    var appContext: Context? = null
    var loadListener: SnsLoadListener? = null
    var parentView: ViewGroup? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var pageUrl: String? = null
    var urlLoading: Boolean = false
    var pageStarted: Boolean = false
    var checkCount: Int = 0
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var vidJson: String? = null
    var vidItems: ArrayList<DownListItem?>? = null

    private fun createWebTask(): Runnable {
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
            parentView?.post(loadPageTask())
        }
    }

    private fun loadPageTask(): Runnable {
        fun loadPageStep(): Runnable {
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
                applyZoomSettings(webSafe, true)
                val viewGroup = parentView
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(loadPageStep())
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
            loadListener?.onError(0)
        }
    }

    private fun deliverVideosTask(): Runnable {
        fun deliverVideos() {
            val vidItems = this.vidItems
            this.vidItems = null
            loadListener?.onResult(0, vidItems)
        }
        return Runnable {
            var jsonArray: JsonArray?
            var items: JsonArray
            val vidJson = this.vidJson
            var foundItems: ArrayList<DownListItem?>? = null
            this.vidJson = null
            if (!vidJson.isNullOrEmpty()) {
                try {
                    val jsonStart = vidJson.indexOf('{')
                    val jsonEnd = if (jsonStart >= 0) vidJson.lastIndexOf('}') else 0
                    if (jsonStart >= 0 && jsonEnd > jsonStart) {
                        jsonArray = JsonParser.parseString(vidJson.substring(jsonStart, jsonEnd + 1)).asJsonObject
                            .get("apiPrefetchCache").asJsonArray
                        if (jsonArray != null) {
                            val size = jsonArray.size()
                            // the first prefetched API answer with videos
                            for (index in 0 until size) {
                                if (appContext == null) break
                                try {
                                    val response = (jsonArray[index] as JsonObject?)?.getAsJsonObject("response") ?: continue
                                    items = response.getAsJsonArray("items") ?: response.getAsJsonArray("videos") ?: continue
                                    val found = parseFiles(items[0] as JsonObject?)
                                    if (!found.isNullOrEmpty()) {
                                        foundItems = found
                                        break
                                    }
                                } catch (e: Exception) {
                                    AppLog.skipped("WebVkvLoad.deliverVideos", e)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                    jsonArray = null
                }
            }
            if (foundItems.isNullOrEmpty()) {
                checkAgain()
                return@Runnable
            }
            this.vidItems = foundItems
            val viewGroup = parentView
            if (viewGroup == null) {
                return@Runnable
            }
            viewGroup.post { deliverVideos() }
        }
    }

    private fun reportErrorLater() {
        loadListener?.onError(0)
    }

    private fun vidData() {
        if (pageStarted) {
            return
        }
        pageStarted = true
        evalJs(
            webSafe,
            "(function(){var data=null;var eles=document.querySelectorAll(\"script\");if(eles&&(eles.length>0)){for(var i=0;i<eles.length;i++){var val=eles[i].innerHTML;if(val&&val.startsWith('extend')){data=val;break;}}}android.onVidData(data);})();",
            true
        )
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onVidData(vidJson: String?) {
            val vidJsonEmpty = vidJson.isNullOrEmpty()
            val webVkvLoad = this@WebVkvLoad
            if (vidJsonEmpty) {
                webVkvLoad.checkAgain()
                return
            }
            webVkvLoad.vidJson = vidJson
            val webViewActivity = webVkvLoad.hostActivity ?: return
            webViewActivity.runInBackground(webVkvLoad.deliverVideosTask())
        }
    }

    init {
        run init@{
        if (webViewActivity == null || viewGroup == null) {
            return@init
        }
        this.hostActivity = webViewActivity
        this.appContext = webViewActivity.applicationContext
        this.loadListener = snsLoadListener
        this.parentView = viewGroup
        if (pageUrl.isNullOrEmpty() || !pageUrl.startsWith("https://m.vkvideo.ru")) {
            this.pageUrl = pageUrl
        } else {
            this.pageUrl = "https://m.vk.com" + pageUrl.substring(20)
        }
        parentView?.post(createWebTask())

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

    /** Video qualities from the player JSON: every "mp4_<height>" entry, sorted by size, with the poster image. </height> */
    fun parseFiles(jsonObject: JsonObject?): ArrayList<DownListItem?>? {
        if (jsonObject == null) {
            return null
        }
        var list: ArrayList<DownListItem?>? = null
        try {
            val files = jsonObject.getAsJsonObject("files") ?: return null
            var index = 0
            for (keyObj in files.keySet()) {
                val key = keyObj as String
                if (appContext == null) {
                    return null
                }
                if (!key.startsWith("mp4_")) {
                    continue
                }
                val url = stripQuotes(files[key].asString)
                if (!URLUtil.isNetworkUrl(url)) {
                    continue
                }
                val quality = key.substring(4)
                val item = DownListItem(index, quality, "MP4")
                item.url = url
                item.quality = parseIntSafe(quality)
                if (list == null) {
                    list = ArrayList()
                }
                list.add(item)
                index++
            }
        } catch (e: Exception) {
            AppLog.skipped("WebVkvLoad.parseFiles", e)
        }
        if (list.isNullOrEmpty()) {
            return list
        }
        try {
            Collections.sort<DownListItem?>(list, SortSize())
        } catch (e: Exception) {
            AppLog.skipped("WebVkvLoad.parseFiles", e)
        }
        if (appContext == null) {
            return null
        }
        try {
            jsonObject.getAsJsonArray("image")?.let { images ->
                val poster = stripQuotes((images[0] as JsonObject)["url"].asString)
                if (URLUtil.isNetworkUrl(poster)) {
                    for (o in list) {
                        (o as DownListItem).thumb = poster
                    }
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("WebVkvLoad.parseFiles", e)
        }
        return list
    }

    fun checkAgain() {
        val checkCount = this.checkCount
        if (checkCount > 20) {
            parentView?.let { viewGroup ->
                viewGroup.post { reportErrorLater() }
                return
            }
            return
        }
        this.checkCount = checkCount + 1
        pageStarted = false
        val viewGroup = parentView ?: return
        viewGroup.postDelayed(Runnable { vidData() }, 200L)
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val webVkvLoad = this@WebVkvLoad
            if (webVkvLoad.webSafe != null) {
                webVkvLoad.pageLoading = false
                webVkvLoad.loadUrl(url)
                if (!webVkvLoad.finishHandled && !url.isNullOrEmpty() && (url != webVkvLoad.lastFinishedUrl)) {
                    webVkvLoad.finishHandled = true
                    webVkvLoad.lastFinishedUrl = url
                    webVkvLoad.parentView?.post(webVkvLoad.clearCacheTask())
                }
                if (webVkvLoad.pageStarted) {
                    return
                }
                webVkvLoad.pageStarted = true
                evalJs(
                    webVkvLoad.webSafe,
                    "(function(){var data=null;var eles=document.querySelectorAll(\"script\");if(eles&&(eles.length>0)){for(var i=0;i<eles.length;i++){var val=eles[i].innerHTML;if(val&&val.startsWith('extend')){data=val;break;}}}android.onVidData(data);})();",
                    true
                )
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val webVkvLoad = this@WebVkvLoad
            if (webVkvLoad.webSafe != null) {
                webVkvLoad.pageLoading = true
                webVkvLoad.loadUrl(url)
                if (webVkvLoad.pageStarted) {
                    return
                }
                webVkvLoad.pageStarted = true
                evalJs(
                    webVkvLoad.webSafe,
                    "(function(){var data=null;var eles=document.querySelectorAll(\"script\");if(eles&&(eles.length>0)){for(var i=0;i<eles.length;i++){var val=eles[i].innerHTML;if(val&&val.startsWith('extend')){data=val;break;}}}android.onVidData(data);})();",
                    true
                )
            }
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val webVkvLoad = this@WebVkvLoad
            webVkvLoad.webSafe = null
            onRenderGone(webView, renderProcessGoneDetail)
            val viewGroup = webVkvLoad.parentView ?: return true
            viewGroup.post(webVkvLoad.reportErrorTask())
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val webVkvLoad = this@WebVkvLoad
            if (webVkvLoad.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                webVkvLoad.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val webVkvLoad = this@WebVkvLoad
            if (webVkvLoad.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    webVkvLoad.loadUrl(url)
                    webVkvLoad.webSafe?.loadUrl(url)
                }
            }
            return true
        }
    }
}
