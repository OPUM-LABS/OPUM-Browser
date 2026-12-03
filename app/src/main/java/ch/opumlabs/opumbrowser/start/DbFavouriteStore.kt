package ch.opumlabs.opumbrowser.start

import android.content.ContentValues
import android.content.Context
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookQuick
import ch.opumlabs.opumbrowser.pref.store.Workspaces

/**
 * The favourites in `DbBookQuick` (the workspace in use), as the old start page kept them: same rows, same orders,
 * same folders, so backups and the favourites editor stay as they are. Blocking: call on a background thread.
 */
class DbFavouriteStore(context: Context) : FavouriteStore {
    private val app = context.applicationContext

    override fun load(): List<Favourite> {
        // the first read after a start also caches the stored favicons (as the old panel did)
        val rows = DbBookQuick.loadItems(app, false, false, firstLoad) ?: return emptyList()
        firstLoad = false
        return rows.mapNotNull { item ->
            val path = item?.path
            if (item == null || item.itemKind != 0 || path.isNullOrEmpty()) return@mapNotNull null
            Favourite(
                path = path,
                label = item.label.orEmpty(),
                letter = item.title.orEmpty(),
                color = item.color,
                letterOnly = item.letterOnly,
                folder = item.isFolder,
                folderIcons = item.subItems.orEmpty().mapNotNull { sub ->
                    sub?.let { FolderIcon(it.iconUrl, it.letterText, it.color, it.letterOnly) }
                },
            )
        }
    }

    override fun saveOrder(paths: List<String>) {
        val db = DbBookQuick.get(app).writableDatabase
        val key = Workspaces.sharedKey()
        paths.forEachIndexed { order, path ->
            val values = ContentValues()
            values.put("_order", order)
            DbUtil.updateWhere(db, "DbBookQuick_table", values, "_secret=? AND _path=?", arrayOf<String?>(key, path))
        }
    }

    override fun delete(paths: Collection<String>) {
        // a folder goes with its sites
        for (path in paths) DbBookQuick.deletePath(app, path, true)
    }

    override fun merge(dragged: Favourite, target: Favourite): Boolean {
        if (dragged.path == target.path) return false
        if (!dragged.folder) {
            if (target.folder) {
                // a site joins a folder, at its end
                val count = DbBookQuick.countInFolder(app, target.path)
                if (count == 0) return false
                DbBookQuick.moveToFolder(app, count, target.path, dragged.path)
            } else {
                // two sites make a new folder where the target was
                DbBookQuick.addToFolder(app, dragged.path, quickItemOf(target), null, 0)
            }
            return true
        }
        val sites = DbBookQuick.itemsInFolder(app, dragged.path)?.mapNotNull { it?.path }.orEmpty()
        if (sites.isEmpty()) return false
        if (target.folder) {
            // a folder's sites join the target folder
            var order = DbBookQuick.countInFolder(app, target.path)
            if (order == 0) return false
            for (site in sites) DbBookQuick.moveToFolder(app, order++, target.path, site)
        } else {
            // a folder dropped on a site: a new folder (the dragged one's name and colour) holds the site and the sites
            val folder = quickItemOf(target)
            DbBookQuick.addToFolder(app, sites.first(), folder, dragged.label, dragged.color)
            var order = 2
            for (site in sites.drop(1)) DbBookQuick.moveToFolder(app, order++, folder.path, site)
        }
        DbBookQuick.deletePath(app, dragged.path, false)
        return true
    }

    override fun loadFolder(folder: String): List<Favourite> =
        DbBookQuick.itemsInFolder(app, folder).orEmpty().mapNotNull { item ->
            val path = item?.path
            if (item == null || path.isNullOrEmpty()) return@mapNotNull null
            Favourite(path, item.label.orEmpty(), item.title.orEmpty(), item.color, item.letterOnly, folder = false)
        }

    override fun saveFolderOrder(folder: String, paths: List<String>) {
        paths.forEachIndexed { order, path -> DbBookQuick.moveToFolder(app, order, folder, path) }
    }

    override fun moveOut(folder: String, site: String) {
        val db = DbBookQuick.get(app).writableDatabase
        val key = Workspaces.sharedKey()
        val values = ContentValues()
        values.put("_rsv1", "")
        values.put("_order", load().size)
        DbUtil.updateWhere(db, "DbBookQuick_table", values, "_secret=? AND _path=?", arrayOf<String?>(key, site))
        dissolveIfSmall(folder)
    }

    override fun deleteInFolder(folder: String, paths: Collection<String>) {
        for (path in paths) DbBookQuick.deletePath(app, path, false)
        dissolveIfSmall(folder)
    }

    /** A folder with one site left gives way to it (at the folder's place); an empty one goes. */
    private fun dissolveIfSmall(folder: String) {
        val left = DbBookQuick.itemsInFolder(app, folder).orEmpty().mapNotNull { it?.path }
        if (left.size >= 2) return
        if (left.size == 1) {
            val order = DbBookQuick.orderOf(app, folder)
            if (order == -1) return
            val values = ContentValues()
            values.put("_rsv1", "")
            values.put("_order", order)
            DbUtil.updateWhere(DbBookQuick.get(app).writableDatabase, "DbBookQuick_table", values, "_secret=? AND _path=?", arrayOf<String?>(Workspaces.sharedKey(), left[0]))
        }
        DbBookQuick.deletePath(app, folder, false)
    }

    /** The old row type the folder helpers take. */
    private fun quickItemOf(favourite: Favourite) = ch.opumlabs.opumbrowser.quick.QuickAdapter.QuickItem().also {
        it.path = favourite.path
        it.label = favourite.label
        it.title = favourite.letter
        it.color = favourite.color
        it.isFolder = favourite.folder
        it.order = DbBookQuick.orderOf(app, favourite.path).coerceAtLeast(0)
    }

    private companion object {
        @Volatile
        var firstLoad = true
    }
}
