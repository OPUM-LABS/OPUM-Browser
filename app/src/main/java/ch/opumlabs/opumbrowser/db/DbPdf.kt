package ch.opumlabs.opumbrowser.db

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.data.DataPdf
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

import java.io.File
import ch.opumlabs.opumbrowser.main.FileNames

class DbPdf(context: Context?, nameParam: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, nameParam, factory, version) {

    internal class ItemForTask(val context: Context?,
                               val path: String?,
                               val size: Long,
                               val time: Long,
                               val count: Int
    ) : Runnable {
        override fun run() {
            val dbPdf: DbPdf? = Companion.cached
            val path = this.path
            if (path.isNullOrEmpty()) {
                return
            }
            val context = this.context
            val childItem = DataPdf.instance(context).itemFor(path) ?: return
            val sizeNow = size
            childItem.count = sizeNow.toInt()
            val time = this.time
            childItem.index = time.toInt()
            val count = this.count
            childItem.page = count
            val args = arrayOf<String?>(path)
            val writableDatabase = get(context).writableDatabase
            val exists = DbUtil.existsWhere(writableDatabase, "DbPdf_table", null, "_path=?", args)
            if (exists != 0) {
                if (exists == 1) {
                    val contentValues = ContentValues()
                    contentValues.put("_count", childItem.count)
                    contentValues.put("_index", childItem.index)
                    contentValues.put("_page", childItem.page)
                    DbUtil.updateWhere(writableDatabase, "DbPdf_table", contentValues, "_path=?", args)
                    return
                }
                MainUri.createIn(context, path, null)?.let { uriItem ->
                    val contentValues = ContentValues()
                    contentValues.put("_dir", uriItem.dirPath)
                    contentValues.put("_dname", uriItem.dirName)
                    contentValues.put("_path", path)
                    contentValues.put("_name", uriItem.name)
                    contentValues.put("_time", uriItem.time)
                    contentValues.put("_size", uriItem.size)
                    contentValues.put("_icon", FileNames.cacheFilePathFor(context, path))
                    contentValues.put("_count", sizeNow)
                    contentValues.put("_index", time)
                    contentValues.put("_page", count)
                    DbUtil.insert(writableDatabase, "DbPdf_table", contentValues)
                }
            }
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbPdf_table (_id INTEGER PRIMARY KEY, _dir TEXT, _dname TEXT, _path TEXT, _name TEXT, _time INTEGER, _size INTEGER, _icon TEXT, _count INTEGER, _index INTEGER, _page INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbPdf_table")
        db.execSQL("CREATE TABLE DbPdf_table (_id INTEGER PRIMARY KEY, _dir TEXT, _dname TEXT, _path TEXT, _name TEXT, _time INTEGER, _size INTEGER, _icon TEXT, _count INTEGER, _index INTEGER, _page INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbPdf? = null

        @JvmStatic
        fun findItem(context: Context?, path: String?): ChildItem? {
            var cursor: Cursor?
            var childItem: ChildItem? = null
            if (context != null && !path.isNullOrEmpty()) {
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbPdf_table",
                        null,
                        "_path=?",
                        arrayOf<String?>(path),
                        null
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                val columnIndex = cursor.getColumnIndex("_dir")
                                val dnameCol = cursor.getColumnIndex("_dname")
                                val nameCol = cursor.getColumnIndex("_name")
                                val timeCol = cursor.getColumnIndex("_time")
                                val sizeCol = cursor.getColumnIndex("_size")
                                val iconCol = cursor.getColumnIndex("_icon")
                                val countCol = cursor.getColumnIndex("_count")
                                val indexCol = cursor.getColumnIndex("_index")
                                val pageCol = cursor.getColumnIndex("_page")
                                val folder = ChildItem()
                                try {
                                    folder.dir = cursor.getString(columnIndex)
                                    folder.dirName = cursor.getString(dnameCol)
                                    folder.path = path
                                    folder.name = cursor.getString(nameCol)
                                    folder.time = cursor.getLong(timeCol)
                                    folder.size = cursor.getLong(sizeCol)
                                    folder.filePath = cursor.getString(iconCol)
                                    folder.count = cursor.getLong(countCol).toInt()
                                    folder.index = cursor.getLong(indexCol).toInt()
                                    folder.page = cursor.getInt(pageCol)
                                } catch (e: Exception) {
                                    AppLog.skipped("DbPdf.findItem", e)
                                }
                                childItem = folder
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbPdf.findItem", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
            return childItem
        }

        @JvmStatic
        fun get(context: Context?): DbPdf {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbPdf::class.java) {
                cached?.let { return it }
                val dbPdf = DbPdf(FileNames.appContextOf(context), "DbPdf.db", null, 2)
                cached = dbPdf
                return dbPdf
            }
        }

        @JvmStatic
        fun addItem(context: Context?, uriItem: UriItem?) {
            if (context == null || uriItem == null || uriItem.uriString.isNullOrEmpty()) {
                return
            }
            val args = arrayOf<String?>(uriItem.uriString)
            var cursor: Cursor? = null
            try {
                val writableDatabase = get(context).writableDatabase
                cursor = DbUtil.query(writableDatabase, "DbPdf_table", null, "_path=?", args, null)
                if (cursor == null || !cursor.moveToFirst()) {
                    if (uriItem.time == 0L) {
                        uriItem.time = System.currentTimeMillis()
                    }
                    if (uriItem.size == 0L) {
                        uriItem.size = FileNames.fileSizeOf(context, uriItem.uriString)
                    }
                    val contentValues = ContentValues()
                    contentValues.put("_dir", uriItem.dirPath)
                    contentValues.put("_dname", uriItem.dirName)
                    contentValues.put("_path", uriItem.uriString)
                    contentValues.put("_name", uriItem.name)
                    contentValues.put("_time", uriItem.time)
                    contentValues.put("_size", uriItem.size)
                    contentValues.put("_icon", FileNames.cacheFilePathFor(context, uriItem.uriString))
                    contentValues.put("_count", 0 as Int?)
                    contentValues.put("_index", 0 as Int?)
                    contentValues.put("_page", 0 as Int?)
                    DbUtil.insert(writableDatabase, "DbPdf_table", contentValues)
                }
            } catch (e: Exception) {
                AppLog.skipped("DbPdf.addItem", e)
            }
            cursor?.close()
        }

        @JvmStatic
        fun removePath(context: Context?, url: String?) {
            if (context == null || url.isNullOrEmpty()) {
                return
            }
            ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(url)
            val cacheFilePath = FileNames.cacheFilePathFor(context, url)
            if (!cacheFilePath.isNullOrEmpty()) {
                File(cacheFilePath).delete()
            }
            DbUtil.deleteWhere(
                get(context).writableDatabase,
                "DbPdf_table",
                "_path=?",
                arrayOf<String?>(url)
            )
        }

        @JvmStatic
        fun updateAsync(context: Context?, path: String?, size: Long, time: Long, count: Int) {
            if (path.isNullOrEmpty()) {
                return
            }
            val appContext: Context = FileNames.appContextOf(context) ?: return
            Background.run(appContext, ItemForTask(appContext, path, size, time, count))
        }
    }
}
