package ch.opumlabs.opumbrowser.list

import ch.opumlabs.opumbrowser.list.book.ListBookDown
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ListBookDownTest {
    private val other = FileType.OTHER

    @Test
    fun albumsAndArchivesHaveTheirOwnChip() {
        assertTrue(ListBookDown.fits(FileType.ALBUM, other, "Holiday.album"))
        assertTrue(ListBookDown.fits(FileType.ARCHIVE, other, "Pictures.zip"))
        assertTrue(ListBookDown.fits(FileType.ARCHIVE, other, "Comic.CBZ"))
        assertFalse(ListBookDown.fits(other, other, "Holiday.album"))
        assertFalse(ListBookDown.fits(other, other, "Pictures.zip"))
        assertTrue(ListBookDown.fits(other, other, "app.apk"))
    }

    @Test
    fun theOtherChipsGoByTheStoredType() {
        assertTrue(ListBookDown.fits(0, other, null))
        assertTrue(ListBookDown.fits(FileType.IMAGE, FileType.IMAGE, "a.png"))
        assertTrue(ListBookDown.fits(FileType.DOCUMENT, FileType.DOCUMENT, "a.pdf"))
        assertFalse(ListBookDown.fits(FileType.ARCHIVE, FileType.IMAGE, "a.zip.png"))
    }

    @Test
    fun everyChipHasAName() = assertEquals(MainConst.downFilterValues.size, MainConst.downFilterNames.size)

    @Test
    fun madeFilesHaveNoAddress() {
        val item = ChildItem()
        item.path = "content://a/1"
        item.url = "content://a/1"
        assertTrue(ListBookDown.isMade(item))
        item.url = "https://example.org/a.zip"
        assertFalse(ListBookDown.isMade(item))
        item.path = null
        item.url = null
        assertFalse(ListBookDown.isMade(item))
    }
}
