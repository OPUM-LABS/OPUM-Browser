package ch.opumlabs.opumbrowser.async

import android.content.Context
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.Background
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/*
 * Background work of dialogs, lists and loaders as coroutines (2026-12-01). The owner keeps the [Job] of its work: a new
 * start or the owner's teardown cancels it. The main-thread part after [offMain] then does not run, and work that checks
 * `isActive` stops early.
 */

/** A main-thread scope for an owner without a lifecycle; it cancels its jobs with `coroutineContext.cancelChildren()`. */
fun ownerScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

/**
 * Runs [work] on the app's background threads and comes back with its result. A failure there ends the job like a
 * cancel (logged under [tag]) instead of crashing the app.
 */
suspend fun <T> offMain(context: Context?, tag: String, work: suspend CoroutineScope.() -> T): T =
    withContext(Background.dispatcher(context) ?: Dispatchers.IO) {
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLog.skipped(tag, e)
            throw CancellationException(tag).apply { initCause(e) }
        }
    }

/**
 * One piece of background work that always runs to its end (a save is never lost when the screen closes), then [then]
 * on the main thread while this scope is still active. A failure is logged under [tag] and skips [then]. Started at
 * once (the work is handed to the background threads before this returns).
 */
fun <T> CoroutineScope.launchWork(context: Context?, tag: String, work: () -> T, then: (T) -> Unit = {}): Job =
    launch(Dispatchers.Main, start = CoroutineStart.UNDISPATCHED) {
        val result = withContext(NonCancellable) { offMain(context, tag) { work() } }
        ensureActive()
        then(result)
    }

/** True while [this] job runs. */
val Job?.running: Boolean get() = this?.isActive == true

/** True when the calling coroutine is [job], i.e. no newer start replaced it (for clean-up in `finally`). */
suspend fun isCurrent(job: Job?): Boolean = job != null && currentCoroutineContext()[Job] === job
