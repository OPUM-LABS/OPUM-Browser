package ch.opumlabs.opumbrowser.ui.viewer

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.core.content.ContextCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings

/**
 * Background playback while the app lock is in use (a locked workspace, or the whole app locked), 2026-11-29.
 *
 * Leaving the app normally means the lock asks again on return. While a video or a page plays on in the background,
 * the workspace stays open instead: coming back (the media notification, the app icon) needs no unlocking. Turning the
 * screen off counts as locking: the lock asks again on return, and unless "Keep playing with the screen off" is on
 * ([ZoneSettings.backPlayScreenOff]) the playback stops there, so its notification goes with it.
 *
 * One playback at a time: the video player ([VideoPlayerActivity]) and a page playing on in the browser each [begin]
 * with themselves as owner and [end] when they come back or stop.
 */
object BackPlayGuard {

    private var owner: Any? = null
    private var stop: (() -> Unit)? = null
    private var receiver: BroadcastReceiver? = null

    /** Whether background playback now needs the guard: the lock would ask on return. */
    fun needed(): Boolean = MainUtil.isLockEnabled()

    /**
     * [owner] goes on playing in the background; [onStop] stops it (called on the main thread when the screen turns off
     * and playing on with the screen off is not allowed). Does nothing without the app lock.
     */
    fun begin(context: Context, owner: Any, onStop: () -> Unit) {
        val app = context.applicationContext
        end(app, this.owner)
        if (!needed()) return
        this.owner = owner
        stop = onStop
        locked = false
        MainApp.from(app)?.skipLockOnce = true
        val screenOff = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action == Intent.ACTION_SCREEN_OFF) locked(app)
            }
        }
        try {
            ContextCompat.registerReceiver(app, screenOff, IntentFilter(Intent.ACTION_SCREEN_OFF), ContextCompat.RECEIVER_NOT_EXPORTED)
            receiver = screenOff
        } catch (e: Throwable) {
            AppLog.skipped("BackPlayGuard.onReceive", e)
        }
        // that it stops with the screen off, and where to change it
        if (!ZoneSettings.backPlayScreenOff.value) MainUtil.showToast(app, R.string.back_play_screen_toast)
    }

    /**
     * [owner]'s playback paused (media notification) or ended in the background, or plays again: the workspace is open
     * only while something plays, so a paused one asks to unlock on return. Not after the screen went off.
     */
    fun playing(context: Context, owner: Any, playing: Boolean) {
        if (owner !== this.owner || receiver == null || locked) return
        MainApp.from(context.applicationContext)?.skipLockOnce = playing
    }

    /** The screen went off since [begin]: stays locked until [end]. */
    private var locked = false

    /** [owner] is back in front or stopped playing: the lock works as usual again. */
    fun end(context: Context, owner: Any?) {
        if (owner == null || owner !== this.owner) return
        val app = context.applicationContext
        receiver?.let { try { app.unregisterReceiver(it) } catch (e: Throwable) { AppLog.skipped("BackPlayGuard.onReceive", e) } }
        receiver = null
        this.owner = null
        stop = null
        MainApp.from(app)?.skipLockOnce = false
    }

    /** The screen went off: locked from now on; the playback stops unless it may go on. */
    private fun locked(app: Context) {
        locked = true
        MainApp.from(app)?.skipLockOnce = false
        if (ZoneSettings.backPlayScreenOff.value) return
        val onStop = stop
        end(app, owner)
        try { onStop?.invoke() } catch (e: Throwable) { AppLog.skipped("BackPlayGuard.locked", e) }
    }
}
