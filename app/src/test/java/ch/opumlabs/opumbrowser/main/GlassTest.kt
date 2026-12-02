package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassTest {
    @After
    fun back() = BrowserSettings.editLocal { set(BrowserSettings.glass, true) }

    @Test
    fun glassBarsAreAlwaysALittleSeeThroughButReadable() {
        BrowserSettings.editLocal { set(BrowserSettings.glass, true) }
        assertEquals(20, Glass.barAlpha(0))
        assertEquals(55, Glass.barAlpha(90))
        assertEquals(55, Glass.barAlpha(200))
        BrowserSettings.editLocal { set(BrowserSettings.glass, false) }
        // off: the slider as set
        assertEquals(0, Glass.barAlpha(0))
        assertEquals(70, Glass.barAlpha(70))
    }

    @Test
    fun edgeIsLightOnDarkGlass() {
        assertEquals(0x33FFFFFF, Glass.edgeFor(0xFF1C1D22.toInt()))
        assertEquals(0x1A000000, Glass.edgeFor(0xFFF1F2F5.toInt()))
    }

    @Test
    fun boxBlurKeepsEvenColourAndSpreadsAPoint() {
        val w = 9
        val even = IntArray(w * 3) { 0xFF336699.toInt() }
        val out = IntArray(w * 3)
        Glass.boxPass(even, out, w, 3, 2, horizontal = true)
        assertTrue(out.all { it == 0xFF336699.toInt() })
        val dot = IntArray(w) { 0xFF000000.toInt() }
        dot[4] = 0xFFFFFFFF.toInt()
        val spread = IntArray(w)
        Glass.boxPass(dot, spread, w, 1, 2, horizontal = true)
        // 255 / 5 in each colour over five pixels round the dot
        assertEquals(0xFF333333.toInt(), spread[2])
        assertEquals(0xFF333333.toInt(), spread[6])
        assertEquals(0xFF000000.toInt(), spread[1])
    }
}
