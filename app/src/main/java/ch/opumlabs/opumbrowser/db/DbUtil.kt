package ch.opumlabs.opumbrowser.db

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase

object DbUtil {
    @JvmStatic
    fun deleteWhere(
        sQLiteDatabase: SQLiteDatabase?,
        table: String?,
        all: String?,
        args: Array<String?>?
    ): Int {
        if (sQLiteDatabase == null || table == null) {
            return 0
        }
        var deleted = 0
        try {
            sQLiteDatabase.beginTransaction()
            deleted = sQLiteDatabase.delete(table, all, args)
            sQLiteDatabase.setTransactionSuccessful()
        } catch (e: Exception) {
            AppLog.skipped("DbUtil.deleteWhere", e)
        }
        try {
            sQLiteDatabase.endTransaction()
        } catch (_: Exception) {
        }
        return deleted
    }

    @JvmStatic
    fun deleteById(sQLiteDatabase: SQLiteDatabase?, table: String?, id: Long) {
        if (sQLiteDatabase == null || table == null) {
            return
        }
        try {
            sQLiteDatabase.beginTransaction()
            sQLiteDatabase.delete(table, "_id=?", arrayOf<String?>(id.toString()))
            sQLiteDatabase.setTransactionSuccessful()
        } catch (e: Exception) {
            AppLog.skipped("DbUtil.deleteById", e)
        }
        try {
            sQLiteDatabase.endTransaction()
        } catch (_: Exception) {
        }
    }

    @JvmStatic
    fun existsById(sQLiteDatabase: SQLiteDatabase?, table: String?, id: Long): Int {
        if (sQLiteDatabase == null || table == null) {
            return 0
        }
        var state = 2
        if (id <= 0) {
            return 2
        }
        var cursorQuery: Cursor? = null
        try {
            cursorQuery = sQLiteDatabase.query(
                table,
                null,
                "_id=?",
                arrayOf<String?>(id.toString()),
                null,
                null,
                null
            )
            if (cursorQuery.moveToFirst()) {
                state = 1
            }
        } catch (_: Exception) {
            state = 0
        }
        if (cursorQuery != null) {
            try {
                cursorQuery.close()
            } catch (_: Exception) {
            }
        }
        return state
    }

    /** Row-existence check used before update-or-insert: 1 = a matching row exists, 2 = none, 0 = query failed.  */
    @JvmStatic
    fun existsWhere(
        sQLiteDatabase: SQLiteDatabase?,
        table: String?,
        columns: Array<String?>?,
        selection: String?,
        args: Array<String?>?
    ): Int {
        if (sQLiteDatabase == null || table == null) {
            return 0
        }
        var cursor: Cursor? = null
        var result: Int
        try {
            cursor = sQLiteDatabase.query(table, columns, selection, args, null, null, null)
            result = if (cursor.moveToFirst()) 1 else 2
        } catch (_: Exception) {
            result = 0
        }
        if (cursor != null) {
            try {
                cursor.close()
            } catch (_: Exception) {
            }
        }
        return result
    }

    @JvmStatic
    fun insert(sQLiteDatabase: SQLiteDatabase?, table: String?, contentValues: ContentValues?): Long {
        if (sQLiteDatabase == null || table == null) {
            return 0
        }
        var rowId: Long = 0
        try {
            sQLiteDatabase.beginTransaction()
            rowId = sQLiteDatabase.insert(table, null, contentValues)
            sQLiteDatabase.setTransactionSuccessful()
        } catch (e: Exception) {
            AppLog.skipped("DbUtil.insert", e)
        }
        try {
            sQLiteDatabase.endTransaction()
        } catch (_: Exception) {
        }
        return rowId
    }

    @JvmStatic
    fun queryById(sQLiteDatabase: SQLiteDatabase?, table: String?, columns: Array<String?>?, id: Long): Cursor? {
        try {
            if (sQLiteDatabase == null || table == null) {
                return null
            }
            return sQLiteDatabase.query(
                table,
                columns,
                "_id=?",
                arrayOf<String?>(id.toString()),
                null,
                null,
                null
            )
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun query(
        sQLiteDatabase: SQLiteDatabase?,
        table: String?,
        columns: Array<String?>?,
        selection: String?,
        args: Array<String?>?,
        order: String?
    ): Cursor? {
        try {
            if (sQLiteDatabase == null) {
                return null
            }
            if (table == null) {
                return null
            }
            return sQLiteDatabase.query(table, columns, selection, args, null, null, order)
        } catch (_: Exception) {
            return null
        }
    }

    @JvmStatic
    fun updateWhere(
        sQLiteDatabase: SQLiteDatabase?,
        table: String?,
        contentValues: ContentValues?,
        selection: String?,
        args: Array<String?>?
    ): Int {
        if (sQLiteDatabase == null || table == null) {
            return 0
        }
        var updated = 0
        try {
            sQLiteDatabase.beginTransaction()
            updated = sQLiteDatabase.update(table, contentValues, selection, args)
            sQLiteDatabase.setTransactionSuccessful()
        } catch (e: Exception) {
            AppLog.skipped("DbUtil.updateWhere", e)
        }
        try {
            sQLiteDatabase.endTransaction()
        } catch (_: Exception) {
        }
        return updated
    }

    @JvmStatic
    fun updateById(sQLiteDatabase: SQLiteDatabase?, table: String?, contentValues: ContentValues?, id: Long) {
        if (sQLiteDatabase == null || table == null) {
            return
        }
        try {
            sQLiteDatabase.beginTransaction()
            sQLiteDatabase.update(table, contentValues, "_id=?", arrayOf<String?>(id.toString()))
            sQLiteDatabase.setTransactionSuccessful()
        } catch (e: Exception) {
            AppLog.skipped("DbUtil.updateById", e)
        }
        try {
            sQLiteDatabase.endTransaction()
        } catch (_: Exception) {
        }
    }
}
