package ch.opumlabs.opumbrowser.ui.game

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.SystemClock
import android.webkit.WebViewClient
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.view.MySnackbar
import ch.opumlabs.opumbrowser.web.WebViewActivity
import ch.opumlabs.opumbrowser.web.WebNestView
import ch.opumlabs.opumbrowser.web.closeAllSnackbars

/**
 * The offline entry to [IbexGameActivity]: when the page in front fails to load because the device has no
 * connection, a bar offers a round with the ibex. Shown at most once every few minutes.
 */
object IbexOffer {
    private const val QUIET_MS = 5 * 60_000L
    private var lastShown = -QUIET_MS

    private fun isNetError(code: Int) = code == WebViewClient.ERROR_HOST_LOOKUP ||
        code == WebViewClient.ERROR_CONNECT || code == WebViewClient.ERROR_TIMEOUT

    fun offline(context: Context): Boolean {
        val cm = context.getSystemService(ConnectivityManager::class.java) ?: return false
        val caps = cm.getNetworkCapabilities(cm.activeNetwork) ?: return true
        return !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) ||
            !caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
    }

    /** Called for a failed main-frame load of [view]. */
    fun onMainFrameError(activity: WebViewActivity, view: WebNestView?, code: Int) {
        if (!isNetError(code) || view == null || view !== activity.currentPage) return
        if (activity.webCoord == null || activity.isClosing) return
        val now = SystemClock.elapsedRealtime()
        if (now - lastShown < QUIET_MS || !offline(activity)) return
        lastShown = now
        activity.closeAllSnackbars()
        val bar = MySnackbar(activity)
        activity.dialogsState.snackbar = bar
        bar.setAppBarView(activity.barsState.barScroll)
        bar.snackType = 5
        bar.show(activity.webCoord, R.string.game_offline_hint, R.string.game_play, 0, object : MySnackbar.SnackbarListener {
            override fun onFirst() = IbexGameActivity.open(activity)
            override fun onSecond() {}
            override fun onDismissed() {}
            override fun onDismiss() {
                if (activity.dialogsState.snackbar === bar) activity.dialogsState.snackbar = null
            }
        })
    }
}
