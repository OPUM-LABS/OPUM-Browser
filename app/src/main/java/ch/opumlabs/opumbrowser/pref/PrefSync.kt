package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefSync(context: Context?) : PrefCore(context, "PrefSync") {
    companion object {
        // the stored values live in pref/store/SyncSettings since 2026-11-17
        var loadedTag: String? = null
        var currentSecretIndex: Int = 0
        var normalIndex: Int = 0
        var savedIndex: Int = 0

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefSync {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefSync(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefSync = mainApp.prefSync
            if (prefSync == null) {
                synchronized(PrefSync::class.java) {
                    if (mainApp.prefSync == null) {
                        mainApp.prefSync = PrefSync(context)
                        reload = false
                    }
                }
            } else if (prefSync.filePath.isNullOrEmpty()) {
                synchronized(PrefSync::class.java) {
                    prefSync.init(context, "PrefSync")
                }
                reload = false
            }
            val loaded = mainApp.prefSync ?: PrefSync(context).also { mainApp.prefSync = it }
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
            ch.opumlabs.opumbrowser.pref.store.SyncSettings.load(context)
            val secretIndex = get(context, false).readInt(0, "mSecretIndex")
            currentSecretIndex = secretIndex
            normalIndex = ch.opumlabs.opumbrowser.pref.store.SyncSettings.normalIndex.value
            savedIndex = secretIndex
        }

        @JvmStatic
        fun saveSecretIndex(context: Context?) {
            if (savedIndex == currentSecretIndex || context == null) return
            val prefSync = get(context, false)
            val secretIndexNow: Int = currentSecretIndex
            savedIndex = secretIndexNow
            prefSync.putInt(secretIndexNow, "mSecretIndex")
            prefSync.saveAsync()
        }

        @JvmStatic
        fun saveNormalIndex(context: Context?) {
            if (context == null) return
            val prefSync = get(context, false)
            val normalIndexNow: Int = normalIndex
            val savedNormalIndex: Int = ch.opumlabs.opumbrowser.pref.store.SyncSettings.normalIndex.value
            if (normalIndexNow != savedNormalIndex) {
                normalIndex = savedNormalIndex
                prefSync.putInt(savedNormalIndex, "mNormalIndex")
            }
            val savedIndexNow: Int = savedIndex
            val secretIndexNow: Int = currentSecretIndex
            if (savedIndexNow != secretIndexNow) {
                savedIndex = secretIndexNow
                prefSync.putInt(secretIndexNow, "mSecretIndex")
            }
            prefSync.putBool("mSecretMode", ch.opumlabs.opumbrowser.pref.store.SyncSettings.secretMode.value)
            prefSync.save()
        }

        @JvmStatic
        fun saveIndexes(context: Context?) {
            if ((normalIndex == ch.opumlabs.opumbrowser.pref.store.SyncSettings.normalIndex.value && savedIndex == currentSecretIndex) || context == null) return
            val prefSync = get(context, false)
            val normalIndexNow: Int = normalIndex
            val savedNormalIndex: Int = ch.opumlabs.opumbrowser.pref.store.SyncSettings.normalIndex.value
            if (normalIndexNow != savedNormalIndex) {
                normalIndex = savedNormalIndex
                prefSync.putInt(savedNormalIndex, "mNormalIndex")
            }
            val savedIndexNow: Int = savedIndex
            val secretIndexNow: Int = currentSecretIndex
            if (savedIndexNow != secretIndexNow) {
                savedIndex = secretIndexNow
                prefSync.putInt(secretIndexNow, "mSecretIndex")
            }
            prefSync.save()
        }
    }
}
