package ch.opumlabs.opumbrowser.web

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.view.ViewGroup
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.ui.lock.LockComposeActivity
import ch.opumlabs.opumbrowser.ui.state.AppState

/**
 * Nothing of a locked workspace shows once it was left (owner 2026-12-10): when the browser goes to the background, or
 * SSH mode is opened from it, the browser screen gets a plain cover, and coming back asks for the lock before the cover
 * goes (the app's lock on start for the background; the same lock screen when coming back from SSH mode). The task
 * switcher shows no picture of the browser while a locked workspace is in use (Android 13 and later).
 */
object LockedSpaceGuard {
    /** The lock screen was opened for the locked workspace in use and has not been passed yet. */
    @Volatile var asking = false

    /** SSH mode was opened from a locked workspace: coming back asks again. */
    @Volatile private var leftForSsh = false

    private const val COVER_TAG = "OpumLockedSpaceCover"

    /** A locked workspace is in use and the lock would ask for it. */
    fun guarded(): Boolean = SecretSettings.lockType.value != 0 && MainUtil.isLockEnabled() && Workspaces.currentLocked()

    /** SSH mode is being opened from the browser. */
    fun onOpenSsh() {
        if (guarded()) leftForSsh = true
    }

    /** The lock screen for the workspace in use (the one the app shows on start: Open Main, or the lock reset). */
    fun ask(context: Context) {
        asking = true
        val intent = AppIntents.lockIntent(context.applicationContext, SecretSettings.lockType.value)
        intent.putExtra(Extras.KIND, LockComposeActivity.UNLOCK_OPEN)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(intent)
    }

    /** The lock was passed. */
    fun passed() { asking = false }

    /** The browser screen left the front: covered while a locked workspace is in use. */
    fun onStop(wa: WebViewActivity) {
        if (guarded()) cover(wa, true)
    }

    /**
     * The browser screen is in front again. [stayInSpace]: no other workspace was picked in SSH mode (one that was
     * picked is opened with its own lock, the cover staying until then).
     */
    fun onResume(wa: WebViewActivity, stayInSpace: Boolean) {
        if (Build.VERSION.SDK_INT >= 33) wa.setRecentsScreenshotEnabled(!guarded())
        if (leftForSsh) {
            leftForSsh = false
            if (guarded()) {
                cover(wa, true)
                if (stayInSpace) ask(wa)
                return
            }
        }
        // still covered while the screen is on its way to another workspace (that one was unlocked, not this one)
        if (!(asking && guarded()) && !WorkspaceSwitch.isLeaving(wa)) cover(wa, false)
    }

    /** Opening another workspace was cancelled at its lock: the covered one in use asks for its own lock. */
    fun onSwitchCancelled(wa: WebViewActivity) {
        if (covered(wa) && guarded()) ask(wa) else cover(wa, false)
    }

    private fun covered(wa: WebViewActivity): Boolean =
        (wa.window?.decorView as? ViewGroup)?.findViewWithTag<View>(COVER_TAG) != null

    private fun cover(wa: WebViewActivity, on: Boolean) {
        val decor = wa.window?.decorView as? ViewGroup ?: return
        val shown = decor.findViewWithTag<View>(COVER_TAG)
        if (on && shown == null) {
            val view = View(wa)
            view.tag = COVER_TAG
            view.setBackgroundColor(if (AppState.darkUi) 0xFF121212.toInt() else 0xFFFFFFFF.toInt())
            // takes the touches too, so nothing under it can be used
            view.isClickable = true
            view.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
            decor.addView(view, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        } else if (!on && shown != null) {
            decor.removeView(shown)
        }
    }
}
