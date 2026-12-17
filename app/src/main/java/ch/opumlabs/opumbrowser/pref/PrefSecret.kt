package ch.opumlabs.opumbrowser.pref

import android.content.Context
import ch.opumlabs.opumbrowser.main.MainApp

class PrefSecret(context: Context?) : PrefCore(context, "PrefSecret") {
    companion object {
        // the stored values live in pref/store/SecretSettings since 2026-11-17
        var loadedTag: String? = null

        @JvmStatic
        fun get(context: Context?, reload: Boolean): PrefSecret {
            var reload = reload
            val mainApp = MainApp.from(context) ?: return PrefSecret(null)
            if (!reload && loadedTag.isNullOrEmpty()) {
                reload = true
            }
            val prefSecret = mainApp.prefSecret
            if (prefSecret == null) {
                synchronized(PrefSecret::class.java) {
                    if (mainApp.prefSecret == null) {
                        mainApp.prefSecret = PrefSecret(context)
                        reload = false
                    }
                }
            } else if (prefSecret.filePath.isNullOrEmpty()) {
                synchronized(PrefSecret::class.java) {
                    prefSecret.init(context, "PrefSecret")
                }
                reload = false
            }
            val loaded = mainApp.prefSecret ?: PrefSecret(context).also { mainApp.prefSecret = it }
            if (reload || loaded.notLoaded()) {
                loaded.load()
            }
            return loaded
        }

        /** Loads the settings ([reload] = read the file again first, e.g. after a backup restore). */
        @JvmStatic
        fun load(context: Context?, reload: Boolean) {
            if (context == null) return
            // asked before the settings are read: reading them may write the file (pinned defaults)
            val fresh = !java.io.File(java.io.File(context.filesDir, ".pref"), "PrefSecret").exists()
            if (reload) get(context, true)
            ch.opumlabs.opumbrowser.pref.store.SecretSettings.load(context)
            if (fresh) ch.opumlabs.opumbrowser.pref.store.SecretSettings.guardRestoredSpaces(context)
        }

        @JvmStatic
        fun saveLinkLock(context: Context?) {
            if (context == null) return
            val prefSecret = get(context, false)
            prefSecret.putInt(ch.opumlabs.opumbrowser.pref.store.SecretSettings.linkLockType.value, "mLinkLockType")
            prefSecret.putString("mLinkLockCode", ch.opumlabs.opumbrowser.pref.store.SecretSettings.linkLockCode.value)
            prefSecret.saveAsync()
        }

        @JvmStatic
        fun saveLock(context: Context?) {
            if (context == null) return
            val prefSecret = get(context, false)
            prefSecret.putInt(ch.opumlabs.opumbrowser.pref.store.SecretSettings.lockType.value, "mLockType2")
            prefSecret.putString("mLockCode2", ch.opumlabs.opumbrowser.pref.store.SecretSettings.lockCode.value)
            prefSecret.saveAsync()
        }

        @JvmStatic
        fun savePassLock(context: Context?) {
            if (context == null) return
            val prefSecret = get(context, false)
            prefSecret.putBool("mSavePass2", ch.opumlabs.opumbrowser.pref.store.SecretSettings.savePass.value)
            prefSecret.putBool("mLoginLock", ch.opumlabs.opumbrowser.pref.store.SecretSettings.loginLock.value)
            prefSecret.putInt(ch.opumlabs.opumbrowser.pref.store.SecretSettings.passLockType.value, "mPassLockType2")
            prefSecret.putString("mPassLockCode2", ch.opumlabs.opumbrowser.pref.store.SecretSettings.passLockCode.value)
            prefSecret.saveAsync()
        }

        @JvmStatic
        fun saveTouchLock(context: Context?) {
            if (context == null) return
            val prefSecret = get(context, false)
            prefSecret.putInt(ch.opumlabs.opumbrowser.pref.store.SecretSettings.touchLockType.value, "mTouchLockType")
            prefSecret.putString("mTouchLockCode", ch.opumlabs.opumbrowser.pref.store.SecretSettings.touchLockCode.value)
            prefSecret.saveAsync()
        }
    }
}
