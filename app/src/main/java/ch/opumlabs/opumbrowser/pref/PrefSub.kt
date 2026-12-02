package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefSub(context: Context?) : PrefCore(context, "PrefSub") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/SubtitleSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?): PrefSub {
            val mainApp = MainApp.from(context) ?: return PrefSub(null)
            var loadedTagEmpty = loadedTag.isNullOrEmpty()
            val prefSub = mainApp.prefSub
            if (prefSub == null) {
                synchronized(PrefSub::class.java) {
                    if (mainApp.prefSub == null) {
                        mainApp.prefSub = PrefSub(context)
                        loadedTagEmpty = false
                    }
                }
            } else if (prefSub.filePath.isNullOrEmpty()) {
                synchronized(PrefSub::class.java) {
                    prefSub.init(context, "PrefSub")
                }
                loadedTagEmpty = false
            }
            val loaded = mainApp.prefSub ?: PrefSub(context).also { mainApp.prefSub = it }
            if (loadedTagEmpty || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }
    }
}
