package ch.opumlabs.opumbrowser.ssh

import ch.opumlabs.opumbrowser.ssh.SshBarActions.Action
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshBarActionsTest {

    @Test
    fun tabButtonsWorkOnSessions() {
        assertEquals(Action.OVERVIEW, SshBarActions.of(30))
        assertEquals(Action.START, SshBarActions.of(5))
        assertEquals(Action.START, SshBarActions.of(28))
        assertEquals(Action.CLOSE, SshBarActions.of(38))
        assertEquals(Action.CLOSE_ALL, SshBarActions.of(39))
        assertEquals(Action.CLOSE_OTHERS, SshBarActions.of(59))
        assertEquals(Action.PREVIOUS, SshBarActions.of(36))
        assertEquals(Action.NEXT, SshBarActions.of(37))
        assertEquals(Action.RECONNECT, SshBarActions.of(35))
    }

    @Test
    fun addressPillIsQuickConnect() {
        assertEquals(Action.QUICK, SshBarActions.of(1))
        assertEquals(Action.QUICK, SshBarActions.of(51))
        assertFalse(SshBarActions.dimmed(1))
    }

    @Test
    fun wayBackToTheBrowser() {
        assertEquals(Action.WEB, SshBarActions.of(83))
        assertEquals(Action.WORKSPACES, SshBarActions.of(74))
        assertEquals(Action.MENU, SshBarActions.of(2))
    }

    @Test
    fun pageButtonsAreDimmed() {
        // back, forward, bookmark, reader, find in page, share
        for (id in intArrayOf(26, 27, 29, 31, 14, 12, 63, 82)) {
            assertNull("action $id", SshBarActions.of(id))
            assertTrue("action $id", SshBarActions.dimmed(id))
        }
    }

    @Test
    fun emptySlotsAreNotDimmed() {
        assertFalse(SshBarActions.dimmed(0))
    }
}
