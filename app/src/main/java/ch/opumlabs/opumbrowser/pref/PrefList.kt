package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefList(context: Context?) : PrefCore(context, "PrefList") {
    companion object {
        // the stored values live in pref/store/ListSettings since 2026-11-17
        var loadedTag: String? = null

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefList {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefList(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefList = mainApp.prefList
            if (prefList == null) {
                synchronized(PrefList::class.java) {
                    if (mainApp.prefList == null) {
                        mainApp.prefList = PrefList(context)
                        reload = false
                    }
                }
            } else if (prefList.filePath.isNullOrEmpty()) {
                synchronized(PrefList::class.java) {
                    prefList.init(context, "PrefList")
                }
                reload = false
            }
            val loaded = mainApp.prefList ?: PrefList(context).also { mainApp.prefList = it }
            if (reload || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }

        /** Loads the settings ([reload] = read the file again first, e.g. after a backup restore). */
        @JvmStatic
        fun load(context: Context?, reload: Boolean) {
            if (context == null) return
            if (reload) get(context, true)
            ch.opumlabs.opumbrowser.pref.store.ListSettings.load(context)
        }
    }
}
