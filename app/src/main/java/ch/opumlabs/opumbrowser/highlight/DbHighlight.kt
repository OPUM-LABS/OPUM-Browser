package ch.opumlabs.opumbrowser.highlight

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Highlights (2026-12-04): one row per marked passage, keyed per workspace (`_secret` =
 * [ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey], as bookmarks). `_key` is the page's address key
 * ([ch.opumlabs.opumbrowser.readlater.ReadLaterText.key]); `_quote` the marked text and `_prefix` / `_suffix` a little
 * text around it, all with spaces folded ([HighlightText.fold]), to find it again. `_missing`: the page was open and
 * the text was not on it. In backups as its own file ([NAME]).
 */
class DbHighlight private constructor(context: Context?) : SQLiteOpenHelper(context, NAME, null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE $TABLE (_id INTEGER PRIMARY KEY, _secret TEXT, _key TEXT, _url TEXT, _title TEXT, _quote TEXT, " +
                "_prefix TEXT, _suffix TEXT, _color INTEGER, _note TEXT, _added INTEGER, _missing INTEGER);"
        )
        db.execSQL("CREATE INDEX ${TABLE}_key ON $TABLE (_secret, _key);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    companion object {
        const val NAME = "DbHighlight.db"
        const val TABLE = "DbHighlight_table"

        @Volatile
        private var cached: DbHighlight? = null

        fun get(context: Context?): DbHighlight {
            cached?.let { return it }
            synchronized(DbHighlight::class.java) {
                cached?.let { return it }
                return DbHighlight(FileNames.appContextOf(context)).also { cached = it }
            }
        }
    }
}
