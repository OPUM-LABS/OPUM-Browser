package ch.opumlabs.opumbrowser.web

import kotlin.math.abs

/**
 * Split screen geometry (2026-12-07), pure so it can be unit tested: the two halves' bounds in the page area, where the
 * divider snaps and when a drag closes a half. Side by side when the area is wider than tall, else one above the other.
 * [ratio] is the first half's share (left / top; on the right in right-to-left layouts).
 */
object SplitMath {
    /** A half's bounds in px (left, top, right, bottom), like Android's Rect but usable in plain unit tests. */
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width: Int get() = right - left
        val height: Int get() = bottom - top
        fun contains(x: Float, y: Float): Boolean = x >= left && x < right && y >= top && y < bottom
    }

    const val MIN_RATIO = 0.12f
    const val MAX_RATIO = 0.88f
    val SNAPS = floatArrayOf(1f / 3f, 0.5f, 2f / 3f)
    /** A snap point pulls within this share of the area. */
    const val SNAP_PULL = 0.035f

    fun sideBySide(width: Int, height: Int): Boolean = width > height

    /**
     * The length the divider is measured along: one above the other, the bottom [covered] px (under the bottom bar)
     * don't count, so ½ is the middle of what can be seen and a half closes before the finger reaches the bar. The
     * second half still runs under the bar, as a single page does.
     */
    private fun axis(width: Int, height: Int, covered: Int): Int =
        if (sideBySide(width, height)) width else (height - covered.coerceAtLeast(0)).coerceAtLeast(height / 2)

    /** The divider's position along the split axis (px from the start of that axis) for [ratio]. */
    fun dividerAt(width: Int, height: Int, ratio: Float, gap: Int, rtl: Boolean, covered: Int = 0): Int {
        val side = sideBySide(width, height)
        val length = axis(width, height, covered)
        val first = ((length - gap) * ratio.coerceIn(MIN_RATIO, MAX_RATIO)).toInt()
        return if (side && rtl) length - first - gap else first
    }

    /** Bounds of the first and the second half; [gap] px between them for the divider. */
    fun halves(width: Int, height: Int, ratio: Float, gap: Int, rtl: Boolean, covered: Int = 0): Pair<Box, Box> {
        val side = sideBySide(width, height)
        val length = axis(width, height, covered)
        val firstLen = ((length - gap) * ratio.coerceIn(MIN_RATIO, MAX_RATIO)).toInt()
        val secondStart = firstLen + gap
        return if (side) {
            val a = Box(0, 0, firstLen, height)
            val b = Box(secondStart, 0, width, height)
            if (rtl) Pair(Box(width - firstLen, 0, width, height), Box(0, 0, width - secondStart, height)) else Pair(a, b)
        } else {
            Pair(Box(0, 0, width, firstLen), Box(0, secondStart, width, height))
        }
    }

    /** The ratio for a finger at [pos] px along the split axis (the divider's centre follows the finger). */
    fun ratioAt(width: Int, height: Int, pos: Float, gap: Int, rtl: Boolean, covered: Int = 0): Float {
        val side = sideBySide(width, height)
        val length = axis(width, height, covered).toFloat()
        val usable = (length - gap).coerceAtLeast(1f)
        val along = if (side && rtl) length - pos else pos
        return (along - gap / 2f) / usable
    }

    /** [ratio] pulled to a nearby snap point (⅓, ½, ⅔), else unchanged; kept inside the allowed range. */
    fun snapped(ratio: Float): Float {
        for (snap in SNAPS) if (abs(ratio - snap) <= SNAP_PULL) return snap
        return ratio.coerceIn(MIN_RATIO, MAX_RATIO)
    }

    /** Which snap point [ratio] sits on, or -1. */
    fun snapIndex(ratio: Float): Int = SNAPS.indexOfFirst { abs(it - ratio) < 0.001f }

    /** Letting go at [ratio] closes a half: 1 the first (dragged to its start), 2 the second, 0 none. */
    fun closes(ratio: Float): Int = when {
        ratio < MIN_RATIO -> 1
        ratio > MAX_RATIO -> 2
        else -> 0
    }

    /** "split:0.50:h" (h: the list item is the first half, t: the second) — the tab row's spare column. */
    fun encode(ratio: Float, headFirst: Boolean): String =
        "split:" + String.format(java.util.Locale.ROOT, "%.3f", ratio.coerceIn(MIN_RATIO, MAX_RATIO)) + ":" + (if (headFirst) "h" else "t")

    /** Ratio and head-first read back from [encode]; null when [text] is not a split. */
    fun decode(text: String?): Pair<Float, Boolean>? {
        if (text == null || !text.startsWith("split:")) return null
        val parts = text.split(':')
        val ratio = parts.getOrNull(1)?.toFloatOrNull() ?: return null
        return Pair(ratio.coerceIn(MIN_RATIO, MAX_RATIO), parts.getOrNull(2) != "t")
    }
}
