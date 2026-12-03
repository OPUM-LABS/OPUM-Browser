package ch.opumlabs.opumbrowser.start

import android.content.Context
import android.view.MotionEvent
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import java.io.File

/**
 * The view that shows the native start page ([StartPageScreen]) in a tab (2026-12-03, start page rewrite). It reads
 * the favourites again whenever it comes back into view or the window gets the focus back (a dialog or the "add"
 * screen may have changed them).
 */
class StartPageHost(context: Context, actions: StartActions) : ch.opumlabs.opumbrowser.ui.browser.ComposeOverlay(context) {
    private val scope = CoroutineScope(Dispatchers.Main.immediate + SupervisorJob())
    val model = StartPageModel(DbFavouriteStore(context), scope, Dispatchers.IO)
    private var actions: StartActions? = actions
    /** The news page's articles and tabs. */
    val news = StartNews(context, actions, scope)

    init {
        setPage({ ch.opumlabs.opumbrowser.main.ColorUtil.isDarkPage(true) }) {
            val now = this.actions
            if (now != null) StartPageScreen(model, news, now)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        model.reload()
    }

    override fun onWindowFocusChanged(hasWindowFocus: Boolean) {
        super.onWindowFocusChanged(hasWindowFocus)
        if (!hasWindowFocus || !isAttachedToWindow) return
        model.reload()
        news.resume()
    }

    /** A pull down at the top of the page is being followed. */
    private var pulling = false

    /** Feeds a pull down at the top of the page to the browser's refresh spinner (as the old panel did). */
    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        val now = actions
        if (now != null) {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> pulling = ZoneSettings.pullRefresh.value && model.canPull &&
                    (BrowserSettings.showStatus.value || event.y >= MainApp.dp16)
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    if (pulling) now.pull(event.x, event.y, event.actionMasked)
                    pulling = false
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    if (pulling) now.pull(0f, 0f, MotionEvent.ACTION_CANCEL)
                    pulling = false
                }
                MotionEvent.ACTION_MOVE -> if (pulling) {
                    if (!model.canPull) {
                        now.pull(0f, 0f, MotionEvent.ACTION_CANCEL)
                        pulling = false
                    } else {
                        now.pull(event.x, event.y, event.actionMasked)
                    }
                }
            }
        }
        return super.dispatchTouchEvent(event)
    }

    /** The back key: true when the start page used it. */
    fun handleBack(): Boolean = model.back()

    /** The tab is going away. */
    fun release() {
        actions = null
        news.close()
        scope.cancel()
    }

    companion object {
        /**
         * While the rewrite is under way the new start page is shown only in debug builds that have the file
         * `files/new_start` (`adb shell run-as <app> touch files/new_start`). Not a setting; it goes with the old page.
         */
        fun wanted(context: Context): Boolean =
            (context.applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0 &&
                File(context.filesDir, "new_start").exists()
    }
}
