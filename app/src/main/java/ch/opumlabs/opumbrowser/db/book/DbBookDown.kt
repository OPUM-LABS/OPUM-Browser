package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.down.DownStatus
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.db.DbAlbum
import ch.opumlabs.opumbrowser.db.DbCmp
import ch.opumlabs.opumbrowser.main.MainUri
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.data.DataUtil.addUri
import ch.opumlabs.opumbrowser.data.DataUtil.fileKind
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainUri.UriItem

import java.io.File
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookDown(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookDown_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _status INTEGER, _type INTEGER, _url TEXT, _dir TEXT, _dname TEXT, _path TEXT, _name TEXT, _size INTEGER, _read INTEGER, _time INTEGER, _fast INTEGER, _vcnt1 INTEGER, _vcnt2 INTEGER, _vcnt3 INTEGER, _acnt1 INTEGER, _acnt2 INTEGER, _acnt3 INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookDown_table")
        db.execSQL("CREATE TABLE DbBookDown_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _status INTEGER, _type INTEGER, _url TEXT, _dir TEXT, _dname TEXT, _path TEXT, _name TEXT, _size INTEGER, _read INTEGER, _time INTEGER, _fast INTEGER, _vcnt1 INTEGER, _vcnt2 INTEGER, _vcnt3 INTEGER, _acnt1 INTEGER, _acnt2 INTEGER, _acnt3 INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookDown? = null

        /**
         * Deletes leftover temp files in the ".down" folder that no running (1) or paused (2)
         * download still uses. Nothing is deleted if the table cannot be read.
         */
        @JvmStatic
        fun clearDone(context: Context?) {
            if (context == null) {
                return
            }
            val dir = FileNames.filesSubdir(context, ".down")
            if (dir.isNullOrEmpty()) {
                return
            }
            val files = File(dir).listFiles()
            if (files == null || files.isEmpty()) {
                return
            }
            val inUse = ArrayList<String?>()
            var readOk = true
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase, "DbBookDown_table",
                    arrayOf<String?>("_status", "_url", "_path"), null, null, null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    val colStatus = cursor.getColumnIndex("_status")
                    val colUrl = cursor.getColumnIndex("_url")
                    val colPath = cursor.getColumnIndex("_path")
                    do {
                        val status = cursor.getInt(colStatus)
                        if (status != DownStatus.RUNNING && status != DownStatus.PAUSED) {
                            continue
                        }
                        val temp = FileNames.downFilePath(context, cursor.getString(colPath))
                        if (temp.isNullOrEmpty()) {
                            continue
                        }
                        inUse.add(temp)
                        if (MainDownSvc.urlType(cursor.getString(colUrl)) == 14) {
                            inUse.add(temp + "b")
                        }
                    } while (cursor.moveToNext())
                }
            } catch (_: Exception) {
                readOk = false
            }
            cursor?.close()
            if (!readOk) {
                return
            }
            try {
                for (file in files) {
                    if (!inUse.contains(file.path)) {
                        FileNames.deleteRecursive(file)
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookDown.clearDone", e)
            }
        }

        @JvmStatic
        fun get(context: Context?): DbBookDown {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookDown::class.java) {
                cached?.let { return it }
                val dbBookDown = DbBookDown(FileNames.appContextOf(context), "DbBookDown.db", null, 6)
                cached = dbBookDown
                return dbBookDown
            }
        }

        @JvmStatic
        fun pathById(context: Context?, longExtra: Long): String? {
            var cursor: Cursor?
            var path: String? = null
            if (context != null && longExtra > 0) {
                try {
                    cursor = DbUtil.queryById(
                        get(context).writableDatabase,
                        "DbBookDown_table",
                        arrayOf<String?>("_path"),
                        longExtra
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                path = cursor.getString(cursor.getColumnIndex("_path"))
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbBookDown.pathById", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
            return path
        }

        @JvmStatic
        fun urlById(context: Context?, longExtra: Long): String? {
            var cursor: Cursor?
            var url: String? = null
            if (context != null && longExtra > 0) {
                try {
                    cursor = DbUtil.queryById(
                        get(context).writableDatabase,
                        "DbBookDown_table",
                        arrayOf<String?>("_url"),
                        longExtra
                    )
                    if (cursor != null) {
                        try {
                            if (cursor.moveToFirst()) {
                                url = cursor.getString(cursor.getColumnIndex("_url"))
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("DbBookDown.urlById", e)
                        }
                    }
                } catch (_: Exception) {
                    cursor = null
                }
                cursor?.close()
            }
            return url
        }

        @JvmStatic
        fun hasPath(context: Context?, uriString: String?, secret: Boolean): Boolean {
            var found = false
            if (context != null && !uriString.isNullOrEmpty()) {
                val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret), uriString)
                var cursor: Cursor? = null
                try {
                    cursor = DbUtil.query(
                        get(context).writableDatabase,
                        "DbBookDown_table",
                        null,
                        "_secret=? AND _path=?",
                        args,
                        null
                    )
                    if (cursor != null && cursor.moveToFirst()) {
                        found = true
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookDown.hasPath", e)
                }
                cursor?.close()
            }
            return found
        }

        @JvmStatic
        fun addFile(context: Context?, path: String?, name: String?, uriItem: UriItem): Long {
            return addFileItem(context, path, name, uriItem, SyncSettings.secretMode.value, SecretSettings.secretDown.value)
        }

        @JvmStatic
        fun addFileItem(
            context: Context?,
            url: String?,
            referer: String?,
            uriItem: UriItem,
            paused: Boolean,
            sessionId: Long
        ): Long {
            if (context == null || uriItem.uriString.isNullOrEmpty()) {
                return 0L
            }
            val archiveIcon = FileNames.archiveIconFor(uriItem.name)
            val count = uriItem.size
            val itemId: Long = insertItem(context, DownStatus.DONE, archiveIcon, url, referer, uriItem, count, count, false, paused, sessionId, true)
            forgetCheck(context, uriItem.uriString)
            val kind: Int = if (uriItem.size == 0L || archiveIcon == 31) -1 else fileKind(uriItem.name)
            if (kind != 1 && kind != 2 && kind != 3) {
                return itemId
            }
            addUri(context, kind, uriItem)
            return itemId
        }

        /**
         * Lists an album or ZIP file the app made itself. It has no address to download it from again: its own path
         * stands there ([ch.opumlabs.opumbrowser.list.book.ListBookDown.isMade]), and [page] is the page its pictures are from.
         */
        fun addMade(context: Context?, page: String?, uriItem: UriItem): Long = addFile(context, uriItem.uriString, page, uriItem)

        /** Takes the file at [path] off the list; the file itself stays. */
        fun removePath(context: Context?, path: String?) {
            if (context == null || path.isNullOrEmpty()) return
            DbUtil.deleteWhere(get(context).writableDatabase, "DbBookDown_table", "_path=?", arrayOf(path))
        }

        /**
         * Once: albums and ZIP files had lists of their own until 2026-12-15. What is in them comes into the downloads,
         * with its date.
         */
        fun importPacks(context: Context) {
            if (ListSettings.packsInDown.value || SyncSettings.secretMode.value) return
            val db = get(context).writableDatabase
            for ((source, table) in listOf(DbAlbum.get(context) to "DbAlbum_table", DbCmp.get(context) to "DbCmp_table")) {
                try {
                    DbUtil.query(source.writableDatabase, table, arrayOf("_dir", "_dname", "_path", "_name", "_time", "_size"), null, null, null)?.use {
                        while (it.moveToNext()) {
                            val path = it.getString(2)
                            if (path.isNullOrEmpty() || hasPath(context, path, false) || !MainUri.isFile(context, path)) continue
                            val values = ContentValues()
                            values.put("_secret", Workspaces.numberFor(false))
                            values.put("_status", DownStatus.DONE)
                            values.put("_type", FileNames.archiveIconFor(it.getString(3)))
                            values.put("_url", path)
                            values.put("_dir", it.getString(0))
                            values.put("_dname", it.getString(1))
                            values.put("_path", path)
                            values.put("_name", it.getString(3))
                            values.put("_size", it.getLong(5))
                            values.put("_read", it.getLong(5))
                            values.put("_time", it.getLong(4))
                            values.put("_rsv4", 0)
                            DbUtil.insert(db, "DbBookDown_table", values)
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookDown.importPacks", e)
                }
            }
            ListSettings.edit(context) { set(ListSettings.packsInDown, true) }
        }

        @JvmStatic
        fun deleteById(context: Context?, id: Long) {
            if (context == null) {
                return
            }
            val contentValues = ContentValues()
            contentValues.put("_status", DownStatus.DONE)
            contentValues.put("_rsv4", 0 as Int?)
            DbUtil.updateWhere(
                get(context).writableDatabase,
                "DbBookDown_table",
                contentValues,
                "_id=?",
                arrayOf<String?>(id.toString())
            )
        }

        @JvmStatic
        fun deleteFile(id: Long, context: Context?, path: String?, url: String?, withData: Boolean) {
            if (context == null || id <= 0) {
                return
            }
            if (withData && !path.isNullOrEmpty()) {
                StreamUtil.deleteUri(context, path)
            }
            if (!url.isNullOrEmpty()) {
                ch.opumlabs.opumbrowser.glide.ImageCache.removeUrl(url)
            }
            DbUtil.deleteById(get(context).writableDatabase, "DbBookDown_table", id)
        }

        @JvmStatic
        fun setStatus(context: Context?, id: Long, readSize: Long, totalSize: Long, pause: Boolean) {
            if (context == null) {
                return
            }
            val contentValues = ContentValues()
            if (pause) {
                contentValues.put("_status", DownStatus.PAUSED)
            } else {
                contentValues.put("_status", DownStatus.RUNNING)
            }
            contentValues.put("_rsv4", 0 as Int?)
            if (readSize > 0) {
                contentValues.put("_size", readSize)
            }
            if (totalSize > 0) {
                contentValues.put("_read", totalSize)
            }
            DbUtil.updateWhere(
                get(context).writableDatabase,
                "DbBookDown_table",
                contentValues,
                "_id=?",
                arrayOf<String?>(id.toString())
            )
        }

        @JvmStatic
        fun setSize(context: Context?, id: Long, readSize: Long, oldParts: Int) {
            if (context != null) {
                if (readSize == 0L && oldParts == 0) {
                    return
                }
                val contentValues = ContentValues()
                if (readSize > 0) {
                    contentValues.put("_size", readSize)
                }
                if (oldParts > 0) {
                    contentValues.put("_fast", oldParts)
                }
                DbUtil.updateWhere(
                    get(context).writableDatabase,
                    "DbBookDown_table",
                    contentValues,
                    "_id=?",
                    arrayOf<String?>(id.toString())
                )
            }
        }

        /** Saves what is known about the file's version and checksums ([ch.opumlabs.opumbrowser.down.DownCheck.encode]). */
        fun setCheck(context: Context?, id: Long, check: String) {
            if (context == null || id <= 0) return
            val values = ContentValues()
            values.put("_rsv2", check)
            DbUtil.updateWhere(get(context).writableDatabase, "DbBookDown_table", values, "_id=?", arrayOf(id.toString()))
        }

        /** The file at [path] has other content now (edited, or a new file in its place): its checksums are void. */
        fun forgetCheck(context: Context?, path: String?) {
            if (context == null || path.isNullOrEmpty()) return
            val values = ContentValues()
            values.putNull("_rsv2")
            DbUtil.updateWhere(get(context).writableDatabase, "DbBookDown_table", values, "_path=?", arrayOf(path))
        }

        fun checkOf(context: Context?, id: Long): String? {
            if (context == null || id <= 0) return null
            return try {
                DbUtil.queryById(get(context).writableDatabase, "DbBookDown_table", arrayOf("_rsv2"), id)
                    ?.use { if (it.moveToFirst()) it.getString(0) else null }
            } catch (e: Exception) {
                AppLog.skipped("DbBookDown.checkOf", e)
                null
            }
        }

        /**
         * Inserts or updates the download row for `uriItem.e` (one row per path and mode).
         *
         * @param status   a [DownStatus] value
         * @param type     file type
         * @param url      source url
         * @param extra    stored in _rsv1
         * @param size     total size, `read` bytes done
         * @param flag     stored in _rsv4 for paused downloads only
         * @param secret   secret-mode row
         * @param session  secret session time; finished secret downloads without one are not kept
         * @param wantId   return the row id (otherwise 0)
         */
        @JvmStatic
        fun insertItem(
            context: Context?, status: Int, type: Int, url: String?, extra: String?,
            uriItem: UriItem?, size: Long, read: Long, isReserved: Boolean, secret: Boolean,
            session: Long, wantId: Boolean
        ): Long {
            if (context == null || url.isNullOrEmpty() || uriItem == null || uriItem.uriString.isNullOrEmpty()
            ) {
                return 0
            }
            val db = get(context).writableDatabase
            if (secret && session == 0L && status > DownStatus.PAUSED) {
                DbUtil.deleteWhere(
                    db,
                    "DbBookDown_table",
                    "_secret=? AND _path=?",
                    arrayOf<String?>("1", uriItem.uriString)
                )
                return 0
            }
            val now = System.currentTimeMillis()
            val mode = ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret)
            val args = arrayOf<String?>(mode, uriItem.uriString)
            var id: Long = 0
            val state = DbUtil.existsWhere(db, "DbBookDown_table", null, "_secret=? AND _path=?", args)
            if (state != 0) {
                val values = ContentValues()
                values.put("_status", status)
                values.put("_type", type)
                values.put("_url", url)
                values.put("_rsv1", extra)
                values.put("_dir", uriItem.dirPath)
                values.put("_dname", uriItem.dirName)
                values.put("_path", uriItem.uriString)
                values.put("_name", uriItem.name)
                values.put("_size", size)
                values.put("_read", read)
                values.put("_time", now)
                values.put("_rsv4", if (status == DownStatus.PAUSED && isReserved) 1 else 0)
                if (state == 1) {
                    DbUtil.updateWhere(db, "DbBookDown_table", values, "_secret=? AND _path=?", args)
                } else {
                    values.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.numberFor(secret))
                    id = DbUtil.insert(db, "DbBookDown_table", values)
                }
            }
            if (!wantId) {
                return 0
            }
            if (id > 0) {
                return id
            }
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.query(
                    db, "DbBookDown_table", arrayOf<String?>("_id"), "_secret=? AND _time=?",
                    arrayOf<String?>(mode, now.toString()), null
                )
                if (cursor != null && cursor.moveToFirst()) {
                    id = cursor.getLong(cursor.getColumnIndex("_id"))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookDown.insertItem", e)
            }
            cursor?.close()
            return max(id, 0)
        }
    }
}
