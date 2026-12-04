package ch.opumlabs.opumbrowser.ui.browser

import kotlin.math.ceil

/**
 * How many columns the tab overview uses (2026-12-03, owner's tablet test): on a phone cards stay about 150 dp wide; on
 * a tablet (smallest side 600 dp or more) they aim for about 270 dp (the nearest whole count), so an 11" tablet gets 4
 * in landscape and 3 in portrait instead of 7 small ones. List and simple rows go into columns of 360–560 dp instead of
 * running across the whole screen. Pinching the cards changes the column count by [zoom] steps (fewer = bigger cards).
 */
internal object TabOverviewSizes {
    private const val GAP = 12f
    const val PHONE_CARD = 150f
    const val TABLET_CARD = 270f
    const val ROW_MIN = 360f
    const val ROW_MAX = 560f
    /** Below this height (dp) a wide overview puts its header and buttons in a side rail (a phone on its side). */
    const val RAIL_MAX_HEIGHT = 520
    /** Whether this device can ever show the side rail: its shorter side is under [RAIL_MAX_HEIGHT] (phones, not tablets). */
    fun railPossible(smallestWidthDp: Int): Boolean = smallestWidthDp < RAIL_MAX_HEIGHT
    /** Pinch steps kept: from three fewer to three more columns than the screen's own count. */
    const val ZOOM_MIN = -3
    const val ZOOM_MAX = 3

    /** Card columns for [width] dp; [tablet]: the screen's smallest side is 600 dp or more. */
    fun cardColumns(width: Float, tablet: Boolean, zoom: Int = 0): Int {
        val own = if (tablet) Math.round((width - GAP) / (TABLET_CARD + GAP)).coerceAtLeast(2)
        else ((width - GAP) / (PHONE_CARD + GAP)).toInt().coerceAtLeast(2)
        // never cards narrower than 100 dp
        val most = ((width - GAP) / (100f + GAP)).toInt().coerceAtLeast(1)
        return (own + zoom.coerceIn(ZOOM_MIN, ZOOM_MAX)).coerceIn(1, most.coerceAtLeast(own))
    }

    /** Columns of list / simple rows for [width] dp: rows at most [ROW_MAX] wide, never narrower than [ROW_MIN]. */
    fun rowColumns(width: Float): Int {
        var cols = ceil((width - GAP) / (ROW_MAX + GAP)).toInt().coerceAtLeast(1)
        while (cols > 1 && (width - GAP) / cols - GAP < ROW_MIN) cols--
        return cols
    }

    /** The pinch step after a pinch by [scale] (spread > 1: bigger cards, fewer columns), or [zoom] when it is too small. */
    fun pinched(zoom: Int, scale: Float): Int = when {
        scale > 1.25f -> (zoom - 1).coerceAtLeast(ZOOM_MIN)
        scale < 0.8f -> (zoom + 1).coerceAtMost(ZOOM_MAX)
        else -> zoom
    }

    /** How many cards peek out behind a closed group (the deck): one per further tab, at most two. */
    fun stackEdges(tabs: Int): Int = (tabs - 1).coerceIn(0, 2)
}
