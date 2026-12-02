package ch.opumlabs.opumbrowser.db.book

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbSite
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookAds(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookAds_table (_id INTEGER PRIMARY KEY, _path TEXT, _title TEXT, _icon BLOB, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookAds_table")
        db.execSQL("CREATE TABLE DbBookAds_table (_id INTEGER PRIMARY KEY, _path TEXT, _title TEXT, _icon BLOB, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookAds? = null

        @JvmStatic
        fun get(context: Context?): DbBookAds {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookAds::class.java) {
                cached?.let { return it }
                val dbBookAds = DbBookAds(FileNames.appContextOf(context), "DbBookAds.db", null, 2)
                cached = dbBookAds
                return dbBookAds
            }
        }

        /** Adds a site to this list (or refreshes its time) and returns it as a list item.  */
        @JvmStatic
        fun addPath(context: Context?, path: String?): ChildItem? {
            if (context == null) {
                return null
            }
            return DbSite.addPath(get(context).writableDatabase, "DbBookAds_table", path)
        }
    }
}
