package ch.opumlabs.opumbrowser.ui.settings

import android.app.Activity
import android.content.Intent
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity

/**
 * Opens settings pages from a page that lists them (the settings start page, Discover): asks for the app lock before
 * the protected ones, and collects what the pages report for the browser ([result]). Create it while the activity is
 * constructed: it registers for activity results.
 */
class PageOpener(private val activity: ComponentActivity) {
    /** The web page the user came from, handed on to the pages that use it. */
    var path: String? = null
    /** A page was left for the browser (something to try, the workspace in use deleted): the one that opened it should close too. */
    var onLeave: () -> Unit = {}

    private class Target(val page: Int, val fromSearch: Boolean, val option: Int, val focus: String?)

    private var waiting: Target? = null
    private var lastWasClean = false
    private var preload = false
    private var filter = false
    private var status = false

    private val lockLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val target = waiting
        waiting = null
        if (result.resultCode == Activity.RESULT_OK && target != null) {
            // the page asks too (it can be opened from elsewhere): tell it the lock was just given
            SettingsLock.passed(if (target.page == SettingsPage.SECURITY) SettingsLock.Kind.SECURITY else SettingsLock.Kind.PASSWORDS)
            openUnlocked(target)
        }
    }

    private val pageLauncher = activity.registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
        val data = result.data
        when {
            data != null && data.hasExtra(EXTRA_LEAVE) -> {
                // what the pages Discover opened reported
                if (data.getBooleanExtra("EXTRA_PRELOAD", false)) preload = true
                if (data.getBooleanExtra("EXTRA_FILTER", false)) filter = true
                if (data.getBooleanExtra("EXTRA_STATUS", false)) status = true
                if (data.getBooleanExtra(EXTRA_LEAVE, false)) onLeave()
            }
            // the web filter page reports that filters changed; the other result-bearing pages only report "changed"
            data != null && data.hasExtra("EXTRA_FILTER") -> {
                preload = true
                if (!filter) filter = data.getBooleanExtra("EXTRA_FILTER", true)
            }
            data != null && lastWasClean -> {
                preload = true
                filter = true
            }
            else -> status = true
        }
    }

    /** What the browser has to do because of the pages opened here, or null for nothing. */
    fun result(): Intent? {
        if (!preload && !status) return null
        val result = Intent()
        if (preload) {
            result.putExtra("EXTRA_PRELOAD", true)
            result.putExtra("EXTRA_FILTER", filter)
        }
        if (status) result.putExtra("EXTRA_STATUS", true)
        return result
    }

    /** Opens [page], going through the app lock first for the protected pages; [focus] is the title of the row to show. */
    fun open(page: Int, fromSearch: Boolean = false, option: Int = 0, focus: String? = null) {
        val target = Target(page, fromSearch, option, focus)
        when (page) {
            SettingsPage.SECURITY -> {
                // only locked workspaces: the lock settings themselves ask (the whole-app lock already asked at start)
                val lockType = SecretSettings.lockType.value
                if (lockType == 0 || !SecretSettings.lockSecret.value) openUnlocked(target) else lock(lockType, target, password = false)
            }
            // saved addresses sit behind the same lock as the passwords
            SettingsPage.PASSWORD, SettingsPage.ADDRESSES -> {
                val lockType = SecretSettings.guardType(1)
                if (lockType == 0) openUnlocked(target) else lock(lockType, target, password = true)
            }
            else -> openUnlocked(target)
        }
    }

    private fun lock(lockType: Int, target: Target, password: Boolean) {
        val lock = AppIntents.lockIntent(activity, lockType)
        if (password) lock.putExtra("EXTRA_PASS", SecretSettings.guardPass(1))
        lock.putExtra(Extras.KIND, LockComposeActivity.VERIFY)
        waiting = target
        lockLauncher.launch(lock)
    }

    private fun openUnlocked(target: Target) {
        val intent = settingsPageIntent(activity, target.page, target.fromSearch, target.option, path, target.focus) ?: return
        lastWasClean = target.page == SettingsPage.CLEAN
        when (target.page) {
            SettingsPage.CLEAN, SettingsPage.SECRET, SettingsPage.PRIVACY, SettingsPage.DISCOVER, SettingsPage.WORKSPACES -> pageLauncher.launch(intent)
            else -> activity.startActivity(intent)
        }
    }

    companion object {
        /** In the result of Discover and Workspaces: true when the user goes to the browser. */
        const val EXTRA_LEAVE = "EXTRA_LEAVE"
    }
}
