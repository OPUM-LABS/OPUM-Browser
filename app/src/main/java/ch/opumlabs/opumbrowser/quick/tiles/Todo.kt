package ch.opumlabs.opumbrowser.quick.tiles

/**
 * The to-do tile's list (2026-12-03): kept in the tile's settings as one task per line, "1|" before a done one and
 * "0|" before an open one. Plain Kotlin so it can be tested.
 */
object Todo {
    class Task(val text: String, val done: Boolean)

    fun parse(raw: String?): List<Task> = raw.orEmpty().split('\n').mapNotNull { line ->
        when {
            line.startsWith("1|") -> Task(line.substring(2), true)
            line.startsWith("0|") -> Task(line.substring(2), false)
            line.isNotBlank() -> Task(line, false)
            else -> null
        }?.takeIf { it.text.isNotBlank() }
    }

    fun format(list: List<Task>): String = list.joinToString("\n") { (if (it.done) "1|" else "0|") + it.text.replace('\n', ' ').trim() }

    /** [list] with a new open task [text] at the end (nothing for blank text). */
    fun add(list: List<Task>, text: String): List<Task> =
        if (text.isBlank()) list else list + Task(text.replace('\n', ' ').trim(), false)

    fun toggle(list: List<Task>, at: Int): List<Task> =
        list.mapIndexed { i, t -> if (i == at) Task(t.text, !t.done) else t }

    fun remove(list: List<Task>, at: Int): List<Task> = list.filterIndexed { i, _ -> i != at }

    fun removeDone(list: List<Task>): List<Task> = list.filter { !it.done }
}
