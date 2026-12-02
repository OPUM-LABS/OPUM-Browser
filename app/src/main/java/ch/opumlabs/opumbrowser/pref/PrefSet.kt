package ch.opumlabs.opumbrowser.pref

import android.content.Context

object PrefSet {
    @JvmStatic
    fun prefFor(context: Context?, prefIndex: Int): PrefCore? {
        if (prefIndex == 0) {
            return PrefAlbum.get(context, false)
        }
        if (prefIndex == 1) {
            return PrefEditor.get(context)
        }
        if (prefIndex == 2) {
            return PrefFloat.get(context)
        }
        if (prefIndex == 3) {
            return PrefImage.get(context, false)
        }
        if (prefIndex == 4) {
            return PrefList.get(context, false)
        }
        if (prefIndex == 5) {
            return PrefMain.get(context, false)
        }
        if (prefIndex == 6) {
            return PrefPath.get(context, false)
        }
        if (prefIndex == 7) {
            return PrefPdf.get(context, false)
        }
        if (prefIndex == 8) {
            return PrefRead.get(context, false)
        }
        if (prefIndex == 9) {
            return PrefSecret.get(context, false)
        }
        if (prefIndex == 10) {
            return PrefSub.get(context)
        }
        if (prefIndex == 11) {
            return PrefSync.get(context, false)
        }
        if (prefIndex == 12) {
            return PrefTts.get(context, false)
        }
        if (prefIndex == 13) {
            return PrefVideo.get(context)
        }
        if (prefIndex == 14) {
            return PrefWeb.get(context, false)
        }
        if (prefIndex == 15) {
            return PrefZone.get(context, false)
        }
        if (prefIndex == 16) {
            return PrefZtwo.get(context, false)
        }
        if (prefIndex == 17) {
            return PrefZtri.get(context)
        }
        return null
    }

    @JvmStatic
    fun putLong(prefIndex: Int, now: Long, context: Context?, key: String?) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.putLong(now, key)
        prefCore.saveAsync()
    }

    @JvmStatic
    fun putBool(prefIndex: Int, context: Context?, key: String?, boolValue: Boolean) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.putBool(key, boolValue)
        prefCore.saveAsync()
    }

    @JvmStatic
    fun putSpeedRate(context: Context?, playbackRate: Float) {
        val prefCore = prefFor(context, 16) ?: return
        prefCore.putFloat("mYouSpdRate", playbackRate)
        prefCore.saveAsync()
    }

    @JvmStatic
    fun putInt(context: Context?, prefIndex: Int, value: Int, key: String?) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.putInt(value, key)
        prefCore.saveAsync()
    }

    @JvmStatic
    fun putString(context: Context?, prefIndex: Int, key: String?, path: String?) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.putString(key, path)
        prefCore.saveAsync()
    }

    @JvmStatic
    fun putBoolNow(prefIndex: Int, context: Context?, key: String?, boolValue: Boolean) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.putBool(key, boolValue)
        prefCore.save()
    }

    @JvmStatic
    fun putDownUri(context: Context?, dir: String?) {
        val prefCore = prefFor(context, 6) ?: return
        prefCore.putString("mUriDown", dir)
        prefCore.save()
    }

    @JvmStatic
    fun remove(context: Context?, prefIndex: Int, key: String?) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.removeKey(key)
        prefCore.saveAsync()
    }

    @JvmStatic
    fun removeNow(context: Context?, prefIndex: Int, key: String?) {
        val prefCore = prefFor(context, prefIndex) ?: return
        prefCore.removeKey(key)
        prefCore.save()
    }
}
