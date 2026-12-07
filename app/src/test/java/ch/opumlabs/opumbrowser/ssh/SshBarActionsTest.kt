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
        // bookmark, reader, find in page, share
        for (id in intArrayOf(29, 31, 14, 12, 63, 82)) {
            assertNull("action $id", SshBarActions.of(id))
            assertTrue("action $id", SshBarActions.dimmed(id))
        }
    }

    @Test
    fun backAndForwardGoThroughTheVisitedPlaces() {
        assertEquals(Action.BACK, SshBarActions.of(26))
        assertEquals(Action.FORWARD, SshBarActions.of(27))
        // dimmed only while there is nowhere to go
        assertTrue(SshBarActions.dimmed(26, canBack = false, canForward = true))
        assertFalse(SshBarActions.dimmed(26, canBack = true, canForward = false))
        assertTrue(SshBarActions.dimmed(27, canBack = true, canForward = false))
        assertFalse(SshBarActions.dimmed(27, canBack = false, canForward = true))
        assertTrue(SshBarActions.dimmed(29, canBack = true, canForward = true))
    }

    @Test
    fun swipesFollowTheirOwnAction() {
        // close tab, overview, next: run in SSH
        for (action in intArrayOf(38, 30, 37)) assertTrue("action $action", SshBarActions.swipeAllowed(action, false, false))
        // bookmark at once, reader, share: left out
        for (action in intArrayOf(82, 31, 63)) assertFalse("action $action", SshBarActions.swipeAllowed(action, true, true))
        // back and forward only while there is somewhere to go
        assertFalse(SshBarActions.swipeAllowed(26, canBack = false, canForward = true))
        assertTrue(SshBarActions.swipeAllowed(26, canBack = true, canForward = false))
        assertFalse(SshBarActions.swipeAllowed(27, canBack = true, canForward = false))
        assertFalse(SshBarActions.swipeAllowed(0, true, true))
    }

    @Test
    fun emptySlotsAreNotDimmed() {
        assertFalse(SshBarActions.dimmed(0))
    }
}
