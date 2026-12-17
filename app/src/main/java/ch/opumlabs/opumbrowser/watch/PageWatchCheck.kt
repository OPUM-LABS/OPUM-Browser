package ch.opumlabs.opumbrowser.watch

import android.annotation.SuppressLint
import android.content.Context
import android.net.ConnectivityManager
import android.os.Handler
import android.os.Looper
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.web.WebProfiles
import ch.opumlabs.opumbrowser.web.filter.UboFilter
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jsoup.Jsoup
import java.io.ByteArrayInputStream
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * One check of one watched page (background thread): its HTML (straight from the server, or from a hidden page with
 * its scripts), the watched part as text, compared with the last check. The first check only remembers the text.
 * A change is recorded and told ([PageWatchNotify]).
 */
object PageWatchCheck {
    private const val TIMEOUT_S = 25L
    /** Pages that build their text with scripts get a moment after loading. */
    private const val SETTLE_MS = 1500L

    private val main = Handler(Looper.getMainLooper())

    /** Held while pages are checked ([PageWatchJob], "Check now"), so two checks never run at once. */
    val lock = Any()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(TIMEOUT_S, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_S, TimeUnit.SECONDS)
            .callTimeout(TIMEOUT_S * 2, TimeUnit.SECONDS)
            .followRedirects(true)
            .build()
    }

    /** [client] that hands redirects back: with cookies on, each hop gets only its own site's cookies ([fetch]). */
    private val manualClient: OkHttpClient by lazy { client.newBuilder().followRedirects(false).followSslRedirects(false).build() }
    private const val MAX_REDIRECTS = 10

    /** Whether the phone is on a metered network now (mobile data), for the Wi-Fi-only pages. */
    fun metered(context: Context): Boolean = try {
        (context.getSystemService(ConnectivityManager::class.java))?.isActiveNetworkMetered ?: false
    } catch (_: Exception) {
        false
    }

    /** Checks [item]; true when it changed. */
    fun check(context: Context, item: PageWatchItem): Boolean {
        val app = context.applicationContext
        val state = PageWatch.state(app, item.id) ?: return false
        val number = state.secret.toIntOrNull() ?: 0
        val page = if (item.scripts) loadWithScripts(app, item.url, number) else fetch(app, item, state, number)
        if (page.error != 0 || page.notModified) {
            PageWatch.record(app, item.id, page.error, null, null, state.etag, state.modified, null)
            return false
        }
        val lines = page.doc?.let { PageWatchText.extract(it, item.selector) }
        if (lines == null) {
            PageWatch.record(app, item.id, PageWatchText.ERROR_GONE, null, null, null, null, null)
            return false
        }
        val text = PageWatchText.join(lines)
        val hash = PageWatchText.hash(text)
        val oldText = state.text
        // a tracked number: its first point is kept at once (also when tracking starts on a page watched before)
        val value = if (item.number) PageWatchText.number(text) else null
        val lastValue = if (item.number) PageWatch.lastValue(app, item.id) else null
        if (value != null && lastValue == null) PageWatch.addValue(app, item.id, value)
        if (state.hash == null || oldText == null) {
            PageWatch.record(app, item.id, 0, hash, text, page.etag, page.modified, null)
            return false
        }
        if (hash == state.hash) {
            PageWatch.record(app, item.id, 0, null, null, page.etag, page.modified, null)
            return false
        }
        val textSummary = PageWatchText.summary(oldText, text) ?: ""
        if (item.number) {
            // only the number counts: other text changes are kept quietly
            if (value == null || lastValue == null || value == lastValue) {
                PageWatch.record(app, item.id, 0, hash, text, page.etag, page.modified, null)
                return false
            }
            PageWatch.addValue(app, item.id, value)
            val summary = PageWatchText.numberChange(lastValue, value) + if (textSummary.isNotEmpty()) "\n" + textSummary else ""
            val tell = PageWatchText.tells(value, item.target)
            PageWatch.record(app, item.id, 0, hash, text, page.etag, page.modified, summary, prev = oldText, tell = tell)
            if (tell) PageWatchNotify.changed(app, item, summary)
            return tell
        }
        PageWatch.record(app, item.id, 0, hash, text, page.etag, page.modified, textSummary, prev = oldText)
        PageWatchNotify.changed(app, item, textSummary)
        return true
    }

    private class Page(
        val doc: org.jsoup.nodes.Document? = null, val error: Int = 0, val notModified: Boolean = false,
        val etag: String? = null, val modified: String? = null,
    )

    /** The page straight from the server, asking for "not modified" when it has not changed since. */
    private fun fetch(app: Context, item: PageWatchItem, state: PageWatch.State, number: Int): Page {
        fun request(address: String): Request {
            val builder = Request.Builder().url(address)
                .header("User-Agent", userAgent(app))
                .header("Accept", "text/html,application/xhtml+xml;q=0.9,*/*;q=0.8")
            java.util.Locale.getDefault().toLanguageTag().takeIf { it.isNotEmpty() }?.let { builder.header("Accept-Language", "$it,en;q=0.5") }
            if (state.hash != null) {
                state.etag?.let { builder.header("If-None-Match", it) }
                state.modified?.let { builder.header("If-Modified-Since", it) }
            }
            // read again for each address: a fixed Cookie header would go on with a redirect to any other site
            if (item.cookies) onMain { WebProfiles.cookiesFor(number, address) }?.takeIf { it.isNotEmpty() }?.let { builder.header("Cookie", it) }
            return builder.build()
        }
        return try {
            var reply = (if (item.cookies) manualClient else client).newCall(request(item.url)).execute()
            var hops = 0
            while (item.cookies && reply.isRedirect && hops < MAX_REDIRECTS) {
                val next = reply.header("Location")?.let { reply.request.url.resolve(it) } ?: break
                reply.close()
                hops++
                reply = manualClient.newCall(request(next.toString())).execute()
            }
            reply.use { response ->
                if (response.code == 304) return Page(notModified = true)
                if (!response.isSuccessful) return Page(error = PageWatchText.ERROR_HTTP)
                val body = response.body
                val bytes = body.source().use { source ->
                    source.request(PageWatchText.MAX_BYTES)
                    val size = minOf(source.buffer.size, PageWatchText.MAX_BYTES)
                    source.buffer.readByteArray(size)
                }
                val charset = body.contentType()?.charset()?.name()
                val doc = Jsoup.parse(ByteArrayInputStream(bytes), charset, response.request.url.toString())
                Page(doc, etag = response.header("ETag"), modified = response.header("Last-Modified"))
            }
        } catch (e: Exception) {
            AppLog.skipped("PageWatchCheck.fetch", e)
            Page(error = PageWatchText.ERROR_NETWORK)
        }
    }

    private fun userAgent(app: Context): String = try {
        WebSettings.getDefaultUserAgent(app)
    } catch (_: Exception) {
        "Mozilla/5.0 (Linux; Android)"
    }

    private fun <T> onMain(block: () -> T): T? {
        if (Looper.myLooper() == Looper.getMainLooper()) return block()
        val result = AtomicReference<T?>()
        val done = CountDownLatch(1)
        main.post {
            try { result.set(block()) } catch (e: Exception) { AppLog.skipped("PageWatchCheck.onMain", e) }
            done.countDown()
        }
        done.await(10, TimeUnit.SECONDS)
        return result.get()
    }

    /**
     * The page as its scripts leave it: loaded in a hidden page of its workspace (with that workspace's cookies), no
     * pictures, through the ad filter; given up after [TIMEOUT_S] seconds.
     */
    @SuppressLint("SetJavaScriptEnabled")
    private fun loadWithScripts(app: Context, url: String, number: Int): Page {
        val html = AtomicReference<String?>()
        val failed = java.util.concurrent.atomic.AtomicBoolean(false)
        val done = CountDownLatch(1)
        val holder = AtomicReference<WebView?>()
        main.post {
            val web = try {
                WebView(app)
            } catch (e: Exception) {
                AppLog.skipped("PageWatchCheck.webView", e)
                done.countDown()
                return@post
            }
            holder.set(web)
            WebData.useChromeAgent(web)
            WebProfiles.applyFor(web, number)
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
                    val scheme = request?.url?.scheme
                    return scheme != "http" && scheme != "https"
                }

                // an error page (offline, server error) is no change of the page
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: android.webkit.WebResourceError?) {
                    if (request?.isForMainFrame == true) { failed.set(true); done.countDown() }
                }

                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                    if (request?.isForMainFrame == true) { failed.set(true); done.countDown() }
                }

                // the hidden page's renderer crashed or was ended for memory: without this Android ends the whole app
                // (the watcher runs in the background); the check counts as failed and the page is thrown away
                override fun onRenderProcessGone(view: WebView?, detail: android.webkit.RenderProcessGoneDetail?): Boolean {
                    holder.compareAndSet(web, null)
                    main.removeCallbacksAndMessages(web)
                    WebData.destroyWebViewNow(web)
                    failed.set(true)
                    done.countDown()
                    return true
                }

                override fun onPageFinished(view: WebView?, address: String?) {
                    if (view == null || view.progress < 100 || done.count == 0L) return
                    main.removeCallbacksAndMessages(web)
                    main.postAtTime({
                        web.evaluateJavascript("document.documentElement.outerHTML") { value ->
                            html.set(decode(value))
                            done.countDown()
                        }
                    }, web, android.os.SystemClock.uptimeMillis() + SETTLE_MS)
                }
            }
            web.loadUrl(url)
        }
        val finished = done.await(TIMEOUT_S, TimeUnit.SECONDS)
        main.post {
            holder.get()?.let { web ->
                main.removeCallbacksAndMessages(web)
                web.stopLoading()
                WebData.destroyWebViewNow(web)
            }
        }
        if (failed.get()) return Page(error = PageWatchText.ERROR_NETWORK)
        val text = html.get()
        if (!finished || text.isNullOrEmpty()) return Page(error = PageWatchText.ERROR_NETWORK)
        return Page(Jsoup.parse(text, url))
    }

    /** A JavaScript string result as text (it comes quoted and escaped as JSON). */
    private fun decode(value: String?): String? {
        if (value.isNullOrEmpty() || value == "null") return null
        return try {
            org.json.JSONArray("[$value]").getString(0)
        } catch (_: Exception) {
            null
        }
    }
}
