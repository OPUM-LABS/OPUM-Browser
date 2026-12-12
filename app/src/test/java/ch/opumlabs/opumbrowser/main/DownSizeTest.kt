package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.dialog.DownSizes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The size shown before a download: which pieces of a stream are asked for, and the names of its qualities. */
class DownSizeTest {
    @Test
    fun piecesAreSpreadOverTheStream() {
        assertEquals(listOf(0), MainDownSize.samplePlaces(1))
        assertEquals(listOf(0, 1, 2), MainDownSize.samplePlaces(3))
        assertEquals(listOf(12, 37, 62, 87), MainDownSize.samplePlaces(100))
        assertEquals(emptyList<Int>(), MainDownSize.samplePlaces(0))
    }

    @Test
    fun qualitiesAreNamedByTheirShortSide() {
        assertEquals("1080p", DownSizes.shortName("1920x1080"))
        assertEquals("1080p", DownSizes.shortName("1080x1920"))
        assertNull(DownSizes.shortName("1920x1080 (2)"))
        assertNull(DownSizes.shortName("HD"))
        assertNull(DownSizes.shortName(null))
    }
}
