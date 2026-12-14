package ch.opumlabs.opumbrowser.list

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Which downloads the PDF and ZIP lists show. */
class RecentFilesTest {
    @Test
    fun goesByTheFileExtension() {
        assertTrue(RecentFiles.isKind("Bill.PDF", FileKind.PDF))
        assertTrue(RecentFiles.isKind("comic.cbz", FileKind.ZIP))
        assertFalse(RecentFiles.isKind("pdf", FileKind.PDF))
        assertFalse(RecentFiles.isKind("pdf.html", FileKind.PDF))
        assertFalse(RecentFiles.isKind("picture.jpg", FileKind.ALBUM))
    }
}
