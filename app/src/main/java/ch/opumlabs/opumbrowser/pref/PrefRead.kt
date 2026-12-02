package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefRead(context: Context?) : PrefCore(context, "PrefRead") {
    companion object {
        // the stored values live in pref/store/ReadSettings since 2026-11-17
        var loadedTag: String? = null

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefRead {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefRead(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefRead = mainApp.prefRead
            if (prefRead == null) {
                synchronized(PrefRead::class.java) {
                    if (mainApp.prefRead == null) {
                        mainApp.prefRead = PrefRead(context)
                        reload = false
                    }
                }
            } else if (prefRead.filePath.isNullOrEmpty()) {
                synchronized(PrefRead::class.java) {
                    prefRead.init(context, "PrefRead")
                }
                reload = false
            }
            val loaded = mainApp.prefRead ?: PrefRead(context).also { mainApp.prefRead = it }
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
            ch.opumlabs.opumbrowser.pref.store.ReadSettings.load(context)
        }
    }
}
