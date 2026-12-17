package ch.opumlabs.opumbrowser.ui.settings

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity

/**
 * The settings pages behind a lock ask for it themselves, however they were opened (2026-12-17: Settings › Buttons and
 * the app-lock rows on other pages opened them without it). One unlock counts for a minute and is renewed while the
 * pages are used, so going from the Password page to its list, or opening a page right after the start page asked,
 * does not ask twice.
 */
object SettingsLock {
    enum class Kind {
        /** The Security page: the app lock, when it locks only the locked workspaces (else it asked at the start). */
        SECURITY,
        /** Passwords, their list and the saved addresses: the password lock. */
        PASSWORDS,
    }

    private const val GRACE = 60_000L
    private val passedAt = LongArray(Kind.entries.size) { Long.MIN_VALUE / 2 }

    /** The lock type [kind] asks for, 0 for none. */
    fun type(kind: Kind): Int = when (kind) {
        Kind.SECURITY -> SecretSettings.lockType.value.takeIf { it != 0 && SecretSettings.lockSecret.value } ?: 0
        Kind.PASSWORDS -> SecretSettings.guardType(1)
    }

    /** True when [kind] needs no lock now: none is set, or it was given within the last minute (which renews it). */
    fun isOpen(kind: Kind): Boolean {
        if (type(kind) == 0) return true
        val now = SystemClock.elapsedRealtime()
        if (now - passedAt[kind.ordinal] >= GRACE) return false
        passedAt[kind.ordinal] = now
        return true
    }

    /** The lock was given for [kind]. */
    fun passed(kind: Kind) {
        passedAt[kind.ordinal] = SystemClock.elapsedRealtime()
    }

    /** The lock screen asking for [kind]'s lock. */
    fun intent(context: Context, kind: Kind): Intent {
        val lock = AppIntents.lockIntent(context, type(kind))
        if (kind == Kind.PASSWORDS) lock.putExtra("EXTRA_PASS", SecretSettings.guardPass(1))
        return lock.putExtra(Extras.KIND, LockComposeActivity.VERIFY)
    }
}

/**
 * Asks for [kind]'s lock when the page opens; false (and nothing to show) until it was given. Cancelling the lock closes
 * [activity].
 */
@Composable
fun settingsLockGate(kind: SettingsLock.Kind, activity: Activity): Boolean {
    var open by remember { mutableStateOf(SettingsLock.isOpen(kind)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == Activity.RESULT_OK) {
            SettingsLock.passed(kind)
            open = true
        } else {
            activity.finish()
        }
    }
    LaunchedEffect(Unit) { if (!open) launcher.launch(SettingsLock.intent(activity, kind)) }
    return open
}
