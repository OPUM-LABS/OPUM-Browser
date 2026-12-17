package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.web.ReadHtml.buildPage
import ch.opumlabs.opumbrowser.web.ReadHtml.filterItems
import ch.opumlabs.opumbrowser.web.ReadHtml.imageSrc
import ch.opumlabs.opumbrowser.web.ReadHtml.mainImage
import ch.opumlabs.opumbrowser.web.ReadHtml.ogUrl
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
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
import ch.opumlabs.opumbrowser.main.TextFormat.stripQuotes
import ch.opumlabs.opumbrowser.main.FileNames.unescapeJavaText
import ch.opumlabs.opumbrowser.db.book.DbAdsCmd.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isYouTubeWatch
import ch.opumlabs.opumbrowser.main.UrlSites.youTubeVideoId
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
import ch.opumlabs.opumbrowser.web.WebClean
import ch.opumlabs.opumbrowser.main.MainApp
import android.webkit.WebView
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.web.WebNestView
import android.webkit.JavascriptInterface
import ch.opumlabs.opumbrowser.main.MainActivity
import org.jsoup.Jsoup
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import ch.opumlabs.opumbrowser.web.WebReadTask.WebReadListener
import ch.opumlabs.opumbrowser.web.WebReadTask.ReadWebListener
import org.jsoup.nodes.TextNode
import ch.opumlabs.opumbrowser.web.WebReadTask
import org.jsoup.nodes.CDataNode
import net.dankito.readability4j.Article
import net.dankito.readability4j.Readability4J
import android.content.Context
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import org.jsoup.nodes.Node
import org.jsoup.select.NodeVisitor
import java.lang.Exception
import java.lang.StringBuilder
import java.util.ArrayList
import ch.opumlabs.opumbrowser.main.FileNames

@Suppress("deprecation")
class WebReadTask(
    var activity: MainActivity?,
    var context: Context?,
    var wantSubTitle: Boolean,
    var withVideo: Boolean,
    var firstLoad: Boolean,
    var webReadListener: WebReadListener?
) {
    var finishHandled: Boolean = false
    var lastFinishedUrl: String? = null
    var pendingJs: String? = null
    var pendingHtml: String? = null
    var pageUrl: String? = null
    var pageHost: String? = null
    var articleTitle: String? = null
    var subTitle: String? = null
    var imageList: ArrayList<String?>? = null
    var imageText: String? = null
    var imageIndex: Int = 0
    private var loadJob: Job? = null
    private val scope = ownerScope()
    var readItems: ArrayList<ReadItem?>? = null
    var headPending: Boolean = false
    var headStarted: Boolean = false
    var readListener: ReadWebListener? = null
    var container: ViewGroup? = null
    var readWeb: WebNestView? = null
    var progressPending: Boolean = false
    var pageCommitted: Boolean = false
    var heightRetries: Int = 0
    var attemptCount: Int = 0
    var urlLoading: Boolean = false
    var cleaner: WebClean? = null

    internal inner class TextNodeVisitor : NodeVisitor {

        override fun head(node: Node, nodeDepth: Int) {
            val isText = node is TextNode
            if (!isText) {
                if (node is Element) {
                    val element = node
                    val tagName = element.tagName()
                    if ("img" != tagName && (!wantSubTitle || "amp-img" != tagName)) {
                        val sb = lastTextBuilder(false)
                        if (sb == null || sb.isEmpty()) {
                            return
                        }
                        if (element.isBlock() || "br" == tagName) {
                            if (sb.isEmpty() || sb[sb.length - 1] != '\n') {
                                val readItem = ReadItem()
                                readItem.itemKind = 0
                                readItems?.add(readItem)
                                return
                            }
                            return
                        }
                        return
                    }
                    if (readItems != null) {
                        val src = imageSrc(element)
                        if (src.isNullOrEmpty()) {
                            return
                        }
                        if (subTitle.isNullOrEmpty()) {
                            subTitle = src
                            val webReadListener = this@WebReadTask.webReadListener
                            webReadListener?.onImageUrl(src)
                            headStarted = false
                            return
                        }
                        if (headStarted) {
                            headStarted = false
                            return
                        }
                        val readItem = ReadItem()
                        readItem.itemKind = 3
                        readItem.subTitle = src
                        readItems?.add(readItem)
                        return
                    }
                    return
                }
                return
            }
            val textNode = node
            val wholeText = textNode.wholeText
            if (wholeText.isNullOrEmpty()) {
                return
            }
            val trimmedText = wholeText.trim { it <= ' ' }
            if (trimmedText.isNullOrEmpty()) {
                // Deliberate change from the original: a whitespace-only node between inline elements
                // (e.g. "<a>x</a> <a>y</a>") becomes one space instead of being dropped.
                val current = lastTextBuilder(false)
                if (current != null && current.isNotEmpty()) {
                    val last = current[current.length - 1]
                    if (last != ' ' && last != '\n') {
                        current.append(' ')
                    }
                }
                return
            }
            if (headPending) {
                headPending = false
                val articleTitle = this@WebReadTask.articleTitle
                // the first text repeats the title (shown above it): dropped only when it is a heading or nearly the whole
                // title; a bold first word that merely starts the title ("Switzerland" of "Switzerland - Wikipedia")
                // stays (2026-11-21)
                val parentTag = textNode.parent()?.tagName()
                val inHeading = parentTag != null && parentTag.length == 2 && parentTag[0] == 'h' && parentTag[1].isDigit()
                if (if (articleTitle.isNullOrEmpty() || trimmedText.isNullOrEmpty() || articleTitle.length < trimmedText.length) false else articleTitle.startsWith(
                        trimmedText
                    ) && (inHeading || trimmedText.length * 10 >= articleTitle.length * 8)
                ) {
                    return
                }
            }
            val sb = lastTextBuilder(true) ?: return
            // inside <pre>/<textarea> (up to 6 levels up) or CDATA: keep the text as is
            val parent = textNode.parentNode()
            if (parent is Element) {
                var element = parent as Element?
                var depth = 0
                while (element != null) {
                    if (element.tag().preserveWhitespace()) {
                        sb.append(trimmedText)
                        return
                    }
                    element = element.parent()
                    depth++
                    if (depth >= 6) {
                        break
                    }
                }
            }
            if (textNode is CDataNode) {
                sb.append(trimmedText)
                return
            }
            // collapse whitespace runs to one space and drop zero-width space / soft hyphen
            // Deliberate change from the original: normalise the untrimmed text so the spaces around inline
            // elements (links, <b>, ...) survive; the original trimmed first and glued words together.
            var afterSpace = true
            if (sb.isNotEmpty()) {
                val last = sb[sb.length - 1]
                afterSpace = last == ' ' || last == '\n'
            }
            var seenText = false
            var lastWasSpace = false
            val length = wholeText.length
            var index = 0
            while (index < length) {
                val cp = wholeText.codePointAt(index)
                if (cp == 32 || cp == 9 || cp == 10 || cp == 12 || cp == 13 || cp == 160) {
                    if ((!afterSpace || seenText) && !lastWasSpace) {
                        sb.append(' ')
                        lastWasSpace = true
                    }
                } else if (cp != 8203 && cp != 173) {
                    sb.appendCodePoint(cp)
                    seenText = true
                    lastWasSpace = false
                }
                index += Character.charCount(cp)
            }
        }

        override fun tail(node: Node, nodeDepth: Int) {
            if (node is Element) {
                val element = node
                val sb = lastTextBuilder(true)
                if (sb != null && element.isBlock() && (node.nextSibling() is TextNode)) {
                    val cCharAt = if (sb.isEmpty()) ' ' else sb[sb.length - 1]
                    if (sb.isEmpty() || !(cCharAt == ' ' || cCharAt == '\n')) {
                        sb.append(' ')
                    }
                }
            }
        }
    }

    private fun startLoadTask(): Runnable {
        return Runnable {
            val pendingHtml = this.pendingHtml
            this.pendingHtml = null
            if (readWeb == null) {
                return@Runnable
            }
            readListener?.onDone()
            startLoad(pendingHtml)
        }
    }

    private fun createWebTask(): Runnable {
        fun createWebStep(): Runnable {
            fun prepareWebStep(): Runnable {
                fun startRead() {
                    if (readWeb == null) {
                        return
                    }
                    readListener?.onProgress(0)
                    readWeb?.openUrl(pageUrl, null)
                }
                return Runnable {
                    this.readWeb?.let { readWeb ->
                        urlLoading = true
                        readWeb.addJavascriptInterface(WebAppInterface(), "android")
                        val viewGroup = container
                        if (viewGroup == null) {
                            return@Runnable
                        }
                        viewGroup.post { startRead() }
                    }
                }
            }
            return Runnable {
                this.readWeb?.let { readWeb ->
                    readWeb.setWebViewClient(ReadWebClient(this@WebReadTask))
                    readWeb.webChromeClient = LocalChromeClient()
                    val viewGroup = container
                    if (viewGroup == null) {
                        return@Runnable
                    }
                    viewGroup.post(prepareWebStep())
                }
            }
        }
        return Runnable {
            this.readWeb?.let { readWeb ->
                val settings = readWeb.settings
                settings.setSupportZoom(true)
                settings.builtInZoomControls = true
                settings.displayZoomControls = false
                settings.useWideViewPort = true
                settings.loadWithOverviewMode = true
                settings.domStorageEnabled = true
                settings.javaScriptCanOpenWindowsAutomatically = false
                settings.setSupportMultipleWindows(false)
                settings.mediaPlaybackRequiresUserGesture = false
                settings.javaScriptEnabled = true
                settings.databaseEnabled = true
                settings.mixedContentMode = android.webkit.WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
                settings.allowFileAccess = true
                // the user's cookie settings, as in a normal tab: all cookies were switched on here, third-party ones
                // too, and for every page loading meanwhile (2026-12-17 review)
                MainApp.applyCookieSetting(context)
                MainApp.setThirdPartyCookies(context, readWeb, MainApp.cookiesAllowed(true))
                readWeb.overScrollMode = 2
                val viewGroup = container
                if (viewGroup == null) {
                    return@Runnable
                }
                viewGroup.post(createWebStep())
            }
        }
    }

    private fun removeJsBridgeTask(): Runnable {
        return Runnable {
            val readWeb = this.readWeb
            if (readWeb == null) {
                return@Runnable
            }
            urlLoading = false
            readWeb.removeJavascriptInterface("android")
        }
    }

    private fun addJsBridgeTask(): Runnable {
        return Runnable {
            val readWeb = this.readWeb
            if (readWeb == null) {
                return@Runnable
            }
            urlLoading = true
            readWeb.addJavascriptInterface(WebAppInterface(), "android")
        }
    }

    fun clearCacheTask(): Runnable {
        return Runnable {
            clearWebCache(readWeb)
            finishHandled = false
        }
    }

    fun reportFailedTask(): Runnable {
        return Runnable {
            webReadListener?.onFailed()
        }
    }

    private fun checkHeightNow() {
        checkHeight()
    }

    private fun articleCallback(): ValueCallback<String> {
        fun articleJs() {
            val pendingJs = this.pendingJs
            this.pendingJs = null
            if (readWeb != null) {
                pendingHtml = FileNames.unescapeJavaText(stripQuotes(pendingJs))
                val viewGroup = container ?: return
                viewGroup.post(startLoadTask())
            }
        }
        return object : ValueCallback<String> {
            override fun onReceiveValue(value: String?) {
                this@WebReadTask.pendingJs = value
                Background.run(context, Runnable { articleJs() })
            }
        }
    }

    private fun checkHeightLater() {
        checkHeight()
    }

    /**
     * One reader build: [parse] (background) turns the page [html] (or the [extracted] article from inside the page,
     * [ReaderExtract]) into the reader page and its items; [deliver] hands them over or retries for a sub-title.
     */
    private class ReadParse(
        private val webReadTask: WebReadTask,
        private val html: String?,
        private val extracted: ReaderExtract.Result?,
    ) {
        val pageUrl: String? = webReadTask.pageUrl
        var page: String? = null
        var items: ArrayList<ReadItem?>? = null

        fun parse() {
            var document: Document?
            var article: Article?
            val videoId: String?
            val pageUrl = this.pageUrl
            val withVideo = webReadTask.withVideo
            var htmlText: String? = null
            val fast = extracted
            try {
                val url = pageUrl
                val html = this.html
                document = when {
                    url == null -> null
                    fast != null -> fast.document(url)
                    html != null -> Jsoup.parse(html, url)
                    else -> null
                }
            } catch (_: Exception) {
                document = null
            } catch (_: LinkageError) {
                document = null
            } catch (_: OutOfMemoryError) {
                document = null
            }
            try {
                val pageOgUrl: String? = ogUrl(document)
                if (UrlSites.isYouTubeWatch(pageOgUrl)) {
                    webReadTask.firstLoad = false
                    webReadTask.webReadListener?.onEmpty()
                    if (pageOgUrl == null) {
                        return
                    }
                    if (pageOgUrl.startsWith("https://www.youtube.com/watch?v=sb_read_")) {
                        videoId = pageOgUrl.substring(40)
                        webReadTask.parseParagraphs(videoId, document)
                    } else {
                        videoId = UrlSites.youTubeVideoId(pageOgUrl)
                        webReadTask.parseJsonArticle(videoId, document)
                    }
                    val items = webReadTask.headerItems()
                    this.items = items
                    page = buildPage(items, webReadTask.withVideo, true, false, videoId, webReadTask.imageIndex)
                    if (withVideo) {
                        this.items = filterItems(this.items)
                        return
                    }
                    return
                }
                if (webReadTask.subTitle.isNullOrEmpty()) {
                    val mainImageUrl: String? = mainImage(document, false)
                    if (!mainImageUrl.isNullOrEmpty()) {
                        webReadTask.subTitle = mainImageUrl
                        webReadTask.webReadListener?.onImageUrl(mainImageUrl)
                    }
                }
                try {
                    val url = pageUrl
                    val doc = document
                    article = if (url == null || doc == null) null else if (fast != null) fast.article(url, doc) else Readability4J(url, doc).parse()
                    try {
                        if (webReadTask.articleTitle.isNullOrEmpty()) {
                            webReadTask.articleTitle = article?.title
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("WebReadTask.ReadParse", e)
                    }
                } catch (_: Exception) {
                    article = null
                }
                if (withVideo) {
                    val items = webReadTask.buildItems(article)
                    this.items = items
                    page = buildPage(items, true, false, webReadTask.firstLoad, null, 0)
                    this.items = filterItems(this.items)
                    return
                }
                try {
                    val elementsSelect = document?.select("meta[name=theme-color]")
                    if (elementsSelect != null && elementsSelect.isNotEmpty()) {
                        val html = elementsSelect.toString()
                        if (!html.isNullOrEmpty() && html.startsWith("<meta") && html.endsWith(
                                ">"
                            )
                        ) {
                            htmlText = html
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("WebReadTask.ReadParse", e)
                }
                page = webReadTask.buildHtml(article, htmlText)
            } catch (e: Exception) {
                AppLog.skipped("WebReadTask.ReadParse", e)
            }
        }

        /** Hands the page over, or (sub-title wanted, few items) tries again after the page grew, at most twice. */
        fun deliver() {
            if (!webReadTask.wantSubTitle || (items?.size ?: 0) >= 3 || webReadTask.readWeb == null || webReadTask.attemptCount >= 2) {
                webReadTask.finishProgress()
                webReadTask.webReadListener?.let { webReadListener ->
                    webReadListener.onArticle(pageUrl, webReadTask.articleTitle, page, items)
                    return
                }
                return
            }
            webReadTask.attemptCount++
            webReadTask.readListener?.onDone()
            webReadTask.readWeb?.postDelayed(Runnable { webReadTask.checkHeightLater() }, 200L)
        }
    }

    private inner class LocalChromeClient : WebChromeClient() {
        override fun onProgressChanged(webView: WebView?, newProgress: Int) {
            val webReadTask = this@WebReadTask
            if (webReadTask.readWeb == null) return
            val readWebListener = webReadTask.readListener ?: return
            readWebListener.onProgress(newProgress)
        }
    }

    class ReadItem {
        var itemKind: Int = 0
        var articleTitle: String? = null
        var subTitle: String? = null
        var imageText: String? = null
        var textBuilder: StringBuilder? = null
        var index: Int = 0
        var end: Int = 0
        var transText: String? = null
        var mediaKind: Int = 0
        var isTitle: Boolean = false
    }

    interface ReadWebListener {
        fun onProgress(progress: Int)

        fun onDone()
    }

    private inner class WebAppInterface {
        @JavascriptInterface
        fun onDocHtml(pendingHtml: String?) {
            val webReadTask = this@WebReadTask
            webReadTask.pendingHtml = pendingHtml
            val viewGroup = webReadTask.container ?: return
            viewGroup.post(webReadTask.startLoadTask())
        }
    }

    interface WebReadListener {
        fun onFailed()

        fun onArticle(pageUrl: String?, pageTitle: String?, html: String?, readItems: ArrayList<ch.opumlabs.opumbrowser.web.WebReadTask.ReadItem?>?)

        fun onEmpty()

        fun onImageUrl(imageUrl: String?)
    }

    fun loadUrl(pageUrl: String?) {
        if (this.readWeb != null) {
            val isHttp = isHttpUrl(pageUrl)
            val urlLoading = this.urlLoading
            if (isHttp) {
                if (urlLoading) {
                    this.urlLoading = false
                    this.readWeb?.let { readWeb ->
                        readWeb.post(removeJsBridgeTask())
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
            val readWeb = this.readWeb ?: return
            readWeb.post(addJsBridgeTask())
        }
    }

    /** Starts from an article Readability.js found inside the page ([ReaderExtract]); no page HTML to parse. */
    fun startLoadArticle(extracted: ReaderExtract.Result) {
        startParse(ReadParse(this, null, extracted))
    }

    /** Builds the reader from the page [html]. */
    fun startLoad(html: String?) {
        startParse(ReadParse(this, html, null))
    }

    private fun startParse(parse: ReadParse) {
        loadJob?.cancel()
        loadJob = scope.launch {
            try {
                offMain(context, "WebReadTask.parse") { parse.parse() }
            } catch (e: CancellationException) {
                webReadListener?.onFailed()
                throw e
            }
            parse.deliver()
        }
    }

    fun createWebView() {
        if (activity == null || this.container == null || this.readWeb != null) {
            return
        }
        if (cleaner == null) {
            cleaner = MainApp.webClean(context, false)
        }
        pageCommitted = false
        heightRetries = 0
        attemptCount = 0
        val readWeb = WebNestView(activity)
        this.readWeb = readWeb
        readWeb.setNoAutofill(true)
        MainApp.resumeWebTimers(context, this.readWeb)
        readWeb.setVisibility(View.INVISIBLE)
        val container = this.container ?: return
        container.addView(readWeb, 0, ViewGroup.LayoutParams(MATCH_PARENT, MATCH_PARENT))
        container.post(createWebTask())
    }

    fun checkHeight() {
        if (this.readWeb == null) {
            return
        }
        readListener?.onDone()
        val readWeb = this.readWeb ?: return
        if (heightRetries < 10 && readWeb.contentHeight < readWeb.height) {
            heightRetries++
            readWeb.postDelayed(Runnable { checkHeightNow() }, 200L)
            return
        }
        val isHttp = isHttpUrl(pageUrl)
        val page = this.readWeb
        if (isHttp) {
            page?.evaluateJavascript(
                "document.documentElement.innerHTML",
                articleCallback()
            )
        } else {
            evalJs(
                page,
                "(function(){var htm=null;if(document.documentElement){htm=document.documentElement.innerHTML;}android.onDocHtml(htm);})();",
                false
            )
        }
    }

    fun release() {
        scope.coroutineContext.cancelChildren()
        finishProgress()
        MainApp.applyCookieSetting(context)
        activity = null
        context = null
        webReadListener = null
        pageUrl = null
        pageHost = null
        articleTitle = null
        subTitle = null
        imageList = null
        imageText = null
        readItems = null
        readListener = null
        container = null
        cleaner = null
    }

    fun finishProgress() {
        if (readWeb == null) {
            return
        }
        readListener?.onProgress(100)
        if (progressPending) {
            progressPending = false
            readWeb?.stopLoading()
        }
        destroyWebViewNow(readWeb)
        readWeb = null
    }

}
