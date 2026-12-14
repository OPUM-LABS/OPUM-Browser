package ch.opumlabs.opumbrowser.start

/**
 * How the start page's favourites look (2026-12-06, replaces the "Big icon" switch): [ICONS] round icons with the name
 * under them and no card, [CARDS] the icon on a card, [LARGE] big cards for big touch targets. Each
 * look has its own cell size and column count; the columns can still be changed after picking a look. Plain Kotlin
 * (unit tested); [current] reads `ZtriSettings.quickLook`.
 */
object FavouriteLook {
    const val ICONS = 0
    const val CARDS = 1
    const val LARGE = 2

    /** A stored value that is not a look becomes [CARDS]. */
    fun valid(look: Int): Int = if (look in ICONS..LARGE) look else CARDS

    /** Height of a favourite's cell (dp). */
    fun cellDp(look: Int): Int = when (valid(look)) {
        ICONS -> 84
        LARGE -> 122
        else -> 90
    }

    /** Size of the favourite's icon (dp), centred where the disc of [discDp] is. */
    fun iconDp(look: Int): Int = when (valid(look)) {
        ICONS -> 32
        LARGE -> 44
        else -> 32
    }

    /** Size of the round ground under the icon (dp); with a card only the add button has it. */
    fun discDp(look: Int): Int = when (valid(look)) {
        ICONS -> 52
        LARGE -> 56
        else -> 40
    }

    /** Space above the disc (dp). */
    fun discTopDp(look: Int): Int = when (valid(look)) {
        ICONS -> 6
        LARGE -> 14
        else -> 10
    }

    /** Space above the name (dp). */
    fun labelTopDp(look: Int): Int = when (valid(look)) {
        ICONS -> 62
        LARGE -> 80
        else -> 54
    }

    /** Height of the card behind the favourite (dp), 0 without a card. */
    fun cardDp(look: Int): Int = when (valid(look)) {
        ICONS -> 0
        LARGE -> 108
        else -> 76
    }

    /** Size of the name (sp). */
    fun labelSp(look: Int): Int = if (valid(look) == LARGE) 14 else 12

    /** The favourite sits on a card. */
    fun card(look: Int): Boolean = cardDp(look) > 0

    /** The columns a look starts with, upright or sideways. */
    fun columns(look: Int, landscape: Boolean): Int = when (valid(look)) {
        ICONS -> if (landscape) 7 else 5
        LARGE -> if (landscape) 5 else 3
        else -> 5
    }

    /**
     * The widest the page's content gets (dp): no wider than [CELL_MAX_DP] a favourite, or on a tablet the cards become
     * long empty bars; but never narrower than a readable page, which the tiles and the row of chips need.
     */
    fun contentDp(columns: Int): Int = maxOf(columns * CELL_MAX_DP, 840)

    private const val CELL_MAX_DP = 180

    /** The chosen look. */
    fun current(): Int = valid(ch.opumlabs.opumbrowser.pref.store.ZtriSettings.quickLook.value)
}
