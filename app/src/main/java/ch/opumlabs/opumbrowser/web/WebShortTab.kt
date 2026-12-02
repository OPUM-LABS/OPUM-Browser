package ch.opumlabs.opumbrowser.web

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppActions
import android.os.Bundle
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import androidx.activity.ComponentActivity
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.WebData

/**
 * The launcher shortcuts "new tab" and "secret tab" (`ACTION_TAB_NORMAL` / `ACTION_TAB_SECRET`): switches the secret mode
 * when needed and opens a new tab in the browser. Invisible; the class name stays because `shortcuts.xml` targets it.
 */
class WebShortTab : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        MainApp.loadSettingsOnce(applicationContext, resources)
        val secret = AppActions.TAB_SECRET == intent.action
        if (SyncSettings.secretMode.value == secret) {
            WebShortcut.openShortcut(this, NEW_TAB, false)
            return
        }
        SyncSettings.editLocal { set(SyncSettings.secretMode, secret) }
        val context = applicationContext
        Background.run(context) {
            PrefSync.saveNormalIndex(context)
            if (MainConst.isApi28) {
                runOnUiThread { AppIntents.restartTask(this, NEW_TAB, false) }
                return@run
            }
            if (!SyncSettings.secretMode.value) WebData.clearAppData(context)
            runOnUiThread { WebShortcut.openShortcut(this, NEW_TAB, false) }
        }
    }

    private companion object {
        const val NEW_TAB = "short_new_tab"
    }
}
