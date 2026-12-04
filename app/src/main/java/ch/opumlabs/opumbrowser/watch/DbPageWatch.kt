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
 * Version 2 (2026-12-04): `_prev` the text before the last change (the "What changed" view), `_number` tracks the first
 * number of the watched part (a price), `_target` tells only when it is at or below that value; [VALUES] keeps the
 * number at each change, for the chart.
 */
class DbPageWatch private constructor(context: Context?) : SQLiteOpenHelper(context, NAME, null, 2) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE (_id INTEGER PRIMARY KEY, _secret TEXT, _url TEXT, _title TEXT, _selector TEXT, " +
                "_interval INTEGER, _scripts INTEGER, _cookies INTEGER, _wifi INTEGER, _paused INTEGER, _added INTEGER, " +
                "_checked INTEGER, _changed INTEGER, _unseen INTEGER, _summary TEXT, _error INTEGER, _hash TEXT, _text TEXT, " +
                "_etag TEXT, _modified TEXT, _prev TEXT, _number INTEGER DEFAULT 0, _target REAL);"
        )
        db.execSQL("CREATE INDEX ${TABLE}_url ON $TABLE (_secret, _url);")
        createValues(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN _prev TEXT;")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN _number INTEGER DEFAULT 0;")
            db.execSQL("ALTER TABLE $TABLE ADD COLUMN _target REAL;")
            createValues(db)
        }
    }

    private fun createValues(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS $VALUES (_watch INTEGER, _time INTEGER, _value REAL);")
        db.execSQL("CREATE INDEX IF NOT EXISTS ${VALUES}_watch ON $VALUES (_watch, _time);")
    }

    companion object {
        const val NAME = "DbPageWatch.db"
        const val TABLE = "DbPageWatch_table"
        /** The tracked number of each page over time. */
        const val VALUES = "DbPageWatch_values"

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
