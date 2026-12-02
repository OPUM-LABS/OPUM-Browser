package ch.opumlabs.opumbrowser.db.book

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
import ch.opumlabs.opumbrowser.main.MainUtil
import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbTabThumb(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbTabThumb_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _uid INTEGER, _tkey TEXT, _thumb BLOB, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbTabThumb_table")
        db.execSQL("CREATE TABLE DbTabThumb_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _uid INTEGER, _tkey TEXT, _thumb BLOB, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbTabThumb? = null

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbTabThumb_table",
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
                        && StreamUtil.writeStringEntry(bufferedWriter, "_tkey", row.getString(row.getColumnIndex("_tkey")))
                        && StreamUtil.writeBytesEntry(bufferedWriter, "_thumb", row.getBlob(row.getColumnIndex("_thumb")))
            })
        }

        @JvmStatic
        fun get(context: Context?): DbTabThumb {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbTabThumb::class.java) {
                cached?.let { return it }
                val dbTabThumb = DbTabThumb(FileNames.appContextOf(context), "DbTabThumb.db", null, 1)
                cached = dbTabThumb
                return dbTabThumb
            }
        }

        /** Stored thumbnail of the tab with id `id`.  */
        @JvmStatic
        fun thumbById(context: Context?, id: Long): Bitmap? {
            if (context == null || id <= 0) {
                return null
            }
            var cursor: Cursor? = null
            var blob: ByteArray? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbTabThumb_table",
                    arrayOf<String?>("_thumb"),
                    "_uid=?",
                    arrayOf<String?>(id.toString()),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    blob = cursor.getBlob(cursor.getColumnIndex("_thumb"))
                }
            } catch (_: Exception) {
                blob = null
            }
            cursor?.close()
            return if (blob != null && blob.isNotEmpty()) BitmapUtil.decodeBytes(blob, blob.size) else null
        }

        /**
         * The stored snapshot of tab [id] as it is in the database (lossy WebP, or PNG for older rows) with the cache
         * key it was taken under (`url + deskMode + secret + "_2"`); null if none.
         */
        @JvmStatic
        fun thumbBytes(context: Context?, id: Long): Pair<ByteArray, String?>? {
            if (context == null || id <= 0) return null
            return try {
                DbUtil.query(get(context).writableDatabase, "DbTabThumb_table", arrayOf<String?>("_thumb", "_tkey"), "_uid=?", arrayOf<String?>(id.toString()), null)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val blob = cursor.getBlob(0)
                    if (blob == null || blob.isEmpty()) null else blob to cursor.getString(1)
                }
            } catch (_: Exception) {
                null
            }
        }

        @JvmStatic
        fun deleteWhere(context: Context?, selection: String?, args: Array<String?>?) {
            if (context != null) {
                DbUtil.deleteWhere(get(context).writableDatabase, "DbTabThumb_table", selection, args)
            }
        }
    }
}
