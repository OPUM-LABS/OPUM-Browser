package ch.opumlabs.opumbrowser.list

import android.content.Context
import android.database.sqlite.SQLiteOpenHelper
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum
import ch.opumlabs.opumbrowser.db.book.DbBookCmp
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookPdf
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces

/**
 * The PDFs, ZIP files and albums the list screen shows without any folder scanned (2026-12-14): the ones opened last,
 * with the page they were left at, and the finished downloads of that kind. Reads databases: in the background only.
 */
object RecentFiles {
    /** [page] of [pages] (0 = unknown) is where it was left. */
    class Item(val path: String, val name: String, val time: Long, val size: Long = 0L, val page: Int = 0, val pages: Int = 0)

    /** The [count] files opened last, newest first; files that are gone are left out. */
    fun opened(context: Context, kind: FileKind, count: Int): List<Item> {
        val (db, table) = places(context, kind)
        val found = LinkedHashMap<String, Item>()
        try {
            // a file has one row per page it was left at; the newest counts
            DbUtil.query(db.writableDatabase, table, arrayOf("_path", "_name", "_count", "_index", "_time"), null, null, "_time DESC")?.use {
                while (it.moveToNext() && found.size < count) {
                    val path = it.getString(0)
                    if (path.isNullOrEmpty() || path in found || !MainUri.isFile(context, path)) continue
                    val name = it.getString(1)?.takeIf { n -> n.isNotBlank() } ?: FileNames.shownName(context, path) ?: continue
                    found[path] = Item(path, name, it.getLong(4), page = it.getInt(3), pages = it.getInt(2))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("RecentFiles.opened", e)
        }
        return found.values.toList()
    }

    /** Takes the file at [path] out of the opened ones, with the pages it was left at. The file itself stays. */
    fun forget(context: Context, kind: FileKind, path: String) {
        val (db, table) = places(context, kind)
        DbUtil.deleteWhere(db.writableDatabase, table, "_path=?", arrayOf(path))
    }

    private fun places(context: Context, kind: FileKind): Pair<SQLiteOpenHelper, String> = when (kind) {
        FileKind.ALBUM -> DbBookAlbum.get(context) to "DbBookAlbum_table"
        FileKind.PDF -> DbBookPdf.get(context) to "DbBookPdf_table"
        FileKind.ZIP -> DbBookCmp.get(context) to "DbBookCmp_table"
    }

    /** The finished downloads of [kind], newest first, with the rules of the downloads list (incognito sees only its own). */
    fun downloaded(context: Context, kind: FileKind, count: Int): List<Item> {
        if (kind == FileKind.ALBUM) return emptyList()
        val secret = SyncSettings.secretMode.value
        val since = if (secret) SecretSettings.secretDown.value else 0L
        if (secret && since == 0L) return emptyList()
        val found = ArrayList<Item>()
        try {
            DbUtil.query(
                DbBookDown.get(context).writableDatabase, "DbBookDown_table", arrayOf("_path", "_name", "_size", "_time"),
                "_secret=? AND _time>? AND _status=?", arrayOf(Workspaces.dataKey(), since.toString(), DownStatus.DONE.toString()), "_time DESC",
            )?.use {
                while (it.moveToNext() && found.size < count) {
                    val path = it.getString(0)
                    val name = it.getString(1)?.takeIf { n -> n.isNotBlank() } ?: path?.substringAfterLast('/')
                    if (path.isNullOrEmpty() || name.isNullOrEmpty() || !isKind(name, kind) || !MainUri.isFile(context, path)) continue
                    found.add(Item(path, name, it.getLong(3), it.getLong(2)))
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("RecentFiles.downloaded", e)
        }
        return found
    }

    /** Whether a file called [name] belongs in the list of [kind]. */
    fun isKind(name: String, kind: FileKind): Boolean {
        val ext = name.substringAfterLast('.', "").lowercase()
        return when (kind) {
            FileKind.PDF -> ext == "pdf"
            FileKind.ZIP -> ext in setOf("zip", "cbz", "tar", "gz", "tgz", "7z", "rar", "cbr")
            FileKind.ALBUM -> false
        }
    }
}
