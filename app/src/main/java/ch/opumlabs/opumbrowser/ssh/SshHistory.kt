package ch.opumlabs.opumbrowser.ssh

/**
 * Where Back and Forward go in SSH mode (2026-12-06, owner: "back and forward for muscle memory"): the places visited in
 * order — sessions and the start screen ([START]) — as the browser's back goes through pages. Going back never closes a
 * session: the one left keeps running. Sessions that are gone ([alive] false) drop out, and the same place twice in a
 * row counts once.
 */
class SshHistory(private val alive: (Long) -> Boolean) {
    private val behind = ArrayList<Long>()
    private val ahead = ArrayList<Long>()

    /** [from] was left for [to] by the user (not by Back or Forward): the way ahead is forgotten, as in a browser. */
    fun moved(from: Long, to: Long) {
        if (from == to) return
        behind.add(from)
        ahead.clear()
        if (behind.size > MAX) behind.removeAt(0)
    }

    fun canBack(here: Long): Boolean = tidy(behind, here).isNotEmpty()

    fun canForward(here: Long): Boolean = tidy(ahead, here).isNotEmpty()

    /** The place before [here] (which becomes the way forward), or null when there is none. */
    fun back(here: Long): Long? {
        tidy(behind, here)
        val to = behind.removeLastOrNull() ?: return null
        ahead.add(here)
        return to
    }

    /** The place Back came from, or null when there is none. */
    fun forward(here: Long): Long? {
        tidy(ahead, here)
        val to = ahead.removeLastOrNull() ?: return null
        behind.add(here)
        return to
    }

    fun clear() {
        behind.clear()
        ahead.clear()
    }

    /** Drops gone sessions, places twice in a row and, at the end, [here] itself. */
    private fun tidy(list: ArrayList<Long>, here: Long): List<Long> {
        list.removeAll { it != START && !alive(it) }
        var i = list.size - 1
        while (i > 0) {
            if (list[i] == list[i - 1]) list.removeAt(i)
            i--
        }
        while (list.isNotEmpty() && list.last() == here) list.removeAt(list.size - 1)
        return list
    }

    companion object {
        /** The start screen's place. */
        const val START = -1L
        private const val MAX = 100

        fun placeOf(session: Long?): Long = session ?: START
        fun sessionOf(place: Long): Long? = if (place == START) null else place
    }
}
