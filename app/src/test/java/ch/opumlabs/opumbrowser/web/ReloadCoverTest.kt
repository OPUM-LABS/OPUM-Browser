package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertNull
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReloadCoverTest {
    @Test
    fun keepsTheTabsLeftMostRecently() {
        val (keep, drop) = ReloadCover.keepOrder(listOf("b", "c", "d"), "a", 3)
        assertEquals(listOf("a", "b", "c"), keep)
        assertEquals(listOf("d"), drop)
    }

    @Test
    fun aTabLeftAgainMovesToTheFrontOnce() {
        val (keep, drop) = ReloadCover.keepOrder(listOf("b", "a", "c"), "a", 5)
        assertEquals(listOf("a", "b", "c"), keep)
        assertTrue(drop.isEmpty())
    }

    @Test
    fun pictureFitsOnlyTheSameShape() {
        assertTrue(ReloadCover.fits(1080, 2000, 1080, 2000))
        // the bars came or went: a few percent taller or shorter still fits
        assertTrue(ReloadCover.fits(1080, 2000, 1080, 2060))
        // the phone was turned
        assertFalse(ReloadCover.fits(1080, 2000, 2000, 1080))
        assertFalse(ReloadCover.fits(0, 0, 1080, 2000))
    }
}

class ReloadCoverMatchTest {
    @Test
    fun onlyAPictureOfThePageThatLoadsAgain() {
        assertTrue(ReloadCover.matches("https://a.example/x", 1200, "https://a.example/x/", 1210))
        // the tab went on to another page since the picture
        assertFalse(ReloadCover.matches("https://www.google.com/search?q=hallo", 0, "https://buymeacoffee.com/opum_labs", 0))
        // scrolled on since the picture
        assertFalse(ReloadCover.matches("https://a.example/x", 0, "https://a.example/x", 900))
        assertFalse(ReloadCover.matches(null, 0, "https://a.example/x", 0))
    }

    @Test
    fun visiblePartOfAFrameReachingUnderTheScreen() {
        // the page runs 126 px under the lower edge (it slides under the hiding bars): the part on screen
        assertArrayEquals(intArrayOf(0, 189, 1080, 2400), ReloadCover.visiblePart(0, 189, 1080, 2526, 1080, 2400))
        // wholly on screen: itself
        assertArrayEquals(intArrayOf(0, 189, 1080, 2274), ReloadCover.visiblePart(0, 189, 1080, 2274, 1080, 2400))
        // mostly off screen or not at all: none
        assertNull(ReloadCover.visiblePart(0, 1500, 1080, 3900, 1080, 2400))
        assertNull(ReloadCover.visiblePart(1080, 0, 2160, 2400, 1080, 2400))
        assertNull(ReloadCover.visiblePart(0, 0, 0, 0, 1080, 2400))
    }
}
