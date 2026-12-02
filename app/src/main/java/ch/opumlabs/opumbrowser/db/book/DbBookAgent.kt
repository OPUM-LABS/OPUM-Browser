package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookAgent(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookAgent_table (_id INTEGER PRIMARY KEY, _title TEXT, _text TEXT, _icon BLOB, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookAgent_table")
        db.execSQL("CREATE TABLE DbBookAgent_table (_id INTEGER PRIMARY KEY, _title TEXT, _text TEXT, _icon BLOB, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookAgent? = null

        @JvmStatic
        fun get(context: Context?): DbBookAgent {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookAgent::class.java) {
                cached?.let { return it }
                val dbBookAgent = DbBookAgent(FileNames.appContextOf(context), "DbBookAgent.db", null, 1)
                cached = dbBookAgent
                return dbBookAgent
            }
        }

        @JvmStatic
        fun titleById(context: Context?, id: Long): String? {
            var cursor: Cursor?
            var title: String? = null
            if (context != null && id > 0) {
                try {
                    cursor = DbUtil.queryById(
                        get(context).writableDatabase,
                        "DbBookAgent_table",
                        arrayOf<String?>("_title"),
                        id
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                title = cursor.getString(cursor.getColumnIndex("_title"))
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbBookAgent.titleById", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
            return title
        }
    }
}
