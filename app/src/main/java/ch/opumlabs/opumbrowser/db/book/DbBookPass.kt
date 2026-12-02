package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.UrlSites
import ch.opumlabs.opumbrowser.main.AppLog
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
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookPass(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookPass_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _path TEXT, _icon BLOB, _user_id TEXT, _user_name TEXT, _user_val TEXT, _pass_id TEXT, _pass_name TEXT, _pass_val TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    /** Seals passwords still stored in plain text (saved before 2026-11-27, or restored from a backup). */
    override fun onOpen(db: SQLiteDatabase) {
        super.onOpen(db)
        sealPlain(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookPass_table")
        db.execSQL("CREATE TABLE DbBookPass_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _path TEXT, _icon BLOB, _user_id TEXT, _user_name TEXT, _user_val TEXT, _pass_id TEXT, _pass_name TEXT, _pass_val TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookPass? = null

        /** Seals every plain password of the table (after a restore, and once for passwords saved before sealing). */
        @JvmStatic
        fun sealPlain(context: Context?) {
            if (context == null) return
            try { sealPlain(get(context).writableDatabase) } catch (e: Exception) { AppLog.skipped("DbBookPass.sealPlain", e) }
        }

        private fun sealPlain(db: SQLiteDatabase) {
            try {
                db.query("DbBookPass_table", arrayOf("_id", "_pass_val"), "_pass_val IS NOT NULL AND _pass_val != '' AND _pass_val NOT LIKE 'enc1:%'", null, null, null, null).use { c ->
                    while (c.moveToNext()) {
                        val sealed = PassCrypt.seal(c.getString(1)) ?: continue
                        db.update("DbBookPass_table", android.content.ContentValues().apply { put("_pass_val", sealed) }, "_id=?", arrayOf(c.getLong(0).toString()))
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookPass.sealPlain", e)
            }
        }

        /**
         * Opens every sealed password in [copy], a copy of the database made for a backup: the backup (protected by
         * the backup password) must restore on any phone, and the keystore key of this one does not travel with it.
         */
        @JvmStatic
        fun openAllIn(copy: File) {
            val db = SQLiteDatabase.openDatabase(copy.path, null, SQLiteDatabase.OPEN_READWRITE)
            try {
                db.query("DbBookPass_table", arrayOf("_id", "_pass_val"), "_pass_val LIKE 'enc1:%'", null, null, null, null).use { c ->
                    while (c.moveToNext()) {
                        val plain = PassCrypt.open(c.getString(1)) ?: continue
                        db.update("DbBookPass_table", android.content.ContentValues().apply { put("_pass_val", plain) }, "_id=?", arrayOf(c.getLong(0).toString()))
                    }
                }
            } finally {
                db.close()
            }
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
                    "DbBookPass_table",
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
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", row.getString(row.getColumnIndex("_path")))
                        && StreamUtil.writeBytesEntry(bufferedWriter, "_icon", row.getBlob(row.getColumnIndex("_icon")))
                        && StreamUtil.writeStringEntry(
                    bufferedWriter,
                    "_user_val",
                    row.getString(row.getColumnIndex("_user_val"))
                )
                        && StreamUtil.writeStringEntry(
                    bufferedWriter,
                    "_pass_val",
                    // opened: the backup (protected by the backup password) must restore on any phone, where this
                    // phone's keystore key does not exist
                    row.getString(row.getColumnIndex("_pass_val")).let { PassCrypt.open(it) ?: it }
                )
            })
        }

        /** Stored site icon for a saved password entry.  */
        @JvmStatic
        fun iconOf(context: Context?, path: String?): Bitmap? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor? = null
            var blob: ByteArray? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookPass_table",
                    arrayOf<String?>("_icon"),
                    "_secret=? AND _path=?",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), path),
                    null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    blob = cursor.getBlob(cursor.getColumnIndex("_icon"))
                }
            } catch (_: Exception) {
                blob = null
            }
            cursor?.close()
            return if (blob != null && blob.isNotEmpty()) BitmapUtil.decodeBytes(blob, blob.size) else null
        }

        @JvmStatic
        fun get(context: Context?): DbBookPass {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookPass::class.java) {
                cached?.let { return it }
                val dbBookPass = DbBookPass(FileNames.appContextOf(context), "DbBookPass.db", null, 2)
                cached = dbBookPass
                return dbBookPass
            }
        }

        @JvmStatic
        fun itemsForHost(context: Context?, pageHost: String?): ArrayList<ChildItem?>? {
            var cursor: Cursor?
            var childItems: ArrayList<ChildItem?>? = null
            if (context != null && !pageHost.isNullOrEmpty()) {
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookPass_table",
                        null,
                        "_secret=? AND _path=?",
                        arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), pageHost),
                        null
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                val columnIndex = cursor.getColumnIndex("_user_val")
                                val passValCol = cursor.getColumnIndex("_pass_val")
                                val items: ArrayList<ChildItem?> = ArrayList()
                                do {
                                    try {
                                        val childItem = ChildItem()
                                        childItem.url = cursor.getString(columnIndex)
                                        childItem.subText = PassCrypt.open(cursor.getString(passValCol)) ?: continue
                                        items.add(childItem)
                                    } catch (e: Exception) {
                                        AppLog.skipped("DbBookPass.itemsForHost", e)
                                    }
                                } while (cursor.moveToNext())
                                childItems = items
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbBookPass.itemsForHost", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
            return childItems
        }

        @JvmStatic
        fun insertItem(
            context: Context?,
            host: String?,
            bitmap: Bitmap?,
            userName: String?,
            pass: String?,
            url: String?
        ): Long {
            var url = url
            if (context == null || host.isNullOrEmpty() || userName.isNullOrEmpty() || pass.isNullOrEmpty()
            ) {
                return 0L
            }
            if (url.isNullOrEmpty()) {
                url = "https://$host"
            }
            val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", host); cv.put("_user_val", userName) }
            contentValues.put("_pass_val", PassCrypt.seal(pass))
            contentValues.put("_rsv1", url)
            if (ImageUtil.isBitmapOk(bitmap)) {
                try {
                    val byteArrayOutputStream = ByteArrayOutputStream()
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, byteArrayOutputStream)
                    contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                    byteArrayOutputStream.close()
                } catch (e: Exception) {
                    AppLog.skipped("DbBookPass.insertItem", e)
                }
            }
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
            return DbUtil.insert(get(context).writableDatabase, "DbBookPass_table", contentValues)
        }

        @JvmStatic
        fun saveItem(
            context: Context?,
            siteUrl: String?,
            bitmap: Bitmap?,
            saveName: String?,
            saveWord: String?,
            siteKey: String?
        ) {
            var bitmap = bitmap
            var siteKey = siteKey
            var change: Char
            if (context == null || siteUrl.isNullOrEmpty() || saveName.isNullOrEmpty() || saveWord.isNullOrEmpty()
            ) {
                return
            }
            if (siteKey.isNullOrEmpty()) {
                siteKey = "https://$siteUrl"
            }
            val columns = arrayOf<String?>("_icon")
            val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedKey(), siteUrl, saveName)
            if (UrlSites.isYouTubeUrl(siteUrl)) {
                bitmap = BitmapUtil.decodeResource(context.resources, R.drawable.baseline_search_youtube)
            } else if (!ImageUtil.isBitmapOk(bitmap)) {
                bitmap = ImageUtil.cachedIcon(UrlUtil.shortHostOf(siteUrl))
            }
            var found = false
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookPass_table",
                    columns,
                    "_secret=? AND _path=? AND _user_val=?",
                    args,
                    null
                )
                if (cursor == null || !cursor.moveToFirst()) {
                    change = '\u0002'
                } else {
                    try {
                        if (ImageUtil.isBitmapOk(bitmap) && cursor.getBlob(cursor.getColumnIndex("_icon"))?.let { it.isNotEmpty() } == true
                        ) {
                            found = true
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("DbBookPass.saveItem", e)
                    }
                    change = '\u0001'
                }
            } catch (_: Exception) {
                change = '\u0000'
            }
            cursor?.close()
            if (change.code != 0) {
                val contentValues = android.content.ContentValues().also { cv -> cv.put("_path", siteUrl); cv.put("_user_val", saveName) }
                contentValues.put("_pass_val", PassCrypt.seal(saveWord))
                contentValues.put("_rsv1", siteKey)
                if (!found && ImageUtil.isBitmapOk(bitmap)) {
                    try {
                        val byteArrayOutputStream = ByteArrayOutputStream()
                        bitmap.compress(Bitmap.CompressFormat.PNG, 100, byteArrayOutputStream)
                        contentValues.put("_icon", byteArrayOutputStream.toByteArray())
                        byteArrayOutputStream.close()
                    } catch (e: Exception) {
                        AppLog.skipped("DbBookPass.saveItem", e)
                    }
                }
                if (change.code == 1) {
                    DbUtil.updateWhere(
                        get(context).writableDatabase,
                        "DbBookPass_table",
                        contentValues,
                        "_secret=? AND _path=? AND _user_val=?",
                        args
                    )
                } else {
                    contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.sharedNumber())
                    DbUtil.insert(get(context).writableDatabase, "DbBookPass_table", contentValues)
                }
            }
        }
    }
}
