package ch.opumlabs.opumbrowser.web

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SplitMathTest {
    @Test
    fun halvesSideBySide() {
        val (a, b) = SplitMath.halves(1000, 600, 0.5f, 20, rtl = false)
        assertEquals(SplitMath.Box(0, 0, 490, 600), a)
        assertEquals(SplitMath.Box(510, 0, 1000, 600), b)
        val (ra, rb) = SplitMath.halves(1000, 600, 0.5f, 20, rtl = true)
        assertEquals(SplitMath.Box(510, 0, 1000, 600), ra)
        assertEquals(SplitMath.Box(0, 0, 490, 600), rb)
    }

    @Test
    fun halvesStacked() {
        assertFalse(SplitMath.sideBySide(600, 1000))
        val (a, b) = SplitMath.halves(600, 1000, 1f / 3f, 20, rtl = true)
        assertEquals(SplitMath.Box(0, 0, 600, 326), a)
        assertEquals(SplitMath.Box(0, 346, 600, 1000), b)
        assertEquals(326, SplitMath.dividerAt(600, 1000, 1f / 3f, 20, rtl = false))
    }

    @Test
    fun ratioFollowsFinger() {
        assertEquals(0.5f, SplitMath.ratioAt(1000, 600, 500f, 20, rtl = false), 0.001f)
        assertEquals(0.25f, SplitMath.ratioAt(1000, 600, 255f, 20, rtl = false), 0.001f)
        // right-to-left: the first half is on the right
        assertEquals(0.25f, SplitMath.ratioAt(1000, 600, 745f, 20, rtl = true), 0.001f)
    }

    @Test
    fun snapsAndCloses() {
        assertEquals(0.5f, SplitMath.snapped(0.52f), 0f)
        assertEquals(1f / 3f, SplitMath.snapped(0.36f), 0f)
        assertEquals(0.42f, SplitMath.snapped(0.42f), 0f)
        assertEquals(SplitMath.MIN_RATIO, SplitMath.snapped(0.02f), 0f)
        assertEquals(1, SplitMath.snapIndex(0.5f))
        assertEquals(-1, SplitMath.snapIndex(0.42f))
        assertEquals(1, SplitMath.closes(0.05f))
        assertEquals(2, SplitMath.closes(0.95f))
        assertEquals(0, SplitMath.closes(0.5f))
    }

    @Test
    fun encodeDecode() {
        assertEquals("split:0.500:h", SplitMath.encode(0.5f, true))
        assertEquals(Pair(0.667f, false), SplitMath.decode(SplitMath.encode(2f / 3f, false))?.let { Pair(Math.round(it.first * 1000) / 1000f, it.second) })
        assertNull(SplitMath.decode(null))
        assertNull(SplitMath.decode("other"))
        assertTrue(SplitMath.decode("split:0.4")?.second == true)
    }

    @Test
    fun bottomBarCoverIsLeftOut() {
        // one above the other, 200 px under the bottom bar: ½ is the middle of the 1000 px that show
        val (first, second) = SplitMath.halves(600, 1200, 0.5f, 20, rtl = false, covered = 200)
        assertEquals(490, first.bottom)
        assertEquals(510, second.top)
        // the second half still reaches the bottom (under the bar)
        assertEquals(1200, second.bottom)
        assertEquals(490, SplitMath.dividerAt(600, 1200, 0.5f, 20, rtl = false, covered = 200))
        assertEquals(0.5f, SplitMath.ratioAt(600, 1200, 500f, 20, rtl = false, covered = 200), 0.001f)
        // a finger just above the bar closes the second half
        assertEquals(2, SplitMath.closes(SplitMath.ratioAt(600, 1200, 980f, 20, rtl = false, covered = 200)))
        // side by side the bar covers both halves alike: no change
        assertEquals(SplitMath.dividerAt(1200, 600, 0.5f, 20, rtl = false), SplitMath.dividerAt(1200, 600, 0.5f, 20, rtl = false, covered = 200))
    }
}
