package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainUri

class PrefPath(context: Context?) : PrefCore(context, "PrefPath") {
    companion object {
        // the stored values live in pref/store/PathSettings since 2026-11-17
        var loadedTag: String? = null
        var picked: String? = null

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefPath {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefPath(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefPath = mainApp.prefPath
            if (prefPath == null) {
                synchronized(PrefPath::class.java) {
                    if (mainApp.prefPath == null) {
                        mainApp.prefPath = PrefPath(context)
                        reload = false
                    }
                }
            } else if (prefPath.filePath.isNullOrEmpty()) {
                synchronized(PrefPath::class.java) {
                    prefPath.init(context, "PrefPath")
                }
                reload = false
            }
            val loaded = mainApp.prefPath ?: PrefPath(context).also { mainApp.prefPath = it }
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
            ch.opumlabs.opumbrowser.pref.store.PathSettings.load(context)
            picked = MainUri.storageVolume()
        }

        @JvmStatic
        fun downFolder(context: Context?): String? {
            if (context == null) {
                return picked
            }
            val prefPath: PrefPath? = get(context, true)
            return if (prefPath == null) picked else MainUri.findChild(
                context,
                prefPath.readString("mUriDown", ""),
                MainUri.externalVolumes(context)
            )
        }

        @JvmStatic
        fun savePaths(context: Context?) {
            if (context == null) return
            val prefPath = get(context, false)
            prefPath.putInt(ch.opumlabs.opumbrowser.pref.store.PathSettings.sdkVer.value, "mSdkVer2")
            prefPath.putBool("mCheckPath", ch.opumlabs.opumbrowser.pref.store.PathSettings.checkPath.value)
            prefPath.putString("mPathDown", ch.opumlabs.opumbrowser.pref.store.PathSettings.pathDown.value)
            prefPath.putString("mPathAlbum", ch.opumlabs.opumbrowser.pref.store.PathSettings.pathAlbum.value)
            prefPath.putString("mDocUri", ch.opumlabs.opumbrowser.pref.store.PathSettings.docUri.value)
            prefPath.saveAsync()
        }
    }
}
