package ch.opumlabs.opumbrowser.ssh

import ch.opumlabs.opumbrowser.ssh.SshHistory.Companion.START
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshHistoryTest {
    private val open = mutableSetOf(1L, 2L, 3L)
    private val history = SshHistory { it in open }

    @Test
    fun backAndForwardRetraceTheWay() {
        // start screen → session 1 → session 2
        history.moved(START, 1)
        history.moved(1, 2)
        assertFalse(history.canForward(2))
        assertEquals(1L, history.back(2))
        assertEquals(START, history.back(1))
        assertNull(history.back(START))
        assertFalse(history.canBack(START))
        assertEquals(1L, history.forward(START))
        assertEquals(2L, history.forward(1))
        assertNull(history.forward(2))
    }

    @Test
    fun aNewMoveForgetsTheWayAhead() {
        history.moved(START, 1)
        history.moved(1, 2)
        assertEquals(1L, history.back(2))
        assertTrue(history.canForward(1))
        history.moved(1, 3)
        assertFalse(history.canForward(3))
        assertEquals(1L, history.back(3))
    }

    @Test
    fun closedSessionsDropOut() {
        history.moved(START, 1)
        history.moved(1, 2)
        history.moved(2, 3)
        open.remove(2)
        assertEquals(1L, history.back(3))
        // and the way ahead skips them too
        assertEquals(3L, history.forward(1))
    }

    @Test
    fun theSamePlaceCountsOnce() {
        history.moved(START, 1)
        history.moved(1, START)
        history.moved(START, 1)
        open.remove(1)
        // back from session 3 (opened after 1 closed): the start screen once, then nothing
        history.moved(START, 3)
        assertEquals(START, history.back(3))
        assertFalse(history.canBack(START))
    }

    @Test
    fun placesAndSessions() {
        assertEquals(START, SshHistory.placeOf(null))
        assertEquals(4L, SshHistory.placeOf(4))
        assertNull(SshHistory.sessionOf(START))
        assertEquals(4L, SshHistory.sessionOf(4))
    }
}
