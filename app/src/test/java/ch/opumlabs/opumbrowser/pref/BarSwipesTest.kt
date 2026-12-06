package ch.opumlabs.opumbrowser.pref

import ch.opumlabs.opumbrowser.web.BarSwipeMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarSwipesTest {

    @Test
    fun parseAndFormatKeepOnlyRealActions() {
        val map = BarSwipes.parse(" 30:70, 1:30 ,63:0,x:5,7:, 2000:44")
        assertEquals(mapOf(30 to 70, 1 to 30, 2000 to 44), map)
        assertEquals("1:30,30:70,2000:44", BarSwipes.format(map))
        assertEquals(emptyMap<Int, Int>(), BarSwipes.parse(""))
        assertEquals(30, BarSwipes.actionFor("1:30", 1))
        assertEquals(0, BarSwipes.actionFor("1:30", 63))
    }

    @Test
    fun oldBottomSwipesMoveToTheirButtons() {
        assertEquals(mapOf(28 to 44, 2 to 65), BarSwipes.migrate("26,27,28,29,30,2", "0,0,44,0,0,65"))
        // lists of different lengths: matched as far as both go
        assertEquals(mapOf(26 to 3), BarSwipes.migrate("26,27", "3,0,5,9"))
        assertEquals(emptyMap<Int, Int>(), BarSwipes.migrate("26,27,28", "0,0,0"))
        assertEquals(emptyMap<Int, Int>(), BarSwipes.migrate(null, null))
    }

    @Test
    fun aSwipeIsMostlyStraightTowardThePage() {
        // bottom bar: up is toward the page
        assertTrue(BarSwipeMath.claims(-1, 100f, 1000f, 110f, 960f, 20f))
        assertFalse(BarSwipeMath.claims(-1, 100f, 1000f, 100f, 1040f, 20f)) // away from the page
        assertFalse(BarSwipeMath.claims(-1, 100f, 1000f, 160f, 970f, 20f)) // mostly sideways
        assertFalse(BarSwipeMath.claims(-1, 100f, 1000f, 100f, 990f, 20f)) // not past the slop
        // top bar: down is toward the page
        assertTrue(BarSwipeMath.claims(1, 100f, 100f, 90f, 140f, 20f))
    }

    @Test
    fun progressArmsAtTheDistanceAndSlidingBackDisarms() {
        assertEquals(0.5f, BarSwipeMath.progress(1, 100f, 150f, 100f), 0.001f)
        assertFalse(BarSwipeMath.armed(1, 100f, 150f, 100f))
        assertTrue(BarSwipeMath.armed(1, 100f, 210f, 100f))
        assertFalse(BarSwipeMath.armed(1, 100f, 120f, 100f)) // slid back
        assertEquals(0f, BarSwipeMath.progress(-1, 1000f, 1100f, 100f), 0.001f)
        assertEquals(1, BarSwipeMath.directionFor(120f, 2400f))
        assertEquals(-1, BarSwipeMath.directionFor(2300f, 2400f))
    }
}
