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

class DbAdsCmd(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbAdsCmd_table (_id INTEGER PRIMARY KEY, _host TEXT, _ele TEXT, _doc TEXT, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbAdsCmd_table")
        db.execSQL("CREATE TABLE DbAdsCmd_table (_id INTEGER PRIMARY KEY, _host TEXT, _ele TEXT, _doc TEXT, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbAdsCmd? = null

        @JvmStatic
        fun getCmd(context: Context?, host: String?, column: String?): String? {
            var cursor: Cursor?
            var valueText: String? = null
            if (context != null && !host.isNullOrEmpty()) {
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbAdsCmd_table",
                        arrayOf<String?>(column),
                        "_host=?",
                        arrayOf<String?>(host),
                        null
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                valueText = cursor.getString(cursor.getColumnIndex(column))
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbAdsCmd.getCmd", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
            return valueText
        }

        @JvmStatic
        fun get(context: Context?): DbAdsCmd {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbAdsCmd::class.java) {
                cached?.let { return it }
                val dbAdsCmd = DbAdsCmd(FileNames.appContextOf(context), "DbAdsCmd.db", null, 1)
                cached = dbAdsCmd
                return dbAdsCmd
            }
        }

    }
}
