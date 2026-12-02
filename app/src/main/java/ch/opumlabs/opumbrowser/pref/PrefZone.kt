package ch.opumlabs.opumbrowser.pref

import android.content.Context
import android.content.res.Resources
import ch.opumlabs.opumbrowser.main.MainApp

class PrefZone(context: Context?) : PrefCore(context, "PrefZone") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/ZoneSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefZone {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefZone(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefZone = mainApp.prefZone
            if (prefZone == null) {
                synchronized(PrefZone::class.java) {
                    if (mainApp.prefZone == null) {
                        mainApp.prefZone = PrefZone(context)
                        reload = false
                    }
                }
            } else if (prefZone.filePath.isNullOrEmpty()) {
                synchronized(PrefZone::class.java) {
                    prefZone.init(context, "PrefZone")
                }
                reload = false
            }
            val loaded = mainApp.prefZone ?: PrefZone(context).also { mainApp.prefZone = it }
            if (reload || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }

        /** Loads the settings ([reload] = read the file again first, e.g. after a backup restore). */
        @JvmStatic
        fun load(context: Context?, resources: Resources?, marks: Boolean) {
            if (context == null) return
            if (marks) get(context, true)
            val store = ch.opumlabs.opumbrowser.pref.store.ZoneSettings
            store.rtl = resources != null && resources.configuration.layoutDirection == 1
            store.load(context)
        }
    }
}
