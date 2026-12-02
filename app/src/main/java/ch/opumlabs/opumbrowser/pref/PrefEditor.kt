package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefEditor(context: Context?) : PrefCore(context, "PrefEditor") {
    companion object {
        // the stored values live in pref/store/EditorSettings since 2026-11-17
        var scrFilArgb: Int = 0
        var gridArgb: Int = 0
        var newsArgb: Int = 0
        var passArgb: Int = 0
        var trnsArgb: Int = 0
        var loadedTag: String? = null
        var iconArgb: Int = 0
        var color: Int = 0
        var zoomArgb: Int = 0

        @JvmStatic
        fun withAlpha(color: Int, alpha: Int): Int {
            var alpha = alpha
            if (alpha < 0) {
                alpha = 0
            } else if (alpha > 90) {
                alpha = 90
            }
            return (Math.round(((100 - alpha) * 255) / 100.0f) shl 24) or (color and 16777215)
        }

        @JvmStatic
        fun get(context: Context?): PrefEditor {
            val mainApp = MainApp.from(context) ?: return PrefEditor(null)
            var loadedTagEmpty = loadedTag.isNullOrEmpty()
            val prefEditor = mainApp.prefEditor
            if (prefEditor == null) {
                synchronized(PrefEditor::class.java) {
                    if (mainApp.prefEditor == null) {
                        mainApp.prefEditor = PrefEditor(context)
                        loadedTagEmpty = false
                    }
                }
            } else if (prefEditor.filePath.isNullOrEmpty()) {
                synchronized(PrefEditor::class.java) {
                    prefEditor.init(context, "PrefEditor")
                }
                loadedTagEmpty = false
            }
            val loaded = mainApp.prefEditor ?: PrefEditor(context).also { mainApp.prefEditor = it }
            if (loadedTagEmpty || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }
    }
}
