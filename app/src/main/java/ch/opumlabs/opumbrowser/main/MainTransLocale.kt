package ch.opumlabs.opumbrowser.main

import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.View

import ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem
import ch.opumlabs.opumbrowser.db.book.DbBookLocale
import ch.opumlabs.opumbrowser.ui.browser.DialogFrame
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
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.DbUtil.existsWhere
import ch.opumlabs.opumbrowser.db.DbUtil.insert
import ch.opumlabs.opumbrowser.db.DbUtil.updateWhere
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbRecentLang.Companion.get
import ch.opumlabs.opumbrowser.script.Script.Companion.parse
import ch.opumlabs.opumbrowser.view.MyWebSafe
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import java.util.Locale

class MainTransLocale(
    mainActivity: android.app.Activity?,
    context: Context?,
    myDialogRelative: DialogFrame?,
    list: MutableList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>?,
    langItems: ArrayList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>?,
    localeTag: String?,
    transLocaleListener: TransLocaleListener?
) {
    var hostActivity: android.app.Activity? = null
    var appContext: Context? = null
    var localeListener: TransLocaleListener? = null
    var dialogFrame: DialogFrame? = null
    var otherItems: MutableList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>? = null
    var localeItems: ArrayList<ch.opumlabs.opumbrowser.main.MainLangAdapter.MainLangItem?>? = null
    var localeNames: ArrayList<String?>? = null
    var webSafe: MyWebSafe? = null
    var pageLoading: Boolean = false
    var jsReady: Boolean = false
    var urlLoading: Boolean = false
    var pendingJs: String? = null
    var observeState: Int = 0
    var observeDone: Boolean = false
    var localeTag: String? = null
    var baseUrl: String? = null
    var trimNames: Boolean = false
    var retryPending: Boolean = false
    var retryCount: Int = 0
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var pendingHtml: String? = null
    var docHtml: String? = null

    private fun createWebTask(): Runnable {
        return Runnable {
            val safe: MyWebSafe?
            if (dialogFrame == null || webSafe != null) {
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
            dialogFrame?.addView(webSafe, 0, ViewGroup.LayoutParams(MATCH_PARENT, WRAP_CONTENT))
            dialogFrame?.post(loadLocalesTask())
        }
    }

    private fun loadLocalesTask(): Runnable {
        fun loadLocalesStep(): Runnable {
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
                        webSafe.addJavascriptInterface(
                            WebAppInterface(),
                            "android"
                        )
                        val dialogFrame: DialogFrame? = this.dialogFrame
                        if (dialogFrame == null) {
                            return@Runnable
                        }
                        dialogFrame.post(runTransScriptStep())
                    }
                }
            }
            return Runnable {
                this.webSafe?.let { webSafe ->
                    webSafe.setWebViewClient(LocalWebViewClient())
                    val dialogFrame: DialogFrame? = this.dialogFrame
                    if (dialogFrame == null) {
                        return@Runnable
                    }
                    dialogFrame.post(prepareWebStep())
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
                val dialogFrame: DialogFrame? = this.dialogFrame
                if (dialogFrame == null) {
                    return@Runnable
                }
                dialogFrame.post(loadLocalesStep())
            }
        }
    }

    private fun clearCacheTask(): Runnable {
        return Runnable {
            WebData.clearWebCache(webSafe)
            finishHandled = false
        }
    }

    private fun deliverNames() {
        localeListener?.onNames(localeNames)
        retryPending = false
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
            val localeItems = this.localeItems
            var isKorean = false
            if (localeItems.isNullOrEmpty()) {
                pendingHtml = null
            } else {
                val sb =
                    StringBuilder("<!DOCTYPE html><html><head><meta charset=\"utf-8\"/><meta name='viewport' content='width=device-width,initial-scale=1.0,minimum-scale=1.0,maximum-scale=1.0,user-scalable=no'/><style>body{margin:0;}div{margin:0;position:absolute;max-width:100%;height:auto;}p,h1{margin:0;font-size:10px;}</style></head><body>")
                val size = localeItems.size
                for (mainLangItem in localeItems) {
                    if (mainLangItem != null) {
                        val langPair = mainLangItem.lang?.replace(" (", "=")?.replace(")", "")
                        if (!langPair.isNullOrEmpty()) {
                            sb.append("<div id='")
                            sb.append(mainLangItem.code)
                            sb.append("'><p>")
                            sb.append(langPair)
                            sb.append("</p><h1>This is test.</h1><h1>이것은 테스트다.</h1><h1>これはテストです。</h1></div>")
                        }
                    }
                }
                sb.append("</body></html>")
                pendingHtml = sb.toString()
            }
            this.pendingHtml = pendingHtml
            if (this.localeTag.isNullOrEmpty()) {
                this.localeTag = MainUtil.appLocaleTag()
            }
            baseUrl = UrlUtil.httpsUrl("opum_loc_", this.localeTag)
            val localeTag = this.localeTag
            if (!localeTag.isNullOrEmpty()) {
                val lowerCase = localeTag.lowercase()
                if (!lowerCase.isNullOrEmpty()) {
                    isKorean = lowerCase.startsWith("ko")
                }
            }
            trimNames = isKorean
            val webSafe = this.webSafe
            if (webSafe == null) {
                return@Runnable
            }
            webSafe.post(evalTransScriptStep())
        }
    }

    internal inner class ReadResultTask : Runnable {

        private fun readAgainStep(): Runnable {
            return Runnable {
                val webSafe = this@MainTransLocale.webSafe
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

        private fun deliverNames() {
            localeListener?.onNames(localeNames)
            retryPending = false
        }

        override fun run() {
            val html = docHtml
            docHtml = null
            var done = false
            var document: Document? = null
            if (!html.isNullOrEmpty()) {
                try {
                    document = baseUrl?.let { Jsoup.parse(html, it) }
                } catch (_: OutOfMemoryError) {
                    document = null
                } catch (_: LinkageError) {
                    document = null
                } catch (_: Exception) {
                    document = null
                }
            }
            val divs = if (document != null) document.select("div") else null
            if (divs != null && divs.isNotEmpty()) {
                val canRetry = retryCount < 5
                var pending = false
                for (div in divs) {
                    val index = ColorUtil.parseColorSafe(div.id())
                    val list = localeItems
                    val item: MainLangItem? =
                        if (list != null && index >= 0 && index < list.size) list[index] else null
                    if (item == null) {
                        continue
                    }
                    div.selectFirst("p")?.let { para ->
                        var paraText = para.text()
                        if (!paraText.isNullOrEmpty()) {
                            paraText = paraText.trim { it <= ' ' }
                            if (!paraText.isNullOrEmpty()) {
                                item.paraText = paraText
                                // a <font> child means the page translator has replaced the text
                                item.corner =
                                    if (para.selectFirst("font") == null) 1 else 2
                            }
                        }
                    }
                    if (item.corner != 2) {
                        pending = true
                        if (canRetry) {
                            break
                        }
                    }
                }
                done = !pending
            }
            if (!done && retryCount < 5) {
                retryCount++
                val webSafe = this@MainTransLocale.webSafe
                webSafe?.postDelayed(readAgainStep(), 100L)
                return
            }
            val list = localeItems
            val code = localeTag
            if (!list.isNullOrEmpty() && !code.isNullOrEmpty()) {
                val names: ArrayList<String?> = ArrayList()
                val locale: Locale = MainApp.currentLocale()
                var index = 0
                for (obj in list) {
                    val item: MainLangItem? = obj
                    if (item == null) {
                        continue
                    }
                    val paraText: String? = item.paraText
                    item.paraText = null
                    if (!paraText.isNullOrEmpty()) {
                        cleanName(paraText, trimNames, locale)?.let { name ->
                            item.translated = "$name)"
                            if (!item.translated.isNullOrEmpty()) {
                                item.lowerTrans = item.translated?.lowercase()
                            }
                        }
                    }
                    saveName(appContext, code, index, item.translated)
                    names.add(item.translated)
                    index++
                }
                localeNames = names
                try {
                    val others = otherItems
                    if (!others.isNullOrEmpty()) {
                        for (obj in others) {
                            val item: MainLangItem? = obj
                            if (item == null || item.rowType != 1) {
                                continue
                            }
                            val pos: Int = item.code - 1000
                            val translated = localeNames
                            item.translated =
                                if (translated != null && pos >= 0 && pos < translated.size) translated[pos] else null
                            if (!item.translated.isNullOrEmpty()) {
                                item.lowerTrans = item.translated?.lowercase()
                            }
                            item.corner = 2
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MainTransLocale.run", e)
                }
            }
            val webSafe = this@MainTransLocale.webSafe
            webSafe?.post { deliverNames() }
        }

        /** Normalises a translated "Language (Region" string; returns null when nothing usable is left.  */
        private fun cleanName(rawName: String, korean: Boolean, locale: Locale?): String? {
            var name = rawName.replace('＝', '=').replace(" = ", " (").replace("=", " (")
                .replace("Turkey", "Türkiye")
            if (name.isNullOrEmpty()) {
                return null
            }
            if (korean) {
                name = name.replace("Türkiye", "튀르키예")
                    .replace("체슈티나", "체코")
                    .replace("방글라 ", "벵골어 ")
                if (!name.contains("어 (")) {
                    name = name.replace(" (", "어 (")
                }
                val length = name.length
                if (name.endsWith("어") && length > 1) {
                    name = name.substring(0, length - 1)
                } else if (name.endsWith(" 왕국") && length > 3) {
                    name = name.substring(0, length - 3)
                }
                if (name.isNullOrEmpty()) {
                    return null
                }
            }
            var capitalised: String? = null
            if (locale != null) {
                try {
                    val parts: Array<String?> =
                        name.split("\\(".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
                    if (parts.size == 2) {
                        val first = TextFormat.capitalize(parts[0], locale)
                        val second =
                            if (first.isNullOrEmpty()) null else TextFormat.capitalize(parts[1], locale)
                        if (!second.isNullOrEmpty()) {
                            capitalised = first + "(" + second
                        }
                    }
                } catch (_: Exception) {
                    capitalised = null
                }
            }
            return if (capitalised.isNullOrEmpty()) name else capitalised
        }

        /** Caches the translated name in DbBookLocale (update when the row exists, insert when not).  */
        private fun saveName(context: Context?, code: String?, index: Int, name: String?) {
            if (context == null || name.isNullOrEmpty()) {
                return
            }
            val args = arrayOf<String?>(code, index.toString())
            val where = "_code=? AND _index=?"
            val db = DbBookLocale.get(context).writableDatabase
            val state = DbUtil.existsWhere(db, "DbBookLocale_table", arrayOf<String?>("_name"), where, args)
            if (state == 0) {
                return
            }
            val values = android.content.ContentValues().also { cv -> cv.put("_code", code) }
            values.put("_index", index)
            values.put("_name", name)
            if (state == 1) {
                DbUtil.updateWhere(db, "DbBookLocale_table", values, where, args)
            } else {
                DbUtil.insert(db, "DbBookLocale_table", values)
            }
        }
    }

    interface TransLocaleListener {
        fun onNames(names: ArrayList<String?>?)
    }

    private inner class WebAppInterface {

        private fun pageReadyStep(): Runnable {
            fun evalJsTask(): Runnable {
                return Runnable {
                    val webSafe = this@MainTransLocale.webSafe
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
                val mainTransLocale = this@MainTransLocale
                if (mainTransLocale.observeState == 1 || !mainTransLocale.observeDone || mainTransLocale.retryPending) {
                    return@Runnable
                }
                mainTransLocale.retryPending = true
                mainTransLocale.retryCount = 0
                mainTransLocale.webSafe?.postDelayed(evalJsTask(), 100L)
            }
        }

        @JavascriptInterface
        fun onDocHtml(docHtml: String?) {
            val mainTransLocale = this@MainTransLocale
            if (mainTransLocale.webSafe == null) {
                return
            }
            mainTransLocale.docHtml = docHtml
            mainTransLocale.runInBackground(mainTransLocale.ReadResultTask())
        }

        @JavascriptInterface
        fun onObserDet(innerText: String?, state: Int) {
            val mainTransLocale = this@MainTransLocale
            if (state == 0) {
                mainTransLocale.observeState = 1
            } else {
                mainTransLocale.observeState = 3
                mainTransLocale.observeDone = state == 2
            }
            val dialogFrame: DialogFrame = mainTransLocale.dialogFrame ?: return
            dialogFrame.post(pageReadyStep())
        }
    }

    init {
        run init@{
        if (context == null || myDialogRelative == null) {
            return@init
        }
        this.hostActivity = mainActivity
        this.appContext = context
        this.localeListener = transLocaleListener
        this.dialogFrame = myDialogRelative
        this.otherItems = list
        this.localeItems = langItems
        this.localeTag = localeTag
        this.observeState = 1
        myDialogRelative.post(createWebTask())

        }
    }

    fun loadUrl(pageUrl: String?) {
        if (webSafe != null) {
            val isHttp = UrlUtil.isHttpUrl(pageUrl)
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
        webSafe?.let { safe ->
            if (pageLoading) {
                pageLoading = false
                safe.stopLoading()
            }
            WebData.destroyWebViewNow(webSafe)
            webSafe = null
        }
        hostActivity = null
        appContext = null
        localeListener = null
        dialogFrame = null
        otherItems = null
        localeItems = null
        localeNames = null
        pendingJs = null
        localeTag = null
        baseUrl = null
    }

    /** Runs [runnable] on the app's background threads ([Background]). */
    fun runInBackground(runnable: Runnable?) {
        Background.run(appContext, runnable)
    }

    private inner class LocalWebViewClient : WebViewClient() {
        override fun onPageFinished(webView: WebView?, url: String?) {
            val mainTransLocale = this@MainTransLocale
            if (mainTransLocale.webSafe != null) {
                mainTransLocale.pageLoading = false
                mainTransLocale.loadUrl(url)
                if (!mainTransLocale.finishHandled && !url.isNullOrEmpty() && (url != mainTransLocale.lastFinishedUrl)) {
                    mainTransLocale.finishHandled = true
                    mainTransLocale.lastFinishedUrl = url
                    mainTransLocale.dialogFrame?.post(mainTransLocale.clearCacheTask())
                }
                mainTransLocale.jsReady = true
                if (mainTransLocale.pendingJs.isNullOrEmpty()) {
                    return
                }
                val pendingJs = mainTransLocale.pendingJs
                mainTransLocale.jsReady = false
                mainTransLocale.pendingJs = null
                PageScripts.evalJsNow(mainTransLocale.webSafe, pendingJs, true)
            }
        }

        override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
            val mainTransLocale = this@MainTransLocale
            if (mainTransLocale.webSafe == null) {
                return
            }
            mainTransLocale.pageLoading = true
            mainTransLocale.loadUrl(url)
        }

        override fun onRenderProcessGone(
            webView: WebView?,
            renderProcessGoneDetail: RenderProcessGoneDetail?
        ): Boolean {
            val mainTransLocale = this@MainTransLocale
            mainTransLocale.webSafe = null
            WebData.onRenderGone(webView, renderProcessGoneDetail)
            val dialogFrame: DialogFrame = mainTransLocale.dialogFrame ?: return true
            dialogFrame.post { mainTransLocale.deliverNames() }
            return true
        }

        override fun shouldInterceptRequest(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): WebResourceResponse? {
            val mainTransLocale = this@MainTransLocale
            if (mainTransLocale.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                mainTransLocale.loadUrl(webResourceRequest.url.toString())
            }
            return null
        }

        override fun shouldOverrideUrlLoading(
            webView: WebView?,
            webResourceRequest: WebResourceRequest?
        ): Boolean {
            val mainTransLocale = this@MainTransLocale
            if (mainTransLocale.webSafe != null && webResourceRequest != null && webResourceRequest.url != null) {
                val url = webResourceRequest.url.toString()
                if (!url.isNullOrEmpty()) {
                    mainTransLocale.loadUrl(url)
                }
            }
            return false
        }
    }
}
