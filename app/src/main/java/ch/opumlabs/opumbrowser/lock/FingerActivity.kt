package ch.opumlabs.opumbrowser.lock

import android.content.Context
import android.hardware.biometrics.BiometricManager
import android.hardware.biometrics.BiometricPrompt
import android.os.Bundle
import android.os.CancellationSignal
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.ui.lock.LockLayout
import ch.opumlabs.opumbrowser.ui.lock.LockSecondaryButton
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Fingerprint lock. The system biometric prompt opens on its own. A recognised fingerprint (or face) unlocks like a
 * correct password. The intent contract and shared behaviour are in [LockComposeActivity].
 *
 * Unlocking also accepts the phone's own screen lock (PIN, pattern or password; 2026-11-28): without it, a phone with
 * no fingerprint set up (a restored backup on a new phone, fingerprints removed in Android) could only be opened by
 * resetting the lock, which deletes data. It weakens nothing: whoever knows the screen lock can add a fingerprint.
 * Android's prompt then has no button of its own, so when it is closed the screen shows buttons to try again and the
 * secondary action of the other lock screens (reset password / open Main / cancel). Setting up the lock asks for a
 * fingerprint only, with that action as the prompt's button; there any other end of the prompt leaves the screen.
 */
class FingerActivity : LockComposeActivity() {

    private var cancel: CancellationSignal? = null
    private var hasFocus = false
    private var leaveWhenFocused = false
    private var paused = false

    /** Unlocking (not setting up the lock): the screen lock may stand in for a fingerprint. */
    private val verifying get() = !isSetting

    private val authenticators get() =
        if (verifying) BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
        else BiometricManager.Authenticators.BIOMETRIC_WEAK

    private val available get() = canAuthenticate(applicationContext, authenticators)

    /** The prompt was closed while unlocking: the screen shows its buttons. */
    private var promptClosed by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (available) startPrompt()
    }

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        leaveWhenFocused = false
    }

    override fun onResume() {
        super.onResume()
        paused = false
        // back from the background: the prompt (Android closed it) opens again, unless the buttons are showing
        if (cancel == null && !promptClosed && available) startPrompt()
    }

    override fun onPause() {
        paused = true
        cancel?.cancel()
        cancel = null
        super.onPause()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        this.hasFocus = hasFocus
        if (leaveWhenFocused && hasFocus) leave()
        leaveWhenFocused = false
    }

    override fun onResetCancelled() = leave()

    /** Leaves the lock screen without unlocking: the app lock goes to the background, other uses close. */
    private fun leave() {
        if (!available) return
        if (type == 0) moveTaskToBack(true) else finish()
    }

    private fun startPrompt() {
        if (cancel != null) return
        try {
            val signal = CancellationSignal()
            cancel = signal
            leaveWhenFocused = false
            promptClosed = false
            val builder = BiometricPrompt.Builder(this)
                .setTitle(getString(R.string.finger_print))
                .setAllowedAuthenticators(authenticators)
            // a prompt that also takes the screen lock may not have a button of its own (Android's rule)
            if (!verifying) builder.setNegativeButton(secondaryText() ?: getString(R.string.cancel), mainExecutor) { _, _ -> onSecondary() }
            builder.build()
                .authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        cancel = null
                        if (paused || errorCode == NEGATIVE_BUTTON) return
                        if (verifying) {
                            // closed or locked out: the buttons (try again, reset password ...) instead of leaving
                            if (errorCode != USER_CANCELED && !errString.isNullOrEmpty()) FileNames.showToastText(this@FingerActivity, errString)
                            promptClosed = true
                            return
                        }
                        if (errString.isNullOrEmpty()) MainUtil.showToast(this@FingerActivity, R.string.cancelled)
                        else FileNames.showToastText(this@FingerActivity, errString)
                        leaveWhenFocused = true
                        if (hasFocus) leave()
                    }

                    override fun onAuthenticationFailed() {
                        // a finger that is not recognised: the prompt stays open for another try when unlocking
                        if (verifying) return
                        leaveWhenFocused = true
                        if (hasFocus) leave()
                    }

                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        cancel = null
                        leaveWhenFocused = false
                        unlocked()
                    }
                })
        } catch (_: Exception) {
            cancel = null
        }
    }

    @Composable
    override fun Content() {
        LockBack()
        androidx.compose.runtime.key(generation) {
            val ready = available
            Surface(
                Modifier.fillMaxSize().clickable { leave() },
                color = MaterialTheme.colorScheme.background,
            ) {
                // with a working fingerprint sensor (or screen lock) only the system prompt is shown; buttons when it
                // cannot open or was closed while unlocking
                val buttons = !ready || promptClosed
                if (buttons || type == 0) {
                    LockLayout(null) {
                        if (buttons) {
                            Button(onClick = {
                                if (cancel == null) startPrompt()
                                if (cancel == null) MainUtil.canUseBiometric(applicationContext, true)
                            }) { Text(stringResource(R.string.finger_print)) }
                            LockSecondaryButton(secondaryLabel()) { onSecondary() }
                        }
                    }
                }
            }
        }
    }

    companion object {
        /** `BiometricPrompt.BIOMETRIC_ERROR_NEGATIVE_BUTTON` of the biometric library. */
        private const val NEGATIVE_BUTTON = 13

        /** `BiometricPrompt.BIOMETRIC_ERROR_USER_CANCELED`. */
        private const val USER_CANCELED = 10

        private fun canAuthenticate(context: Context, authenticators: Int): Boolean = try {
            context.getSystemService(BiometricManager::class.java)?.canAuthenticate(authenticators) == BiometricManager.BIOMETRIC_SUCCESS
        } catch (_: Exception) {
            false
        }

        /** A fingerprint lock can be opened on this phone: a fingerprint or face is set up, or a screen lock. */
        @JvmStatic
        fun canUnlock(context: Context): Boolean = canAuthenticate(
            context, BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL,
        )

        /** The phone can read fingerprints (or faces), but none is set up yet. */
        @JvmStatic
        fun noneSetUp(context: Context): Boolean = try {
            context.getSystemService(BiometricManager::class.java)
                ?.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
        } catch (_: Exception) {
            false
        }

        /** Android's screen for setting up a fingerprint (or face). */
        @JvmStatic
        fun enrollIntent(): android.content.Intent =
            android.content.Intent(android.provider.Settings.ACTION_BIOMETRIC_ENROLL)
                .putExtra(android.provider.Settings.EXTRA_BIOMETRIC_AUTHENTICATORS_ALLOWED, BiometricManager.Authenticators.BIOMETRIC_WEAK)

        /** The settings that keep the type of the app lock and of the locks of their own (4 = fingerprint). */
        val LOCK_TYPE_KEYS = arrayOf("mLockType2", "mPassLockType2", "mLinkLockType", "mTouchLockType")

        /** Any of the locks uses a fingerprint. */
        @JvmStatic
        fun anyFingerLock(): Boolean = with(ch.opumlabs.opumbrowser.pref.store.SecretSettings) {
            listOf(lockType, passLockType, linkLockType, touchLockType).any { it.value == 4 }
        }
    }
}
