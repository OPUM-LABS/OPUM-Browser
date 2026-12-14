package ch.opumlabs.opumbrowser.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetsTest {

    @Test
    fun foldersSurviveSavingAndReading() {
        val folders = mapOf(3 to "/", 12 to "/Work/News", 40 to "/a, b#c")
        assertEquals(folders, WidgetFolders.parse(WidgetFolders.format(folders)))
    }

    @Test
    fun readsWhatOlderVersionsSaved() {
        assertEquals(mapOf(7 to "/", 8 to "/Recipes"), WidgetFolders.parse("7#/,8#/Recipes"))
        assertEquals(mapOf(7 to "/"), WidgetFolders.parse("7#"))
    }

    @Test
    fun brokenEntriesAreSkipped() {
        assertTrue(WidgetFolders.parse("").isEmpty())
        assertTrue(WidgetFolders.parse(null).isEmpty())
        assertTrue(WidgetFolders.parse("nonsense").isEmpty())
    }

    @Test
    fun appLockHidesTheContent() {
        assertTrue(Widgets.contentLocked(lockType = 1, spacesOnly = false, spaceLocked = false, showAnyway = false))
        assertFalse(Widgets.contentLocked(lockType = 0, spacesOnly = false, spaceLocked = true, showAnyway = false))
        assertFalse(Widgets.contentLocked(lockType = 1, spacesOnly = false, spaceLocked = true, showAnyway = true))
    }

    @Test
    fun lockForSingleWorkspacesHidesOnlyThose() {
        assertTrue(Widgets.contentLocked(lockType = 1, spacesOnly = true, spaceLocked = true, showAnyway = false))
        assertFalse(Widgets.contentLocked(lockType = 1, spacesOnly = true, spaceLocked = false, showAnyway = false))
    }
}
