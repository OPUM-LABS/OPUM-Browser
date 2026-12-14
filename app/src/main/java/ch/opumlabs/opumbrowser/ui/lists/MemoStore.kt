package ch.opumlabs.opumbrowser.ui.lists

import android.content.ContentValues
import android.content.Context
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookMemo
import ch.opumlabs.opumbrowser.main.AppLog

internal data class Memo(val id: Long, val text: String, val time: Long, val order: Long) {
    /** The first line with letters in it, and what follows. */
    val title: String get() = text.trim().substringBefore('\n').trim()
    val rest: String get() = text.trim().substringAfter('\n', "").trim()
}

/** The memo store (`_text`, `_time`, `_order`; a new memo gets the current time as its order). In the background. */
internal class MemoStore(private val context: Context) {
    private fun db() = DbBookMemo.get(context).writableDatabase

    fun load(): List<Memo> {
        val result = ArrayList<Memo>()
        try {
            DbUtil.query(db(), TABLE, null, null, null, "_order ASC")?.use { cursor ->
                val id = cursor.getColumnIndex("_id")
                val text = cursor.getColumnIndex("_text")
                val time = cursor.getColumnIndex("_time")
                val order = cursor.getColumnIndex("_order")
                while (cursor.moveToNext()) {
                    result.add(Memo(cursor.getLong(id), cursor.getString(text) ?: "", cursor.getLong(time), cursor.getLong(order)))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("MemoStore.load", e)
        }
        return result.sortedWith(compareBy<Memo> { it.order }.thenBy { it.time })
    }

    /** Saves [text] in memo [id], or as a new one (0), and returns its id. */
    @Synchronized
    fun save(id: Long, text: String): Long {
        val values = ContentValues()
        values.put("_text", text)
        if (id > 0) {
            DbUtil.updateById(db(), TABLE, values, id)
            return id
        }
        val now = System.currentTimeMillis()
        values.put("_time", now)
        values.put("_order", now)
        return db().insert(TABLE, null, values).coerceAtLeast(0L)
    }

    /** Puts a deleted memo back where it was. */
    fun restore(memo: Memo) {
        val values = ContentValues()
        values.put("_text", memo.text)
        values.put("_time", memo.time)
        values.put("_order", memo.order)
        DbUtil.insert(db(), TABLE, values)
    }

    fun delete(id: Long) = DbUtil.deleteById(db(), TABLE, id)

    fun deleteAll() = DbUtil.deleteWhere(db(), TABLE, null, null)

    fun setOrder(id: Long, order: Long) {
        val values = ContentValues()
        values.put("_order", order)
        DbUtil.updateById(db(), TABLE, values, id)
    }

    private companion object {
        const val TABLE = "DbBookMemo_table"
    }
}
