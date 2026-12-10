package ch.opumlabs.opumbrowser.main

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class BackgroundPoolTest {
    @Test
    fun burstRunsEveryTaskWithCappedThreads() {
        val pool = BackgroundPool.create()
        val running = AtomicInteger()
        val most = AtomicInteger()
        val gate = CountDownLatch(1)
        val done = CountDownLatch(300)
        val threads = java.util.Collections.synchronizedSet(HashSet<String>())
        repeat(300) {
            pool.execute {
                threads.add(Thread.currentThread().name)
                most.accumulateAndGet(running.incrementAndGet(), ::maxOf)
                gate.await(5, TimeUnit.SECONDS)
                running.decrementAndGet()
                done.countDown()
            }
        }
        Thread.sleep(200)
        gate.countDown()
        assertTrue("all tasks ran", done.await(10, TimeUnit.SECONDS))
        assertTrue("at most MAX + OVERFLOW at once, was ${most.get()}", most.get() <= BackgroundPool.MAX + BackgroundPool.OVERFLOW)
        assertTrue("no more threads than the cap, was ${threads.size}", threads.size <= BackgroundPool.MAX + BackgroundPool.OVERFLOW)
        pool.shutdown()
        assertTrue(pool.awaitTermination(5, TimeUnit.SECONDS))
    }

    @Test
    fun shutdownNowReturnsQueuedWork() {
        val pool = BackgroundPool.create()
        val gate = CountDownLatch(1)
        repeat(BackgroundPool.MAX + BackgroundPool.OVERFLOW + 5) { pool.execute { gate.await(5, TimeUnit.SECONDS) } }
        Thread.sleep(100)
        assertEquals(5, pool.shutdownNow().size)
        gate.countDown()
    }
}
