package ch.opumlabs.opumbrowser.pref

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import com.google.gson.JsonElement
import com.google.gson.JsonNull
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.io.BufferedReader
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.io.InputStreamReader
import java.nio.charset.StandardCharsets
import ch.opumlabs.opumbrowser.main.StreamUtil

open class PrefCore(context: Context?, prefName: String?) {
    val dataLock: Any = Any()
    val saveLock: Any = Any()
    var oldPath: String? = null
    var filePath: String? = null
    var json: JsonObject? = null
    var saving: Boolean = false
    var saveAgain: Boolean = false
    /** Set by [init]; the background save needs it. */
    private var appContext: Context? = null

    private fun saveTask(): Runnable {
        return Runnable {
            save()
        }
    }

    init {
        if (context != null) {
            init(context, prefName)
        }
    }

    fun saveAsync() {
        val saveTask: Runnable = saveTask()
        Background.run(appContext, saveTask)
    }

    fun writeFile() {
        val save: String?
        val path = filePath
        if (json == null || path.isNullOrEmpty()) {
            return
        }
        // written to a side file and renamed over the old one, so a failed write (full storage, app killed)
        // leaves the previous settings whole instead of an empty or cut file
        val temp = File("$path.tmp")
        try {
            synchronized(dataLock) {
                save = json.toString()
            }
            if (save.isNullOrEmpty()) {
                return
            }
            val oldDir = oldPath
            if (!oldDir.isNullOrEmpty()) {
                val file = File(oldDir)
                if (!file.isDirectory()) {
                    file.mkdir()
                }
            }
            FileOutputStream(temp).use { fileOut ->
                fileOut.write(save.toByteArray(StandardCharsets.UTF_8))
                fileOut.flush()
                fileOut.fd.sync()
            }
            if (!temp.renameTo(File(path))) {
                temp.delete()
            }
        } catch (e: Exception) {
            AppLog.skipped("PrefCore.writeFile", e)
            temp.delete()
        }
    }

    fun save() {
        synchronized(saveLock) {
            if (saving) {
                this.saveAgain = true
                return
            }
            saving = true
            writeFile()
            val saveAgain = this.saveAgain
            this.saveAgain = false
            if (saveAgain) {
                writeFile()
            }
            synchronized(saveLock) {
                saving = false
            }
        }
    }

    fun readBool(key: String?, fallback: Boolean): Boolean {
        val jsonObject = json
        val jsonElement: JsonElement? = if (jsonObject != null) jsonObject[key] else null
        if (jsonObject != null && jsonElement != null) {
            try {
                if (jsonElement !is JsonNull) {
                    return jsonElement.asBoolean
                }
            } catch (e: Exception) {
                AppLog.skipped("PrefCore.readBool", e)
            }
        }
        return fallback
    }

    fun readFloat(key: String?, fallback: Float): Float {
        val jsonObject = json
        val jsonElement: JsonElement? = if (jsonObject != null) jsonObject[key] else null
        if (jsonObject != null && jsonElement != null) {
            try {
                if (jsonElement !is JsonNull) {
                    return jsonElement.asFloat
                }
            } catch (e: Exception) {
                AppLog.skipped("PrefCore.readFloat", e)
            }
        }
        return fallback
    }

    fun readInt(fallback: Int, key: String?): Int {
        val jsonObject = json
        val jsonElement: JsonElement? = if (jsonObject != null) jsonObject[key] else null
        if (jsonObject != null && jsonElement != null) {
            try {
                if (jsonElement !is JsonNull) {
                    return jsonElement.asInt
                }
            } catch (e: Exception) {
                AppLog.skipped("PrefCore.readInt", e)
            }
        }
        return fallback
    }

    fun readLong(fallback: Long, key: String?): Long {
        val jsonObject = json
        val jsonElement: JsonElement? = if (jsonObject != null) jsonObject[key] else null
        if (jsonObject != null && jsonElement != null) {
            try {
                if (jsonElement !is JsonNull) {
                    return jsonElement.asLong
                }
            } catch (e: Exception) {
                AppLog.skipped("PrefCore.readLong", e)
            }
        }
        return fallback
    }

    fun readString(key: String?, fallback: String?): String? {
        val jsonObject = json
        val jsonElement: JsonElement? = if (jsonObject != null) jsonObject[key] else null
        if (jsonObject != null && jsonElement != null) {
            try {
                val text: String? = if (jsonElement !is JsonNull) jsonElement.asString else null
                if (jsonElement !is JsonNull && text != null) {
                    return text
                }
            } catch (e: Exception) {
                AppLog.skipped("PrefCore.readString", e)
            }
        }
        return fallback
    }

    fun init(context: Context?, fileName: String?) {
        if (context != null) {
            appContext = context.applicationContext
            try {
                val path = File(context.filesDir, ".pref").path
                if (path.isNullOrEmpty()) {
                    return
                }
                oldPath = path
                filePath = path + "/" + fileName
                load()
            } catch (e: Exception) {
                AppLog.skipped("PrefCore.init", e)
            }
        }
    }

    fun notLoaded(): Boolean {
        return json == null
    }

    /** Loads the stored preference JSON from [.d] into [.e] (kept as is if unreadable).  */
    fun load() {
        val path = filePath
        if (path.isNullOrEmpty() || !File(path).exists()) {
            return
        }
        var json: String? = null
        var `in`: InputStream? = null
        var reader: BufferedReader? = null
        try {
            `in` = StreamUtil.openFileInput(path)
            reader = BufferedReader(InputStreamReader(`in`, StandardCharsets.UTF_8))
            val sb = StringBuilder()
            for (line in reader.lineSequence()) {
                sb.append(line)
            }
            json = sb.toString()
        } catch (e: Exception) {
            AppLog.skipped("PrefCore.load", e)
        }
        if (reader != null) {
            try {
                reader.close()
            } catch (_: Exception) {
            }
        }
        if (`in` != null) {
            try {
                `in`.close()
            } catch (_: Exception) {
            }
        }
        if (json.isNullOrEmpty()) {
            return
        }
        var loaded: JsonObject? = null
        try {
            loaded = JsonParser.parseString(json).asJsonObject
        } catch (e: Exception) {
            AppLog.skipped("PrefCore.load", e)
        }
        if (loaded != null) {
            synchronized(dataLock) {
                this.json = loaded
            }
        }
    }

    fun putBool(key: String?, user: Boolean) {
        synchronized(dataLock) {
            var jsonObject = json
            if (jsonObject == null) {
                jsonObject = JsonObject()
                json = jsonObject
            }
            jsonObject.addProperty(key, user)
        }
    }

    fun putFloat(key: String?, rate: Float) {
        synchronized(dataLock) {
            var jsonObject = json
            if (jsonObject == null) {
                jsonObject = JsonObject()
                json = jsonObject
            }
            jsonObject.addProperty(key, rate)
        }
    }

    fun putInt(days: Int, key: String?) {
        synchronized(dataLock) {
            var jsonObject = json
            if (jsonObject == null) {
                jsonObject = JsonObject()
                json = jsonObject
            }
            jsonObject.addProperty(key, days)
        }
    }

    fun putLong(now: Long, key: String?) {
        synchronized(dataLock) {
            var jsonObject = json
            if (jsonObject == null) {
                jsonObject = JsonObject()
                json = jsonObject
            }
            jsonObject.addProperty(key, now)
        }
    }

    fun putString(key: String?, lang: String?) {
        var lang = lang
        if (lang == null) {
            lang = ""
        }
        synchronized(dataLock) {
            var jsonObject = json
            if (jsonObject == null) {
                jsonObject = JsonObject()
                json = jsonObject
            }
            jsonObject.addProperty(key, lang)
        }
    }

    /** The file holds a value for [key] (stored once; absent = never changed). */
    fun has(key: String?): Boolean = synchronized(this.dataLock) { this.json?.has(key) == true }

    /** Removes every key not in [keep]; true when something was removed (the caller saves). */
    fun dropKeysExcept(keep: Set<String>): Boolean {
        synchronized(dataLock) {
            val jsonObject = json ?: return false
            val stale = jsonObject.keySet().filter { it !in keep }
            for (k in stale) jsonObject.remove(k)
            return stale.isNotEmpty()
        }
    }

    fun removeKey(key: String?) {
        synchronized(dataLock) {
            val jsonObject = json ?: return
            jsonObject.remove(key)
        }
    }
}
