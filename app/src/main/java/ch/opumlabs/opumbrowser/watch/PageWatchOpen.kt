package ch.opumlabs.opumbrowser.watch

import android.os.Bundle
import androidx.activity.ComponentActivity
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.web.RendererRecovery
import ch.opumlabs.opumbrowser.web.WebLauncher
import ch.opumlabs.opumbrowser.web.WorkspaceSwitch

/**
 * A tap on a "page changed" notification: the change counts as looked at, and the page opens in the browser, in the
 * workspace it is watched in (2026-12-04). With the browser open, the browser switches the space ([WorkspaceSwitch]);
 * without it, the space is made the one in use before the browser starts. From incognito, or when that space is locked
 * and the browser is not open, the page opens in the space in use.
 */
class PageWatchOpen : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val id = intent.getLongExtra(EXTRA_ID, -1L)
        val url = intent.getStringExtra("EXTRA_PATH")
        val space = intent.getIntExtra(WorkspaceSwitch.EXTRA_SPACE, -1)
        val app = applicationContext
        if (id >= 0) Background.run(app) { PageWatch.seen(app, id) }
        if (!url.isNullOrEmpty()) {
            val browser = AppIntents.browserIntent(app)
            browser.putExtra("EXTRA_PATH", url)
            if (WorkspaceSwitch.otherSpace(space)) {
                if (RendererRecovery.liveBrowser() != null) {
                    browser.putExtra(WorkspaceSwitch.EXTRA_SPACE, space)
                } else {
                    WorkspaceSwitch.switchBeforeStart(app, space)
                }
            }
            WebLauncher.launchBrowser(this, browser, false)
        }
        finish()
    }

    companion object {
        const val EXTRA_ID = "EXTRA_WATCH_ID"
    }
}
