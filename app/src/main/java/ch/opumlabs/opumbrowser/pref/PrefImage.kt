package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefImage(context: Context?) : PrefCore(context, "PrefImage") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/ImageSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefImage {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefImage(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefImage = mainApp.prefImage
            if (prefImage == null) {
                synchronized(PrefImage::class.java) {
                    if (mainApp.prefImage == null) {
                        mainApp.prefImage = PrefImage(context)
                        reload = false
                    }
                }
            } else if (prefImage.filePath.isNullOrEmpty()) {
                synchronized(PrefImage::class.java) {
                    prefImage.init(context, "PrefImage")
                }
                reload = false
            }
            val loaded = mainApp.prefImage ?: PrefImage(context).also { mainApp.prefImage = it }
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
            ch.opumlabs.opumbrowser.pref.store.ImageSettings.load(context)
        }
    }
}
