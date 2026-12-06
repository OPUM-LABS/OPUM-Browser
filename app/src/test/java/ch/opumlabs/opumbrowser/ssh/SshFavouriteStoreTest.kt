package ch.opumlabs.opumbrowser.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SshFavouriteStoreTest {

    private fun host(id: Long, name: String, sort: Int = 0, folder: Long = 0, color: Int = 0) =
        SshHost(id = id, name = name, host = "$name.example", user = "me", sort = sort, folder = folder, color = color)

    @Test
    fun pathsTellServersFromFolders() {
        assertEquals("h12", SshFavouriteStore.hostPath(12))
        assertEquals("f3", SshFavouriteStore.folderPath(3))
        assertEquals(12L, SshFavouriteStore.hostId("h12"))
        assertNull(SshFavouriteStore.hostId("f12"))
        assertEquals(3L, SshFavouriteStore.folderId("f3"))
        assertNull(SshFavouriteStore.folderId("h3"))
        assertNull(SshFavouriteStore.hostId("hx"))
    }

    @Test
    fun serversWithoutAnOrderKeepTheirListOrder() {
        // DbSsh lists them by sort, then name: all 0 before any were moved
        val list = SshFavouriteStore.arrange(listOf(host(2, "alpha"), host(1, "beta")), emptyList())
        assertEquals(listOf("h2", "h1"), list.map { it.path })
    }

    @Test
    fun foldersShareTheOrderAndHoldTheirServers() {
        val hosts = listOf(host(1, "a", sort = 0), host(2, "b", sort = 0, folder = 7), host(3, "c", sort = 1, folder = 7), host(4, "d", sort = 2))
        val folders = listOf(SshFolder(id = 7, name = "Work", color = 5, sort = 1))
        val list = SshFavouriteStore.arrange(hosts, folders)
        assertEquals(listOf("h1", "f7", "h4"), list.map { it.path })
        val folder = list[1]
        assertTrue(folder.folder)
        assertEquals("Work", folder.label)
        assertEquals(2, folder.folderIcons.size)
        assertFalse(list[0].folder)
        assertTrue(list[0].letterOnly)
    }

    @Test
    fun aServerBeforeAFolderOnTheSamePlace() {
        val hosts = listOf(host(1, "a", sort = 1), host(2, "b", folder = 7), host(3, "c", folder = 7))
        val list = SshFavouriteStore.arrange(hosts, listOf(SshFolder(id = 7, name = "", color = 0, sort = 1)))
        assertEquals(listOf("h1", "f7"), list.map { it.path })
    }

    @Test
    fun emptyOrMissingFoldersLeaveNoHoles() {
        // a folder without servers is not shown; a server whose folder is gone shows on its own
        val hosts = listOf(host(1, "a", folder = 99))
        val list = SshFavouriteStore.arrange(hosts, listOf(SshFolder(id = 7, name = "Empty", color = 0)))
        assertEquals(listOf("h1"), list.map { it.path })
    }
}
