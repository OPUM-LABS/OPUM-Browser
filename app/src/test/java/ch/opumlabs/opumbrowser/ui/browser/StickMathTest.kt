package ch.opumlabs.opumbrowser.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickMathTest {
    @Test
    fun deadZoneThenFasterTheFurther() {
        assertEquals(0f, StickMath.strength(8f, 8f, 46f), 0f)
        assertEquals(0f, StickMath.speed(0f, 100), 0f)
        assertEquals(0.5f, StickMath.strength(-31f, 8f, 46f), 0.001f)
        assertEquals(1f, StickMath.strength(500f, 8f, 46f), 0f)
        val half = StickMath.speed(0.5f, 100)
        assertEquals(StickMath.FAST, StickMath.speed(1f, 100), 0.1f)
        // a curve: half a push is well below half the speed
        assertTrue(half > StickMath.SLOW && half < StickMath.FAST / 3)
        assertEquals(half / 2, StickMath.speed(0.5f, 50), 0.1f)
    }

    @Test
    fun slowIsEasyToHit() {
        fun at(dp: Float) = StickMath.speed(StickMath.strength(8f + dp, 8f, StickMath.REACH), 100)
        // a third of the way stays at reading speed, two thirds are still well below the fastest
        assertTrue(at(10f) < 50f)
        assertTrue(at(20f) < 160f)
        assertTrue(at(37f) < StickMath.FAST / 3)
        assertEquals(StickMath.FAST, at(StickMath.REACH), 0.1f)
    }

    @Test
    fun staysWithItsDirection() {
        assertFalse(StickMath.sideways(50f, 10f, null, allowed = false))
        assertTrue(StickMath.sideways(50f, 10f, null, allowed = true))
        // started up and down: a slightly stronger side push does not turn it
        assertFalse(StickMath.sideways(50f, 40f, false, allowed = true))
        assertTrue(StickMath.sideways(70f, 40f, false, allowed = true))
        assertTrue(StickMath.sideways(40f, 50f, true, allowed = true))
        assertFalse(StickMath.sideways(40f, 70f, true, allowed = true))
    }

    @Test
    fun goesInEveryDirection() {
        fun check(x: Float, y: Float, dx: Float, dy: Float) {
            val (a, b) = StickMath.direction(dx, dy)
            assertEquals(x, a, 0.001f)
            assertEquals(y, b, 0.001f)
        }
        check(0f, 0f, 0f, 0f)
        val half = 0.7071f
        check(half, half, 40f, 40f)
        check(-half, half, -40f, 40f)
        check(-half, -half, -40f, -40f)
        // nearly straight is straight
        check(0f, 1f, 8f, 50f)
        check(-1f, 0f, -50f, 8f)
        // as fast in every direction, and no step anywhere around the circle
        var last = StickMath.direction(0f, -1f)
        for (degree in 1..360) {
            val turn = Math.toRadians(degree.toDouble())
            val now = StickMath.direction(kotlin.math.sin(turn).toFloat(), -kotlin.math.cos(turn).toFloat())
            assertEquals(1f, kotlin.math.hypot(now.first, now.second), 0.001f)
            assertTrue("step at $degree", kotlin.math.hypot(now.first - last.first, now.second - last.second) < 0.03f)
            last = now
        }
    }

    @Test
    fun keepsItsPlaceWhenTheScreenTurns() {
        assertEquals(930, StickMath.place(1f, 10, 1000, 70))
        assertEquals(2270, StickMath.place(1f, 10, 2340, 70))
        assertEquals(10, StickMath.place(-3f, 10, 1000, 70))
        // no room at all: at the start
        assertEquals(10, StickMath.place(0.5f, 10, 60, 70))
    }

    @Test
    fun movesWithTheFinger() {
        val part = StickMath.moved(0.5f, 92f, 10, 1000, 70)
        assertEquals(0.6f, part, 0.001f)
        assertEquals(StickMath.place(0.5f, 10, 1000, 70) + 92, StickMath.place(part, 10, 1000, 70))
        assertEquals(1f, StickMath.moved(0.9f, 5000f, 10, 1000, 70), 0f)
        assertEquals(0.4f, StickMath.moved(0.4f, 20f, 10, 60, 70), 0f)
    }

    @Test
    fun staysAmongTheCards() {
        // a rail of 300 px on the left, buttons below 1800
        assertEquals(300, StickMath.place(StickMath.kept(0f, 10, 1000, 300, 1000, 70), 10, 1000, 70))
        assertEquals(1730, StickMath.place(StickMath.kept(1f, 10, 2340, 100, 1800, 70), 10, 2340, 70))
        assertEquals(0.5f, StickMath.kept(0.5f, 10, 2340, 100, 1800, 70), 0f)
    }

    // two columns of cards 100 wide and 200 high, with gaps of 10
    private val cards = (0 until 5).map { i ->
        val left = (i % 2) * 110f
        val top = (i / 2) * 210f
        StickSlot("card$i", i, left, top, left + 100f, top + 200f)
    }

    @Test
    fun thePickStaysNearTheMiddle() {
        // above the middle and pushed down: to the middle first, the rest scrolls the view
        assertEquals(500f to 20f, StickMath.steer(480f, 40f, 1000f))
        assertEquals(140f to 0f, StickMath.steer(100f, 40f, 1000f))
        assertEquals(500f to 40f, StickMath.steer(500f, 40f, 1000f))
        assertEquals(500f to -10f, StickMath.steer(510f, -20f, 1000f))
        assertEquals(400f to -20f, StickMath.steer(400f, -20f, 1000f))
    }

    @Test
    fun picksTheCardAtThePoint() {
        assertEquals("card0", StickMath.nearest(cards, 50f, 100f)?.key)
        assertEquals("card3", StickMath.nearest(cards, 160f, 300f)?.key)
        // an empty place in the last row: the card next to it
        assertEquals("card4", StickMath.nearest(cards, 130f, 600f)?.key)
        assertEquals(null, StickMath.nearest(emptyList(), 0f, 0f))
    }

    @Test
    fun aNudgeIsOneCard() {
        assertEquals("card1", StickMath.neighbour(cards, cards[0], 1, 0)?.key)
        assertEquals("card2", StickMath.neighbour(cards, cards[0], 0, 1)?.key)
        assertEquals("card1", StickMath.neighbour(cards, cards[3], 0, -3)?.key)
        assertEquals("card4", StickMath.neighbour(cards, cards[3], 0, 1)?.key)
        assertEquals(null, StickMath.neighbour(cards, cards[1], 1, 0))
        assertEquals(null, StickMath.neighbour(cards, cards[4], 0, 1))
    }

    @Test
    fun showsThePickWhole() {
        assertEquals(0f, StickMath.overhang(10f, 210f, 1000f), 0f)
        assertEquals(-30f, StickMath.overhang(-30f, 170f, 1000f), 0f)
        assertEquals(60f, StickMath.overhang(860f, 1060f, 1000f), 0f)
        assertEquals(40f, StickMath.overhang(40f, 1240f, 1000f), 0f)
    }

    @Test
    fun zoomGrowsUpwardsAndWithThePush() {
        assertEquals(1f, StickMath.zoom(0f, -10f, 0.016f), 0f)
        assertTrue(StickMath.zoom(0.5f, -10f, 0.016f) > 1f)
        assertTrue(StickMath.zoom(0.5f, 10f, 0.016f) < 1f)
        assertTrue(StickMath.zoom(1f, -10f, 0.016f) > StickMath.zoom(0.3f, -10f, 0.016f))
        // up and down for as long undo each other
        assertEquals(1f, StickMath.zoom(0.7f, -10f, 0.5f) * StickMath.zoom(0.7f, 10f, 0.5f), 0.001f)
    }
}
