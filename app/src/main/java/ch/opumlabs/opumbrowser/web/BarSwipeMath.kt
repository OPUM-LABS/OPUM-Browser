package ch.opumlabs.opumbrowser.web

import kotlin.math.abs

/**
 * The geometry of a button swipe (2026-12-06, see [BarSwipe]): how far the finger went toward the page, and whether the
 * move is a swipe at all. [direction] is +1 for a bar at the top (the page is below) and -1 for a bar at the bottom.
 * Plain Kotlin (unit tested).
 */
object BarSwipeMath {
    /** The steepest angle from straight toward the page that still counts, as tan: about 35°. */
    private const val MAX_SLANT = 0.7f

    /** The distance toward the page (negative when the finger went the other way). */
    fun toward(direction: Int, startY: Float, y: Float): Float = (y - startY) * direction

    /**
     * True when the move from the start becomes a button swipe: more than [slop] toward the page, and mostly straight
     * (a sideways move stays with the other gestures).
     */
    fun claims(direction: Int, startX: Float, startY: Float, x: Float, y: Float, slop: Float): Boolean {
        val along = toward(direction, startY, y)
        if (along <= slop) return false
        return abs(x - startX) <= along * MAX_SLANT
    }

    /** How far the swipe is, 0 to 1; 1 means letting go now runs the action. */
    fun progress(direction: Int, startY: Float, y: Float, distance: Float): Float {
        if (distance <= 0f) return 1f
        return (toward(direction, startY, y) / distance).coerceIn(0f, 1f)
    }

    /** Letting go here runs the action. */
    fun armed(direction: Int, startY: Float, y: Float, distance: Float): Boolean = progress(direction, startY, y, distance) >= 1f

    /** +1 when the bar's middle is above the screen's middle (swipe down), else -1 (swipe up). */
    fun directionFor(barCenterY: Float, screenHeight: Float): Int = if (barCenterY < screenHeight / 2f) 1 else -1
}
