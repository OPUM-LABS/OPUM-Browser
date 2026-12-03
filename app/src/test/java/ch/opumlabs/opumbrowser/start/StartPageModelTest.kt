package ch.opumlabs.opumbrowser.start

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private fun site(path: String) = Favourite(path, path, path, 0, false, false)
private fun folder(path: String) = Favourite(path, path, path, 0, false, true)

@OptIn(ExperimentalCoroutinesApi::class)
class StartPageModelTest {

    /** Favourites in a list; a merge puts the dragged one into the target's folder. */
    private class ListStore(var list: MutableList<Favourite>) : FavouriteStore {
        val saved = ArrayList<List<String>>()
        val folders = HashMap<String, MutableList<String>>()
        override fun load() = list.toList()
        override fun saveOrder(paths: List<String>) {
            saved.add(paths)
            list = paths.mapNotNull { p -> list.firstOrNull { it.path == p } }.toMutableList()
        }
        override fun delete(paths: Collection<String>) {
            list.removeAll { it.path in paths }
        }
        override fun merge(dragged: Favourite, target: Favourite): Boolean {
            folders.getOrPut(target.path) { mutableListOf() }.add(dragged.path)
            list.remove(dragged)
            return true
        }
        override fun loadFolder(folder: String) = folders[folder].orEmpty().map { site(it) }
        override fun saveFolderOrder(folder: String, paths: List<String>) {
            folders[folder] = paths.toMutableList()
        }
        override fun moveOut(folder: String, site: String) {
            folders[folder]?.remove(site)
            list.add(site(site))
        }
        override fun deleteInFolder(folder: String, paths: Collection<String>) {
            folders[folder]?.removeAll(paths)
        }
    }

    private fun model(store: FavouriteStore, scope: TestScope): StartPageModel {
        val dispatcher = UnconfinedTestDispatcher(scope.testScheduler)
        return StartPageModel(store, scope, dispatcher)
    }

    @Test
    fun reloadReadsTheStore() = runTest {
        val m = model(ListStore(mutableListOf(site("a"), site("b"))), this)
        m.reload()
        advanceUntilIdle()
        assertTrue(m.loaded)
        assertEquals(listOf("a", "b"), m.favourites.map { it.path })
    }

    @Test
    fun aLongPressStartsEditingWithThatFavouriteSelected() = runTest {
        val m = model(ListStore(mutableListOf(site("a"), site("b"))), this)
        m.reload(); advanceUntilIdle()
        m.startEditing("b")
        assertTrue(m.editing)
        assertEquals(setOf("b"), m.checked)
        m.toggle("a")
        m.toggle("b")
        assertEquals(setOf("a"), m.checked)
        assertEquals("a", m.singleChecked()?.path)
    }

    @Test
    fun toggleAllSelectsAllThenNone() = runTest {
        val m = model(ListStore(mutableListOf(site("a"), site("b"))), this)
        m.reload(); advanceUntilIdle()
        m.startEditing(null)
        m.toggleAll()
        assertTrue(m.allChecked)
        m.toggleAll()
        assertTrue(m.checked.isEmpty())
    }

    @Test
    fun aMovedOrderIsSavedWhenTheDragEnds() = runTest {
        val store = ListStore(mutableListOf(site("a"), site("b"), site("c")))
        val m = model(store, this)
        m.reload(); advanceUntilIdle()
        m.startEditing("a")
        assertTrue(m.move(0, 2))
        assertEquals(listOf("b", "c", "a"), m.favourites.map { it.path })
        assertTrue(store.saved.isEmpty())
        m.dragEnded(); advanceUntilIdle()
        assertEquals(listOf(listOf("b", "c", "a")), store.saved)
        // nothing moved since: nothing saved again
        m.stopEditing(); advanceUntilIdle()
        assertEquals(1, store.saved.size)
    }

    @Test
    fun movesOutsideTheListAreIgnored() = runTest {
        val m = model(ListStore(mutableListOf(site("a"))), this)
        m.reload(); advanceUntilIdle()
        assertFalse(m.move(0, 1))
        assertFalse(m.move(0, 0))
    }

    @Test
    fun deleteRemovesTheSelected() = runTest {
        val store = ListStore(mutableListOf(site("a"), folder("f"), site("b")))
        val m = model(store, this)
        m.reload(); advanceUntilIdle()
        m.startEditing("a")
        m.toggle("f")
        var result: Boolean? = null
        m.deleteChecked { result = it }
        advanceUntilIdle()
        assertEquals(true, result)
        assertEquals(listOf("b"), m.favourites.map { it.path })
        assertTrue(m.checked.isEmpty())
    }

    @Test
    fun aDropJoinsTheTargetAndReloads() = runTest {
        val store = ListStore(mutableListOf(site("a"), site("b"), site("c")))
        val m = model(store, this)
        m.reload(); advanceUntilIdle()
        m.merge(0, 2)
        advanceUntilIdle()
        assertEquals(listOf("a"), store.folders["c"])
        assertEquals(listOf("b", "c"), m.favourites.map { it.path })
        assertFalse(m.saving)
    }

    @Test
    fun backClosesFolderThenNewsThenEditing() = runTest {
        val m = model(ListStore(mutableListOf(folder("f"))), this)
        m.reload(); advanceUntilIdle()
        m.openNews()
        m.openFolder("f")
        assertTrue(m.back())
        assertNull(m.openFolder)
        assertTrue(m.newsOpen)
        assertTrue(m.back())
        assertFalse(m.newsOpen)
        m.startEditing("f")
        assertTrue(m.back())
        assertFalse(m.editing)
        assertFalse(m.back())
    }

    @Test
    fun newsAndFoldersWaitWhileEditing() = runTest {
        val m = model(ListStore(mutableListOf(folder("f"))), this)
        m.reload(); advanceUntilIdle()
        m.startEditing("f")
        m.openNews()
        m.openFolder("f")
        assertFalse(m.newsOpen)
        assertNull(m.openFolder)
    }

    @Test
    fun aFolderShowsItsSitesAndKeepsAMovedOrder() = runTest {
        val store = ListStore(mutableListOf(folder("f")))
        store.folders["f"] = mutableListOf("a", "b", "c")
        val m = model(store, this)
        m.reload(); advanceUntilIdle()
        m.openFolder("f"); advanceUntilIdle()
        assertEquals(listOf("a", "b", "c"), m.folderSites.map { it.path })
        m.startFolderEditing("a")
        assertTrue(m.moveInFolder(0, 2))
        m.folderDragEnded(); advanceUntilIdle()
        assertEquals(listOf("b", "c", "a"), store.folders["f"])
        assertTrue(m.back())
        assertFalse(m.folderEditing)
        assertTrue(m.back())
        assertNull(m.openFolder)
    }

    @Test
    fun aSiteDraggedOutLeavesTheFolder() = runTest {
        val store = ListStore(mutableListOf(folder("f")))
        store.folders["f"] = mutableListOf("a", "b", "c")
        val m = model(store, this)
        m.reload(); advanceUntilIdle()
        m.openFolder("f"); advanceUntilIdle()
        m.moveOutOfFolder("b"); advanceUntilIdle()
        assertNull(m.openFolder)
        assertEquals(listOf("a", "c"), store.folders["f"])
        assertEquals(listOf("f", "b"), m.favourites.map { it.path })
    }

    @Test
    fun deletingInAFolderKeepsItOpenWhileTwoAreLeft() = runTest {
        val store = ListStore(mutableListOf(folder("f")))
        store.folders["f"] = mutableListOf("a", "b", "c")
        val m = model(store, this)
        m.reload(); advanceUntilIdle()
        m.openFolder("f"); advanceUntilIdle()
        m.startFolderEditing("a")
        m.deleteCheckedInFolder(); advanceUntilIdle()
        assertEquals("f", m.openFolder)
        assertEquals(listOf("b", "c"), m.folderSites.map { it.path })
        m.startFolderEditing("b")
        m.deleteCheckedInFolder(); advanceUntilIdle()
        assertNull(m.openFolder)
    }
}
