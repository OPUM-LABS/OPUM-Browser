package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.WebData
import ch.opumlabs.opumbrowser.main.ColorUtil

class PrefWeb(context: Context?) : PrefCore(context, "PrefWeb") {
    companion object {
        /**
         * Run-time bar colours worked out from the settings (`WebData.resetTextSizePref`); not stored. With the own
         * colour filling the bars they follow light / dark at every read: the colour by day, a deep tone of it at night
         * ([ch.opumlabs.opumbrowser.ui.theme.AppColor.barColor]).
         */
        var headColor: Int = 0
            get() = if (colourBars()) nightAware() else field
        var iconColor: Int = 0
            get() = if (colourBars()) ColorUtil.lighterColor(nightAware()) else field

        private fun colourBars(): Boolean =
            ch.opumlabs.opumbrowser.pref.store.BrowserSettings.colorTheme.value && ch.opumlabs.opumbrowser.pref.store.BrowserSettings.colorBars.value

        private var toneKey = 0L
        private var toneValue = 0

        /** The bar colour for the current light / dark (cached per colour and mode). */
        private fun nightAware(): Int {
            val seed = ch.opumlabs.opumbrowser.pref.store.BrowserSettings.themeColor.value
            val dark = ch.opumlabs.opumbrowser.ui.state.AppState.darkUi
            val key = (seed.toLong() shl 1) or (if (dark) 1L else 0L)
            if (key != toneKey || toneValue == 0) {
                toneValue = ch.opumlabs.opumbrowser.ui.theme.AppColor.barColor(seed, dark)
                toneKey = key
            }
            return toneValue
        }
        var loadedTag: String? = null
        // the stored values live in pref/store/BrowserSettings since 2026-11-17

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefWeb {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefWeb(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefWeb = mainApp.prefWeb
            if (prefWeb == null) {
                synchronized(PrefWeb::class.java) {
                    if (mainApp.prefWeb == null) {
                        mainApp.prefWeb = PrefWeb(context)
                        reload = false
                    }
                }
            } else if (prefWeb.filePath.isNullOrEmpty()) {
                synchronized(PrefWeb::class.java) {
                    prefWeb.init(context, "PrefWeb")
                }
                reload = false
            }
            val loaded = mainApp.prefWeb ?: PrefWeb(context).also { mainApp.prefWeb = it }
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
            ch.opumlabs.opumbrowser.pref.store.BrowserSettings.load(context)
            ch.opumlabs.opumbrowser.pref.store.BrowserSettings.migrateHeaderColor(context)
            ch.opumlabs.opumbrowser.pref.store.BrowserSettings.migrateWallColors(context)
        }

        /** Stores the quick-back switch of the current mode (secret or normal). */
        @JvmStatic
        fun saveQuickBack(context: Context?, quickBack: Boolean) {
            val settings = ch.opumlabs.opumbrowser.pref.store.BrowserSettings
            settings.edit(context) { set(if (ch.opumlabs.opumbrowser.pref.store.SyncSettings.secretMode.value) settings.quickBackSecret else settings.quickBack, quickBack) }
        }
    }
}
