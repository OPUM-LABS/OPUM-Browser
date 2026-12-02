package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import ch.opumlabs.opumbrowser.ui.state.AppState
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ZtriSettings
import android.content.Context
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
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.quick.QuickIcons
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem
import ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickSubItem
import ch.opumlabs.opumbrowser.R
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.regex.Pattern
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookQuick(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookQuick_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _path TEXT, _title TEXT, _icon BLOB, _order INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookQuick_table")
        db.execSQL("CREATE TABLE DbBookQuick_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _path TEXT, _title TEXT, _icon BLOB, _order INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookQuick? = null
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
                    "DbBookQuick_table",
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
                        && StreamUtil.writeIntEntry(bufferedWriter, "_rsv5", row.getInt(row.getColumnIndex("_rsv5")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_rsv1", row.getString(row.getColumnIndex("_rsv1")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", row.getString(row.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", row.getString(row.getColumnIndex("_title")))
                        && StreamUtil.writeBytesEntry(bufferedWriter, "_icon", row.getBlob(row.getColumnIndex("_icon")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_rsv4", row.getInt(row.getColumnIndex("_rsv4")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_order", row.getInt(row.getColumnIndex("_order")))
            })
        }

        @JvmStatic
        fun iconFromCursor(cursor: Cursor, colIcon: Int, path: String?, secret: Boolean): Bitmap? {
            var bitmap: Bitmap? = null
            if (path.isNullOrEmpty()) {
                return null
            }
            try {
                bitmap = MainListLoader.cachedListIcon(path, secret)
                val blob: ByteArray? = if (ImageUtil.isBitmapOk(bitmap)) null else cursor.getBlob(colIcon)
                if (blob != null && blob.size > 1) {
                    bitmap = BitmapUtil.decodeBytes(blob, blob.size)
                    if (!ImageUtil.isBitmapOk(bitmap)) {
                        return bitmap
                    }
                    MainListLoader.cacheListIcon(path, bitmap, secret)
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookQuick.iconFromCursor", e)
            }
            return bitmap
        }

        @JvmStatic
        fun countInFolder(context: Context?, path: String?): Int {
            var count = 0
            if (context != null && !path.isNullOrEmpty()) {
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), path)
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookQuick_table",
                        null,
                        "_secret=? AND _rsv1=?",
                        args,
                        null
                    )
                    if (cursor != null) {
                        count = cursor.count
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookQuick.countInFolder", e)
                }
                cursor?.close()
            }
            return count
        }

        @JvmStatic
        fun itemsInFolder(context: Context?, path: String?): ArrayList<QuickItem?>? {
            var cursor: Cursor? = null
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            val quickItems: ArrayList<QuickItem?> = ArrayList()
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookQuick_table",
                    null,
                    "_secret=? AND _rsv1=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), path),
                    "_order ASC"
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex("_id")
                    val pathCol = cursor.getColumnIndex("_path")
                    val titleCol = cursor.getColumnIndex("_title")
                    val rsv4Col = cursor.getColumnIndex("_rsv4")
                    val orderCol = cursor.getColumnIndex("_order")
                    val patternCompile = Pattern.compile("\\p{Punct}")
                    do {
                        val quickItem = QuickItem()
                        quickItem.path = cursor.getString(pathCol)
                        val label = cursor.getString(titleCol)
                        quickItem.label = label
                        quickItem.title = TextFormat.stripPunctuation(label, patternCompile)
                        quickItem.color = cursor.getInt(rsv4Col)
                        quickItem.order = cursor.getInt(orderCol)
                        quickItems.add(quickItem)
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookQuick.itemsInFolder", e)
            }
            cursor?.close()
            return quickItems
        }

        @JvmStatic
        fun iconRes(color: Int): Int {
            val length = MainConst.iconColors.size
            for (index in 0..<length) {
                if (color == MainConst.iconColors[index]) {
                    return if (color == 0xFF000000.toInt() && AppState.darkUi) R.drawable.baseline_folder_2_black_24 else MainConst.folderIcons[index]
                }
            }
            return MainConst.folderIcons[0]
        }

        @JvmStatic
        fun get(context: Context?): DbBookQuick {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookQuick::class.java) {
                cached?.let { return it }
                val dbBookQuick = DbBookQuick(FileNames.appContextOf(context), "DbBookQuick.db", null, 1)
                if (colorIndex == 0) {
                    colorIndex = TextFormat.randomBetween(0, MainConst.iconColors.size)
                }
                cached = dbBookQuick
                return dbBookQuick
            }
        }

        @JvmStatic
        fun folderCount(context: Context?): Int {
            var index = 0
            if (context == null) {
                return 0
            }
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookQuick_table",
                    arrayOf<String?>("_rsv1"),
                    "_secret=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex("_rsv1")
                    do {
                        if (cursor.getString(columnIndex).isNullOrEmpty()) {
                            index++
                        }
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookQuick.folderCount", e)
            }
            cursor?.close()
            return index
        }

        @JvmStatic
        fun loadItems(context: Context?, withNews: Boolean, withFolders: Boolean, firstLoad: Boolean): ArrayList<QuickItem?>? {
            var cursorG: Cursor?
            var iconColumn: Int
            var cursor: Cursor? = null
            var patternCompile: Pattern? = null
            if (context == null) {
                return null
            }
            val quickItems: ArrayList<QuickItem?> = ArrayList()
            try {
                cursorG = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookQuick_table",
                    null,
                    "_secret=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()),
                    "_order ASC"
                )
                if (cursorG != null) {
                    try {
                        if (cursorG.moveToFirst()) {
                            val columnIndex = cursorG.getColumnIndex("_id")
                            val rsv5Col = cursorG.getColumnIndex("_rsv5")
                            val rsv1Col = cursorG.getColumnIndex("_rsv1")
                            val pathCol = cursorG.getColumnIndex("_path")
                            val titleCol = cursorG.getColumnIndex("_title")
                            var iconCol = cursorG.getColumnIndex("_icon")
                            val rsv4Col = cursorG.getColumnIndex("_rsv4")
                            val orderCol = cursorG.getColumnIndex("_order")
                            val rsv6Col = cursorG.getColumnIndex("_rsv6")
                            while (true) {
                                if (cursorG.getString(rsv1Col).isNullOrEmpty()) {
                                    if (patternCompile == null) {
                                        patternCompile = Pattern.compile("\\p{Punct}")
                                    }
                                    val quickItem = QuickItem()
                                    val iconIndex = iconCol
                                    quickItem.isFolder = cursorG.getInt(rsv5Col) == 1
                                    quickItem.path = cursorG.getString(pathCol)
                                    val label = cursorG.getString(titleCol)
                                    quickItem.label = label
                                    quickItem.title = TextFormat.stripPunctuation(label, patternCompile)
                                    quickItem.color = cursorG.getInt(rsv4Col)
                                    quickItem.letterOnly = QuickIcons.letterOnly(cursorG.getBlob(iconIndex))
                                    quickItem.order = cursorG.getInt(orderCol)
                                    if (quickItem.isFolder && cursorG.getInt(rsv6Col) != 1) {
                                        quickItem.subItems = subItems(context, quickItem.path)
                                    }
                                    quickItems.add(quickItem)
                                    if (firstLoad && (quickItem.color == 0 || quickItem.color == MainConst.ICON_LIGHT)) {
                                        iconColumn = iconIndex
                                        iconFromCursor(cursorG, iconColumn, quickItem.path, SyncSettings.secretMode.value)
                                    } else {
                                        iconColumn = iconIndex
                                    }
                                } else {
                                    iconColumn = iconCol
                                }
                                if (!cursorG.moveToNext()) {
                                    break
                                }
                                iconCol = iconColumn
                            }
                        }
                    } catch (_: Exception) {
                        cursor = cursorG
                        cursorG = cursor
                    }
                }
            } catch (_: Exception) {
                cursorG = cursor
            }
            cursorG?.close()
            if (withNews) {
                val quickItem = QuickItem()
                quickItem.itemKind = 9
                quickItems.add(0, quickItem)
            }
            val folderItem = QuickItem()
            if (ZtriSettings.quickPlus.value) {
                folderItem.itemKind = 1
            } else {
                folderItem.itemKind = 2
            }
            quickItems.add(folderItem)
            if (withFolders) {
                val quickItem = QuickItem()
                quickItem.itemKind = 8
                quickItems.add(quickItem)
            }
            return quickItems
        }

        @JvmStatic
        fun orderOf(context: Context?, folderPath: String?): Int {
            var order = -1
            if (context != null && !folderPath.isNullOrEmpty()) {
                val columns = arrayOf<String?>("_order")
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), folderPath)
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookQuick_table",
                        columns,
                        "_secret=? AND _path=?",
                        args,
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        order = cursor.getInt(cursor.getColumnIndex("_order"))
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookQuick.orderOf", e)
                }
                cursor?.close()
            }
            return order
        }

        @JvmStatic
        fun nextColor(): Int {
            val colors = MainConst.iconColors
            val length = colors.size
            var index: Int = colorIndex % length
            if (index < 0) {
                index = 0
            }
            val color = colors[index]
            colorIndex = (index + 3) % length
            return color
        }

        @JvmStatic
        fun subItems(context: Context?, path: String?): ArrayList<QuickSubItem?>? {
            var cursor: Cursor? = null
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            val quickSubItems: ArrayList<QuickSubItem?> = ArrayList()
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookQuick_table",
                    null,
                    "_secret=? AND _rsv1=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), path),
                    "_order ASC"
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val columnIndex = cursor.getColumnIndex("_id")
                    val pathCol = cursor.getColumnIndex("_path")
                    val titleCol = cursor.getColumnIndex("_title")
                    val rsv4Col = cursor.getColumnIndex("_rsv4")
                    val patternCompile = Pattern.compile("\\p{Punct}")
                    var index = 0
                    do {
                        val quickSubItem = QuickSubItem()
                        quickSubItem.iconUrl = cursor.getString(pathCol)
                        quickSubItem.letterText =
                            TextFormat.stripPunctuation(cursor.getString(titleCol), patternCompile)
                        quickSubItem.color = cursor.getInt(rsv4Col)
                        quickSubItem.letterOnly = QuickIcons.letterOnly(cursor.getBlob(cursor.getColumnIndex("_icon")))
                        quickSubItems.add(quickSubItem)
                        index++
                        if (index >= 4) {
                            break
                        }
                    } while (cursor.moveToNext())
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookQuick.subItems", e)
            }
            cursor?.close()
            return quickSubItems
        }

        @JvmStatic
        fun hasPath(context: Context?, url: String?): Boolean {
            var found = false
            if (context != null && !url.isNullOrEmpty()) {
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), url)
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookQuick_table",
                        null,
                        "_secret=? AND _path=?",
                        args,
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        found = true
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookQuick.hasPath", e)
                }
                cursor?.close()
            }
            return found
        }

        @JvmStatic
        fun addToFolder(context: Context?, path: String?, quickItem: QuickItem, label: String?, color: Int) {
            var label = label
            var color = color
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            val currentTimeMillis = System.currentTimeMillis().toString()
            if (label == null) {
                label = ""
            }
            if (color == 0) {
                color = nextColor()
            }
            val contentValues = ContentValues()
            contentValues.put("_rsv5", 1 as Int?)
            contentValues.put("_path", currentTimeMillis)
            contentValues.put("_title", label)
            contentValues.put("_order", quickItem.order)
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
            contentValues.put("_rsv4", color)
            val rowId = DbUtil.insert(get(context).writableDatabase, "DbBookQuick_table", contentValues)
            if (rowId != 0L) {
                moveToFolder(context, 0, currentTimeMillis, quickItem.path)
                moveToFolder(context, 1, currentTimeMillis, path)
                quickItem.isFolder = true
                quickItem.path = currentTimeMillis
                quickItem.label = label
                quickItem.title = TextFormat.stripPunctuation(label, null)
                quickItem.color = color
            }
        }

        @JvmStatic
        fun deletePath(context: Context?, path: String?, notify: Boolean): Boolean {
            var deleted = false
            if (context != null && !path.isNullOrEmpty()) {
                deleted = DbUtil.deleteWhere(
                    get(context).writableDatabase,
                    "DbBookQuick_table",
                    "_secret=? AND _path=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), path)
                ) > 0
                if (notify && deleted) {
                    DbUtil.deleteWhere(
                        get(context).writableDatabase,
                        "DbBookQuick_table",
                        "_secret=? AND _rsv1=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), path)
                    )
                }
            }
            return deleted
        }

        @JvmStatic
        fun insertItem(
            context: Context?,
            type: Int,
            extra: String?,
            path: String?,
            title: String?,
            bitmap: Bitmap?,
            color: Int,
            order: Int
        ) {
            var color = color
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            val contentValues = ContentValues()
            contentValues.put("_rsv5", type)
            contentValues.put("_rsv1", extra)
            contentValues.put("_path", path)
            contentValues.put("_title", title)
            contentValues.put("_order", order)
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
            if (ImageUtil.isBitmapOk(bitmap)) {
                try {
                    val byteArrayOutputStream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, byteArrayOutputStream)
                    contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                    byteArrayOutputStream.close()
                } catch (e: Exception) {
                    AppLog.skipped("DbBookQuick.insertItem", e)
                }
            } else {
                if (color == 0) {
                    color = nextColor()
                }
                contentValues.put("_rsv4", color)
            }
            DbUtil.insert(get(context).writableDatabase, "DbBookQuick_table", contentValues)
        }

        @JvmStatic
        fun moveToFolder(context: Context?, order: Int, path: String?, folderPath: String?) {
            if (context == null || path.isNullOrEmpty() || folderPath.isNullOrEmpty()) {
                return
            }
            val secret = ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey()
            val contentValues = android.content.ContentValues().also { cv -> cv.put("_rsv1", path) }
            contentValues.put("_order", order)
            DbUtil.updateWhere(
                get(context).writableDatabase,
                "DbBookQuick_table",
                contentValues,
                "_secret=? AND _path=?",
                arrayOf<String?>(secret, folderPath)
            )
        }
    }
}
