package ch.opumlabs.opumbrowser.start

import java.util.TreeSet

/**
 * Where a tab's start pages sit in its WebView history (2026-12-03, start page rewrite). The start page is a native
 * screen, not a page in the WebView, so the WebView's history holds only the sites; this record keeps the places
 * between them where a start page was: slot `k` is a start page between history entry `k - 1` and entry `k` (slot 0:
 * before the first site, the tab's own start page).
 *
 * The WebView's history is passed in as `index` (its current entry, -1 when empty) and `size`. Each move answers
 * what the WebView has to do ([Step]); the caller does it and reports each new history entry with [visited].
 *
 * Old saved tabs may still have the start page as a real entry of the WebView (the asset page): that entry is shown
 * as the start page too ([onMarkerEntry]) and left by the WebView's own back and forward.
 */
class StartTrail {
    /** The slots that hold a start page. */
    private val slots = TreeSet<Int>()

    /** The slot shown, -1 when a site is shown. */
    var shownAt = -1
        private set

    /** The start page shown is an old real entry of the WebView (see the class comment). */
    var onMarkerEntry = false
        private set

    /** The entries after this slot are left over from before Home: forward from the start page shown is not possible. */
    private var cutAt = -1

    /** A history move of ours is under way: the start page goes when it arrives. */
    private var hideOnVisit = false

    /** An address is being opened from the start page: it goes when the new entry arrives. */
    private var opening = false

    /** The history is cleared once the opened page has arrived (opened from the tab's own start page over a site). */
    private var clearAfterOpen = false

    /** A move back runs first, then the page is opened ([Step.LOAD] from [visited]). */
    private var loadAfterBack = false

    /** A jump is under way to this start page: it shows when the WebView arrives (-1: none). */
    private var showOnVisit = -1

    /** How far [Step.WEB_JUMP] goes: entries back (negative) or forward. */
    var jumpBy = 0
        private set

    /** The last entry reported by [visited]. */
    private var lastIndex = -1

    val shown: Boolean get() = shownAt >= 0 || onMarkerEntry

    /** The start page is about to go (a move or an opened page is on its way). */
    val leaving: Boolean get() = hideOnVisit || opening || loadAfterBack

    /** What the WebView has to do. */
    enum class Step {
        /** Nothing. */
        NONE,

        /** Show the start page (the WebView stays where it is). */
        SHOW,

        /** Hide the start page; the WebView's entry shows. */
        HIDE,

        /** The WebView goes back; the start page goes when it arrives. */
        WEB_BACK,

        /** The WebView goes forward; the start page goes when it arrives. */
        WEB_FORWARD,

        /** The WebView goes [jumpBy] entries in its history; what shows is settled when it arrives. */
        WEB_JUMP,

        /** Load the address now. */
        LOAD,

        /** The opened page arrived: hide the start page and clear the WebView's history (all but that page). */
        HIDE_AND_CLEAR,
    }

    /** Home (a new tab, the home button): a start page after the entry shown. */
    fun home(index: Int, size: Int): Step {
        if (shown) return Step.NONE
        val slot = index + 1
        slots.removeAll { it > slot }
        slots.add(slot)
        shownAt = slot
        cutAt = if (size > slot) slot else -1
        resetPending()
        return Step.SHOW
    }

    /** A place in the tab's history: the start page of slot [at], or the WebView's entry [at]. */
    data class Place(val at: Int, val start: Boolean)

    /** All places in order, oldest first, for a WebView history of [size] entries at [index]. */
    fun places(index: Int, size: Int): List<Place> {
        val list = ArrayList<Place>()
        // Home was pressed here: the entries after it can't be reached any more
        val end = if (shownAt >= 0 && cutAt == shownAt) shownAt else Int.MAX_VALUE
        for (i in 0..size) {
            if (i in slots) list.add(Place(i, true))
            if (i >= end || i == size) break
            list.add(Place(i, false))
        }
        return list
    }

    /** The place shown now. */
    fun placeNow(index: Int): Place = if (shownAt >= 0) Place(shownAt, true) else Place(index, false)

    /** Goes straight to [place] (one of [places]), over any number of steps. */
    fun jump(place: Place, index: Int, size: Int): Step {
        resetPending()
        if (place !in places(index, size) || place == placeNow(index)) return Step.NONE
        if (place.start) {
            // a start page shows over the entry before or after it
            if (!onMarkerEntry && (index == place.at || index == place.at - 1)) {
                shownAt = place.at
                cutAt = -1
                return Step.SHOW
            }
            showOnVisit = place.at
            return webJump((if (index < place.at) place.at - 1 else place.at).coerceIn(0, size - 1) - index)
        }
        if (place.at == index) {
            shownAt = -1
            return Step.HIDE
        }
        hideOnVisit = shown
        return webJump(place.at - index)
    }

    private fun webJump(by: Int): Step {
        jumpBy = by
        return Step.WEB_JUMP
    }

    fun canGoBack(index: Int): Boolean = when {
        onMarkerEntry -> index > 0
        shownAt >= 0 -> shownAt > 0
        else -> index in slots || index > 0
    }

    fun back(index: Int): Step {
        resetPending()
        if (onMarkerEntry) {
            if (index <= 0) return Step.NONE
            hideOnVisit = true
            return Step.WEB_BACK
        }
        val slot = shownAt
        if (slot >= 0) {
            if (slot == 0) return Step.NONE
            if (index >= slot) {
                hideOnVisit = true
                return Step.WEB_BACK
            }
            shownAt = -1
            return Step.HIDE
        }
        if (index in slots) {
            shownAt = index
            cutAt = -1
            return Step.SHOW
        }
        return if (index > 0) Step.WEB_BACK else Step.NONE
    }

    fun canGoForward(index: Int, size: Int): Boolean = when {
        onMarkerEntry -> index < size - 1
        shownAt >= 0 -> cutAt != shownAt && (index == shownAt && index < size || index == shownAt - 1 && shownAt < size)
        else -> (index + 1) in slots || index < size - 1
    }

    fun forward(index: Int, size: Int): Step {
        resetPending()
        if (onMarkerEntry) {
            if (index >= size - 1) return Step.NONE
            hideOnVisit = true
            return Step.WEB_FORWARD
        }
        val slot = shownAt
        if (slot >= 0) {
            if (cutAt == slot) return Step.NONE
            if (index == slot && index < size) {
                shownAt = -1
                return Step.HIDE
            }
            if (index == slot - 1 && slot < size) {
                hideOnVisit = true
                return Step.WEB_FORWARD
            }
            return Step.NONE
        }
        if ((index + 1) in slots) {
            shownAt = index + 1
            cutAt = -1
            return Step.SHOW
        }
        return if (index < size - 1) Step.WEB_FORWARD else Step.NONE
    }

    /**
     * An address is opened from the start page shown: [Step.LOAD] (the start page goes when it arrives), or
     * [Step.WEB_BACK] first when the WebView sits on the entry after the start page (the page is loaded from
     * [visited]). A site shown: [Step.LOAD], nothing else to do.
     */
    fun open(index: Int): Step {
        resetPending()
        if (onMarkerEntry) {
            opening = true
            return Step.LOAD
        }
        val slot = shownAt
        if (slot < 0) return Step.LOAD
        if (index == slot && slot > 0) {
            loadAfterBack = true
            return Step.WEB_BACK
        }
        opening = true
        clearAfterOpen = index == slot && slot == 0
        return Step.LOAD
    }

    /**
     * The WebView arrived at entry [index] of [size] (a new page, a move in its history); [marker] it is an old start
     * page entry; [byUs] the move was one of ours ([Step.WEB_BACK], [Step.WEB_FORWARD]).
     */
    fun visited(index: Int, size: Int, marker: Boolean, byUs: Boolean): Step {
        val before = lastIndex
        lastIndex = index
        if (loadAfterBack) {
            loadAfterBack = false
            opening = true
            return Step.LOAD
        }
        if (showOnVisit >= 0) {
            // a jump to a start page: it shows over the entry beside it
            shownAt = showOnVisit
            cutAt = -1
            onMarkerEntry = false
            resetPending()
            return Step.SHOW
        }
        if (marker) {
            // an old start page entry: shown as the start page
            val was = shown
            onMarkerEntry = true
            shownAt = -1
            resetPending()
            return if (was) Step.NONE else Step.SHOW
        }
        if (onMarkerEntry) {
            onMarkerEntry = false
            resetPending()
            if (!byUs && index == before + 1) slots.removeAll { it >= index }
            return Step.HIDE
        }
        val slot = shownAt
        if (slot >= 0) {
            if (opening) {
                val clear = clearAfterOpen
                resetPending()
                shownAt = -1
                cutAt = -1
                if (clear) {
                    slots.clear()
                    slots.add(0)
                    lastIndex = 0
                    return Step.HIDE_AND_CLEAR
                }
                // the new page took the place after the start page; what was after it is gone
                slots.removeAll { it > index }
                return Step.HIDE
            }
            if (hideOnVisit) {
                resetPending()
                shownAt = -1
                return Step.HIDE
            }
            // the page under the start page moved by itself: the start page stays
            return Step.NONE
        }
        resetPending()
        // a new page from a site (not a move in the history): the start pages after it are gone
        if (!byUs && index == before + 1) slots.removeAll { it >= index }
        return Step.NONE
    }

    /** The history was restored (a saved tab) at [index]. */
    fun restored(index: Int) {
        lastIndex = index
    }

    private fun resetPending() {
        hideOnVisit = false
        opening = false
        clearAfterOpen = false
        loadAfterBack = false
        showOnVisit = -1
    }

    /** The record to keep with the tab's saved history. */
    fun save(): IntArray = intArrayOf(shownAt, cutAt) + slots.toIntArray()

    /** Takes back what [save] gave; an unknown or broken record leaves the trail empty. */
    fun load(saved: IntArray?) {
        slots.clear()
        shownAt = -1
        cutAt = -1
        onMarkerEntry = false
        resetPending()
        if (saved == null || saved.size < 2) return
        for (i in 2 until saved.size) if (saved[i] >= 0) slots.add(saved[i])
        // a start page shown is not saved with a history (the tab comes back on a fresh start page)
        cutAt = -1
    }

    companion object {
        /** What [save] gave as text, for the tab's row in the database (null: no start pages). */
        fun toText(saved: IntArray?): String? = saved?.takeIf { it.size > 2 }?.joinToString(",")

        /** [toText] back for [load]; null for none or anything unreadable. */
        fun fromText(text: String?): IntArray? {
            if (text.isNullOrEmpty()) return null
            val parts = text.split(',').map { it.trim().toIntOrNull() ?: return null }
            return parts.toIntArray().takeIf { it.size > 2 }
        }
    }

    /** The slots, for tests. */
    internal fun slots(): Set<Int> = slots
}
