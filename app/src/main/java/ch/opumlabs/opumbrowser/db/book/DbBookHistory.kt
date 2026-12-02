package ch.opumlabs.opumbrowser.db.book

import android.content.Context
import ch.opumlabs.opumbrowser.pref.store.BrowserSettings
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbExport
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.main.MainUtil
import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookHistory(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookHistory_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _path TEXT, _title TEXT, _icon BLOB, _time INTEGER, _count INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookHistory_table")
        db.execSQL("CREATE TABLE DbBookHistory_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _path TEXT, _title TEXT, _icon BLOB, _time INTEGER, _count INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookHistory? = null

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookHistory_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return DbExport.exportCsv(cursor, path, RowWriter { bufferedWriter: BufferedWriter, row: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeIntEntry(bufferedWriter, "_secret", row.getInt(row.getColumnIndex("_secret")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", row.getString(row.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", row.getString(row.getColumnIndex("_title")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", row.getLong(row.getColumnIndex("_time")))
            })
        }

        @JvmStatic
        fun get(context: Context?): DbBookHistory {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookHistory::class.java) {
                cached?.let { return it }
                val dbBookHistory = DbBookHistory(FileNames.appContextOf(context), "DbBookHistory.db", null, 2)
                cached = dbBookHistory
                return dbBookHistory
            }
        }

        @JvmStatic
        fun clearAll(context: Context?) {
            if (context == null) {
                return
            }
            DbUtil.deleteWhere(get(context).writableDatabase, "DbBookHistory_table", null, null)
        }

        @JvmStatic
        fun clearSecret(context: Context?, secret: Boolean) {
            if (context == null) {
                return
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase,
                "DbBookHistory_table",
                "_secret=?",
                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret))
            )
        }

        @JvmStatic
        fun clearOld(context: Context?) {
            if (BrowserSettings.historyTime.value == -1 || context == null) {
                return
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase,
                "DbBookHistory_table",
                "_time<?",
                arrayOf<String?>((System.currentTimeMillis() - ((BrowserSettings.historyTime.value.toLong()) * 86400000)).toString())
            )
        }
    }
}
