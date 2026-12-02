package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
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
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.R
import java.io.BufferedWriter
import java.io.ByteArrayOutputStream
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookWeb(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookWeb_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _isdir INTEGER, _dir TEXT, _path TEXT, _title TEXT, _icon BLOB, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    /** When each row last changed, for the bookmark sync (2026-11-28, [ch.opumlabs.opumbrowser.sync.BookmarkSyncLocal]). */
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        if (!db.isReadOnly) ch.opumlabs.opumbrowser.sync.BookmarkSyncLocal.ensureTracking(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookWeb_table")
        db.execSQL("CREATE TABLE DbBookWeb_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _isdir INTEGER, _dir TEXT, _path TEXT, _title TEXT, _icon BLOB, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookWeb? = null

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookWeb_table",
                    null,
                    null,
                    null,
                    null
                )
            } catch (_: Exception) {
                cursor = null
            }
            return DbExport.exportCsv(cursor, path, RowWriter { bufferedWriter: BufferedWriter, record: Cursor ->
                StreamUtil.writeLineMark(bufferedWriter)
                        && StreamUtil.writeIntEntry(bufferedWriter, "_secret", record.getInt(record.getColumnIndex("_secret")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_isdir", record.getInt(record.getColumnIndex("_isdir")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_dir", record.getString(record.getColumnIndex("_dir")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeBytesEntry(bufferedWriter, "_icon", record.getBlob(record.getColumnIndex("_icon")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_rsv4", record.getLong(record.getColumnIndex("_rsv4")))
            })
        }

        @JvmStatic
        fun insertItem(
            context: Context?,
            isDir: Boolean,
            type: String?,
            path: String?,
            name: String?,
            time: Long,
            order: Long
        ): ChildItem? {
            var cursor: Cursor?
            var id: Long
            var newOrder: Long
            val dir: String?
            val childItem: ChildItem
            val host: String?
            if (context != null) {
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookWeb_table",
                        arrayOf<String?>("_id", "_dir", "_title", "_rsv4"),
                        "_secret=? AND _time=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), time.toString()),
                        null
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                id = cursor.getLong(cursor.getColumnIndex("_id"))
                                try {
                                    newOrder = cursor.getLong(cursor.getColumnIndex("_rsv4"))
                                } catch (_: Exception) {
                                    newOrder = order
                                }
                            } else {
                                newOrder = order
                                id = 0
                            }
                        } catch (_: Exception) {
                            id = 0
                            newOrder = order
                        }
                    } else {
                        newOrder = order
                        id = 0
                    }
                } catch (_: Exception) {
                    cursor = null
                    newOrder = order
                    id = 0
                }
                cursor?.close()
                if (id > 0) {
                    if (type.isNullOrEmpty()) {
                        dir = "/"
                    } else {
                        dir = type
                    }
                    childItem = ChildItem()
                    childItem.isDir = isDir
                    childItem.dir = dir
                    childItem.name = name
                    if (isDir) {
                        if (dir == "/") {
                            childItem.path = "/" + childItem.name
                        } else {
                            val sb = StringBuilder(dir).append("/")
                            sb.append(childItem.name)
                            childItem.path = sb.toString()
                        }
                        childItem.subText = " "
                        childItem.itemType = 0
                        childItem.iconColor = 0
                        childItem.iconRes = R.drawable.outline_folder_black_24
                    } else {
                        childItem.path = path
                        host = UrlUtil.hostOfUrl(path, false)
                        childItem.subText = host
                        if (host.isNullOrEmpty()) {
                            childItem.subText = childItem.path
                        }
                        childItem.filePath = UrlUtil.pageUrlOrNull(childItem.path)
                        childItem.itemType = 11
                        childItem.iconColor = MainConst.ICON_LIGHT
                        childItem.iconRes = R.drawable.outline_public_black_24
                    }
                    childItem.id = id
                    childItem.time = time
                    childItem.dateText = TextFormat.formatDate(time, null, "yyyy.MM.dd")
                    childItem.order = newOrder
                    childItem.position = newOrder.toInt()
                    return childItem
                }
            }
            return null
        }

        @JvmStatic
        fun idByPath(context: Context?, menuItemText: String?): Long {
            var id: Long = 0
            if (context != null && !menuItemText.isNullOrEmpty()) {
                val columns = arrayOf<String?>("_id")
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), menuItemText)
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookWeb_table",
                        columns,
                        "_secret=? AND _path=?",
                        args,
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        id = cursor.getLong(cursor.getColumnIndex("_id"))
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookWeb.idByPath", e)
                }
                cursor?.close()
            }
            return id
        }

        @JvmStatic
        fun iconById(context: Context?, id: Long): ByteArray? {
            var cursor: Cursor?
            var blob: ByteArray? = null
            if (id <= 0) {
                return null
            }
            try {
                cursor = DbUtil.queryById(
                    get(context).writableDatabase,
                    "DbBookWeb_table",
                    arrayOf<String?>("_icon"),
                    id
                )
                if (cursor != null) {
                    try {
                        if (cursor.moveToFirst()) {
                            blob = cursor.getBlob(cursor.getColumnIndex("_icon"))
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("DbBookWeb.iconById", e)
                    }
                }
            } catch (_: Exception) {
                cursor = null
            }
            cursor?.close()
            return blob
        }

        @JvmStatic
        fun get(context: Context?): DbBookWeb {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookWeb::class.java) {
                cached?.let { return it }
                val dbBookWeb = DbBookWeb(FileNames.appContextOf(context), "DbBookWeb.db", null, 2)
                cached = dbBookWeb
                return dbBookWeb
            }
        }

        @JvmStatic
        fun hasFolder(context: Context?, dir: String?, name: String?): Boolean {
            var found = false
            if (context != null && !name.isNullOrEmpty()) {
                val trimmed = TextFormat.trimSlashes(dir)
                val folderPath = if (trimmed.isNullOrEmpty()) "/" else "/$trimmed"
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookWeb_table",
                        null,
                        "_secret=? AND _isdir=? AND _dir=? AND _title=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), "1", folderPath, name),
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        found = true
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookWeb.hasFolder", e)
                }
                cursor?.close()
            }
            return found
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
                        "DbBookWeb_table",
                        null,
                        "_secret=? AND _path=?",
                        args,
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        found = true
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookWeb.hasPath", e)
                }
                cursor?.close()
            }
            return found
        }

        @JvmStatic
        fun deleteById(context: Context?, id: Long) {
            if (context == null || id <= 0) {
                return
            }
            DbUtil.deleteById(get(context).writableDatabase, "DbBookWeb_table", id)
        }

        @JvmStatic
        fun addFolder(parentId: Long, context: Context?, dir: String?, title: String?, secret: Boolean): ChildItem? {
            if (context == null || title.isNullOrEmpty()) {
                return null
            }
            val trimmed = TextFormat.trimSlashes(dir)
            val folderPath = if (trimmed.isNullOrEmpty()) "/" else "/$trimmed"
            val now = System.currentTimeMillis()
            val time = if (parentId < 0) now else parentId
            val contentValues = ContentValues()
            contentValues.put("_isdir", 1 as Int?)
            contentValues.put("_dir", folderPath)
            contentValues.put("_title", title)
            contentValues.put("_time", now)
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
            contentValues.put("_rsv4", time)
            DbUtil.insert(get(context).writableDatabase, "DbBookWeb_table", contentValues)
            if (secret) {
                return insertItem(context, true, folderPath, null, title, now, time)
            }
            return null
        }

        @JvmStatic
        fun addBookmark(context: Context?, folder: String?, path: String?, title: String?, bitmap: Bitmap?) {
            var folder = folder
            var bitmap = bitmap
            if (context == null || path.isNullOrEmpty()) {
                return
            }
            if (folder.isNullOrEmpty()) {
                folder = "/"
            }
            val now = System.currentTimeMillis()
            val contentValues = ContentValues()
            contentValues.put("_isdir", 0 as Int?)
            contentValues.put("_dir", folder)
            contentValues.put("_path", path)
            contentValues.put("_title", title)
            contentValues.put("_time", now)
            contentValues.put("_rsv4", now)
            if (UrlSites.isYouTubeUrl(path)) {
                bitmap = BitmapUtil.decodeResource(context.resources, R.drawable.baseline_search_youtube)
            }
            if (ImageUtil.isBitmapOk(bitmap)) {
                try {
                    val byteArrayOutputStream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, byteArrayOutputStream)
                    contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                    byteArrayOutputStream.close()
                } catch (e: Exception) {
                    AppLog.skipped("DbBookWeb.addBookmark", e)
                }
            }
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
            DbUtil.insert(get(context).writableDatabase, "DbBookWeb_table", contentValues)
        }

        @JvmStatic
        fun updateById(context: Context?, id: Long, contentValues: ContentValues?) {
            if (context == null || id <= 0) {
                return
            }
            val writableDatabase = get(context).writableDatabase
            if (DbUtil.existsById(writableDatabase, "DbBookWeb_table", id) == 1) {
                DbUtil.updateById(writableDatabase, "DbBookWeb_table", contentValues, id)
            }
        }

        @JvmStatic
        fun setIcon(context: Context?, bitmap: Bitmap?, url: String?) {
            if (context == null || url.isNullOrEmpty() || !ImageUtil.isBitmapOk(bitmap)) {
                return
            }
            val columns = arrayOf<String?>("_icon")
            val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), url)
            var found = false
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookWeb_table",
                    columns,
                    "_secret=? AND _path=?",
                    args,
                    null
                )
                if (cursor != null && cursor.moveToFirst() && cursor.getBlob(
                        cursor.getColumnIndex(
                            "_icon"
                        )
                    )?.let { it.isNotEmpty() } == true
                ) {
                    found = true
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookWeb.setIcon", e)
            }
            cursor?.close()
            if (found || !ImageUtil.isBitmapOk(bitmap)) {
                return
            }
            try {
                val contentValues = ContentValues()
                val byteArrayOutputStream = ByteArrayOutputStream()
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, byteArrayOutputStream)
                contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                DbUtil.updateWhere(
                    get(context).writableDatabase,
                    "DbBookWeb_table",
                    contentValues,
                    "_secret=? AND _path=?",
                    args
                )
                byteArrayOutputStream.close()
            } catch (e: Exception) {
                AppLog.skipped("DbBookWeb.setIcon", e)
            }
        }

        @JvmStatic
        fun addItem(
            context: Context?,
            dir: String,
            url: String?,
            title: String?,
            bitmap: Bitmap?
        ): ChildItem? {
            var dir = dir
            if (context == null || url.isNullOrEmpty()) {
                return null
            }
            if (dir.isNullOrEmpty()) {
                dir = "/"
            }
            val type = dir
            val now = System.currentTimeMillis()
            val contentValues = ContentValues()
            contentValues.put("_isdir", 0 as Int?)
            contentValues.put("_path", url)
            contentValues.put("_time", now)
            Companion.editItem(
                context,
                arrayOf<String?>("_icon"),
                arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), url),
                contentValues,
                type,
                url,
                title,
                bitmap
            )
            return insertItem(context, false, type, url, title, now, now)
        }

        @JvmStatic
        fun editItem(
            context: Context?,
            columns: Array<String?>?,
            args: Array<String?>?,
            contentValues: ContentValues,
            type: String?,
            url: String?,
            title: String?,
            bitmap: Bitmap?
        ): Long {
            // returns the row id of the saved bookmark (0 when unknown), so the list can scroll to it
            var rowId = 0L
            var change: Char
            if (context != null) {
                var found = false
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookWeb_table",
                        columns,
                        "_secret=? AND _path=?",
                        args,
                        null
                    )
                    if (cursor == null || !cursor.moveToFirst()) {
                        change = '\u0002'
                    } else {
                        val idCol = cursor.getColumnIndex("_id")
                        if (idCol >= 0) rowId = cursor.getLong(idCol)
                        try {
                            if (ImageUtil.isBitmapOk(bitmap) && cursor.getBlob(cursor.getColumnIndex("_icon"))?.let { it.isNotEmpty() } == true
                            ) {
                                found = true
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbBookWeb.editItem", e)
                        }
                        change = '\u0001'
                    }
                } catch (_: Exception) {
                    change = '\u0000'
                }
                cursor?.close()
                if (change.code != 0) {
                    val icon = if (found || !UrlSites.isYouTubeUrl(url)) bitmap else BitmapUtil.decodeResource(
                        context.resources,
                        R.drawable.baseline_search_youtube
                    )
                    if (!found && ImageUtil.isBitmapOk(icon)) {
                        try {
                            val byteArrayOutputStream = ByteArrayOutputStream()
                            icon.compress(
                                Bitmap.CompressFormat.PNG,
                                100,
                                byteArrayOutputStream
                            )
                            contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                            byteArrayOutputStream.close()
                        } catch (e: Exception) {
                            AppLog.skipped("DbBookWeb.editItem", e)
                        }
                    }
                    if (change.code == 1) {
                        contentValues.put("_dir", type)
                        contentValues.put("_title", title)
                        contentValues.put("_rsv4", System.currentTimeMillis())
                        DbUtil.updateWhere(
                            get(context).writableDatabase,
                            "DbBookWeb_table",
                            contentValues,
                            "_secret=? AND _path=?",
                            args
                        )
                        return rowId
                    }
                    contentValues.put("_dir", type)
                    contentValues.put("_title", title)
                    contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
                    contentValues.put("_rsv4", System.currentTimeMillis())
                    rowId = DbUtil.insert(get(context).writableDatabase, "DbBookWeb_table", contentValues)
                }
            }
            return rowId
        }

        @JvmStatic
        fun setOrder(context: Context?, childItem: ChildItem, index: Int) {
            if (context == null || childItem.path.isNullOrEmpty()) {
                return
            }
            val contentValues = ContentValues()
            contentValues.put("_rsv4", index)
            val isDir = childItem.isDir
            val secret = SyncSettings.secretMode.value
            if (isDir) {
                DbUtil.updateWhere(
                    get(context).writableDatabase,
                    "DbBookWeb_table",
                    contentValues,
                    "_secret=? AND _isdir=? AND _dir=? AND _title=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), "1", childItem.dir, childItem.name)
                )
            } else {
                DbUtil.updateWhere(
                    get(context).writableDatabase,
                    "DbBookWeb_table",
                    contentValues,
                    "_secret=? AND _path=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), childItem.path)
                )
            }
        }
    }
}
