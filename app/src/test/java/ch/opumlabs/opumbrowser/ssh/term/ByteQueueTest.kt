package ch.opumlabs.opumbrowser.ssh.term

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Typing into a terminal never waits: the queue grows (keeping the order across its wrap-around) up to its limit. */
class ByteQueueTest {
    private fun bytes(from: Int, count: Int) = ByteArray(count) { (from + it).toByte() }

    private fun readAll(queue: ByteQueue, count: Int): ByteArray {
        val out = ByteArray(count)
        var got = 0
        while (got < count) {
            val buf = ByteArray(minOf(7, count - got))
            val n = queue.read(buf, false)
            if (n <= 0) break
            System.arraycopy(buf, 0, out, got, n)
            got += n
        }
        assertEquals(count, got)
        return out
    }

    @Test
    fun growsAcrossTheWrapAround() {
        val queue = ByteQueue(8, 64)
        assertTrue(queue.offer(bytes(0, 6), 0, 6))
        readAll(queue, 4) // head moves to 4, 2 bytes left
        assertTrue(queue.offer(bytes(6, 5), 0, 5)) // wraps around
        assertTrue(queue.offer(bytes(11, 20), 0, 20)) // grows
        assertArrayEquals(bytes(4, 27), readAll(queue, 27))
    }

    @Test
    fun dropsWhatGoesPastTheLimitAndAfterClose() {
        val queue = ByteQueue(8, 16)
        assertTrue(queue.offer(bytes(0, 16), 0, 16))
        assertFalse(queue.offer(bytes(0, 1), 0, 1))
        queue.close()
        assertFalse(ByteQueue(8, 16).also { it.close() }.offer(bytes(0, 1), 0, 1))
    }
}
