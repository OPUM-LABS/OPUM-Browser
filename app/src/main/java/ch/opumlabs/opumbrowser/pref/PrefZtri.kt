package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefZtri(context: Context?) : PrefCore(context, "PrefZtri") {
    companion object {
        // the stored values live in pref/store/ZtriSettings since 2026-11-17
        var loadedTag: String? = null

        @JvmStatic
        fun get(context: Context?): PrefZtri {
            val mainApp = MainApp.from(context) ?: return PrefZtri(null)
            var loadedTagEmpty = loadedTag.isNullOrEmpty()
            val prefZtri = mainApp.prefZtri
            if (prefZtri == null) {
                synchronized(PrefZtri::class.java) {
                    if (mainApp.prefZtri == null) {
                        mainApp.prefZtri = PrefZtri(context)
                        loadedTagEmpty = false
                    }
                }
            } else if (prefZtri.filePath.isNullOrEmpty()) {
                synchronized(PrefZtri::class.java) {
                    prefZtri.init(context, "PrefZtri")
                }
                loadedTagEmpty = false
            }
            val loaded = mainApp.prefZtri ?: PrefZtri(context).also { mainApp.prefZtri = it }
            if (loadedTagEmpty || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }

        @JvmStatic
        fun saveDownPos(context: Context?) {
            if (context == null) return
            val prefZtri = get(context)
            prefZtri.putFloat("mDownLtX", ch.opumlabs.opumbrowser.pref.store.ZtriSettings.downLtX.value)
            prefZtri.putFloat("mDownRtX", ch.opumlabs.opumbrowser.pref.store.ZtriSettings.downRtX.value)
            prefZtri.putFloat("mDownUpY", ch.opumlabs.opumbrowser.pref.store.ZtriSettings.downUpY.value)
            prefZtri.putFloat("mDownDnY", ch.opumlabs.opumbrowser.pref.store.ZtriSettings.downDnY.value)
            prefZtri.saveAsync()
        }
    }
}
