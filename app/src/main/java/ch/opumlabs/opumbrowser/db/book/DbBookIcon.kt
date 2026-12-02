package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.UrlSites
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
import ch.opumlabs.opumbrowser.R
import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookIcon(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookIcon_table (_id INTEGER PRIMARY KEY, _host TEXT, _icon BLOB, _time INTEGER, _count INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookIcon_table")
        db.execSQL("CREATE TABLE DbBookIcon_table (_id INTEGER PRIMARY KEY, _host TEXT, _icon BLOB, _time INTEGER, _count INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookIcon? = null

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookIcon_table",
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
                        && StreamUtil.writeStringEntry(bufferedWriter, "_host", row.getString(row.getColumnIndex("_host")))
                        && StreamUtil.writeBytesEntry(bufferedWriter, "_icon", row.getBlob(row.getColumnIndex("_icon")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", row.getLong(row.getColumnIndex("_time")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_count", row.getInt(row.getColumnIndex("_count")))
            })
        }

        /** Cached favicon for a host (YouTube search uses a built-in icon).  */
        @JvmStatic
        fun iconOf(context: Context?, path: String?): Bitmap? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            if (UrlSites.isYouTubeHost(path)) {
                return BitmapUtil.decodeResource(context.resources, R.drawable.baseline_search_youtube)
            }
            var cursor: Cursor? = null
            var blob: ByteArray? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookIcon_table",
                    arrayOf<String?>("_icon"),
                    "_host=?",
                    arrayOf<String?>(path),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    blob = cursor.getBlob(cursor.getColumnIndex("_icon"))
                }
            } catch (_: Exception) {
                blob = null
            }
            cursor?.close()
            if (blob == null || blob.isEmpty()) {
                return null
            }
            return BitmapUtil.decodeBytes(blob, blob.size)
        }

        @JvmStatic
        fun get(context: Context?): DbBookIcon {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookIcon::class.java) {
                cached?.let { return it }
                val dbBookIcon = DbBookIcon(FileNames.appContextOf(context), "DbBookIcon.db", null, 1)
                cached = dbBookIcon
                return dbBookIcon
            }
        }
    }
}
