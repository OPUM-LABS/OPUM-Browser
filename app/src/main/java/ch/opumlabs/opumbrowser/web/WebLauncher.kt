package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.UrlExtract
import android.os.Bundle
import androidx.activity.ComponentActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import android.content.Intent
import ch.opumlabs.opumbrowser.main.AppIntents

/**
 * Entry for web links and searches from other apps (`VIEW` of http / https, `WEB_SEARCH`, `SEND` of text): works out the
 * address and hands it to the browser, then closes. It shows nothing, so it is a plain activity with a transparent
 * theme rather than part of the old screen hierarchy. The class name stays because it is the default-browser entry and
 * is referenced by the system.
 */
class WebLauncher : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val inApp = intent.getBooleanExtra("EXTRA_IN_APP", false)
        try {
            when (intent.action) {
                Intent.ACTION_WEB_SEARCH -> {
                    open(UrlExtract.searchUrlFor(intent.getStringExtra("query")) ?: WebViewActivity.homePageUrl(), false, inApp)
                }
                Intent.ACTION_SEND -> {
                    val shared = if ("text/plain" == intent.type) intent.getStringExtra(Intent.EXTRA_TEXT) else null
                    open(UrlExtract.normalizeUrl(null, sharedLink(shared)), false, inApp)
                }
                else -> {
                    val data = intent.data
                    open(data?.toString() ?: WebViewActivity.homePageUrl(), true, inApp)
                }
            }
        } catch (_: Exception) {
            open(WebViewActivity.homePageUrl(), true, false)
        }
    }

    private fun open(address: String?, external: Boolean, inApp: Boolean) {
        val browser = AppIntents.browserIntent(applicationContext)
        // a javascript: address or a private file from another app is not opened (2026-12-10)
        browser.putExtra("EXTRA_PATH", address?.takeIf { !ch.opumlabs.opumbrowser.main.UrlUtil.refusedFromOutside(this, it) } ?: WebViewActivity.homePageUrl())
        if (external) browser.putExtra("EXTRA_EXT", true)
        launchBrowser(this, browser, inApp)
        finish()
    }

    companion object {
        /** The web address inside shared text (up to the next space or line break), or the whole text when there is none. */
        internal fun sharedLink(input: String?): String? {
            if (input == null || input.length < 8) return input
            val https = input.indexOf("https://")
            val http = input.indexOf("http://")
            val start = when {
                https != -1 && http != -1 -> minOf(https, http)
                https != -1 -> https
                else -> http
            }
            if (start == -1) return input
            return input.substring(start).takeWhile { !it.isWhitespace() }
        }

        /** Starts the browser with [browser] from another app (the app lock is asked for once, as for any outside start). */
        internal fun launchBrowser(from: ComponentActivity, browser: Intent, inApp: Boolean) {
            val context = from.applicationContext
            if (!inApp && MainUtil.isLockEnabled()) {
                MainApp.from(context)?.skipLockOnce = true
                browser.putExtra("EXTRA_LAUNCH_LOCK", true)
            }
            browser.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
            from.startActivity(browser)
        }
    }
}
