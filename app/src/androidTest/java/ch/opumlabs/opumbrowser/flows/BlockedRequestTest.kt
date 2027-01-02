package ch.opumlabs.opumbrowser.flows

import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import ch.opumlabs.opumbrowser.web.filter.UboFilter
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * What a page sees of a request the Web Filter blocked ([UboFilter.blockedResponse]), in a real WebView: a script fails
 * (pages with an ad-blocker wall look for one that "loaded" but is empty), a frame stays an empty page.
 */
@RunWith(AndroidJUnit4::class)
@LargeTest
class BlockedRequestTest {

    @Test
    fun blockedScriptFailsAndFrameStaysEmpty() {
        val page = """
            <!doctype html><html><body><script>
            var seen = {};
            function note(name, what) { seen[name] = what; if (Object.keys(seen).length == 3) document.title = "script=" + seen.script + " bare=" + seen.bare + " frame=" + seen.frame; }
            </script>
            <script src="https://ads.test/main.js" onload="note('script','load')" onerror="note('script','error')"></script>
            <script src="https://ads.test/tag?id=1" onload="note('bare','load')" onerror="note('bare','error')"></script>
            <iframe src="https://ads.test/frame" onload="note('frame','load')"></iframe>
            </body></html>
        """.trimIndent()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val result = AtomicReference("")
        val frameFailed = AtomicReference(false)
        val done = CountDownLatch(1)
        val holder = AtomicReference<WebView>()
        instrumentation.runOnMainSync {
            val web = WebView(instrumentation.targetContext)
            holder.set(web)
            web.settings.javaScriptEnabled = true
            web.webChromeClient = object : android.webkit.WebChromeClient() {
                override fun onReceivedTitle(view: WebView?, title: String?) {
                    if (title?.startsWith("script=") == true) {
                        result.set(title)
                        done.countDown()
                    }
                }
            }
            web.webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val url = request?.url?.toString() ?: return null
                    return if (url.startsWith("https://ads.test/")) UboFilter.blockedResponse(request, url) else null
                }

                override fun onReceivedHttpError(view: WebView?, request: WebResourceRequest?, errorResponse: WebResourceResponse?) {
                    if (request?.url?.path == "/frame") frameFailed.set(true)
                }
            }
            web.loadDataWithBaseURL("https://news.test/", page, "text/html", "utf-8", null)
        }
        try {
            done.await(20, TimeUnit.SECONDS)
            assertEquals("script=error bare=error frame=load", result.get())
            assertEquals("the frame is no error page", false, frameFailed.get())
        } finally {
            instrumentation.runOnMainSync { holder.get()?.destroy() }
        }
    }
}
