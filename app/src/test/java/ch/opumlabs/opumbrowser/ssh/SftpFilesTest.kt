package ch.opumlabs.opumbrowser.ssh

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SftpFilesTest {
    private fun e(name: String, dir: Boolean = false, size: Long = 0, mtime: Long = 0) =
        RemoteEntry(name, "/x/$name", size, mtime, dir, false, "")

    @Test
    fun arrange() {
        val list = listOf(e("."), e(".."), e("b.txt", size = 5, mtime = 3), e("A.txt", size = 50, mtime = 1), e("zdir", dir = true), e(".hidden"), e("cdir", dir = true))
        // folders first, then by name (case ignored), no . / .., no hidden ones
        assertEquals(listOf("cdir", "zdir", "A.txt", "b.txt"), SftpFiles.arrange(list, false, SftpFiles.SORT_NAME).map { it.name })
        assertEquals(listOf("cdir", "zdir", ".hidden", "A.txt", "b.txt"), SftpFiles.arrange(list, true, SftpFiles.SORT_NAME).map { it.name })
        assertEquals(listOf("cdir", "zdir", "A.txt", "b.txt"), SftpFiles.arrange(list, false, SftpFiles.SORT_SIZE).map { it.name })
        assertEquals(listOf("cdir", "zdir", "b.txt", "A.txt"), SftpFiles.arrange(list, false, SftpFiles.SORT_DATE).map { it.name })
    }

    @Test
    fun paths() {
        assertEquals("/home/me/a", SftpFiles.join("/home/me", "a"))
        assertEquals("/a", SftpFiles.join("/", "a"))
        assertEquals("/home", SftpFiles.parent("/home/me"))
        assertEquals("/", SftpFiles.parent("/home"))
        assertEquals("/home", SftpFiles.parent("/home/me/"))
        assertNull(SftpFiles.parent("/"))
        assertEquals(listOf("/" to "/", "home" to "/home", "me" to "/home/me"), SftpFiles.crumbs("/home/me"))
        assertEquals(listOf("/" to "/"), SftpFiles.crumbs("/"))
    }

    @Test
    fun names() {
        assertEquals("a.txt", SftpFiles.freeName("a.txt", setOf("b.txt")))
        assertEquals("a (2).txt", SftpFiles.freeName("a.txt", setOf("a.txt")))
        assertEquals("a (3).txt", SftpFiles.freeName("a.txt", setOf("a.txt", "a (2).txt")))
        assertEquals("notes (2)", SftpFiles.freeName("notes", setOf("notes")))
        assertEquals(".bashrc (2)", SftpFiles.freeName(".bashrc", setOf(".bashrc")))
        assertTrue(SftpFiles.validName("new folder"))
        assertFalse(SftpFiles.validName(""))
        assertFalse(SftpFiles.validName("a/b"))
        assertFalse(SftpFiles.validName(".."))
    }

    @Test
    fun uploadNames() {
        // another app's name keeps only its last part
        assertEquals("authorized_keys", SftpFiles.uploadName("../.ssh/authorized_keys"))
        assertEquals("x.txt", SftpFiles.uploadName("..\\x.txt"))
        assertEquals("photo.jpg", SftpFiles.uploadName("photo.jpg"))
        assertNull(SftpFiles.uploadName(null))
        assertNull(SftpFiles.uploadName(""))
        assertNull(SftpFiles.uploadName("a/.."))
        assertNull(SftpFiles.uploadName("a/."))
        assertNull(SftpFiles.uploadName("dir/"))
        assertEquals(".a.txt.7.part", SftpFiles.partName("a.txt", 7))
    }
}
