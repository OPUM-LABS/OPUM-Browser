package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefFloat(context: Context?) : PrefCore(context, "PrefFloat") {
    companion object {
        // the stored values live in pref/store/FloatSettings since 2026-11-17
        var flt3Argb: Int = 0
        var loadedTag: String? = null
        var flt1Argb: Int = 0
        var flt2Argb: Int = 0

        @JvmStatic
        fun get(context: Context?): PrefFloat {
            val mainApp = MainApp.from(context) ?: return PrefFloat(null)
            var loadedTagEmpty = loadedTag.isNullOrEmpty()
            val prefFloat = mainApp.prefFloat
            if (prefFloat == null) {
                synchronized(PrefFloat::class.java) {
                    if (mainApp.prefFloat == null) {
                        mainApp.prefFloat = PrefFloat(context)
                        loadedTagEmpty = false
                    }
                }
            } else if (prefFloat.filePath.isNullOrEmpty()) {
                synchronized(PrefFloat::class.java) {
                    prefFloat.init(context, "PrefFloat")
                }
                loadedTagEmpty = false
            }
            val loaded = mainApp.prefFloat ?: PrefFloat(context).also { mainApp.prefFloat = it }
            if (loadedTagEmpty || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }
    }
}
