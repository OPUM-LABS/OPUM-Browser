package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.ZtwoSettings
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import android.graphics.Bitmap
import ch.opumlabs.opumbrowser.db.DbExport
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.main.BitmapUtil
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.pref.PrefZtwo
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.web.WebSearch
import ch.opumlabs.opumbrowser.web.WebSearch.WebSchItem

import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookSearch(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookSearch_table (_id INTEGER PRIMARY KEY, _title TEXT, _text TEXT, _icon BLOB, _color INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookSearch_table")
        db.execSQL("CREATE TABLE DbBookSearch_table (_id INTEGER PRIMARY KEY, _title TEXT, _text TEXT, _icon BLOB, _color INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookSearch? = null
        var colorIndex: Int = 0

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookSearch_table",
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
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", row.getString(row.getColumnIndex("_title")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_text", row.getString(row.getColumnIndex("_text")))
                        && StreamUtil.writeBytesEntry(bufferedWriter, "_icon", row.getBlob(row.getColumnIndex("_icon")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_color", row.getInt(row.getColumnIndex("_color")))
            })
        }

        @JvmStatic
        fun cachedIcon(url: String?): Bitmap? {
            if (url.isNullOrEmpty()) {
                return null
            }
            return ch.opumlabs.opumbrowser.glide.ImageCache.get(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url))
        }

        @JvmStatic
        fun iconById(context: Context?, id: Long): Bitmap? {
            if (context == null || id <= 0) {
                return null
            }
            var blob: ByteArray? = null
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.queryById(
                    get(context).writableDatabase,
                    "DbBookSearch_table",
                    arrayOf<String?>("_icon"),
                    id
                )
                if (cursor != null && cursor.moveToFirst()) {
                    blob = cursor.getBlob(cursor.getColumnIndex("_icon"))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookSearch.iconById", e)
            }
            cursor?.close()
            if (blob == null || blob.size <= 1) {
                return null
            }
            return BitmapUtil.decodeBytes(blob, blob.size)
        }

        @JvmStatic
        fun iconRes(color: Int): Int {
            val length = MainConst.iconColors.size
            for (index in 0..<length) {
                if (color == MainConst.iconColors[index]) {
                    return if (color == 0xFF000000.toInt() && AppState.darkUi) R.drawable.baseline_search_15_dark_24 else MainConst.searchIcons[index]
                }
            }
            return MainConst.searchIcons[0]
        }

        @JvmStatic
        fun get(context: Context?): DbBookSearch {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookSearch::class.java) {
                cached?.let { return it }
                val dbBookSearch = DbBookSearch(FileNames.appContextOf(context), "DbBookSearch.db", null, 1)
                if (colorIndex == 0) {
                    colorIndex = TextFormat.randomBetween(0, MainConst.iconColors.size)
                }
                cached = dbBookSearch
                return dbBookSearch
            }
        }

        @JvmStatic
        fun engines(context: Context?): MutableList<WebSchItem?>? {
            if (context == null) {
                return null
            }
            val cached = WebSearch.instance().engines
            if (cached != null && cached.isNotEmpty()) {
                return cached
            }
            // Custom engines; also re-checks the selected custom engine (index >= 10 is item id + 100).
            var index = 4
            var url: String? = null
            var color = 0
            var list: ArrayList<WebSchItem?>? = null
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookSearch_table",
                    null,
                    null,
                    null,
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val idCol = cursor.getColumnIndex("_id")
                    val titleCol = cursor.getColumnIndex("_title")
                    val textCol = cursor.getColumnIndex("_text")
                    val colorCol = cursor.getColumnIndex("_color")
                    list = ArrayList()
                    do {
                        val engineText = cursor.getString(textCol)
                        if (!engineText.isNullOrEmpty()) {
                            val item = WebSchItem()
                            item.id = cursor.getLong(idCol)
                            item.name = cursor.getString(titleCol)
                            item.engineUrl = engineText
                            item.color = cursor.getInt(colorCol)
                            list.add(item)
                            if (ZtwoSettings.searchType.value.toLong() == item.id + 100) {
                                url = item.engineUrl
                                color = item.color
                                index = ZtwoSettings.searchType.value
                            }
                        }
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookSearch.engines", e)
            }
            cursor?.close()
            if (ZtwoSettings.searchType.value >= 10 && (ZtwoSettings.searchType.value != index || ZtwoSettings.searchColor.value != color || !MainUtil.sameObject(
                    ZtwoSettings.searchUser.value,
                    url
                ))
            ) {
                ZtwoSettings.editLocal { set(ZtwoSettings.searchType, index) }
                ZtwoSettings.editLocal { set(ZtwoSettings.searchUser, url) }
                ZtwoSettings.editLocal { set(ZtwoSettings.searchColor, color) }
                PrefZtwo.saveSearch(context)
            }
            if (list != null) {
                WebSearch.instance().engines = list
            }
            return list
        }

        @JvmStatic
        fun cacheEngineIcon(url: String?, bitmap: Bitmap?) {
            if (url.isNullOrEmpty() || !ImageUtil.isBitmapOk(bitmap)) {
                return
            }
            ch.opumlabs.opumbrowser.glide.ImageCache.put(ch.opumlabs.opumbrowser.glide.ImageCache.key(2, url), bitmap)
        }
    }
}
