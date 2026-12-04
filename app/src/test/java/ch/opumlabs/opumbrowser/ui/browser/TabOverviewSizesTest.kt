package ch.opumlabs.opumbrowser.ui.browser

import org.junit.Assert.assertEquals
import org.junit.Test

class TabOverviewSizesTest {
    @Test
    fun phonesKeepTheirColumns() {
        assertEquals(2, TabOverviewSizes.cardColumns(411f, tablet = false))
        assertEquals(5, TabOverviewSizes.cardColumns(915f, tablet = false))
    }

    @Test
    fun tabletsGetBiggerCards() {
        // 11" tablet: 1280 x 800 dp
        assertEquals(4, TabOverviewSizes.cardColumns(1280f, tablet = true))
        assertEquals(3, TabOverviewSizes.cardColumns(800f, tablet = true))
        assertEquals(2, TabOverviewSizes.cardColumns(600f, tablet = true))
    }

    @Test
    fun pinchChangesColumnsWithinLimits() {
        assertEquals(3, TabOverviewSizes.cardColumns(1280f, tablet = true, zoom = -1))
        assertEquals(1, TabOverviewSizes.cardColumns(411f, tablet = false, zoom = -3))
        // never cards narrower than 100 dp
        assertEquals(3, TabOverviewSizes.cardColumns(360f, tablet = false, zoom = 3))
        assertEquals(-1, TabOverviewSizes.pinched(0, 1.5f))
        assertEquals(1, TabOverviewSizes.pinched(0, 0.6f))
        assertEquals(0, TabOverviewSizes.pinched(0, 1.1f))
        assertEquals(TabOverviewSizes.ZOOM_MIN, TabOverviewSizes.pinched(TabOverviewSizes.ZOOM_MIN, 2f))
    }

    @Test
    fun rowsGoIntoColumnsOnWideScreens() {
        assertEquals(1, TabOverviewSizes.rowColumns(411f))
        assertEquals(2, TabOverviewSizes.rowColumns(800f))
        assertEquals(3, TabOverviewSizes.rowColumns(1280f))
    }

    @Test
    fun onlyPhonesGetTheSideRail() {
        assertEquals(true, TabOverviewSizes.railPossible(411))
        assertEquals(false, TabOverviewSizes.railPossible(800))
    }

    @Test
    fun deckShowsAtMostTwoCardsBehind() {
        assertEquals(0, TabOverviewSizes.stackEdges(1))
        assertEquals(1, TabOverviewSizes.stackEdges(2))
        assertEquals(2, TabOverviewSizes.stackEdges(9))
    }
}
