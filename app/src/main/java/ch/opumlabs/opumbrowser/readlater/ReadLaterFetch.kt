package ch.opumlabs.opumbrowser.readlater

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.web.ReaderExtract
import ch.opumlabs.opumbrowser.web.WebProfiles
import ch.opumlabs.opumbrowser.web.filter.UboFilter

/**
 * Saves a link to read later without opening it (the link menu, the share sheet): the address is stored at once (so it
 * is kept offline too), then a hidden page loads it, Readability finds the article and its text is stored. The page
 * has no pictures, goes through the ad filter and is given up after [TIMEOUT_MS]. An entry left without text is fetched
 * when it is opened instead.
 */
object ReadLaterFetch {
    private const val TIMEOUT_MS = 20_000L
    /** Pages that build their article with scripts get a moment after loading. */
    private const val SETTLE_MS = 800L

    private val main = Handler(Looper.getMainLooper())

    /** Saves [url]; [done] (main thread) gets whether the article's text was stored (false: the address only). */
    fun save(context: Context, url: String, title: String?, done: ((Boolean) -> Unit)? = null) {
        val app = context.applicationContext
        // taken now: the list and the logins are those of the space the link was saved in, even after a switch
        val space = Workspaces.sharedNumber()
        val profile = if (WebProfiles.incognitoProcess) Workspaces.MAIN else Workspaces.dataNumber()
        Background.run(app) {
            val old = ReadLater.find(app, url, space)
            if (old?.stored == true) {
                main.post { done?.invoke(true) }
                return@run
            }
            if (old == null) ReadLater.add(app, url, title, null, space)
            main.post { fetch(app, url, title, space, profile, done) }
        }
    }

    /**
     * Loads [url] in a hidden page with the WebView profile of rows [profile] (its cookies and storage) and stores its
     * article in workspace [space]'s list. Main thread.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun fetch(app: Context, url: String, title: String?, space: Int, profile: Int, done: ((Boolean) -> Unit)?) {
        val web = try {
            WebView(app)
        } catch (e: Exception) {
            AppLog.skipped("ReadLaterFetch.fetch", e)
            done?.invoke(false)
            return
        }
        var finished = false
        fun finish(article: ReaderExtract.Result?) {
            if (finished) return
            finished = true
            main.removeCallbacksAndMessages(web)
            web.stopLoading()
            WebData.destroyWebViewNow(web)
            if (article == null) {
                done?.invoke(false)
                return
            }
            Background.run(app) {
                ReadLater.add(app, url, title, article, space)
                main.post { done?.invoke(true) }
            }
        }
        WebData.useChromeAgent(web)
        WebProfiles.applyFor(web, profile)
        UboFilter.ensure(app)
        web.settings.javaScriptEnabled = true
        web.settings.domStorageEnabled = true
        web.settings.blockNetworkImage = true
        web.settings.mediaPlaybackRequiresUserGesture = true
        web.webViewClient = object : WebViewClient() {
            override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                val address = request?.url?.toString() ?: return null
                if (request.isForMainFrame) return null
                return if (UboFilter.check(request, address, url) == true) WebResourceResponse("text/plain", "utf-8", null) else null
            }

            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                // redirects of the page itself load; anything else (an app link, a pop-up) does not
                val scheme = request?.url?.scheme
                return scheme != "http" && scheme != "https"
            }

            // the hidden page's renderer crashed or was ended for memory: without this Android ends the whole app; the
            // address stays saved without its text
            override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                finish(null)
                return true
            }

            // an error page (offline, 404, 503, a "checking your browser" page) is no article: the address stays saved
            // without text and is fetched again when it is opened (as the page watcher does)
            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                if (request?.isForMainFrame == true) main.post { finish(null) }
            }

            override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                if (request?.isForMainFrame == true) main.post { finish(null) }
            }

            override fun onPageFinished(view: WebView?, address: String?) {
                if (finished || view == null || view.progress < 100) return
                main.postAtTime({
                    if (!finished) ReaderExtract.run(web, address ?: url) { found -> finish(found) }
                }, web, android.os.SystemClock.uptimeMillis() + SETTLE_MS)
            }
        }
        main.postAtTime({ finish(null) }, web, android.os.SystemClock.uptimeMillis() + TIMEOUT_MS)
        web.loadUrl(url)
    }
}
