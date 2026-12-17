package ch.opumlabs.opumbrowser.ui.lock

import ch.opumlabs.opumbrowser.lock.LockSecret
import ch.opumlabs.opumbrowser.main.Extras
import android.content.Intent
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.content.pm.ActivityInfo
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.dialog.DialogLockReset
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.pref.PrefSecret
import ch.opumlabs.opumbrowser.pref.PrefSync
import ch.opumlabs.opumbrowser.ui.OpumComposeActivity
import ch.opumlabs.opumbrowser.widget.WidgetSearchActivity
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.AppIntents

/**
 * Shared behaviour of the lock screens (password, PIN, pattern). They are started with these extras:
 * `EXTRA_PASS` which lock (0 secret mode / app, 1, 2, 3 the other locks) and `EXTRA_TYPE` what to do (the purposes in
 * the companion object). A verified unlock closes with RESULT_OK or opens the
 * browser; leaving the screen (stop, not pause) closes it again (so it never stays in the background unlocked).
 */
abstract class LockComposeActivity : OpumComposeActivity() {

    /** Which stored lock this screen is about (`EXTRA_PASS`). */
    protected var pass = 0
    /** What it is for (`EXTRA_TYPE`, one of the purposes below). */
    protected var type = UNLOCK_OPEN
    protected var path: String? = null
    protected var voice = false
    private var resetDialog: DialogLockReset? = null
    /** Bumped when the activity gets a new intent, so the screens restart their input state. */
    protected var generation by mutableIntStateOf(0)
        private set

    protected val isSetting get() = type == SET_CODE

    override fun onCreate(savedInstanceState: Bundle?) {
        readIntent(intent)
        applyOrientation()
        super.onCreate(savedInstanceState)
        if (type == VERIFY_FULL_SCREEN) hideSystemBars()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntent(intent)
        generation++
    }

    // Closed when it leaves the screen (Home, recents, screen off, another full screen), not on a mere pause: a
    // see-through window of another app pauses it without hiding the app, and the lock must still be there after it.
    override fun onStop() {
        super.onStop()
        resetDialog?.dismiss()
        resetDialog = null
        finish()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && type == VERIFY_FULL_SCREEN) hideSystemBars()
    }

    private fun readIntent(intent: Intent?) {
        if (intent == null) return
        pass = intent.getIntExtra("EXTRA_PASS", 0)
        type = intent.getIntExtra(Extras.KIND, UNLOCK_OPEN)
        path = if (type == UNLOCK_OPEN) intent.getStringExtra("EXTRA_PATH") else null
        voice = type == VOICE_WIDGET && intent.getBooleanExtra("EXTRA_VOICE", false)
    }

    /**
     * Same rule as the browser: phones follow the app's rotation setting, tablets, foldables and split screen are free.
     * (Until 2026-11-30 it was the other way round: phones were always held upright and tablets followed the setting.)
     */
    private fun applyOrientation() {
        requestedOrientation = if (isInMultiWindowMode || ScreenUtil.isLargeDevice(this)) {
            ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        } else {
            when (MainSettings.appRotation.value) {
                1 -> ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                2 -> ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
                else -> ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
            }
        }
    }

    private fun hideSystemBars() {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    /** The stored secret of this screen's lock: a hash ([LockSecret]), or as typed from before 2026-12-17. */
    private fun storedSecret(): String? = when (pass) {
        1 -> SecretSettings.passLockCode.value
        2 -> SecretSettings.linkLockCode.value
        3 -> SecretSettings.touchLockCode.value
        else -> SecretSettings.lockCode.value
    }

    /**
     * [input] is this lock's secret. A secret still stored as typed (set before 2026-12-17) is stored as a hash
     * once it was entered right, so it leaves the settings file at the first unlock.
     */
    protected fun secretMatches(input: String?): Boolean {
        val stored = storedSecret()
        if (!LockSecret.matches(input, stored)) return false
        if (!LockSecret.isHashed(stored)) writeCode(LockSecret.stored(input))
        return true
    }

    /** Writes this lock's stored secret (with its kind, already set) to the settings file. */
    private fun writeCode(code: String) {
        when (pass) {
            1 -> { SecretSettings.editLocal { set(SecretSettings.passLockCode, code) }; PrefSecret.savePassLock(applicationContext) }
            2 -> { SecretSettings.editLocal { set(SecretSettings.linkLockCode, code) }; PrefSecret.saveLinkLock(applicationContext) }
            3 -> { SecretSettings.editLocal { set(SecretSettings.touchLockCode, code) }; PrefSecret.saveTouchLock(applicationContext) }
            else -> { SecretSettings.editLocal { set(SecretSettings.lockCode, code) }; PrefSecret.saveLock(applicationContext) }
        }
    }

    /** Stores a new secret of [kind] (1 pattern, 2 PIN, 3 password) for this lock, as a hash, and closes with RESULT_OK. */
    protected fun storeSecret(lockKind: Int, secret: String?) {
        when (pass) {
            1 -> SecretSettings.editLocal { set(SecretSettings.passLockType, lockKind) }
            2 -> SecretSettings.editLocal { set(SecretSettings.linkLockType, lockKind) }
            3 -> SecretSettings.editLocal { set(SecretSettings.touchLockType, lockKind) }
            else -> SecretSettings.editLocal { set(SecretSettings.lockType, lockKind) }
        }
        writeCode(LockSecret.stored(secret))
        setResult(RESULT_OK)
        finish()
    }

    /** The unlock succeeded: open the voice-search widget, report back, or open the browser. */
    protected fun unlocked() {
        if (type == UNLOCK_OPEN) ch.opumlabs.opumbrowser.web.LockedSpaceGuard.passed()
        if (type == VOICE_WIDGET) {
            openVoiceSearch()
        } else if (path.isNullOrEmpty()) {
            setResult(RESULT_OK)
            finish()
        } else {
            startActivity(AppIntents.browserIntent(applicationContext).putExtra("EXTRA_PATH", path))
        }
    }

    private fun openVoiceSearch() {
        finishAffinity()
        startActivity(
            Intent(applicationContext, WidgetSearchActivity::class.java)
                .putExtra("EXTRA_LOCK", true)
                .putExtra("EXTRA_VOICE", voice)
        )
    }

    /** Text of the secondary button under the input (null in the "set a new secret" flow, which has its own buttons). */
    @Composable
    protected fun secondaryLabel(): String? = secondaryText()

    /** [secondaryLabel] outside Compose (the fingerprint prompt's button). */
    protected fun secondaryText(): String? = when {
        type == SET_CODE -> null
        type == VERIFY -> getString(R.string.secret_reset)
        type == VERIFY_FULL_SCREEN -> getString(R.string.cancel)
        opensMain() -> getString(R.string.space_open_main)
        else -> getString(R.string.secret_reset)
    }

    /**
     * The lock asks only because a locked workspace is in use: it can be left closed and the browser opened in Main.
     * (With the whole app locked Main is locked too, so there the button is the reset.)
     */
    private fun opensMain(): Boolean = SecretSettings.lockSecret.value && ch.opumlabs.opumbrowser.pref.store.Workspaces.currentLocked()

    protected fun onSecondary() {
        when {
            type == VERIFY_FULL_SCREEN -> finish()
            type == VERIFY -> showReset()
            opensMain() -> {
                // the locked workspace stays closed: the browser opens Main
                val tab = ch.opumlabs.opumbrowser.pref.store.Workspaces.switchTo(applicationContext, ch.opumlabs.opumbrowser.pref.store.Workspaces.MAIN, SyncSettings.normalIndex.value)
                SyncSettings.editLocal { set(SyncSettings.normalIndex, tab) }
                PrefSync.saveNormalIndex(applicationContext)
                if (type == VOICE_WIDGET) openVoiceSearch() else AppIntents.restartTask(this, path, false)
            }
            else -> showReset()
        }
    }

    /** The reset dialog was closed without resetting. */
    protected open fun onResetCancelled() {}

    protected fun showReset() {
        if (resetDialog != null) return
        var applied = false
        val dialog = DialogLockReset(this, pass, object : DialogApplyListener {
            override fun onApply() {
                applied = true
                val leftSpace = resetDialog?.leftSpace == true
                resetDialog?.dismiss()
                resetDialog = null
                when {
                    type == VOICE_WIDGET -> openVoiceSearch()
                    // the locked workspace in use was cleared: the browser starts again in Main
                    leftSpace -> AppIntents.restartTask(this@LockComposeActivity, path, false)
                    type != UNLOCK_OPEN -> {
                        setResult(RESULT_OK, Intent().putExtra("EXTRA_LOAD", true))
                        finish()
                    }
                    else -> {
                        finishAffinity()
                        val intent = AppIntents.browserIntent(applicationContext)
                        if (!path.isNullOrEmpty()) intent.putExtra("EXTRA_PATH", path)
                        startActivity(intent)
                    }
                }
            }
        })
        resetDialog = dialog
        dialog.setOnDismissListener {
            resetDialog = null
            if (!applied) onResetCancelled()
        }
    }

    /** Back: the app lock only goes to the background (never back into the locked app); other uses just close. */
    @Composable
    protected fun LockBack() {
        BackHandler { if (type == UNLOCK_OPEN) moveTaskToBack(true) else finish() }
    }

    companion object {
        /** Unlock, then open the browser at `EXTRA_PATH`. */
        const val UNLOCK_OPEN = 0
        /** Set a new code for the lock. */
        const val SET_CODE = 1
        /** Check the code before a settings screen (offers a reset). */
        const val VERIFY = 2
        /** The same, full screen and with a cancel button. */
        const val VERIFY_FULL_SCREEN = 3
        /** Unlock for the voice-search widget (`EXTRA_VOICE`). */
        const val VOICE_WIDGET = 4
    }
}

/** The big lock symbol, a message line and then [content], centred like the old screens. */
@Composable
fun LockLayout(message: String?, content: @Composable () -> Unit) {
    androidx.compose.material3.Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
    Column(
        Modifier.fillMaxSize().systemBarsPadding().imePadding().padding(horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Icon(
            painterResource(if (AppState.darkUi) R.drawable.outline_lock_dark_84 else R.drawable.outline_lock_black_84),
            contentDescription = null,
            tint = androidx.compose.ui.graphics.Color.Unspecified,
        )
        Text(
            message ?: " ",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(vertical = 16.dp),
        )
        content()
    }
    }
}

@Composable
fun LockSecondaryButton(label: String?, onClick: () -> Unit) {
    if (label != null) TextButton(onClick = onClick) { Text(label) }
}
