package ch.opumlabs.opumbrowser.web

import android.content.Intent
import android.os.Bundle
import android.webkit.URLUtil
import androidx.activity.ComponentActivity
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.UrlExtract
import ch.opumlabs.opumbrowser.readlater.ReadLaterFetch

/**
 * "Read later with OPUM Browser" in other apps' share sheets: the shared link goes on the read-later list (its article is
 * fetched in the background) without opening the browser. Shows a toast and closes.
 */
class ReadLaterShare : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val shared = if (Intent.ACTION_SEND == intent.action && "text/plain" == intent.type) intent.getStringExtra(Intent.EXTRA_TEXT) else null
        val url = UrlExtract.normalizeUrl(null, WebLauncher.sharedLink(shared?.trim()))
        if (url.isNullOrEmpty() || !URLUtil.isNetworkUrl(url)) {
            MainUtil.showToast(applicationContext, R.string.invalid_url)
        } else {
            // the subject is the page's title in most apps' shares
            val title = intent.getStringExtra(Intent.EXTRA_SUBJECT)?.trim()?.takeIf { it.isNotEmpty() && it != url }
            ReadLaterFetch.save(applicationContext, url, title)
            MainUtil.showToast(applicationContext, R.string.read_later_saved)
        }
        finish()
    }
}
