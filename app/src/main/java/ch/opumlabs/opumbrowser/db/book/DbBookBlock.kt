package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.MainConst
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbSite
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookBlock(context: Context?, name: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, name, factory, version) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookBlock_table (_id INTEGER PRIMARY KEY, _type INTEGER, _path TEXT, _image TEXT, _icon BLOB, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookBlock_table")
        db.execSQL("CREATE TABLE DbBookBlock_table (_id INTEGER PRIMARY KEY, _type INTEGER, _path TEXT, _image TEXT, _icon BLOB, _time INTEGER, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    companion object {
        var cached: DbBookBlock? = null

        @JvmStatic
        fun get(context: Context?): DbBookBlock {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookBlock::class.java) {
                cached?.let { return it }
                val dbBookBlock = DbBookBlock(FileNames.appContextOf(context), "DbBookBlock.db", null, 2)
                cached = dbBookBlock
                return dbBookBlock
            }
        }

        /** Blocks image `str2` on page `str` (or refreshes the entry) and returns it as a list item.  */
        @JvmStatic
        fun addPath(context: Context?, path: String?, name: String?): ChildItem? {
            if (context == null || path.isNullOrEmpty() || name.isNullOrEmpty()) {
                return null
            }
            val now = System.currentTimeMillis()
            val args = arrayOf<String?>(path, name)
            val db = get(context).writableDatabase
            val state = DbUtil.existsWhere(db, "DbBookBlock_table", null, "_path=? AND _image=?", args)
            if (state != 0) {
                val values = ContentValues()
                values.put("_type", 0)
                values.put("_path", path)
                values.put("_image", name)
                values.put("_time", now)
                if (state == 1) {
                    DbUtil.updateWhere(db, "DbBookBlock_table", values, "_path=? AND _image=?", args)
                } else {
                    DbUtil.insert(db, "DbBookBlock_table", values)
                }
            }
            val id = DbSite.findId(db, "DbBookBlock_table", "_path=? AND _image=?", args)
            if (id <= 0) {
                return null
            }
            val item = ChildItem()
            item.id = id
            item.path = path
            item.name = name
            item.time = now
            item.itemType = 0
            item.iconColor = MainConst.ICON_LIGHT
            item.iconRes = R.drawable.outline_public_black_24
            item.dateText = TextFormat.formatDate(now, null, "yyyy.MM.dd")
            item.subText = UrlUtil.pathOfUrl(path, false)
            return item
        }
    }
}
