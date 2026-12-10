package ch.opumlabs.opumbrowser.main

import java.util.concurrent.ExecutorService
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.RejectedExecutionHandler
import java.util.concurrent.SynchronousQueue
import java.util.concurrent.ThreadFactory
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * The app's background pool ([MainApp.execute], `runInBackground`). Like the cached pool it replaced (2026-12-10, code
 * review): a thread is made only when every thread is busy and goes after 30 s without work. But at most [MAX] run
 * at once; work beyond that waits in a queue that [OVERFLOW] more threads work through, so a burst of hundreds of small
 * tasks (icons, files, list rows) no longer makes hundreds of threads.
 */
object BackgroundPool {
    const val MAX = 32
    const val OVERFLOW = 4
    private const val IDLE_S = 30L

    fun create(): ExecutorService {
        val count = AtomicInteger()
        val factory = ThreadFactory { task -> Thread(task, "opum-bg-" + count.incrementAndGet()) }
        val overflow = ThreadPoolExecutor(OVERFLOW, OVERFLOW, IDLE_S, TimeUnit.SECONDS, LinkedBlockingQueue(), factory)
        overflow.allowCoreThreadTimeOut(true)
        val toOverflow = RejectedExecutionHandler { task, pool -> if (!pool.isShutdown) overflow.execute(task) }
        return object : ThreadPoolExecutor(0, MAX, IDLE_S, TimeUnit.SECONDS, SynchronousQueue(), factory, toOverflow) {
            override fun shutdown() {
                super.shutdown()
                overflow.shutdown()
            }

            override fun shutdownNow(): MutableList<Runnable> {
                val left = overflow.shutdownNow()
                return (super.shutdownNow() + left).toMutableList()
            }
        }
    }
}
