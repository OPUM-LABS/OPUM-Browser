package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** A feature left to try runs once, and not at all when the browser comes back late. */
class TryItTest {
    @Test
    fun runsOnce() {
        TryIt.leave(84, now = 1_000)
        assertTrue(TryIt.pending(now = 2_000))
        assertEquals(84, TryIt.take(now = 2_000))
        assertEquals(0, TryIt.take(now = 2_000))
    }

    @Test
    fun isVoidAfterAWhile() {
        TryIt.leave(TryIt.LONG_SHOT, now = 1_000)
        assertFalse(TryIt.pending(now = 60_000))
        assertEquals(0, TryIt.take(now = 1_500))
    }

    @Test
    fun aWidgetsRequestWaitsForTheAppLock() {
        TryIt.leave(TryIt.QR_SCAN, validMs = 120_000, now = 1_000)
        assertTrue(TryIt.pending(now = 60_000))
        assertEquals(TryIt.QR_SCAN, TryIt.take(now = 60_000))
    }
}
