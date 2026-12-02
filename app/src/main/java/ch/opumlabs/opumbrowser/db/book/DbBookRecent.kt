package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.data.book.DataBookRecent.Companion.instance
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.web.WebSearchAdapter.SearchItem
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookRecent(context: Context?, nameParam: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, nameParam, factory, version) {

    internal class ExistsWhereTask(val context: Context?,
                                   val title: String?
    ) : Runnable {
        override fun run() {
            if (isEnabled()) {
                val title = this.title
                if (title.isNullOrEmpty()) {
                    return
                }
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey(), title)
                val context = this.context
                val writableDatabase = get(context).writableDatabase
                val exists = DbUtil.existsWhere(
                    writableDatabase,
                    "DbBookRecent_table",
                    null,
                    "_secret=? AND _title=?",
                    args
                )
                if (exists != 0) {
                    val contentValues = ContentValues()
                    contentValues.put("_time", System.currentTimeMillis())
                    if (exists == 1) {
                        DbUtil.updateWhere(
                            writableDatabase,
                            "DbBookRecent_table",
                            contentValues,
                            "_secret=? AND _title=?",
                            args
                        )
                        val dataBookRecent = instance(context)
                        dataBookRecent.reloadNeeded = true
                        dataBookRecent.changed = true
                        return
                    }
                    contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.dataNumber())
                    contentValues.put("_title", title)
                    DbUtil.insert(writableDatabase, "DbBookRecent_table", contentValues)
                    val dataBookRecent = instance(context)
                    dataBookRecent.reloadNeeded = true
                    dataBookRecent.changed = true
                }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookRecent_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _title TEXT, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookRecent_table")
        db.execSQL("CREATE TABLE DbBookRecent_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _title TEXT, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookRecent? = null

        @JvmStatic
        fun trimOld(context: Context?, secretFlag: Boolean) {
            if (context == null) {
                return
            }
            val limit = ZtwoSettings.recentLimit.value
            if (limit == -1) {
                return
            }
            if (limit == 0) {
                clearSecret(context, secretFlag)
                return
            }
            val secret = ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secretFlag)
            var cutoff: Long = 0
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookRecent_table",
                    arrayOf<String?>("_time"),
                    "_secret=?",
                    arrayOf<String?>(secret),
                    "_time DESC"
                )
                if (cursor != null && cursor.count > limit && cursor.moveToPosition(limit - 1)) {
                    cutoff = cursor.getLong(cursor.getColumnIndex("_time"))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookRecent.trimOld", e)
            }
            cursor?.close()
            if (cutoff <= 0) {
                return
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase, "DbBookRecent_table", "_secret=? AND _time<?",
                arrayOf<String?>(secret, cutoff.toString())
            )
            instance(context).changed = true
        }

        @JvmStatic
        fun get(context: Context?): DbBookRecent {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookRecent::class.java) {
                cached?.let { return it }
                val dbBookRecent = DbBookRecent(FileNames.appContextOf(context), "DbBookRecent.db", null, 1)
                cached = dbBookRecent
                return dbBookRecent
            }
        }

        @JvmStatic
        fun loadItems(context: Context?): ArrayList<SearchItem?>? {
            var cursor: Cursor? = null
            if (context == null) {
                return null
            }
            val searchItems: ArrayList<SearchItem?> = ArrayList()
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookRecent_table",
                    arrayOf<String?>("_id", "_title"),
                    "_secret=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.dataKey()),
                    "_time DESC"
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex("_id")
                    val titleCol = cursor.getColumnIndex("_title")
                    var limit = ZtwoSettings.recentLimit.value
                    if (limit == -1) {
                        limit = Int.MAX_VALUE
                    }
                    var index = 0
                    do {
                        val searchItem = SearchItem()
                        searchItem.type = 37
                        searchItem.id = cursor.getLong(columnIndex)
                        searchItem.title = cursor.getString(titleCol)
                        searchItems.add(searchItem)
                        index++
                        if (index >= limit) {
                            break
                        }
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookRecent.loadItems", e)
            }
            cursor?.close()
            return searchItems
        }

        @JvmStatic
        fun deleteById(context: Context?, id: Long) {
            if (context == null || id <= 0) {
                return
            }
            DbUtil.deleteById(get(context).writableDatabase, "DbBookRecent_table", id)
            instance(context).changed = true
        }

        @JvmStatic
        fun clearAll(context: Context?) {
            if (context == null) {
                return
            }
            DbUtil.deleteWhere(get(context).writableDatabase, "DbBookRecent_table", null, null)
            instance(context).changed = true
        }

        @JvmStatic
        fun clearSecret(context: Context?, secret: Boolean) {
            if (context == null) {
                return
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase,
                "DbBookRecent_table",
                "_secret=?",
                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret))
            )
            instance(context).changed = true
        }

        @JvmStatic
        fun addAsync(context: Context?, title: String?) {
            val appContext = FileNames.appContextOf(context) ?: return
            Background.run(appContext, ExistsWhereTask(appContext, title))
        }

        @JvmStatic
        fun isEnabled(): Boolean {
            if (ZtwoSettings.recentLimit.value == 0) {
                return false
            }
            return !SyncSettings.secretMode.value || ZtwoSettings.recentSecret.value
        }
    }
}
