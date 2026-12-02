package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbExport
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbUtil
import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbRecentLang(context: Context?, nameParam: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, nameParam, factory, version) {

    internal class AddLangTask(val context: Context?, typeParam: Int,
                               val lang: String?,
                               val langText: String?
    ) : Runnable {
        val type: Int

        init {
            this.type = typeParam
        }

        override fun run() {
            val lang = this.lang
            val langEmpty = lang.isNullOrEmpty()
            val type = this.type
            val context = this.context
            if (!langEmpty) {
                addLang(context, type, lang)
            }
            addLang(context, type, langText)
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbRecentLang_table (_id INTEGER PRIMARY KEY, _type INTEGER, _lang TEXT, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbRecentLang_table")
        db.execSQL("CREATE TABLE DbRecentLang_table (_id INTEGER PRIMARY KEY, _type INTEGER, _lang TEXT, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbRecentLang? = null

        @JvmStatic
        fun trimOld(context: Context?, type: Int) {
            if (context == null) {
                return
            }
            val limit: Int = limitOf(type)
            if (limit == -1) {
                return
            }
            if (limit == 0) {
                trimType(context, type)
                return
            }
            var cutoff: Long = 0
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbRecentLang_table",
                    arrayOf<String?>("_time"),
                    "_type=?",
                    arrayOf<String?>(type.toString()),
                    "_time DESC"
                )
                if (cursor != null && cursor.count > limit && cursor.moveToPosition(limit - 1)) {
                    cutoff = cursor.getLong(cursor.getColumnIndex("_time"))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbRecentLang.trimOld", e)
            }
            cursor?.close()
            if (cutoff <= 0) {
                return
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase, "DbRecentLang_table", "_type=? AND _time<?",
                arrayOf<String?>(type.toString(), cutoff.toString())
            )
        }

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbRecentLang_table",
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
                        && StreamUtil.writeIntEntry(bufferedWriter, "_type", row.getInt(row.getColumnIndex("_type")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_lang", row.getString(row.getColumnIndex("_lang")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", row.getLong(row.getColumnIndex("_time")))
            })
        }

        @JvmStatic
        fun get(context: Context?): DbRecentLang {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbRecentLang::class.java) {
                cached?.let { return it }
                val dbRecentLang = DbRecentLang(FileNames.appContextOf(context), "DbRecentLang.db", null, 1)
                cached = dbRecentLang
                return dbRecentLang
            }
        }

        @JvmStatic
        fun limitOf(type: Int): Int {
            if (type == 0) {
                return ZtwoSettings.recentLocal.value
            }
            return if (type == 1) ZtwoSettings.recentTitle.value else ZtwoSettings.recentTrans.value
        }

        @JvmStatic
        fun trimType(context: Context?, type: Int) {
            if (context == null) {
                return
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase,
                "DbRecentLang_table",
                "_type=?",
                arrayOf<String?>(type.toString())
            )
        }

        @JvmStatic
        fun addLang(context: Context?, type: Int, lang: String?) {
            if (limitOf(type) == 0 || lang.isNullOrEmpty()) {
                return
            }
            val writableDatabase = get(context).writableDatabase
            val args: Array<String?>? = arrayOf<String?>(type.toString(), lang)
            val exists = DbUtil.existsWhere(writableDatabase, "DbRecentLang_table", null, "_type=? AND _lang=?", args)
            if (exists == 0) {
                return
            }
            val contentValues = ContentValues()
            contentValues.put("_time", System.currentTimeMillis())
            if (exists == 1) {
                DbUtil.updateWhere(
                    writableDatabase,
                    "DbRecentLang_table",
                    contentValues,
                    "_type=? AND _lang=?",
                    args
                )
                return
            }
            contentValues.put("_type", type)
            contentValues.put("_lang", lang)
            if (DbUtil.insert(writableDatabase, "DbRecentLang_table", contentValues) != 0L) {
                trimOld(context, type)
            }
        }

        @JvmStatic
        fun addAsync(context: Context?, type: Int, langText: String?, lang: String?) {
            val appContext = FileNames.appContextOf(context) ?: return
            Background.run(appContext, AddLangTask(appContext, type, langText, lang))
        }
    }
}
