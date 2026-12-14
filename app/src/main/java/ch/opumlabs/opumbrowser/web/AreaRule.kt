package ch.opumlabs.opumbrowser.web

/**
 * A rule of the [AreaPicker] in its parts, to edit it by hand: one [Level] per element (joined with ">"), each with its
 * tag and the `[attribute="value"]` parts. Parts in use are [Part.on]; the element's other attributes are offered too.
 */
class AreaRule(val levels: List<Level>) {
    data class Part(val text: String, val on: Boolean)

    data class Level(val tag: Part, val attrs: List<Part>)

    fun css(): String = levels.map { level ->
        (if (level.tag.on) level.tag.text else "") + level.attrs.filter { it.on }.joinToString("") { it.text }
    }.filter { it.isNotEmpty() }.joinToString(">")

    /** The rule with part [index] (-1 = the tag) of level [level] changed. */
    fun with(level: Int, index: Int, change: (Part) -> Part): AreaRule = AreaRule(
        levels.mapIndexed { i, l ->
            if (i != level) l
            else if (index < 0) l.copy(tag = change(l.tag))
            else l.copy(attrs = l.attrs.mapIndexed { j, p -> if (j == index) change(p) else p })
        },
    )

    companion object {
        private val ATTR = Regex("\\[[^\\[\\]]*]")

        /** [css] and, per level, all attributes of its element as the page script gives them ("null" = none). */
        fun of(css: String, attrs: List<String>): AreaRule = AreaRule(
            css.split('>').map { it.trim() }.filter { it.isNotEmpty() }.mapIndexed { i, text ->
                val used = ATTR.findAll(text).map { Part(it.value, true) }.toList()
                val names = used.map { nameOf(it.text) }.toSet()
                val others = ATTR.findAll(attrs.getOrNull(i).orEmpty()).map { it.value }.filter { nameOf(it) !in names }.map { Part(it, false) }
                Level(Part(text.replace(ATTR, ""), true), used + others)
            },
        )

        /** `id` of `[id^="ad"]`. */
        private fun nameOf(attr: String): String = attr.drop(1).takeWhile { it !in "^$*=]" }
    }
}
