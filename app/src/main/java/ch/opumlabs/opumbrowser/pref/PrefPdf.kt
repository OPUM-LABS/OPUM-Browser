package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefPdf(context: Context?) : PrefCore(context, "PrefPdf") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/PdfSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefPdf {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefPdf(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefPdf = mainApp.prefPdf
            if (prefPdf == null) {
                synchronized(PrefPdf::class.java) {
                    if (mainApp.prefPdf == null) {
                        mainApp.prefPdf = PrefPdf(context)
                        reload = false
                    }
                }
            } else if (prefPdf.filePath.isNullOrEmpty()) {
                synchronized(PrefPdf::class.java) {
                    prefPdf.init(context, "PrefPdf")
                }
                reload = false
            }
            val loaded = mainApp.prefPdf ?: PrefPdf(context).also { mainApp.prefPdf = it }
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
            ch.opumlabs.opumbrowser.pref.store.PdfSettings.load(context)
            ch.opumlabs.opumbrowser.pref.store.PdfSettings.dropOldQuickSmall(context)
        }
    }
}
