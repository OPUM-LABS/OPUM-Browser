package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookVpos(context: Context?, nameParam: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, nameParam, factory, version) {

    internal class ExistsWhereTask(val context: Context?,
                                   val position: Int,
                                   val path: String?
    ) : Runnable {
        override fun run() {
            val path = this.path
            if (path.isNullOrEmpty()) {
                return
            }
            val args = arrayOf<String?>(path)
            val context = this.context
            val db = get(context).writableDatabase
            val state = DbUtil.existsWhere(db, "DbBookVpos_table", null, "_path=?", args)
            if (state == 0) {
                return
            }
            val cv = android.content.ContentValues().also { cv -> cv.put("_path", path) }
            cv.put("_pos", position)
            cv.put("_time", System.currentTimeMillis())
            if (state == 1) {
                DbUtil.updateWhere(db, "DbBookVpos_table", cv, "_path=?", args)
                return
            }
            if (DbUtil.insert(db, "DbBookVpos_table", cv) == 0L) {
                return
            }
            // Keeps at most 500 positions: drops the oldest one.
            var oldest: Long = 0
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookVpos_table",
                    arrayOf<String?>("_id"),
                    null,
                    null,
                    "_time ASC"
                )
                if (cursor != null && cursor.count > 500 && cursor.moveToFirst()) {
                    oldest = cursor.getLong(cursor.getColumnIndex("_id"))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookVpos.run", e)
            }
            cursor?.close()
            if (oldest > 0) {
                DbUtil.deleteById(get(context).writableDatabase, "DbBookVpos_table", oldest)
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookVpos_table (_id INTEGER PRIMARY KEY, _path TEXT, _pos INTEGER, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookVpos_table")
        db.execSQL("CREATE TABLE DbBookVpos_table (_id INTEGER PRIMARY KEY, _path TEXT, _pos INTEGER, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookVpos? = null

        /** Where [path] (a video, a recording, a text) was left, 0 when nothing is remembered. Reads the database. */
        fun positionOf(context: Context?, path: String): Int = try {
            DbUtil.query(get(context).writableDatabase, "DbBookVpos_table", arrayOf("_pos"), "_path=?", arrayOf(path), null)?.use {
                if (it.moveToFirst()) it.getInt(0) else 0
            } ?: 0
        } catch (_: Throwable) {
            0
        }

        @JvmStatic
        fun get(context: Context?): DbBookVpos {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookVpos::class.java) {
                cached?.let { return it }
                val dbBookVpos = DbBookVpos(FileNames.appContextOf(context), "DbBookVpos.db", null, 1)
                cached = dbBookVpos
                return dbBookVpos
            }
        }

        @JvmStatic
        fun savePosition(context: Context?, current: Int, source: String?) {
            val appContext = FileNames.appContextOf(context) ?: return
            Background.run(appContext, ExistsWhereTask(appContext, current, source))
        }
    }
}
