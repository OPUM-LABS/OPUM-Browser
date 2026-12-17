package ch.opumlabs.opumbrowser.readlater

import android.content.ContentValues
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.web.ReaderExtract
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The read-later list (owner, 2026-12-04): articles saved as reader text to read later, offline too, with how far
 * they were read. All calls touch the database: call them off the main thread. Changes bump [version] (Compose state)
 * and tell [listeners] on the main thread.
 */
object ReadLater {
    private const val T = DbReadLater.TABLE
    private const val COLUMNS = "_id, _url, _title, _site, _excerpt, _image, _added, _read, _progress, _article IS NOT NULL"

    /** Goes up on every change; the tile and the list read it to redraw. */
    var version by mutableIntStateOf(0)
        private set

    val listeners = CopyOnWriteArrayList<() -> Unit>()

    private val main = Handler(Looper.getMainLooper())

    private fun changed() {
        main.post {
            version++
            for (listener in listeners) listener()
        }
    }

    private fun db(context: Context): android.database.sqlite.SQLiteDatabase = DbReadLater.get(context).writableDatabase

    /**
     * Saves [url] with its [article] (null: the address alone, fetched when opened). An address already on the list
     * keeps its place and read state, and gets the article when it had none. [space]: the workspace whose list gets it
     * (a fetch that ends after a workspace switch still files it where it was saved). The entry's id, or -1.
     */
    fun add(context: Context, url: String, title: String?, article: ReaderExtract.Result? = null, space: Int = Workspaces.sharedNumber()): Long = try {
        val key = ReadLaterText.key(url)
        val secret = space.toString()
        val db = db(context)
        val old = db.rawQuery("SELECT _id FROM $T WHERE _secret=? AND _key=?", arrayOf(secret, key)).use { if (it.moveToFirst()) it.getLong(0) else -1L }
        val values = ContentValues()
        val name = title?.trim()?.takeIf { it.isNotEmpty() } ?: article?.title?.trim()?.takeIf { it.isNotEmpty() }
        if (article != null) {
            values.put("_article", ReadLaterText.toJson(article))
            article.excerpt?.let { values.put("_excerpt", it.take(300)) }
            ReadLaterText.image(article.head)?.let { values.put("_image", it) }
        }
        val id = if (old >= 0) {
            if (name != null) values.put("_title", name)
            if (values.size() > 0) db.update(T, values, "_id=?", arrayOf(old.toString()))
            old
        } else {
            values.put("_secret", secret)
            values.put("_key", key)
            values.put("_url", url)
            values.put("_title", name ?: ReadLaterText.site(url))
            values.put("_site", ReadLaterText.site(url))
            values.put("_added", System.currentTimeMillis())
            values.put("_read", 0L)
            values.put("_progress", 0)
            db.insert(T, null, values)
        }
        changed()
        id
    } catch (e: Exception) {
        AppLog.skipped("ReadLater.add", e)
        -1L
    }

    /** The entry for [url] in workspace [space] (default: the one in use), or null. */
    fun find(context: Context, url: String?, space: Int = Workspaces.sharedNumber()): ReadLaterItem? {
        if (url.isNullOrEmpty()) return null
        return query(context, "_secret=? AND _key=?", arrayOf(space.toString(), ReadLaterText.key(url))).firstOrNull()
    }

    fun item(context: Context, id: Long): ReadLaterItem? = query(context, "_id=?", arrayOf(id.toString())).firstOrNull()

    /** This workspace's list in its order ([ReadLaterText.sorted]). */
    fun list(context: Context): List<ReadLaterItem> = ReadLaterText.sorted(query(context, "_secret=?", arrayOf(Workspaces.sharedKey())))

    fun unreadCount(context: Context): Int = try {
        db(context).rawQuery("SELECT COUNT(*) FROM $T WHERE _secret=? AND _read=0", arrayOf(Workspaces.sharedKey())).use { if (it.moveToFirst()) it.getInt(0) else 0 }
    } catch (e: Exception) {
        AppLog.skipped("ReadLater.unreadCount", e)
        0
    }

    /** The stored article of entry [id], or null (none stored, or it cannot be read). */
    fun article(context: Context, id: Long): ReaderExtract.Result? = try {
        db(context).rawQuery("SELECT _article FROM $T WHERE _id=?", arrayOf(id.toString())).use { if (it.moveToFirst()) ReadLaterText.fromJson(it.getString(0)) else null }
    } catch (e: Exception) {
        AppLog.skipped("ReadLater.article", e)
        null
    }

    fun remove(context: Context, id: Long) = write("remove") { db(context).delete(T, "_id=?", arrayOf(id.toString())) }

    /** Removes this workspace's read articles. */
    fun removeRead(context: Context) = write("removeRead") { db(context).delete(T, "_secret=? AND _read>0", arrayOf(Workspaces.sharedKey())) }

    fun setRead(context: Context, id: Long, read: Boolean) = write("setRead") {
        val values = ContentValues()
        values.put("_read", if (read) System.currentTimeMillis() else 0L)
        if (!read) values.put("_progress", 0)
        db(context).update(T, values, "_id=?", arrayOf(id.toString()))
    }

    /** How far [id] was read; from [ReadLaterText.READ_AT] on it counts as read. */
    fun setProgress(context: Context, id: Long, percent: Int) = write("setProgress") {
        val p = percent.coerceIn(0, 100)
        val values = ContentValues()
        values.put("_progress", p)
        if (p >= ReadLaterText.READ_AT) {
            db(context).rawQuery("SELECT _read FROM $T WHERE _id=?", arrayOf(id.toString())).use {
                if (it.moveToFirst() && it.getLong(0) == 0L) values.put("_read", System.currentTimeMillis())
            }
        }
        db(context).update(T, values, "_id=?", arrayOf(id.toString()))
    }

    private inline fun write(name: String, block: () -> Unit) {
        try {
            block()
            changed()
        } catch (e: Exception) {
            AppLog.skipped("ReadLater.$name", e)
        }
    }

    private fun query(context: Context, where: String, args: Array<String>): List<ReadLaterItem> = try {
        db(context).rawQuery("SELECT $COLUMNS FROM $T WHERE $where", args).use { c ->
            val out = ArrayList<ReadLaterItem>()
            while (c.moveToNext()) {
                out.add(
                    ReadLaterItem(
                        c.getLong(0), c.getString(1).orEmpty(), c.getString(2).orEmpty(), c.getString(3).orEmpty(),
                        c.getString(4), c.getString(5), c.getLong(6), c.getLong(7), c.getInt(8), c.getInt(9) != 0,
                    )
                )
            }
            out
        }
    } catch (e: Exception) {
        AppLog.skipped("ReadLater.query", e)
        emptyList()
    }
}
