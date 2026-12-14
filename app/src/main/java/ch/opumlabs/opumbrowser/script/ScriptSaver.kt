package ch.opumlabs.opumbrowser.script

import android.content.Context
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** Loads and saves what the user script editor works on (`DbBookScript`). All in the background. */
class ScriptSaver(private val context: Context, private val item: ChildItem?) {
    class Result(val id: Long, val exists: Boolean, val error: String?)

    private val newName: String by lazy {
        val now = Date()
        "User." + try { SimpleDateFormat("yyyyMMddhhmmssSSS", MainApp.currentLocale()).format(now) } catch (_: Exception) { now.time.toString() }
    }

    /** The stored source of [item]; null when there is none. */
    fun load(): String? {
        if (item == null || item.name.isNullOrEmpty() || item.namespace.isNullOrEmpty()) return null
        return try {
            DbUtil.query(
                DbBookScript.get(context).writableDatabase, "DbBookScript_table", arrayOf("_content"),
                "_name=? AND _namespace=?", arrayOf(item.name, item.namespace), null,
            )?.use { if (it.moveToFirst()) it.getString(0) else null }?.takeIf { it.isNotEmpty() }
        } catch (e: Exception) {
            AppLog.skipped("ScriptSaver.load", e)
            null
        }
    }

    fun template(): String = """
        // ==UserScript==
        // @name             $newName
        // @namespace        userscript://${newName.lowercase()}
        // @version          1.0
        // @description      User
        // @run-at           document-end
        // @match            https://*
        // ==/UserScript==

        (function() {

            // your code here

        })();

    """.trimIndent()

    /** Saves [text]; a new name that another script has is refused ([Result.exists]). */
    fun save(text: String): Result {
        val locale: Locale? = MainApp.currentLocale()
        val language = locale?.language?.takeIf { it.isNotEmpty() }?.lowercase(Locale.US)
        val region = locale?.country?.takeIf { it.isNotEmpty() && language != null }?.let { "$language-${it.lowercase(Locale.US)}" }
        val hasPath = !item?.path.isNullOrEmpty()
        val script = Script.parse(
            context, if (hasPath) item.path else "userscript://${newName.lowercase()}", if (hasPath) item.name else newName, text, language, region, true,
        )
        val error = Script.pendingText
        Script.pendingText = null
        if (script == null) return Result(0L, false, error)
        val name = script.name
        val namespace = script.namespace
        val renamed = name != item?.name || namespace != item?.namespace
        if (renamed && !name.isNullOrEmpty() && !namespace.isNullOrEmpty() && DbUtil.existsWhere(
                DbBookScript.get(context).writableDatabase, "DbBookScript_table", null, "_name=? AND _namespace=?", arrayOf(name, namespace),
            ) == 1
        ) return Result(0L, true, null)
        val saved = DbBookScript.saveScript(context, script, item, language, region) ?: return Result(0L, false, error)
        val data = DataBookScript.instance(context)
        if (data.itemIds != null) data.putItem(saved)
        return Result(saved.id, false, null)
    }
}
