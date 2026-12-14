package ch.opumlabs.opumbrowser.widget

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.MainSettings

/** Which folder each bookmarks widget shows, kept as "id#path,id#path" in `MainSettings.widgetBook`. */
object WidgetFolders {
    const val ROOT = "/"

    /** A comma only separates when a widget id follows: folder names may hold commas. */
    private val SEPARATOR = Regex(",(?=-?\\d+#)")

    fun folderOf(id: Int): String = parse(MainSettings.widgetBook.value)[id] ?: ROOT

    @Synchronized
    fun remember(context: Context, id: Int, folder: String) = change(context) { it[id] = folder }

    @Synchronized
    fun forget(context: Context, ids: IntArray) = change(context) { map -> ids.forEach { map.remove(it) } }

    private fun change(context: Context, edit: (MutableMap<Int, String>) -> Unit) {
        val old = MainSettings.widgetBook.value.orEmpty()
        val value = format(parse(old).toMutableMap().also(edit))
        if (value != old) MainSettings.edit(context) { set(MainSettings.widgetBook, value) }
    }

    internal fun parse(text: String?): Map<Int, String> {
        if (text.isNullOrEmpty()) return emptyMap()
        val folders = LinkedHashMap<Int, String>()
        for (entry in text.split(SEPARATOR)) {
            val id = entry.substringBefore('#', "").toIntOrNull() ?: continue
            folders[id] = entry.substringAfter('#').ifEmpty { ROOT }
        }
        return folders
    }

    internal fun format(folders: Map<Int, String>): String = folders.entries.joinToString(",") { "${it.key}#${it.value}" }
}
