package ch.opumlabs.opumbrowser.pref

/**
 * Button swipes (2026-12-06): the action a bar button runs when it is swiped toward the page, by button id, stored in
 * `MainSettings.barSwipes` as `id:action,id:action`. A button keeps its swipe when it moves to the other bar. Plain
 * Kotlin (unit tested).
 */
object BarSwipes {
    /** The stored text as a map; entries without a usable action are left out. */
    fun parse(text: String?): Map<Int, Int> {
        if (text.isNullOrBlank()) return emptyMap()
        val map = LinkedHashMap<Int, Int>()
        for (part in text.split(',')) {
            val id = part.substringBefore(':', "").trim().toIntOrNull() ?: continue
            val action = part.substringAfter(':', "").trim().toIntOrNull() ?: continue
            if (action > 0) map[id] = action
        }
        return map
    }

    /** The map as stored text (ids in order, no empty actions). */
    fun format(map: Map<Int, Int>): String =
        map.entries.filter { it.value > 0 }.sortedBy { it.key }.joinToString(",") { "${it.key}:${it.value}" }

    /** The swipe action of button [id] in [text], or 0. */
    fun actionFor(text: String?, id: Int): Int = parse(text)[id] ?: 0

    /**
     * The old bottom-bar swipes (`botSwipe`, by place in `botItems`) as the map: each place's action goes to the
     * button at that place. Lists of different lengths are matched as far as both go.
     */
    fun migrate(botItems: String?, botSwipe: String?): Map<Int, Int> {
        val ids = ints(botItems)
        val actions = ints(botSwipe)
        val map = LinkedHashMap<Int, Int>()
        for (i in 0 until minOf(ids.size, actions.size)) {
            if (actions[i] > 0 && ids[i] != 0) map[ids[i]] = actions[i]
        }
        return map
    }

    private fun ints(text: String?): List<Int> =
        text?.split(',')?.mapNotNull { it.trim().toIntOrNull() } ?: emptyList()
}
