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

class DbBookSub(context: Context?, nameParam: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, nameParam, factory, version) {

    internal class ExistsWhereTask(val context: Context?,
                                   val path: String?,
                                   val sub: String?,
                                   val sync: Int,
                                   val count: Int
    ) : Runnable {
        override fun run() {
            val dbBookSub: DbBookSub? = Companion.cached
            val path = this.path
            if (path.isNullOrEmpty()) {
                return
            }
            val args = arrayOf<String?>(path)
            val context = this.context
            val writableDatabase = get(context).writableDatabase
            val exists = DbUtil.existsWhere(writableDatabase, "DbBookSub_table", null, "_path=?", args)
            if (exists != 0) {
                val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", path); cv.put("_sub", sub) }
                contentValues.put("_sync", sync)
                contentValues.put("_lang", count)
                contentValues.put("_time", System.currentTimeMillis())
                if (exists == 1) {
                    DbUtil.updateWhere(writableDatabase, "DbBookSub_table", contentValues, "_path=?", args)
                } else if (DbUtil.insert(writableDatabase, "DbBookSub_table", contentValues) != 0L) {
                    trimOld(context)
                }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookSub_table (_id INTEGER PRIMARY KEY, _path TEXT, _sub TEXT, _sync INTEGER, _lang INTEGER, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookSub_table")
        db.execSQL("CREATE TABLE DbBookSub_table (_id INTEGER PRIMARY KEY, _path TEXT, _sub TEXT, _sync INTEGER, _lang INTEGER, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookSub? = null

        @JvmStatic
        fun trimOld(context: Context?) {
            if (context == null) {
                return
            }
            // Keeps at most 500 rows: drops the oldest one.
            var oldest: Long = 0
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookSub_table",
                    arrayOf<String?>("_id"),
                    null,
                    null,
                    "_time ASC"
                )
                if (cursor != null && cursor.count > 500 && cursor.moveToFirst()) {
                    oldest = cursor.getLong(cursor.getColumnIndex("_id"))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookSub.trimOld", e)
            }
            cursor?.close()
            if (oldest > 0) {
                DbUtil.deleteById(get(context).writableDatabase, "DbBookSub_table", oldest)
            }
        }

        @JvmStatic
        fun get(context: Context?): DbBookSub {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookSub::class.java) {
                cached?.let { return it }
                val dbBookSub = DbBookSub(FileNames.appContextOf(context), "DbBookSub.db", null, 1)
                cached = dbBookSub
                return dbBookSub
            }
        }

        @JvmStatic
        fun putSub(context: Context?, type: Int, path: String?, uriString: String?) {
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            val writableDatabase = get(context).writableDatabase
            val args: Array<String?>? = arrayOf<String?>(path)
            val exists = DbUtil.existsWhere(writableDatabase, "DbBookSub_table", null, "_path=?", args)
            if (exists == 0) {
                return
            }
            val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", path); cv.put("_rsv1", uriString) }
            contentValues.put("_rsv4", type)
            contentValues.put("_time", System.currentTimeMillis())
            if (exists == 1) {
                DbUtil.updateWhere(writableDatabase, "DbBookSub_table", contentValues, "_path=?", args)
            } else if (DbUtil.insert(writableDatabase, "DbBookSub_table", contentValues) != 0L) {
                trimOld(context)
            }
        }

        @JvmStatic
        fun addAsync(context: Context?, path: String?, sub: String?, type: Int, sync: Int) {
            val appContext = FileNames.appContextOf(context) ?: return
            Background.run(appContext, ExistsWhereTask(appContext, path, sub, type, sync))
        }

    }
}
