package ch.opumlabs.opumbrowser.db.book

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.ContentValues
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteDatabase.CursorFactory
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbExport
import ch.opumlabs.opumbrowser.db.DbExport.RowWriter
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.web.WebTabItem
import java.io.BufferedWriter
import java.io.File
import kotlin.math.max
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.FileNames

class DbBookTab(context: Context?, nameParam: String?, factory: CursorFactory?, version: Int) :
    SQLiteOpenHelper(context, nameParam, factory, version) {

    internal class UpdateWhereTask(val context: Context?,
                                   val tabs: ArrayList<WebTabItem?>
    ) : Runnable {
        override fun run() {
            val dbBookTab: DbBookTab? = Companion.cached
            val tabs = this.tabs
            if (tabs.isNotEmpty()) {
                for (tab in tabs) {
                    if (tab != null) {
                        val uid = tab.uid
                        if (uid > 0 && tab.parentId != 0L) {
                            val args = arrayOf<String?>(uid.toString())
                            val contentValues = ContentValues()
                            contentValues.put("_pid", tab.parentId)
                            contentValues.put("_gid", tab.groupId)
                            contentValues.put("_gname", tab.groupName)
                            contentValues.put("_color", tab.groupColor)
                            DbUtil.updateWhere(
                                get(context).writableDatabase,
                                "DbBookTab3_table",
                                contentValues,
                                "_uid=?",
                                args
                            )
                        }
                    }
                }
            }
            Companion.isSaving = false
        }
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE DbBookTab3_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _uid INTEGER, _pid INTEGER, _gid INTEGER, _gname TEXT, _color INTEGER, _path TEXT, _title TEXT, _state TEXT, _desk INTEGER, _ikey TEXT, _icon BLOB, _tkey TEXT, _thumb BLOB, _ads TEXT, _pages TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        db.execSQL("DROP TABLE IF EXISTS DbBookTab3_table")
        db.execSQL("CREATE TABLE DbBookTab3_table (_id INTEGER PRIMARY KEY, _secret INTEGER, _uid INTEGER, _pid INTEGER, _gid INTEGER, _gname TEXT, _color INTEGER, _path TEXT, _title TEXT, _state TEXT, _desk INTEGER, _ikey TEXT, _icon BLOB, _tkey TEXT, _thumb BLOB, _ads TEXT, _pages TEXT, _rsv1 TEXT, _rsv2 TEXT, _rsv3 TEXT, _rsv4 INTEGER, _rsv5 INTEGER, _rsv6 INTEGER);")
    }

    /** One archived tab: the tab as `loadTabs` would build it, and when it was archived (ms). */
    class Archived(val tab: WebTabItem, val archivedAt: Long)

    companion object {
        var cached: DbBookTab? = null
        var isSaving: Boolean = false

        @JvmStatic
        fun exportFile(context: Context?, path: String?): File? {
            if (context == null || path.isNullOrEmpty()) {
                return null
            }
            var cursor: Cursor?
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookTab3_table",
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
                        && StreamUtil.writeLongEntry(bufferedWriter, "_uid", record.getLong(record.getColumnIndex("_uid")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_pid", record.getLong(record.getColumnIndex("_pid")))
                        && StreamUtil.writeLongEntry(bufferedWriter, "_gid", record.getLong(record.getColumnIndex("_gid")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_gname", record.getString(record.getColumnIndex("_gname")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_color", record.getInt(record.getColumnIndex("_color")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_path", record.getString(record.getColumnIndex("_path")))
                        && StreamUtil.writeStringEntry(bufferedWriter, "_title", record.getString(record.getColumnIndex("_title")))
                        && StreamUtil.writeIntEntry(bufferedWriter, "_desk", record.getInt(record.getColumnIndex("_desk")))
            })
        }

        @JvmStatic
        fun get(context: Context?): DbBookTab {
            cached?.let { existing ->
                return existing
            }
            synchronized(DbBookTab::class.java) {
                cached?.let { return it }
                val dbBookTab = DbBookTab(FileNames.appContextOf(context), "DbBookTab3.db", null, 1)
                cached = dbBookTab
                return dbBookTab
            }
        }

        @JvmStatic
        fun loadTabs(context: Context?, secret: Boolean): ArrayList<WebTabItem?>? {
            var loaded: ArrayList<WebTabItem?>? = null
            var result: ArrayList<WebTabItem?>? = null
            var cursor: Cursor?
            var position: Int
            var countCursor: Cursor?
            var count = 0
            var oldCursor: Cursor?
            var oldCount = 0
            var oldTabs: ArrayList<WebTabItem?>? = null
            if (context == null) {
                return null
            }
            if (SecretSettings.checkTab.value) {
                SecretSettings.edit(context) { set(SecretSettings.checkTab, false) }
                try {
                    countCursor = DbUtil.query(
                        DbBookTabOld.get(context).writableDatabase,
                        "DbBookTab2_table",
                        null,
                        null,
                        null,
                        null
                    )
                    if (countCursor != null) {
                        try {
                            count = countCursor.count
                        } catch (_: Exception) {
                            count = 0
                        }
                    } else {
                        count = 0
                    }
                } catch (_: Exception) {
                    countCursor = null
                }
                countCursor?.close()
                if (count > 0) {
                    try {
                        oldCursor = DbUtil.query(
                            get(context).writableDatabase,
                            "DbBookTab3_table",
                            null,
                            null,
                            null,
                            null
                        )
                        if (oldCursor != null) {
                            try {
                                oldCount = oldCursor.count
                            } catch (_: Exception) {
                                oldCount = 0
                            }
                        } else {
                            oldCount = 0
                        }
                    } catch (_: Exception) {
                        oldCursor = null
                    }
                    oldCursor?.close()
                    if (oldCount <= 0) {
                        DbBookTabOld.readTabs(context, false)
                        DbBookTabOld.readTabs(context, true)
                        DbUtil.deleteWhere(
                            DbBookTabOld.get(context).writableDatabase,
                            "DbBookTab2_table",
                            null,
                            null
                        )
                    }
                }
            }
            var loadedTabs: ArrayList<WebTabItem?>? = ArrayList<WebTabItem?>()
            try {
                cursor = DbUtil.query(
                    get(context).writableDatabase,
                    "DbBookTab3_table",
                    null,
                    // archived tabs (`_rsv5` = when, see [archiveTabs]) are not in the tab list
                    "_secret=? AND (_rsv5 IS NULL OR _rsv5=0)",
                    arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret)),
                    "_pid ASC"
                )
                if (cursor != null) {
                    try {
                        if (cursor.moveToFirst()) {
                            val columnIndex = cursor.getColumnIndex("_id")
                            val uidCol = cursor.getColumnIndex("_uid")
                            val pidCol = cursor.getColumnIndex("_pid")
                            val gidCol = cursor.getColumnIndex("_gid")
                            val gnameCol = cursor.getColumnIndex("_gname")
                            val colorCol = cursor.getColumnIndex("_color")
                            val pathCol = cursor.getColumnIndex("_path")
                            val titleCol = cursor.getColumnIndex("_title")
                            val deskCol = cursor.getColumnIndex("_desk")
                            val columnUsed = cursor.getColumnIndex("_rsv4") // last used (ms), see [setLastUsed]
                            while (true) {
                                try {
                                    val tab = WebTabItem()
                                    cursor.getLong(columnIndex)
                                    loaded = oldTabs
                                    val collected = loadedTabs
                                    try {
                                        tab.uid = cursor.getLong(uidCol)
                                        tab.parentId = cursor.getLong(pidCol)
                                        val groupId = cursor.getLong(gidCol)
                                        tab.groupId = groupId
                                        if (groupId != 0L) {
                                            tab.groupName = cursor.getString(gnameCol)
                                            tab.groupColor = cursor.getInt(colorCol)
                                        }
                                        val tabUrl = cursor.getString(pathCol)
                                        tab.tabUrl = tabUrl
                                        tab.tabUrl = UrlUtil.offlinePathFor(context, tabUrl)
                                        tab.tabTitle = cursor.getString(titleCol)
                                        tab.deskMode = cursor.getInt(deskCol) == 1
                                        if (columnUsed >= 0) tab.lastUsed = cursor.getLong(columnUsed)
                                        result = collected
                                        try {
                                            result?.add(tab)
                                        } catch (e: Exception) {
                                            AppLog.skipped("DbBookTab.loadTabs", e)
                                        }
                                    } catch (_: Exception) {
                                        result = collected
                                    }
                                } catch (_: Exception) {
                                    loaded = oldTabs
                                    result = loadedTabs
                                }
                                try {
                                    if (!cursor.moveToNext()) {
                                        break
                                    }
                                    loadedTabs = result
                                    oldTabs = loaded
                                } catch (e: Exception) {
                                    AppLog.skipped("DbBookTab.loadTabs", e)
                                }
                            }
                        } else {
                            loaded = null
                            result = loadedTabs
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("DbBookTab.loadTabs", e)
                    }
                } else {
                    loaded = null
                    result = loadedTabs
                }
            } catch (_: Exception) {
                loaded = null
                result = loadedTabs
                cursor = null
            }
            cursor?.close()
            if (result == null || result.isEmpty()) {
                return loaded
            }
            var tabItem: WebTabItem? = Companion.firstChild(result, -1L)
            if (tabItem == null) {
                tabItem = Companion.firstRoot(result)
                if (tabItem == null) {
                    return loaded
                }
                tabItem.parentId = -1L
                val copies: ArrayList<WebTabItem?> = ArrayList<WebTabItem?>()
                val copy = WebTabItem()
                copy.uid = tabItem.uid
                copy.parentId = tabItem.parentId
                copies.add(copy)
                loaded = copies
            }
            val singleTabs: ArrayList<WebTabItem?> = ArrayList<WebTabItem?>()
            try {
                result.remove(tabItem)
                singleTabs.add(tabItem)
                tabItem.position = 0
                position = 1
                var current: WebTabItem = tabItem
                while (true) {
                    try {
                        val next = Companion.firstChild(result, current.uid) ?: Companion.firstRoot(result) ?: break
                        result.remove(next)
                        singleTabs.add(next)
                        next.position = position
                        position++
                        current = next
                    } catch (_: Exception) {
                        // the state would not change, so retrying would loop forever; the remaining tabs are
                        // appended below
                        break
                    }
                }
            } catch (_: Exception) {
                position = 0
            }
            if (result.isNotEmpty()) {
                try {
                    var previousUid: Long = prevUid(position, singleTabs)
                    val size = result.size
                    var index = 0
                    while (index < size) {
                        val tab = result[index]
                        index++
                        if (tab != null) {
                            singleTabs.add(tab)
                            val newParent = tab.parentId != previousUid
                            tab.parentId = previousUid
                            tab.position = position
                            previousUid = tab.uid
                            position++
                            if (newParent) {
                                val withOthers =
                                    if (loaded == null) ArrayList<WebTabItem?>() else loaded
                                try {
                                    val otherCopy = WebTabItem()
                                    otherCopy.uid = tab.uid
                                    otherCopy.parentId = tab.parentId
                                    withOthers.add(otherCopy)
                                    loaded = withOthers
                                } catch (e: Exception) {
                                    AppLog.skipped("DbBookTab.loadTabs", e)
                                }
                            }
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DbBookTab.loadTabs", e)
                }
            }
            val tabs = loaded
            if (!tabs.isNullOrEmpty()) {
                updateParents(context, tabs)
            }
            return singleTabs
        }

        @JvmStatic
        fun firstRoot(tabs: ArrayList<WebTabItem?>): WebTabItem? {
            var otherTab: WebTabItem?
            if (tabs.isEmpty()) {
                return null
            }
            val size = tabs.size
            for (tab in tabs) {
                if (tab != null) {
                    val parentId = tab.parentId
                    if (tabs.isNotEmpty()) {
                        val tabCount = tabs.size
                        var tabIndex = 0
                        while (true) {
                            if (tabIndex >= tabCount) {
                                otherTab = null
                                break
                            }
                            val otherEntry = tabs[tabIndex]
                            tabIndex++
                            otherTab = otherEntry
                            if (otherTab != null && otherTab.uid == parentId) {
                                break
                            }
                        }
                    } else {
                        otherTab = null
                        break
                    }
                    if (otherTab == null) {
                        return tab
                    }
                }
            }
            return tabs[0]
        }

        @JvmStatic
        fun newUid(tabs: ArrayList<WebTabItem?>?): Long {
            val now = System.currentTimeMillis()
            if (!tabs.isNullOrEmpty()) {
                var found = false
                var maxUid: Long = 0
                for (tabItem in tabs) {
                    if (tabItem != null) {
                        val uid = tabItem.uid
                        if (uid == now) {
                            found = true
                        }
                        maxUid = max(maxUid, uid)
                    }
                }
                if (found) {
                    return maxUid + 1
                }
            }
            return now
        }

        @JvmStatic
        fun firstChild(tabs: ArrayList<WebTabItem?>, uid: Long): WebTabItem? {
            if (tabs.isEmpty()) {
                return null
            }
            for (tab in tabs) {
                if (tab != null && tab.parentId == uid) {
                    return tab
                }
            }
            return null
        }

        @JvmStatic
        fun prevUid(size: Int, tabs: ArrayList<WebTabItem?>?): Long {
            val index = size - 1
            val tab =
                if (tabs == null || index < 0 || index >= tabs.size) null else tabs[index]
            if (tab == null) {
                return -1L
            }
            return tab.uid
        }

        @JvmStatic
        fun deleteTabs(context: Context?, tabs: ArrayList<WebTabItem?>?) {
            if (context == null || tabs.isNullOrEmpty()) {
                return
            }
            for (tab in tabs) {
                if (tab != null) {
                    val uid = tab.uid
                    if (uid > 0) {
                        val args = arrayOf<String?>(uid.toString())
                        DbUtil.deleteWhere(
                            get(context).writableDatabase,
                            "DbBookTab3_table",
                            "_uid=?",
                            args
                        )
                        DbTabState.deleteWhere(context, "_uid=?", args)
                        DbTabThumb.deleteWhere(context, "_uid=?", args)
                    }
                }
            }
        }

        @JvmStatic
        fun deleteById(context: Context?, id: Long) {
            if (context == null || id <= 0) {
                return
            }
            val args = arrayOf<String?>(id.toString())
            DbUtil.deleteWhere(get(context).writableDatabase, "DbBookTab3_table", "_uid=?", args)
            DbTabState.deleteWhere(context, "_uid=?", args)
            DbTabThumb.deleteWhere(context, "_uid=?", args)
        }

        @JvmStatic
        fun clearAll(context: Context?) {
            if (context == null) {
                return
            }
            DbUtil.deleteWhere(get(context).writableDatabase, "DbBookTab3_table", null, null)
            DbUtil.deleteWhere(
                DbTabState.get(context).writableDatabase,
                "DbTabState_table",
                null,
                null
            )
            DbUtil.deleteWhere(
                DbTabThumb.get(context).writableDatabase,
                "DbTabThumb_table",
                null,
                null
            )
        }

        @JvmStatic
        fun clearSecret(context: Context?, secret: Boolean) {
            if (context == null) {
                return
            }
            val args = arrayOf<String?>(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(secret))
            DbUtil.deleteWhere(get(context).writableDatabase, "DbBookTab3_table", "_secret=?", args)
            DbTabState.deleteWhere(context, "_secret=?", args)
            DbTabThumb.deleteWhere(context, "_secret=?", args)
        }

        @JvmStatic
        fun insertTab(context: Context?, webTabItem: WebTabItem?, secret: Boolean) {
            if (context == null || webTabItem == null) {
                return
            }
            val fileTitle = FileNames.pageTitleForFile(context, webTabItem.tabUrl)
            val contentValues = ContentValues()
            contentValues.put("_secret", ch.opumlabs.opumbrowser.pref.store.Workspaces.numberFor(secret))
            contentValues.put("_uid", webTabItem.uid)
            contentValues.put("_pid", webTabItem.parentId)
            contentValues.put("_gid", webTabItem.groupId)
            contentValues.put("_gname", webTabItem.groupName)
            contentValues.put("_color", webTabItem.groupColor)
            contentValues.put("_path", fileTitle)
            contentValues.put("_title", webTabItem.tabTitle)
            contentValues.put("_desk", if (webTabItem.deskMode) 1 else 0)
            DbUtil.insert(get(context).writableDatabase, "DbBookTab3_table", contentValues)
        }

        @JvmStatic
        fun updateParents(context: Context?, parents: ArrayList<WebTabItem?>?) {
            if (context == null || parents.isNullOrEmpty()) {
                return
            }
            for (tab in parents) {
                if (tab != null) {
                    val uid = tab.uid
                    if (uid > 0 && tab.parentId != 0L) {
                        val args = arrayOf<String?>(uid.toString())
                        val contentValues = ContentValues()
                        contentValues.put("_pid", tab.parentId)
                        DbUtil.updateWhere(
                            get(context).writableDatabase,
                            "DbBookTab3_table",
                            contentValues,
                            "_uid=?",
                            args
                        )
                    }
                }
            }
        }

        @JvmStatic
        fun setGroup(context: Context?, uid: Long, groupId: Long) {
            if (context == null || uid <= 0 || groupId <= 0) {
                return
            }
            val args = arrayOf<String?>(uid.toString())
            val contentValues = ContentValues()
            contentValues.put("_gid", groupId)
            DbUtil.updateWhere(
                get(context).writableDatabase,
                "DbBookTab3_table",
                contentValues,
                "_uid=?",
                args
            )
        }

        /**
         * When tab [uid] was last made the current tab (ms), kept in the spare column `_rsv4` (2026-11-19) so the tab overview can
         * offer "close tabs not used for N days" after a restart. Written in the background.
         */
        @JvmStatic
        fun setLastUsed(context: Context?, uid: Long, time: Long) {
            val app = FileNames.appContextOf(context) ?: return
            if (uid <= 0 || time <= 0) return
            Background.run(app, Runnable {
                try {
                    val values = ContentValues()
                    values.put("_rsv4", time)
                    DbUtil.updateWhere(get(app).writableDatabase, "DbBookTab3_table", values, "_uid=?", arrayOf<String?>(uid.toString()))
                } catch (e: Exception) {
                    AppLog.skipped("DbBookTab.setLastUsed", e)
                }
            })
        }

        // ---- archive (2026-11-21) ---------------------------------------------------------------------------------
        // An archived tab keeps its row (and its state and thumbnail rows) with the archive time in the spare column
        // `_rsv5`; [loadTabs] leaves such rows out. Restoring clears the mark. A version bump would drop the table
        // (see onUpgrade), hence the spare column.

        private fun uidList(uids: Collection<Long>): String = uids.filter { it > 0 }.joinToString(",")

        /** Marks tabs [uids] archived at [time]. Main thread is fine (one statement). */
        @JvmStatic
        fun archiveTabs(context: Context?, uids: Collection<Long>, time: Long) {
            val list = uidList(uids)
            if (context == null || list.isEmpty()) return
            try {
                get(context).writableDatabase.execSQL("UPDATE DbBookTab3_table SET _rsv5=$time WHERE _uid IN ($list)")
            } catch (e: Exception) {
                AppLog.skipped("DbBookTab.archiveTabs", e)
            }
        }

        /** The archived (normal, not incognito) tabs, the most recently archived first. Background thread. */
        @JvmStatic
        fun archivedTabs(context: Context?): ArrayList<Archived> {
            val out = ArrayList<Archived>()
            if (context == null) return out
            var cursor: android.database.Cursor? = null
            try {
                cursor = get(context).readableDatabase.rawQuery(
                    "SELECT _uid, _gid, _gname, _color, _path, _title, _desk, _rsv4, _rsv5 FROM DbBookTab3_table " +
                        "WHERE _secret=? AND _rsv5>0 ORDER BY _rsv5 DESC, _pid ASC", arrayOf(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(false)),
                )
                while (cursor.moveToNext()) {
                    val tab = WebTabItem()
                    tab.uid = cursor.getLong(0)
                    tab.groupId = cursor.getLong(1)
                    if (tab.groupId != 0L) {
                        tab.groupName = cursor.getString(2)
                        tab.groupColor = cursor.getInt(3)
                    }
                    tab.tabUrl = UrlUtil.offlinePathFor(context, cursor.getString(4))
                    tab.tabTitle = cursor.getString(5)
                    tab.deskMode = cursor.getInt(6) == 1
                    tab.lastUsed = cursor.getLong(7)
                    out.add(Archived(tab, cursor.getLong(8)))
                }
            } catch (e: Exception) {
                AppLog.skipped("DbBookTab.archivedTabs", e)
            } finally {
                cursor?.close()
            }
            return out
        }

        /** How many tabs are archived (normal tabs only). */
        @JvmStatic
        fun archivedCount(context: Context?): Int {
            if (context == null) return 0
            return try {
                android.database.DatabaseUtils.longForQuery(
                    get(context).readableDatabase, "SELECT COUNT(*) FROM DbBookTab3_table WHERE _secret=? AND _rsv5>0", arrayOf(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(false)),
                ).toInt()
            } catch (_: Exception) {
                0
            }
        }

        /** Takes tabs [uids] out of the archive; they count as used at [now] (so they are not archived again at once). */
        @JvmStatic
        fun restoreArchived(context: Context?, uids: Collection<Long>, now: Long) {
            val list = uidList(uids)
            if (context == null || list.isEmpty()) return
            try {
                get(context).writableDatabase.execSQL("UPDATE DbBookTab3_table SET _rsv5=0, _rsv4=$now WHERE _uid IN ($list)")
            } catch (e: Exception) {
                AppLog.skipped("DbBookTab.restoreArchived", e)
            }
        }

        /** Deletes the archived tabs archived before [cutoff] (ms), with their state and thumbnail rows; returns how many. */
        @JvmStatic
        fun deleteArchivedBefore(context: Context?, cutoff: Long): Int {
            if (context == null) return 0
            val old = archivedTabs(context).filter { it.archivedAt < cutoff }
            for (item in old) deleteById(context, item.tab.uid)
            return old.size
        }

        /**
         * "Close all tabs": deletes the open tabs of a mode but keeps the archived ones ([clearSecret] deletes all, for
         * the privacy clean-ups).
         */
        @JvmStatic
        fun clearOpen(context: Context?, secret: Boolean) {
            if (context == null) return
            if (secret) { clearSecret(context, true); return }
            val uids = ArrayList<Long>()
            var cursor: android.database.Cursor? = null
            try {
                cursor = get(context).readableDatabase.rawQuery(
                    "SELECT _uid FROM DbBookTab3_table WHERE _secret=? AND (_rsv5 IS NULL OR _rsv5=0)", arrayOf(ch.opumlabs.opumbrowser.pref.store.Workspaces.keyFor(false)),
                )
                while (cursor.moveToNext()) uids.add(cursor.getLong(0))
            } catch (e: Exception) {
                AppLog.skipped("DbBookTab.clearOpen", e)
            } finally {
                cursor?.close()
            }
            for (uid in uids) deleteById(context, uid)
        }

        @JvmStatic
        fun setParent(context: Context?, uid: Long, parentUid: Long) {
            if (context == null || uid <= 0 || parentUid == 0L) {
                return
            }
            val args = arrayOf<String?>(uid.toString())
            val contentValues = ContentValues()
            contentValues.put("_pid", parentUid)
            DbUtil.updateWhere(
                get(context).writableDatabase,
                "DbBookTab3_table",
                contentValues,
                "_uid=?",
                args
            )
        }

        @JvmStatic
        fun updateTabs(context: Context?, tabs: ArrayList<WebTabItem?>) {
            val appContext = FileNames.appContextOf(context) ?: return
            isSaving = true
            Background.run(appContext, UpdateWhereTask(appContext, tabs))
        }
    }
}
