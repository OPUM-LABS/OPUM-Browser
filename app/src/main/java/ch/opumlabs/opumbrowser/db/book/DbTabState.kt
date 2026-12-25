package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.start.StartTrail
import ch.opumlabs.opumbrowser.web.START_TRAIL_KEY
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import android.os.Bundle
import android.util.Base64
import ch.opumlabs.opumbrowser.db.DbExport
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.web.WebNestFrame.PageItem
import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbTabState(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    class StateItem {
        var bundle: Bundle? = null
        var pages: ArrayList<PageItem?>? = null
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbTabState_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _uid INTEGER, _path TEXT, _state TEXT, _pages TEXT, _ads TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbTabState_table")
        db.execSQL("CREATE TABLE DbTabState_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _uid INTEGER, _path TEXT, _state TEXT, _pages TEXT, _ads TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbTabState? = null

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbTabState_table",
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
                        && StreamUtil.writeLongEntry(bufferedWriter, "_uid", row.getLong(row.getColumnIndex("_uid")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", row.getString(row.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_state", row.getString(row.getColumnIndex("_state")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_pages", row.getString(row.getColumnIndex("_pages")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_rsv1", row.getString(row.getColumnIndex("_rsv1")))
            })
        }

        @JvmStatic
        fun get(context: Context?): DbTabState {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbTabState::class.java) {
                cached?.let { return it }
                val dbTabState = DbTabState(FileNames.appContextOf(context), "DbTabState.db", null, 1)
                cached = dbTabState
                return dbTabState
            }
        }

        /**
         * Saved state of tab `uid`: the WebView back/forward state and, with page stacking on
         * (ZtwoSettings.addPage.value), the extra pages. Null if nothing is stored.
         */
        @JvmStatic
        fun stateById(context: Context?, uid: Long): StateItem? {
            if (context == null || uid <= 0) {
                return null
            }
            var state: String? = null
            var pages: String? = null
            var trail: String? = null
            var found = false
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbTabState_table",
                    arrayOf<String?>("_state", "_pages", "_rsv1"),
                    "_uid=?",
                    arrayOf<String?>(uid.toString()),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    state = cursor.getString(cursor.getColumnIndex("_state"))
                    pages =
                        if (ZtwoSettings.addPage.value) cursor.getString(cursor.getColumnIndex("_pages")) else null
                    trail = cursor.getString(cursor.getColumnIndex("_rsv1"))
                    found = true
                }
            } catch (_: Exception) {
                found = false
            }
            cursor?.close()
            if (!found) {
                return null
            }
            val item = StateItem()
            if (!state.isNullOrEmpty()) {
                try {
                    val bytes = Base64.decode(state, Base64.NO_WRAP)
                    if (bytes != null && bytes.isNotEmpty()) {
                        val bundle = Bundle()
                        bundle.putByteArray("WEBVIEW_CHROMIUM_STATE", bytes)
                        // where the start pages sit between the sites; without it Back passed them by after a restart
                        bundle.putIntArray(START_TRAIL_KEY, StartTrail.fromText(trail))
                        item.bundle = bundle
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbTabState.stateById", e)
                } catch (_: OutOfMemoryError) {
                }
            }
            if (ZtwoSettings.addPage.value && !pages.isNullOrEmpty()) {
                for (page in pages.split("!@!").dropLastWhile { it.isEmpty() }
                    .toTypedArray()) {
                    val url = UrlUtil.offlinePathFor(context, page)
                    if (url.isNullOrEmpty()) {
                        continue
                    }
                    val pageItem = PageItem()
                    pageItem.url = url
                    if (item.pages == null) {
                        item.pages = ArrayList()
                    }
                    item.pages?.add(pageItem)
                }
            }
            return item
        }

        @JvmStatic
        fun deleteWhere(context: Context?, whereText: String?, args: Array<String?>?) {
            if (context != null) {
                DbUtil.deleteWhere(get(context).writableDatabase, "DbTabState_table", whereText, args)
            }
        }

        @JvmStatic
        fun saveState(context: Context?, tabUid: Long, validPageUrl: String?, bundle: Bundle?, listToStr: String?) {
            if (context == null || tabUid <= 0) {
                return
            }
            val args = arrayOf<String?>(tabUid.toString())
            val writableDatabase = get(context).writableDatabase
            var stateText: String? = null
            val exists = DbUtil.existsWhere(writableDatabase, "DbTabState_table", null, "_uid=?", args)
            if (exists != 0) {
                if (bundle != null) {
                    try {
                        val byteArray = bundle.getByteArray("WEBVIEW_CHROMIUM_STATE")
                        if (byteArray != null && byteArray.isNotEmpty()) {
                            stateText = Base64.encodeToString(byteArray, 2)
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("DbTabState.saveState", e)
                    } catch (_: OutOfMemoryError) {
                    }
                }
                val contentValues = ContentValues()
                contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.dataNumber())
                contentValues.put("_uid", tabUid)
                contentValues.put("_path", validPageUrl)
                contentValues.put("_state", stateText)
                contentValues.put("_pages", listToStr)
                contentValues.put("_rsv1", if (stateText == null) null else StartTrail.toText(bundle?.getIntArray(START_TRAIL_KEY)))
                if (exists == 1) {
                    DbUtil.updateWhere(writableDatabase, "DbTabState_table", contentValues, "_uid=?", args)
                } else {
                    DbUtil.insert(writableDatabase, "DbTabState_table", contentValues)
                }
            }
        }
    }
}
