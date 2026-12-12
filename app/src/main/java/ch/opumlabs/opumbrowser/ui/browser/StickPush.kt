package ch.opumlabs.opumbrowser.ui.browser

import kotlin.math.hypot
import kotlin.math.min

/**
 * How far and which way the finger pushes the scroll stick ([StickView]), in px from the knob's middle.
 *
 * It starts once the finger has gone [slop] (until then it may be a tap or a hold). From there the middle moves up behind
 * the finger, so only [dead] px around it do nothing: turning back used to mean going through the whole slop twice. Past a
 * full push ([dead] + reach) the middle follows the finger, so turning back slows down at once (owner, 2026-12-12).
 */
class StickPush(private val slop: Float, val dead: Float) {
    private var middleX = 0f
    private var middleY = 0f

    var x = 0f
        private set
    var y = 0f
        private set
    val far: Float get() = hypot(x, y)

    /** The finger has gone far enough to be a push. */
    var on = false
        private set

    fun down(fingerX: Float, fingerY: Float) {
        middleX = fingerX
        middleY = fingerY
        x = 0f
        y = 0f
        on = false
    }

    /** The finger is at [fingerX], [fingerY]; a full push is [reach] past the dead zone, [round]: in any direction, else along each side. */
    fun move(fingerX: Float, fingerY: Float, reach: Float, round: Boolean) {
        x = fingerX - middleX
        y = fingerY - middleY
        if (!on) {
            if (far <= slop) return
            on = true
            val part = (far - (slop - dead)) / far
            put(x * part, y * part)
        }
        val full = dead + reach
        if (round) {
            val part = min(1f, full / far.coerceAtLeast(1f))
            put(x * part, y * part)
        } else {
            put(x.coerceIn(-full, full), y.coerceIn(-full, full))
        }
    }

    /** Moves the middle so that the push is [toX], [toY]. */
    private fun put(toX: Float, toY: Float) {
        middleX += x - toX
        middleY += y - toY
        x = toX
        y = toY
    }
}
