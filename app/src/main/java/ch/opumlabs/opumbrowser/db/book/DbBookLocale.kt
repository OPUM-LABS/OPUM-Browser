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

class DbBookLocale(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookLocale_table (_id INTEGER PRIMARY KEY, _code TEXT, _index INTEGER, _name TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookLocale_table")
        db.execSQL("CREATE TABLE DbBookLocale_table (_id INTEGER PRIMARY KEY, _code TEXT, _index INTEGER, _name TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookLocale? = null

        @JvmStatic
        fun get(context: Context?): DbBookLocale {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookLocale::class.java) {
                cached?.let { return it }
                val dbBookLocale = DbBookLocale(FileNames.appContextOf(context), "DbBookLocale.db", null, 1)
                cached = dbBookLocale
                return dbBookLocale
            }
        }

        @JvmStatic
        fun tagsOf(context: Context?, localeTag: String?): ArrayList<String?>? {
            var cursor: Cursor? = null
            if (context == null || localeTag.isNullOrEmpty()) {
                return null
            }
            val columns = arrayOf<String?>("_name")
            val args = arrayOf<String?>(localeTag)
            val tags: ArrayList<String?> = ArrayList()
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookLocale_table",
                    columns,
                    "_code=?",
                    args,
                    "_index ASC"
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex("_name")
                    do {
                        val tag = cursor.getString(columnIndex)
                        if (!tag.isNullOrEmpty()) {
                            tags.add(tag)
                        }
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookLocale.tagsOf", e)
            }
            cursor?.close()
            return tags
        }
    }
}
