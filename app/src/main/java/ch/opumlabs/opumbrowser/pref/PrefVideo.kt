package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefVideo(context: Context?) : PrefCore(context, "PrefVideo") {
    companion object {
        var loadedTag: String? = null
        // the values live in pref/store/VideoSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?): PrefVideo {
            val mainApp = MainApp.from(context) ?: return PrefVideo(null)
            var loadedTagEmpty = loadedTag.isNullOrEmpty()
            val prefVideo = mainApp.prefVideo
            if (prefVideo == null) {
                synchronized(PrefVideo::class.java) {
                    if (mainApp.prefVideo == null) {
                        mainApp.prefVideo = PrefVideo(context)
                        loadedTagEmpty = false
                    }
                }
            } else if (prefVideo.filePath.isNullOrEmpty()) {
                synchronized(PrefVideo::class.java) {
                    prefVideo.init(context, "PrefVideo")
                }
                loadedTagEmpty = false
            }
            val loaded = mainApp.prefVideo ?: PrefVideo(context).also { mainApp.prefVideo = it }
            if (loadedTagEmpty || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }
    }
}
