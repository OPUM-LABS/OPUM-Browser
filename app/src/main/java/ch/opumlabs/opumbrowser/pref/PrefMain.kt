package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefMain(context: Context?) : PrefCore(context, "PrefMain") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/MainSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefMain {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefMain(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefMain = mainApp.prefMain
            if (prefMain == null) {
                synchronized(PrefMain::class.java) {
                    if (mainApp.prefMain == null) {
                        mainApp.prefMain = PrefMain(context)
                        reload = false
                    }
                }
            } else if (prefMain.filePath.isNullOrEmpty()) {
                synchronized(PrefMain::class.java) {
                    prefMain.init(context, "PrefMain")
                }
                reload = false
            }
            val loaded = mainApp.prefMain ?: PrefMain(context).also { mainApp.prefMain = it }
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
            ch.opumlabs.opumbrowser.pref.store.MainSettings.load(context)
            ch.opumlabs.opumbrowser.pref.store.MainSettings.moveOldSwipes(context)
            ch.opumlabs.opumbrowser.pref.store.MainSettings.moveOldLongs(context)
        }
    }
}
