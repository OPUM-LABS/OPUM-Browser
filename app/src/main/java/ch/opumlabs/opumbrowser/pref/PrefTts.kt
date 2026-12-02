package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefTts(context: Context?) : PrefCore(context, "PrefTts") {
    companion object {
        // the stored values live in pref/store/TtsSettings since 2026-11-17
        var loadedTag: String? = null

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefTts {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefTts(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefTts = mainApp.prefTts
            if (prefTts == null) {
                synchronized(PrefTts::class.java) {
                    if (mainApp.prefTts == null) {
                        mainApp.prefTts = PrefTts(context)
                        reload = false
                    }
                }
            } else if (prefTts.filePath.isNullOrEmpty()) {
                synchronized(PrefTts::class.java) {
                    prefTts.init(context, "PrefTts")
                }
                reload = false
            }
            val loaded = mainApp.prefTts ?: PrefTts(context).also { mainApp.prefTts = it }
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
            ch.opumlabs.opumbrowser.pref.store.TtsSettings.load(context)
        }

        @JvmStatic
        fun saveTtsPos(context: Context?) {
            if (context == null) return
            val prefTts = get(context, false)
            prefTts.putFloat("mTtsLtX", ch.opumlabs.opumbrowser.pref.store.TtsSettings.ttsLtX.value)
            prefTts.putFloat("mTtsRtX", ch.opumlabs.opumbrowser.pref.store.TtsSettings.ttsRtX.value)
            prefTts.putFloat("mTtsUpY", ch.opumlabs.opumbrowser.pref.store.TtsSettings.ttsUpY.value)
            prefTts.putFloat("mTtsDnY", ch.opumlabs.opumbrowser.pref.store.TtsSettings.ttsDnY.value)
            prefTts.saveAsync()
        }
    }
}
