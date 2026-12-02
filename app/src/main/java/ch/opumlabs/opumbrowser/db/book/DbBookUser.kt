package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbExport
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.list.book.ListBookUser
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import java.io.BufferedWriter
import java.io.File
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookUser(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookUser_table (_id INTEGER PRIMARY KEY, _path TEXT, _time INTEGER, _use INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookUser_table")
        db.execSQL("CREATE TABLE DbBookUser_table (_id INTEGER PRIMARY KEY, _path TEXT, _time INTEGER, _use INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookUser? = null

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookUser_table",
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
                        && StreamUtil.writeStringEntry(bufferedWriter, "_rsv1", record.getString(record.getColumnIndex("_rsv1")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_time", record.getLong(record.getColumnIndex("_time")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_use", record.getInt(record.getColumnIndex("_use")))
            })
        }

        @JvmStatic
        fun get(context: Context?): DbBookUser {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookUser::class.java) {
                cached?.let { return it }
                val dbBookUser = DbBookUser(FileNames.appContextOf(context), "DbBookUser.db", null, 1)
                cached = dbBookUser
                return dbBookUser
            }
        }

        @JvmStatic
        fun hostOfRule(path: String?): String? {
            if (path == null || path.isEmpty()) {
                return null
            }
            val length = path.length
            val hashIndex = path.indexOf('#')
            return if (hashIndex <= 0 || hashIndex >= length) "noname" else path.substring(0, hashIndex)
        }

        /**
         * Saves user rule `str2` for host `str`: updates row `ruleId` if it exists, otherwise
         * inserts an enabled rule. Returns the saved row as a list item.
         */
        @JvmStatic
        fun saveRule(context: Context?, ruleId: Long, host: String?, ruleText: String?): ChildItem? {
            var ruleId = ruleId
            if (context == null || ruleText.isNullOrEmpty()) {
                return null
            }
            val db = get(context).writableDatabase
            val state = DbUtil.existsById(db, "DbBookUser_table", ruleId)
            if (state != 0) {
                val values = ContentValues()
                values.put("_rsv1", host)
                values.put("_path", ruleText)
                if (state == 1) {
                    DbUtil.updateById(db, "DbBookUser_table", values, ruleId)
                } else {
                    values.put("_time", System.currentTimeMillis())
                    values.put("_use", 1)
                    ruleId = DbUtil.insert(db, "DbBookUser_table", values)
                }
            }
            if (ruleId == 0L) {
                return null
            }
            var item: ChildItem? = null
            var cursor: Cursor? = null
            try {
                cursor = DbUtil.queryById(db, "DbBookUser_table", null, ruleId)
                if (cursor != null && cursor.moveToFirst()) {
                    val path = cursor.getString(cursor.getColumnIndex("_path"))
                    if (!path.isNullOrEmpty()) {
                        item = ChildItem()
                        item.id = cursor.getLong(cursor.getColumnIndex("_id"))
                        item.path = path
                        item.name = path
                        item.time = cursor.getLong(cursor.getColumnIndex("_time"))
                        item.isEnabled = cursor.getInt(cursor.getColumnIndex("_use")) == 1
                        item.itemType = 0
                        item.iconColor = MainConst.ICON_LIGHT
                        item.iconRes = R.drawable.outline_verified_user_black_24
                        item.subText = hostOfRule(path)
                        ListBookUser.applyFold(item)
                    }
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookUser.saveRule", e)
            }
            cursor?.close()
            return item
        }

        @JvmStatic
        fun setUse(context: Context?, id: Long, on: Boolean) {
            if (context == null) {
                return
            }
            val contentValues = ContentValues()
            contentValues.put("_use", if (on) 1 else 0)
            DbUtil.updateWhere(
                get(context).writableDatabase,
                "DbBookUser_table",
                contentValues,
                "_id=?",
                arrayOf<String?>(id.toString())
            )
        }
    }
}
