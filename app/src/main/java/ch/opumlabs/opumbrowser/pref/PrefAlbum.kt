package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefAlbum(context: Context?) : PrefCore(context, "PrefAlbum") {
    companion object {
        // the stored values live in pref/store/AlbumSettings since 2026-11-17
        var loadedTag: String? = null

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefAlbum {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefAlbum(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefAlbum = mainApp.prefAlbum
            if (prefAlbum == null) {
                synchronized(PrefAlbum::class.java) {
                    if (mainApp.prefAlbum == null) {
                        mainApp.prefAlbum = PrefAlbum(context)
                        reload = false
                    }
                }
            } else if (prefAlbum.filePath.isNullOrEmpty()) {
                synchronized(PrefAlbum::class.java) {
                    prefAlbum.init(context, "PrefAlbum")
                }
                reload = false
            }
            val loaded = mainApp.prefAlbum ?: PrefAlbum(context).also { mainApp.prefAlbum = it }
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
            ch.opumlabs.opumbrowser.pref.store.AlbumSettings.load(context)
        }

        @JvmStatic
        fun saveDefaultApp(context: Context?) {
            if (context == null) return
            val prefAlbum = get(context, false)
            prefAlbum.putString("mDappName2", ch.opumlabs.opumbrowser.pref.store.AlbumSettings.dappName.value)
            prefAlbum.putString("mDappPkg2", ch.opumlabs.opumbrowser.pref.store.AlbumSettings.dappPkg.value)
            prefAlbum.putString("mDappCls2", ch.opumlabs.opumbrowser.pref.store.AlbumSettings.dappCls.value)
            prefAlbum.saveAsync()
        }

        @JvmStatic
        fun saveTrans(context: Context?) {
            if (context == null) return
            val prefAlbum = get(context, false)
            prefAlbum.putString("mTransPick", ch.opumlabs.opumbrowser.pref.store.AlbumSettings.transPick.value)
            prefAlbum.putString("mTransCode", ch.opumlabs.opumbrowser.pref.store.AlbumSettings.transCode.value)
            prefAlbum.saveAsync()
        }
    }
}
