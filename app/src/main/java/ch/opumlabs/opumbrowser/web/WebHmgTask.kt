package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.DbUtil.query
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.main.TextFormat.hasChar
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.DataUrl.Companion.instance
import ch.opumlabs.opumbrowser.main.TextFormat.parseIntSafe
import ch.opumlabs.opumbrowser.main.UrlSites.hmgPageNumber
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
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.data.DataUrl
import ch.opumlabs.opumbrowser.web.WebNestView.WebHtmlListener
import org.jsoup.Jsoup
import ch.opumlabs.opumbrowser.web.NetError
import ch.opumlabs.opumbrowser.web.WebHmgTask
import ch.opumlabs.opumbrowser.web.WebHmgTask.HmgTaskListener
import android.content.Context
import android.webkit.URLUtil
import org.jsoup.nodes.Document
import java.lang.Exception
import java.util.ArrayList
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.TextFormat

class WebHmgTask(var context: Context?, var webNestView: WebNestView?, var hmgTaskListener: HmgTaskListener?) {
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
                    this.hmgTaskListener?.let { hmgTaskListener ->
                        hmgTaskListener.onFailed()
                        return@Runnable
                    }
                    return@Runnable
                }
                val context = this.context
                cancel()
                if (URLUtil.isNetworkUrl(pageUrl) && !pageHtml.isNullOrEmpty()) {
                    val parse = PageParse(this, pageUrl, pageHtml)
                    pageJob = scope.launch {
                        hmgTaskListener?.onLoading()
                        offMain(context, "WebHmgTask.parse") { parse.parse() }
                        parse.deliver()
                    }
                } else {
                    this.hmgTaskListener?.onResult(null, null, -1)
                }
            }
        }
        return object : WebHtmlListener {
            override fun onHtml(pageUrl: String?, html: String?) {
                this@WebHmgTask.pageUrl = pageUrl
                pageHtml = html
                val page = webNestView ?: return
                page.post(readHtmlStep())
            }
        }
    }

    interface HmgTaskListener {
        fun onFailed()

        fun onLoading()

        fun onResult(urls: ArrayList<String?>?, thumbs: ArrayList<String?>?, position: Int)
    }

    /** One parse of the page HTML for the image and thumbnail addresses and the page index ([parse] in the background). */
    private class PageParse(private val task: WebHmgTask, var url: String?, var html: String?) {
        var urls: ArrayList<String?>? = DataUrl.instance(task.context).urls
        var thumbs: ArrayList<String?>? = DataUrl.instance(task.context).thumbUrls
        var page: Int = -1

        fun parse() {
            if (!task.alive) {
                return
            }
            val page = hmgPageNumber(this.url)
            this.page = page
            if (page < 0) {
                return
            }
            try {
                val doc = Jsoup.parse(html ?: return, this.url ?: return)
                if (!task.alive) {
                    return
                }
                val urlList = urls
                val thumbList = thumbs
                val known =
                    if (urlList != null && thumbList != null && urlList.size == thumbList.size) urlList.size else 0
                val count: Int
                if (known != 0 && this.page < known) {
                    count = known
                } else {
                    count = pageCount(doc)
                    if (count == 0 || this.page >= count) {
                        return
                    }
                }
                if (known != count) {
                    // Page urls are "<gallery url>#<n>" (1-based); images start as placeholders.
                    var base: String? = null
                    val url = this.url
                    if (url != null && url.isNotEmpty()) {
                        val hash = url.lastIndexOf('#')
                        if (hash >= 0 && hash + 1 < url.length) {
                            base = url.substring(0, hash + 1)
                        }
                    }
                    if (base.isNullOrEmpty()) {
                        return
                    }
                    urls = ArrayList()
                    thumbs = ArrayList()
                    for (k in 0..<count) {
                        if (!task.alive) {
                            return
                        }
                        urls?.add(k.toString() + ".webp")
                        thumbs?.add(base + (k + 1))
                    }
                }
                if (!task.alive) {
                    return
                }
                val cur = this.page
                val pageUrls = urls ?: return
                if (!URLUtil.isNetworkUrl(pageUrls[cur])) {
                    val src: String? = imageSrc(doc, "div[id='mobileImages']>picture>img")
                    if (!URLUtil.isNetworkUrl(src)) {
                        return
                    }
                    urls?.set(cur, src)
                }
                if (!task.alive) {
                    return
                }
                val next = cur + 1
                if (next >= count || URLUtil.isNetworkUrl(pageUrls[next])) {
                    return
                }
                val preload: String? = imageSrc(doc, "div[id='preload']>picture>img")
                if (URLUtil.isNetworkUrl(preload)) {
                    urls?.set(next, preload)
                }
            } catch (e: Exception) {
                AppLog.skipped("WebHmgTask.doInBackground", e)
            } catch (_: OutOfMemoryError) {
            } catch (e: LinkageError) {
                AppLog.skipped("WebHmgTask.doInBackground", e)
            }
        }

        fun deliver() {
            task.hmgTaskListener?.onResult(urls, thumbs, page)
        }

        companion object {
            private fun imageSrc(doc: Document, query: String): String? {
                try {
                    val img = doc.selectFirst(query) ?: return null
                    val src = img.attribute("src")
                    return if (src != null) src.value else null
                } catch (_: Exception) {
                    return null
                }
            }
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

    fun cancel() {
        netError = false
        pageJob?.cancel()
    }

    fun loadProgress(): Int {
        val page = webNestView ?: return 0
        return page.progress
    }

    fun readPage() {
        netError = false
        if (webNestView != null) {
            cancel()
            evalJs(
                webNestView,
                "(function(){android.onViewHtml(window.location.href,document.body.innerHTML);})();",
                false
            )
        } else {
            hmgTaskListener?.onFailed()
        }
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
        cancel()
        alive = false
        webNestView?.let { page ->
            page.setHtmlListener(null)
            webNestView = null
        }
        hmgTaskListener = null
        netError = false
    }

    companion object {

        @JvmStatic
        fun optionPageCount(document: Document): Int {
            var maxPage = 0
            try {
                val elementsSelect = document.select("option")
                if (elementsSelect.isNotEmpty()) {
                    for (element in elementsSelect) {
                        for (attribute in element.attributes()) {
                            val value = attribute.value
                            if (!value.isNullOrEmpty() && !TextFormat.hasChar(45, value)) {
                                maxPage = max(parseIntSafe(value), maxPage)
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("WebHmgTask.optionPageCount", e)
            }
            return maxPage
        }

        @JvmStatic
        fun pageCount(document: Document): Int {
            var maxPage = 0
            try {
                val elementSelectFirst =
                    document.selectFirst("select[id='mobile-single-page-select']")
                if (elementSelectFirst == null) {
                    return optionPageCount(document)
                }
                val elementsSelect = elementSelectFirst.select("option")
                if (elementsSelect.isNotEmpty()) {
                    for (element in elementsSelect) {
                        for (attribute in element.attributes()) {
                            val value = attribute.value
                            if (!value.isNullOrEmpty()) {
                                maxPage = max(parseIntSafe(value), maxPage)
                            }
                        }
                    }
                }
                return maxPage
            } catch (e: Exception) {
                AppLog.skipped("WebHmgTask.pageCount", e)
            }
            return 0
        }
    }
}
