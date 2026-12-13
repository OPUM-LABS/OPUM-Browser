package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The workspace in use is deleted once by the browser, and not at all when the browser comes back late. */
class WorkspaceDeleteTest {
    @Test
    fun isTakenOnce() {
        WorkspaceSwitch.leaveToDelete(3, now = 1_000)
        assertTrue(WorkspaceSwitch.deletePending(now = 2_000))
        assertEquals(3, WorkspaceSwitch.takeDelete(now = 2_000))
        assertEquals(-1, WorkspaceSwitch.takeDelete(now = 2_000))
    }

    @Test
    fun isVoidAfterAWhile() {
        WorkspaceSwitch.leaveToDelete(3, now = 1_000)
        assertFalse(WorkspaceSwitch.deletePending(now = 60_000))
        assertEquals(-1, WorkspaceSwitch.takeDelete(now = 1_500))
    }
}
