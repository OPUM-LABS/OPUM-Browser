package ch.opumlabs.opumbrowser.widget

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.MainSettings
import android.util.SparseArray
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefSet
import ch.opumlabs.opumbrowser.main.ColorUtil

class WidgetBookData {
    var widgetPaths: SparseArray<String?>? = null
    var widgetItems: SparseArray<MutableList<ChildItem?>?>? = null

    fun pathFor(widgetId: Int): String? {
        val sparseArray = widgetPaths
        if (sparseArray != null && sparseArray.size() != 0) {
            if (widgetId == 0) {
                return null
            }
            try {
                return sparseArray[widgetId]
            } catch (_: Exception) {
                return null
            }
        }
        val widgetBook = MainSettings.widgetBook.value
        val entries = widgetBook?.split(",".toRegex())?.dropLastWhile { it.isEmpty() }
        if (entries.isNullOrEmpty()) return null
        for (entry in entries) {
            val idAndPath =
                entry.split("#".toRegex()).dropLastWhile { it.isEmpty() }.toTypedArray()
            if (idAndPath.size == 2 && widgetId == ColorUtil.parseColorSafe(idAndPath[0])) {
                return idAndPath[1]
            }
        }
        return null
    }

    /** Saves the widget id to folder map as "id#path,id#path" in `MainSettings.widgetBook` ("/" for the root folder).  */
    fun savePaths(context: Context?) {
        var value = ""
        val paths = widgetPaths
        if (paths != null && paths.size() != 0) {
            var sb: StringBuilder? = null
            val size = paths.size()
            for (index in 0..<size) {
                var id: Int = 0
                var path: String?
                try {
                    id = paths.keyAt(index)
                    path = paths.get(id)
                } catch (_: Exception) {
                    id = 0
                    path = null
                }
                if (path.isNullOrEmpty()) {
                    path = "/"
                }
                if (sb == null) {
                    sb = StringBuilder()
                } else {
                    sb.append(",")
                }
                sb.append(id).append("#").append(path)
            }
            if (sb != null) {
                value = sb.toString()
            }
            if (MainUtil.sameObject(MainSettings.widgetBook.value, value)) {
                return
            }
        } else if (MainSettings.widgetBook.value.isNullOrEmpty()) {
            return
        }
        MainSettings.editLocal { set(MainSettings.widgetBook, value) }
        PrefSet.putString(context, 5, "mWidgetBook", value)
    }

    companion object {
        var cached: WidgetBookData? = null
        @JvmStatic
        fun instance(): WidgetBookData {
            cached?.let { existing ->
                return existing
            }
            synchronized(WidgetBookData::class.java) {
                return cached ?: WidgetBookData().also { cached = it }
            }
        }
    }
}
