package ch.opumlabs.opumbrowser.highlight

import android.content.ContentValues
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.readlater.ReadLaterText

/**
 * Highlights (owner, 2026-12-04): passages marked in pages and in the reader, with a colour and a note, shown again
 * when the page opens. Kept per workspace like bookmarks (incognito uses the workspace it came from). All calls touch
 * the database: call them off the main thread. Changes bump [version] (Compose state).
 */
object Highlights {
    private const val T = DbHighlight.TABLE
    private const val COLUMNS = "_id, _url, _title, _quote, _prefix, _suffix, _color, _note, _added, _missing"

    /** Goes up on every change; the list reads it to redraw. */
    var version by mutableIntStateOf(0)
        private set

    private val main = Handler(Looper.getMainLooper())

    private fun changed() {
        main.post { version++ }
    }

    private fun db(context: Context): android.database.sqlite.SQLiteDatabase = DbHighlight.get(context).writableDatabase

    /** Keeps a new passage of [url]; its id, or -1. */
    fun add(context: Context, url: String, title: String?, quote: String, prefix: String, suffix: String, color: Int): Long = try {
        val values = ContentValues()
        values.put("_secret", Workspaces.sharedKey())
        values.put("_key", ReadLaterText.key(url))
        values.put("_url", url)
        values.put("_title", title?.trim()?.takeIf { it.isNotEmpty() } ?: ReadLaterText.site(url))
        values.put("_quote", quote)
        values.put("_prefix", prefix)
        values.put("_suffix", suffix)
        values.put("_color", color.coerceIn(0, HighlightText.COLORS - 1))
        values.put("_added", System.currentTimeMillis())
        values.put("_missing", 0)
        db(context).insert(T, null, values).also { changed() }
    } catch (e: Exception) {
        AppLog.skipped("Highlights.add", e)
        -1L
    }

    /** The passages of [url] in this workspace, oldest first. */
    fun forPage(context: Context, url: String?): List<Highlight> {
        if (url.isNullOrEmpty()) return emptyList()
        return query(context, "_secret=? AND _key=?", arrayOf(Workspaces.sharedKey(), ReadLaterText.key(url)), "_added")
    }

    /** Whether [url] has any passage in this workspace (cheap: checked on every page load). */
    fun any(context: Context, url: String?): Boolean = try {
        if (url.isNullOrEmpty()) false
        else db(context).rawQuery("SELECT 1 FROM $T WHERE _secret=? AND _key=? LIMIT 1", arrayOf(Workspaces.sharedKey(), ReadLaterText.key(url))).use { it.moveToFirst() }
    } catch (e: Exception) {
        AppLog.skipped("Highlights.any", e)
        false
    }

    /** This workspace's passages, newest first. */
    fun list(context: Context): List<Highlight> = query(context, "_secret=?", arrayOf(Workspaces.sharedKey()), "_added DESC")

    fun item(context: Context, id: Long): Highlight? = query(context, "_id=?", arrayOf(id.toString()), "_id").firstOrNull()

    fun remove(context: Context, id: Long) = write("remove") { db(context).delete(T, "_id=?", arrayOf(id.toString())) }

    /** Removes every passage of [url] in this workspace. */
    fun removePage(context: Context, url: String) = write("removePage") {
        db(context).delete(T, "_secret=? AND _key=?", arrayOf(Workspaces.sharedKey(), ReadLaterText.key(url)))
    }

    fun update(context: Context, id: Long, color: Int, note: String?) = write("update") {
        val values = ContentValues()
        values.put("_color", color.coerceIn(0, HighlightText.COLORS - 1))
        val text = note?.trim()?.takeIf { it.isNotEmpty() }
        if (text == null) values.putNull("_note") else values.put("_note", text)
        db(context).update(T, values, "_id=?", arrayOf(id.toString()))
    }

    /** Records which passages the open page had ([found]) and had not ([missing]); only real changes are written. */
    fun setMissing(context: Context, found: Collection<Long>, missing: Collection<Long>) {
        try {
            val db = db(context)
            var count = 0
            for ((ids, flag) in listOf(found to 0, missing to 1)) {
                if (ids.isEmpty()) continue
                val values = ContentValues()
                values.put("_missing", flag)
                count += db.update(T, values, "_missing<>$flag AND _id IN (${ids.joinToString(",")})", null)
            }
            if (count > 0) changed()
        } catch (e: Exception) {
            AppLog.skipped("Highlights.setMissing", e)
        }
    }

    private inline fun write(name: String, block: () -> Unit) {
        try {
            block()
            changed()
        } catch (e: Exception) {
            AppLog.skipped("Highlights.$name", e)
        }
    }

    private fun query(context: Context, where: String, args: Array<String>, order: String): List<Highlight> = try {
        db(context).rawQuery("SELECT $COLUMNS FROM $T WHERE $where ORDER BY $order", args).use { c ->
            val out = ArrayList<Highlight>()
            while (c.moveToNext()) {
                out.add(
                    Highlight(
                        c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getString(3).orEmpty(),
                        c.getString(4).orEmpty(), c.getString(5).orEmpty(), c.getInt(6), c.getString(7), c.getLong(8),
                        c.getInt(9) != 0,
                    )
                )
            }
            out
        }
    } catch (e: Exception) {
        AppLog.skipped("Highlights.query", e)
        emptyList()
    }
}
