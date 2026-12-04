package ch.opumlabs.opumbrowser.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.WebLauncher

/** A tap on a "page changed" notification: the change counts as looked at, and the page opens in the browser. */
class PageWatchOpen : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val url = intent.getStringExtra("EXTRA_PATH")
        val app = applicationContext
        if (id >= 0) Background.run(app) { PageWatch.seen(app, id) }
        if (!url.isNullOrEmpty()) {
            val browser = AppIntents.browserIntent(app)
            browser.putExtra("EXTRA_PATH", url)
            WebLauncher.launchBrowser(this, browser, false)
        }
        finish()
    }

    companion object {
        const val EXTRA_ID = "EXTRA_WATCH_ID"
    }
}
