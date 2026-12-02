package ch.opumlabs.opumbrowser.main

import android.content.Context
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.asCoroutineDispatcher
import java.util.concurrent.ExecutorService

/** The app's background threads: [MainApp]'s shared pool, for plain tasks and for coroutines. */
object Background {
    private var dispatcherPool: ExecutorService? = null
    private var dispatcherCache: CoroutineDispatcher? = null

    /** Runs [work] on the shared pool; false when it could not be started (no app, pool shut down). */
    @JvmStatic
    fun run(context: Context?, work: Runnable?): Boolean {
        if (work == null) return false
        val pool = MainApp.executor(context) ?: return false
        return try {
            pool.execute(work)
            true
        } catch (e: Exception) {
            AppLog.skipped("Background.run", e)
            false
        }
    }

    /** A coroutine dispatcher on the same threads as [run] (for `withContext` / `launch`). */
    @JvmStatic
    @Synchronized
    fun dispatcher(context: Context?): CoroutineDispatcher? {
        val pool = MainApp.executor(context) ?: return null
        if (pool !== dispatcherPool || dispatcherCache == null) {
            dispatcherPool = pool
            dispatcherCache = pool.asCoroutineDispatcher()
        }
        return dispatcherCache
    }
}
