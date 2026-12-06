package ch.opumlabs.opumbrowser.start

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FavouriteLookTest {

    @Test
    fun eachLookHasItsOwnSizeAndColumns() {
        assertEquals(84, FavouriteLook.cellDp(FavouriteLook.ICONS))
        assertEquals(90, FavouriteLook.cellDp(FavouriteLook.CARDS))
        assertEquals(122, FavouriteLook.cellDp(FavouriteLook.LARGE))
        assertEquals(5, FavouriteLook.columns(FavouriteLook.ICONS, false))
        assertEquals(7, FavouriteLook.columns(FavouriteLook.ICONS, true))
        assertEquals(5, FavouriteLook.columns(FavouriteLook.CARDS, true))
        assertEquals(3, FavouriteLook.columns(FavouriteLook.LARGE, false))
        assertFalse(FavouriteLook.card(FavouriteLook.ICONS))
        assertTrue(FavouriteLook.card(FavouriteLook.LARGE))
        assertEquals(14, FavouriteLook.labelSp(FavouriteLook.LARGE))
        // everything fits in the cell: the name (one line) below the disc, the card inside the cell
        for (look in FavouriteLook.ICONS..FavouriteLook.LARGE) {
            assertTrue(FavouriteLook.labelTopDp(look) >= FavouriteLook.discTopDp(look) + FavouriteLook.discDp(look))
            assertTrue(FavouriteLook.labelTopDp(look) + FavouriteLook.labelSp(look) * 3 / 2 <= FavouriteLook.cellDp(look))
            assertTrue(3 + FavouriteLook.cardDp(look) <= FavouriteLook.cellDp(look))
            assertTrue(FavouriteLook.iconDp(look) <= FavouriteLook.discDp(look))
        }
    }

    @Test
    fun anUnknownValueIsCards() {
        assertEquals(FavouriteLook.CARDS, FavouriteLook.valid(7))
        assertEquals(FavouriteLook.CARDS, FavouriteLook.valid(-1))
        assertEquals(90, FavouriteLook.cellDp(42))
        assertEquals(32, FavouriteLook.iconDp(42))
        assertEquals(40, FavouriteLook.discDp(42))
    }
}
