package ch.opumlabs.opumbrowser.ui.browser

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/** The scroll stick's numbers ([StickView], 2026-12-12): how far a push scrolls, which way, and where the stick sits. */
object StickMath {
    /** Scrolling speed in dp per second just past the dead zone, and at a full push (at 100 %). */
    const val SLOW = 30f
    const val FAST = 2600f

    /** The finger's way from the dead zone to a full push, in dp (on a large stick longer, [StickView]). */
    const val REACH = 56f

    /**
     * How steeply the speed grows with the push: the first third of the way is for reading speeds (owner, 2026-12-12: slow
     * was hard to hit with 2.2 and a way of 46 dp).
     */
    private const val CURVE = 3f

    /** How far off straight (in degrees) a push still goes straight. */
    private const val STRAIGHT = 12f

    /** Zooming: the growth per second (e to the power of it) just past the dead zone, and at a full push (twice in half a second). */
    private const val ZOOM_SLOW = 0.12f
    private const val ZOOM_FAST = 1.4f
    private const val ZOOM_CURVE = 1.6f

    /** The finger's way past [slop] (the dead zone) as 0–1 of [reach]. */
    fun strength(distance: Float, slop: Float, reach: Float): Float =
        if (reach <= 0f) 0f else ((abs(distance) - slop) / reach).coerceIn(0f, 1f)

    /** dp per second for a push of [strength] (0–1) with the speed setting [percent]; 0 in the dead zone. */
    fun speed(strength: Float, percent: Int): Float =
        if (strength <= 0f) 0f else (SLOW + (FAST - SLOW) * strength.coerceAtMost(1f).pow(CURVE)) * percent / 100f

    /** How much larger (or smaller, [push] downwards) a frame of [seconds] makes things at a push of [strength] (0–1). */
    fun zoom(strength: Float, push: Float, seconds: Float): Float {
        if (strength <= 0f) return 1f
        val rate = ZOOM_SLOW + (ZOOM_FAST - ZOOM_SLOW) * strength.coerceAtMost(1f).pow(ZOOM_CURVE)
        return exp((if (push < 0f) rate else -rate) * seconds)
    }

    /**
     * Whether a push of [dx], [dy] scrolls sideways: the stronger direction, and it stays with the one it has ([was],
     * null at the start) until the other is clearly stronger, so a slanted push does not flicker between them.
     */
    fun sideways(dx: Float, dy: Float, was: Boolean?, allowed: Boolean): Boolean {
        if (!allowed) return false
        val x = abs(dx)
        val y = abs(dy)
        return when (was) {
            null -> x > y
            true -> y <= x * 1.5f
            false -> x > y * 1.5f
        }
    }

    /**
     * The direction of a push of [dx], [dy] in any direction, as the sides of a triangle with a longest side of 1. Nearly
     * straight ([STRAIGHT] degrees) is straight, so a page read downwards does not drift sideways; from there the
     * direction turns evenly up to the slanted one, without a step.
     */
    fun direction(dx: Float, dy: Float): Pair<Float, Float> {
        if (hypot(dx, dy) == 0f) return 0f to 0f
        val across = abs(dx) > abs(dy)
        val off = atan2(minOf(abs(dx), abs(dy)), maxOf(abs(dx), abs(dy))) * 180f / PI.toFloat()
        val turned = ((off - STRAIGHT).coerceAtLeast(0f) * 45f / (45f - STRAIGHT)) * PI.toFloat() / 180f
        val x = if (across) cos(turned) else sin(turned)
        val y = if (across) sin(turned) else cos(turned)
        return (if (dx < 0f) -x else x) to (if (dy < 0f) -y else y)
    }

    /** Where a stick of [side] px goes between [from] and [to] for its stored place [part] (0–1 of the free way). */
    fun place(part: Float, from: Int, to: Int, side: Int): Int =
        from + (part.coerceIn(0f, 1f) * (to - from - side).coerceAtLeast(0)).roundToInt()

    /** [part] (of the way from [from] to [to]) held back so that the stick stays between [keepFrom] and [keepTo]. */
    fun kept(part: Float, from: Int, to: Int, keepFrom: Int, keepTo: Int, side: Int): Float {
        val free = to - from - side
        if (free <= 0) return part
        val low = ((keepFrom - from).toFloat() / free).coerceIn(0f, 1f)
        val high = ((keepTo - side - from).toFloat() / free).coerceIn(low, 1f)
        return part.coerceIn(low, high)
    }

    /** [part] after moving [by] px between [from] and [to]. */
    fun moved(part: Float, by: Float, from: Int, to: Int, side: Int): Float {
        val free = to - from - side
        return if (free <= 0) part else (part + by / free).coerceIn(0f, 1f)
    }

    /**
     * Moves the picked point at [y] by [dy] in a view [height] high: first towards the middle, the rest is for the view to
     * scroll. Returns the new point and that rest.
     */
    fun steer(y: Float, dy: Float, height: Float): Pair<Float, Float> {
        val toMiddle = height / 2f - y
        val own = if (toMiddle * dy <= 0f) 0f else if (abs(toMiddle) < abs(dy)) toMiddle else dy
        return (y + own) to (dy - own)
    }

    /** The card at [x], [y], or the nearest one. */
    fun nearest(slots: List<StickSlot>, x: Float, y: Float): StickSlot? = slots.minByOrNull {
        val dx = maxOf(it.left - x, x - it.right, 0f)
        val dy = maxOf(it.top - y, y - it.bottom, 0f)
        dx * dx + dy * dy
    }

    /** The next card from [slot] to the side ([dx]) or up / down ([dy]), as seen on the screen; null at the edge. */
    fun neighbour(slots: List<StickSlot>, slot: StickSlot, dx: Int, dy: Int): StickSlot? =
        if (dx != 0) {
            slots.filter { abs(it.y - slot.y) < (slot.bottom - slot.top) / 2f && (it.x - slot.x) * dx > 1f }.minByOrNull { abs(it.x - slot.x) }
        } else {
            val rows = slots.filter { (it.y - slot.y) * dy > 1f && abs(it.y - slot.y) > (slot.bottom - slot.top) / 2f }
            val next = rows.minOfOrNull { abs(it.y - slot.y) } ?: 0f
            rows.filter { abs(it.y - slot.y) < next + 1f }.minByOrNull { abs(it.x - slot.x) }
        }

    /** How far a card from [top] to [bottom] sticks out of a view [height] high (up: negative); its top edge comes first. */
    fun overhang(top: Float, bottom: Float, height: Float): Float = when {
        top < 0f || bottom - top > height -> top
        bottom > height -> bottom - height
        else -> 0f
    }
}
