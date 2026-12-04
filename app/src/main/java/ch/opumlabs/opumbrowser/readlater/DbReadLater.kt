package ch.opumlabs.opumbrowser.readlater

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * The read-later list (2026-12-04): one row per article, keyed per workspace (`_secret` = [ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey],
 * as bookmarks). `_key` is [ReadLaterText.key] of the address, `_article` the article as JSON ([ReadLaterText.toJson]),
 * null for an address not fetched yet. In backups as its own file ([NAME]).
 */
class DbReadLater private constructor(context: Context?) : SQLiteOpenHelper(context, NAME, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE (_id INTEGER PRIMARY KEY, _secret TEXT, _key TEXT, _url TEXT, _title TEXT, _site TEXT, " +
                "_excerpt TEXT, _image TEXT, _added INTEGER, _read INTEGER, _progress INTEGER, _article TEXT);"
        )
        db.execSQL("CREATE INDEX ${TABLE}_key ON $TABLE (_secret, _key);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        const val NAME = "DbReadLater.db"
        const val TABLE = "DbReadLater_table"

        @Volatile
        private var cached: DbReadLater? = null

        fun get(context: Context?): DbReadLater {
            cached?.let { return it }
            synchronized(DbReadLater::class.java) {
                cached?.let { return it }
                return DbReadLater(FileNames.appContextOf(context)).also { cached = it }
            }
        }
    }
}
