package ch.opumlabs.opumbrowser.web

import android.content.Intent
import android.os.Bundle
import android.webkit.URLUtil
import androidx.activity.ComponentActivity
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.UrlExtract

/**
 * "Download with OPUM Browser" in other apps' share sheets (owner, 2026-12-04: the GitHub app hands release files only to the
 * default browser). A shared link to a file goes straight to the browser's download dialog; a link to a page (no file
 * ending, or .html) opens as a page instead, where the file can be tapped. Shows nothing itself and closes.
 */
class WebDownloadShare : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val shared = if (Intent.ACTION_SEND == intent.action && "text/plain" == intent.type) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val url = UrlExtract.normalizeUrl(null, WebLauncher.sharedLink(shared?.trim()))
        if (url.isNullOrEmpty() || !URLUtil.isNetworkUrl(url)) {
            MainUtil.showToast(applicationContext, ch.opumlabs.opumbrowser.R.string.invalid_url)
            finish()
            return
        }
        val browser = AppIntents.browserIntent(applicationContext)
        if (isFile(url)) {
            // the browser opens the download dialog once it has a page to show it on (takeSharedDownload)
            SharedDownload.pending = url
            browser.putExtra(SharedDownload.EXTRA, true)
        } else {
            browser.putExtra("EXTRA_PATH", url)
        }
        WebLauncher.launchBrowser(this, browser, false)
        finish()
    }

    companion object {
        /** The link's last part has a file ending that is not a web page's (an ending without letters, as in `v1.0`, is a version, not a file type). */
        internal fun isFile(url: String): Boolean {
            val path = try { java.net.URI(url).rawPath } catch (_: Exception) { null } ?: return false
            val name = path.substringAfterLast('/')
            val dot = name.lastIndexOf('.')
            if (dot <= 0 || dot == name.length - 1) return false
            val ending = name.substring(dot + 1).lowercase()
            return ending.any { it.isLetter() } && ending !in PAGE_ENDINGS
        }

        private val PAGE_ENDINGS = setOf("html", "htm", "xhtml", "shtml")
    }
}

/** A shared link waiting for the browser's download dialog ([WebDownloadShare]). Main thread. */
internal object SharedDownload {
    const val EXTRA = "EXTRA_SHARED_DOWNLOAD"
    var pending: String? = null
}

/** Opens the download dialog for a link shared with "Download with OPUM Browser", once the browser has a page to show it on. */
fun WebViewActivity.takeSharedDownload(tries: Int = 0) {
    val url = SharedDownload.pending ?: return
    val handler = mainHandler ?: return
    if (currentPage == null || isClosing || !hasWindowFocus()) {
        // the browser is still starting (about six seconds at most)
        if (tries < 30) handler.postDelayed({ takeSharedDownload(tries + 1) }, 200L) else SharedDownload.pending = null
        return
    }
    SharedDownload.pending = null
    startUrlDownload(url, null, null, 0)
}
