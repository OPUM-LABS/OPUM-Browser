package ch.opumlabs.opumbrowser.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StickPushTest {
    private val push = StickPush(slop = 8f, dead = 2f).apply { down(100f, 100f) }
    private fun to(y: Float, x: Float = 100f, round: Boolean = false) = push.move(x, y, 56f, round)

    @Test
    fun aSmallMoveIsNoPushYet() {
        to(107f)
        assertFalse(push.on)
        to(109f)
        assertTrue(push.on)
        // just past the dead zone, so it starts slowly
        assertEquals(3f, push.y, 0.001f)
    }

    @Test
    fun turningBackNeedsOnlyASmallMove() {
        to(120f)
        assertEquals(14f, push.y, 0.001f)
        // the middle is 6 behind the first touch: up begins at 104, not at 92
        to(103f)
        assertEquals(-3f, push.y, 0.001f)
        to(109f)
        assertEquals(3f, push.y, 0.001f)
    }

    @Test
    fun theMiddleFollowsAFingerPastAFullPush() {
        to(300f)
        assertEquals(58f, push.y, 0.001f)
        // back by 10: slower at once
        to(290f)
        assertEquals(48f, push.y, 0.001f)
    }

    @Test
    fun aFullPushIsARoundOne() {
        to(400f, 400f, round = true)
        assertEquals(58f, push.far, 0.001f)
        assertEquals(push.x, push.y, 0.001f)
        // up and down only: drifting sideways does not take anything from it
        push.down(100f, 100f)
        to(400f, 400f)
        assertEquals(58f, push.y, 0.001f)
    }

    @Test
    fun aNewTouchStartsAfresh() {
        to(300f)
        push.down(50f, 50f)
        assertFalse(push.on)
        assertEquals(0f, push.far, 0f)
    }
}
