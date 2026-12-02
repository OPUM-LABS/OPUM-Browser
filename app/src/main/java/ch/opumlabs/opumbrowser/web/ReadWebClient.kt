package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.pref.PrefPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookBlock.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.main.UrlUtil.hostOfUrl
import ch.opumlabs.opumbrowser.main.WebData.onRenderGone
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
import android.webkit.WebView
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebViewClient
import android.webkit.RenderProcessGoneDetail
import ch.opumlabs.opumbrowser.web.WebReadTask
import android.graphics.Bitmap

/**
 * The reader page's web client: loads the page for the reader, runs its scripts and reports the article back to the [WebReadTask] that owns it.
 */
class ReadWebClient(private val task: WebReadTask) : WebViewClient() {

    private fun pageFinished() {
        val webReadTask = task
        webReadTask.readWeb?.blocking?.startAdsClean(webReadTask.pageUrl, webReadTask.pageHost, false)
    }

    private fun pageStartedTask(): Runnable = Runnable {
        val webReadTask = task
        webReadTask.readWeb?.blocking?.startAdsClean(webReadTask.pageUrl, webReadTask.pageHost, false)
    }

    override fun doUpdateVisitedHistory(webView: WebView?, url: String?, isReload: Boolean) {
        val webReadTask = task
        webReadTask.pageUrl = url
        webReadTask.pageHost = hostOfUrl(url, true)
    }

    override fun onPageCommitVisible(webView: WebView?, url: String?) {
        val webReadTask = task
        if (webReadTask.pageCommitted) {
            return
        }
        webReadTask.pageCommitted = true
        webReadTask.checkHeight()
    }

    override fun onPageFinished(webView: WebView?, url: String?) {
        val webReadTask = task
        if (webReadTask.readWeb == null) {
            return
        }
        webReadTask.progressPending = false
        webReadTask.loadUrl(url)
        if (!webReadTask.finishHandled && !url.isNullOrEmpty() && (url != webReadTask.lastFinishedUrl)) {
            webReadTask.finishHandled = true
            webReadTask.lastFinishedUrl = url
            webReadTask.container?.post(webReadTask.clearCacheTask())
        }
        webReadTask.pageUrl = url
        webReadTask.pageHost = hostOfUrl(url, true)
        if (!webReadTask.pageCommitted) {
            webReadTask.pageCommitted = true
            webReadTask.checkHeight()
        }
        Background.run(webReadTask.context, pageStartedTask())
    }

    override fun onPageStarted(webView: WebView?, url: String?, bitmap: Bitmap?) {
        val webReadTask = task
        if (webReadTask.readWeb == null) {
            return
        }
        webReadTask.progressPending = true
        webReadTask.loadUrl(url)
        webReadTask.pageUrl = url
        webReadTask.pageHost = hostOfUrl(url, true)
        Background.run(webReadTask.context, Runnable { pageFinished() })
    }

    override fun onRenderProcessGone(
        webView: WebView?,
        renderProcessGoneDetail: RenderProcessGoneDetail?
    ): Boolean {
        val webReadTask = task
        webReadTask.readWeb = null
        onRenderGone(webView, renderProcessGoneDetail)
        val viewGroup = webReadTask.container ?: return true
        viewGroup.post(webReadTask.reportFailedTask())
        return true
    }

    override fun shouldInterceptRequest(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): WebResourceResponse? {
        val webReadTask = task
        if (webReadTask.readWeb == null || webResourceRequest == null || webResourceRequest.url == null) {
            return null
        }
        val url = webResourceRequest.url.toString()
        webReadTask.loadUrl(url)
        val webClean = webReadTask.cleaner
        val webResourceResponse: WebResourceResponse? = if (webClean == null) null else webClean.intercept(
                webReadTask.context,
                webView,
                webResourceRequest,
                webReadTask.pageUrl,
                webReadTask.pageHost,
                url,
                0
            )
        if (webClean == null || webResourceResponse == null) {
            return null
        }
        return webResourceResponse
    }

    override fun shouldOverrideUrlLoading(
        webView: WebView?,
        webResourceRequest: WebResourceRequest?
    ): Boolean {
        val webReadTask = task
        if (webReadTask.readWeb != null && webResourceRequest != null && webResourceRequest.url != null) {
            val url = webResourceRequest.url.toString()
            if (!url.isNullOrEmpty()) {
                webReadTask.loadUrl(url)
            }
        }
        return false
    }
}
