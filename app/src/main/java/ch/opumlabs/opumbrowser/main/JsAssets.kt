package ch.opumlabs.opumbrowser.main

import android.content.Context
import android.content.res.AssetManager
import java.util.concurrent.ConcurrentHashMap

/**
 * The page scripts in `assets/js/<name>.js`: read on first use, then kept for the life of the app.
 * A script marks a value the app fills in as `%%key%%` ([fill]).
 */
object JsAssets {
    @Volatile
    private var assets: AssetManager? = null
    private val scripts = ConcurrentHashMap<String, String>()

    /** Called once from MainApp.onCreate. */
    fun init(context: Context) {
        assets = context.applicationContext.assets
    }

    /** The script `assets/js/[name].js`; "" when it can't be read (logged), which evaluates to nothing. */
    fun text(name: String): String {
        scripts[name]?.let { return it }
        val text = try {
            assets?.open("js/$name.js")?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: return ""
        } catch (e: Exception) {
            AppLog.skipped("JsAssets.text", e)
            return ""
        }
        scripts[name] = text
        return text
    }

    /** The script [name] with each `%%key%%` replaced by its value. */
    fun fill(name: String, vararg values: Pair<String, String>): String {
        var text = text(name)
        for ((key, value) in values) {
            text = text.replace("%%$key%%", value)
        }
        return text
    }

    /** [text] made safe to place between single quotes in a script. */
    fun quoted(text: String): String = text.replace("\\", "\\\\").replace("'", "\\'").replace("\n", "\\n")
}
