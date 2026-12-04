package ch.opumlabs.opumbrowser.watch

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Watched pages (2026-12-04): one row per page and workspace (`_secret` = the workspace number, as bookmarks).
 * `_selector` is the watched part (CSS) or null for the whole page, `_text` / `_hash` the text seen at the last check
 * ([PageWatchText.join]), `_etag` / `_modified` the server's answers for a cheap "not modified". In backups as its own
 * file ([NAME]).
 */
class DbPageWatch private constructor(context: Context?) : SQLiteOpenHelper(context, NAME, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE (_id INTEGER PRIMARY KEY, _secret TEXT, _url TEXT, _title TEXT, _selector TEXT, " +
                "_interval INTEGER, _scripts INTEGER, _cookies INTEGER, _wifi INTEGER, _paused INTEGER, _added INTEGER, " +
                "_checked INTEGER, _changed INTEGER, _unseen INTEGER, _summary TEXT, _error INTEGER, _hash TEXT, _text TEXT, " +
                "_etag TEXT, _modified TEXT);"
        )
        db.execSQL("CREATE INDEX ${TABLE}_url ON $TABLE (_secret, _url);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        const val NAME = "DbPageWatch.db"
        const val TABLE = "DbPageWatch_table"

        @Volatile
        private var cached: DbPageWatch? = null

        fun get(context: Context?): DbPageWatch {
            cached?.let { return it }
            synchronized(DbPageWatch::class.java) {
                cached?.let { return it }
                return DbPageWatch(FileNames.appContextOf(context)).also { cached = it }
            }
        }
    }
}
