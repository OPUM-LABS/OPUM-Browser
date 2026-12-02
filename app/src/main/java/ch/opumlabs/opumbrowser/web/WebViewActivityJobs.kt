package ch.opumlabs.opumbrowser.web

import androidx.lifecycle.lifecycleScope
import ch.opumlabs.opumbrowser.main.Background
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume

/*
 * Multi-step browser actions as coroutines (2026-12-01). A running job is the action's "busy" state: it ends when the
 * steps finish, fail or the browser closes, so nothing can stay blocked the way the old *Busy flags could.
 */

/** Starts [block] on the main thread right away (up to its first wait), cancelled when the browser is destroyed. */
internal fun WebViewActivity.startJob(block: suspend CoroutineScope.() -> Unit): Job =
    lifecycleScope.launch(Dispatchers.Main, start = CoroutineStart.UNDISPATCHED, block = block)

/** Waits for the next main-thread turn, like `webCoord.post { }` did; ends the job when the page area is gone. */
internal suspend fun WebViewActivity.nextTurn() = suspendCancellableCoroutine { cont ->
    val coord = webCoord
    if (coord == null) {
        cont.cancel()
    } else {
        coord.post { if (cont.isActive) cont.resume(Unit) }
    }
}

/** Runs [work] on the app's background threads and comes back to the main thread with its result. */
internal suspend fun <T> WebViewActivity.inBackground(work: () -> T): T =
    withContext(Background.dispatcher(appContext) ?: Dispatchers.IO) { work() }

/** Applies the tab limit and waits for its answer (after a tab limit that is already running). */
internal suspend fun WebViewActivity.applyTabLimitAndWait(): Boolean {
    dialogsState.applyTabLimitJob?.join()
    return suspendCancellableCoroutine { cont ->
        pageTabs.applyTabLimit(object : WebViewActivity.TabLimitListener {
            override fun onLimitApplied(isChanged: Boolean) {
                if (cont.isActive) cont.resume(isChanged)
            }
        })
    }
}
