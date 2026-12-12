package ch.opumlabs.opumbrowser.web

import android.os.SystemClock

/**
 * A feature to try in the browser, left by the Discover page (2026-12-12). It is kept here and not in an intent: other
 * apps can start the browser, and must not be able to run its actions. The browser takes it once it is in front and
 * ready; after a few seconds it is void, so nothing runs by surprise later.
 */
object TryIt {
    /** Not a menu action: the screenshot of the whole page at once (the action takes the visible part). */
    const val LONG_SHOT = -1
    private const val VALID_MS = 15_000L

    private var action = 0
    private var leftAt = 0L

    fun leave(action: Int, now: Long = SystemClock.elapsedRealtime()) {
        this.action = action
        leftAt = now
    }

    fun pending(now: Long = SystemClock.elapsedRealtime()): Boolean {
        if (action != 0 && now - leftAt > VALID_MS) action = 0
        return action != 0
    }

    fun take(now: Long = SystemClock.elapsedRealtime()): Int = if (pending(now)) action.also { action = 0 } else 0
}

/** Runs what Discover left, once the browser shows its page again. */
fun WebViewActivity.takeTryIt() {
    if (!TryIt.pending()) return
    val handler = mainHandler ?: return
    if (currentPage == null || isClosing || !hasWindowFocus() || isBusy() || isAnyDialogOpen()) {
        handler.postDelayed({ takeTryIt() }, 200L)
        return
    }
    when (val action = TryIt.take()) {
        0 -> {}
        TryIt.LONG_SHOT -> BrowserSettingListener(this).onSetting(null, 1, false, 0)
        else -> runMenuItem(webCoord, action)
    }
}
