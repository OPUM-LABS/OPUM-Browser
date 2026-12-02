package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlSites.isEmgUrl
import ch.opumlabs.opumbrowser.main.UrlSites.isHmgPath
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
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
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.WebEmgTask
import ch.opumlabs.opumbrowser.web.WebEmgTask.EmgTaskListener
import ch.opumlabs.opumbrowser.web.WebNestView.WebHtmlListener
import org.jsoup.Jsoup
import ch.opumlabs.opumbrowser.web.NetError
import android.content.Context
import android.webkit.URLUtil
import org.jsoup.nodes.Element
import java.lang.Exception
import java.util.ArrayList
import kotlin.math.max
import kotlin.math.min

class WebEmgTask(var context: Context?, var webNestView: WebNestView?, var emgTaskListener: EmgTaskListener?) {
    var alive: Boolean = true
    private var pageJob: Job? = null
    private val scope = ownerScope()
    var netError: Boolean = false
    var pageUrl: String? = null
    var pageHtml: String? = null

    private fun pageHtmlListener(): WebHtmlListener {
        fun readHtmlStep(): Runnable {
            return Runnable {
                val pageUrl = this.pageUrl
                val pageHtml = this.pageHtml
                this.pageUrl = null
                this.pageHtml = null
                if (webNestView == null) {
                    this.emgTaskListener?.let { emgTaskListener ->
                        emgTaskListener.onFailed()
                        return@Runnable
                    }
                    return@Runnable
                }
                val context = this.context
                netError = false
                pageJob?.cancel()
                if (URLUtil.isNetworkUrl(pageUrl) && !pageHtml.isNullOrEmpty()) {
                    val parse = PageParse(this, pageUrl, pageHtml)
                    pageJob = scope.launch {
                        emgTaskListener?.onLoading()
                        offMain(context, "WebEmgTask.parse") { parse.parse() }
                        parse.deliver()
                    }
                } else {
                    this.emgTaskListener?.onResult(null, -1, -1, null)
                }
            }
        }
        return object : WebHtmlListener {
            override fun onHtml(pageUrl: String?, html: String?) {
                this@WebEmgTask.pageUrl = pageUrl
                pageHtml = html
                val page = webNestView ?: return
                page.post(readHtmlStep())
            }
        }
    }

    interface EmgTaskListener {
        fun onFailed()

        fun onLoading()

        fun onResult(links: ArrayList<String?>?, position: Int, count: Int, title: String?)
    }

    /** One parse of the page HTML for its image links, page position and title ([parse] in the background). */
    private class PageParse(private val webEmgTask: WebEmgTask, var baseUrl: String?, var html: String?) {
        var urls: ArrayList<String?>? = ArrayList()
        var index: Int = -1
        var count: Int = -1
        var title: String? = null

        fun parse() {
            if (!webEmgTask.alive) {
                return
            }
            val html = this.html ?: return
            val baseUrl = this.baseUrl ?: return
            try {
                val document = Jsoup.parse(html, baseUrl)
                if (!webEmgTask.alive) {
                    return
                }
                val elementsSelect = document.select("a")
                var imageIndex = 0
                if (elementsSelect.isNotEmpty()) {
                    val size = elementsSelect.size
                    var index = 0
                    while (index < size) {
                        val rawElement = elementsSelect[index]
                        index++
                        val element = rawElement as Element?
                        if (element != null) {
                            if (!webEmgTask.alive) {
                                return
                            }
                            for (attribute in element.attributes()) {
                                if (!webEmgTask.alive) {
                                    return
                                }
                                val value = attribute.value
                                val found = urls
                                if (found != null && UrlSites.isEmgUrl(value) && !found.contains(value)) {
                                    found.add(value)
                                }
                            }
                        }
                    }
                }
                val spans = document.select("span")
                if (spans.isNotEmpty()) {
                    val size = spans.size
                    var spanIndex = 0
                    while (spanIndex < size) {
                        val rawElement = spans[spanIndex]
                        spanIndex++
                        val element = rawElement as Element?
                        if (element != null) {
                            if (!webEmgTask.alive) {
                                return
                            }
                            val pageText = element.text()
                            if (!pageText.isNullOrEmpty()) {
                                val pageCount = parseIntSafe(pageText)
                                val index = this.index
                                if (index == -1) {
                                    this.index = pageCount
                                } else {
                                    this.index = min(pageCount, index)
                                }
                                val count = this.count
                                if (count == -1) {
                                    this.count = pageCount
                                } else {
                                    this.count = max(pageCount, count)
                                }
                            }
                        }
                    }
                }
                val images = document.select("img")
                if (images.isEmpty()) {
                    return
                }
                val size = images.size
                while (imageIndex < size) {
                    val element = images[imageIndex] as Element?
                    imageIndex++
                    if (element != null) {
                        if (!webEmgTask.alive) {
                            return
                        }
                        for (attribute in element.attributes()) {
                            if (!webEmgTask.alive) {
                                return
                            }
                            val title = attribute.value
                            if (UrlSites.isHmgPath(title)) {
                                this.title = title
                                break
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebEmgTask.doInBackground", e)
            } catch (_: LinkageError) {
            } catch (e: OutOfMemoryError) {
                AppLog.skipped("WebEmgTask.doInBackground", e)
            }
        }

        fun deliver() {
            webEmgTask.emgTaskListener?.onResult(urls, index - 1, count, title)
        }
    }

    init {
        run init@{
        if (webNestView == null) {
            return@init
        }
        webNestView?.setHtmlListener(pageHtmlListener())

        }
    }

    fun loadProgress(): Int {
        val page = webNestView ?: return 0
        return page.progress
    }

    fun readPage() {
        netError = false
        val page = webNestView
        if (page == null) {
            this.emgTaskListener?.let { emgTaskListener ->
                emgTaskListener.onFailed()
                return
            }
            return
        }
        netError = false
        pageJob?.cancel()
        evalJs(
            page,
            "(function(){android.onViewHtml(window.location.href,document.body.innerHTML);})();",
            false
        )
    }

    fun checkNetError(code: Int) {
        var netError = true
        when (code) {
            NetError.ERR_SOCKET_NOT_CONNECTED, NetError.ERR_UPLOAD_FILE_CHANGED, NetError.ERR_OUT_OF_MEMORY, NetError.ERR_INSUFFICIENT_RESOURCES, NetError.ERR_NOT_IMPLEMENTED, NetError.ERR_ACCESS_DENIED, NetError.ERR_UNEXPECTED, NetError.ERR_FILE_TOO_BIG, NetError.ERR_TIMED_OUT, -6, -5, -4, -3, -2, -1 -> {}
            else -> netError = false
        }
        this.netError = netError
    }

    fun release() {
        netError = false
        scope.coroutineContext.cancelChildren()
        alive = false
        webNestView?.let { page ->
            page.setHtmlListener(null)
            webNestView = null
        }
        emgTaskListener = null
        netError = false
    }
}
