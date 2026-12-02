package ch.opumlabs.opumbrowser.main

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** [FileNames.isImagePath]: an address that loads an image (by its extension), the part after '#' ignored. */
class ImagePathTest {
    @Test
    fun imageAddressesCount() {
        assertTrue(FileNames.isImagePath("https://example.org/photo.jpg"))
        assertTrue(FileNames.isImagePath("https://example.org/photo.webp"))
        assertTrue(FileNames.isImagePath("https://example.org/photo.png?size=large"))
        assertTrue(FileNames.isImagePath("https://example.org/photo.jpeg#top"))
    }

    @Test
    fun pagesDoNot() {
        assertFalse(FileNames.isImagePath("https://example.org/article"))
        assertFalse(FileNames.isImagePath("https://example.org/index.php?img=a.jpg&x=1"))
        assertFalse(FileNames.isImagePath(null))
    }

    @Test
    fun fileNameAfterHashIsNotAnImage() {
        // Wikipedia's image viewer: the article stays a page
        assertFalse(FileNames.isImagePath("https://en.wikipedia.org/wiki/Matterhorn#/media/File:Matterhorn_from_Domh%C3%BCtte_-_2.jpg"))
    }
}
