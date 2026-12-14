package ch.opumlabs.opumbrowser.widget

import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import ch.opumlabs.opumbrowser.web.ReadLaterOpen
import ch.opumlabs.opumbrowser.web.TryIt

/**
 * What a widget's button asks of the browser (a screen to open, a saved article). Never seen: it hands over in memory
 * ([TryIt], [ReadLaterOpen]) and closes, so that no other app can ask the browser for the same through an intent.
 */
class WidgetOpenActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val article = intent.getLongExtra(EXTRA_ARTICLE, -1L)
        val action = intent.getIntExtra(EXTRA_ACTION, 0)
        if (article >= 0) ReadLaterOpen.id = article
        // the app lock may come first: the request waits longer than one from inside the app
        else if (action != 0) TryIt.leave(action, WAIT_MS)
        // no address: with an app lock the app itself asks for it as it comes to the front
        startActivity(browser(applicationContext))
        finish()
    }

    companion object {
        private const val EXTRA_ACTION = "EXTRA_ACTION"
        private const val EXTRA_ARTICLE = "EXTRA_ARTICLE"
        private const val WAIT_MS = 120_000L

        private fun intent(context: Context) = Intent(context, WidgetOpenActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

        /** The browser's page. A settings page or list left open above it closes, it would come back instead and nothing would open. */
        fun browser(context: Context): Intent = AppIntents.browserIntent(context)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)

        /** Opens the browser and runs [action] there (a menu action or one of [TryIt]'s; 0: just the browser). */
        fun pending(context: Context, action: Int): PendingIntent = PendingIntent.getActivity(
            context, 0, intent(context).putExtra(EXTRA_ACTION, action).setData(Uri.parse("widget:action/$action")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        /** The tap of the article rows; each adds its [article]. It must be mutable for that. */
        fun articleTemplate(context: Context): PendingIntent = PendingIntent.getActivity(
            context, 0, intent(context).setData(Uri.parse("widget:article")),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )

        fun article(id: Long): Intent = Intent().putExtra(EXTRA_ARTICLE, id)

        /** Opens [address] in the browser, behind the app lock when there is one. */
        fun openAddress(context: Context, address: String?) {
            if (address.isNullOrEmpty()) return
            val browser = browser(context).putExtra("EXTRA_PATH", address)
            if (TtsSettings.appKeypad.value) browser.putExtra("EXTRA_KEYPAD", true)
            if (MainUtil.isLockEnabled()) {
                // the browser asks for the lock itself and then opens the address
                MainApp.from(context)?.skipLockOnce = true
                browser.putExtra("EXTRA_LAUNCH_LOCK", true)
            }
            context.startActivity(browser)
        }
    }
}
