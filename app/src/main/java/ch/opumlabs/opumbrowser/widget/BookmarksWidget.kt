package ch.opumlabs.opumbrowser.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookWeb
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.list.book.ListBookWeb
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.main.SortChildUser
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.pref.store.ListSettings
import ch.opumlabs.opumbrowser.pref.store.Workspaces
import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.web.TryIt
import ch.opumlabs.opumbrowser.widget.Widgets.emptyText
import ch.opumlabs.opumbrowser.widget.Widgets.rowIcon

/**
 * The bookmarks widget: the folder it shows in the header, its folders and links below. A folder opens inside the
 * widget (the header's arrow goes back up), a link in the browser.
 */
internal object BookmarksWidget {
    fun views(context: Context, id: Int, chosen: String?): RemoteViews {
        val folder = existing(context, chosen ?: WidgetFolders.folderOf(id))
        WidgetFolders.remember(context, id, folder)
        val root = folder == WidgetFolders.ROOT
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        views.setTextViewText(R.id.title_view, if (root) context.getString(R.string.bookmark) else folder.substringAfterLast('/'))
        views.setViewVisibility(R.id.mark_view, if (root) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.up_button, if (root) View.GONE else View.VISIBLE)
        if (!root) {
            val up = folder.substringBeforeLast('/').ifEmpty { WidgetFolders.ROOT }
            views.setOnClickPendingIntent(R.id.up_button, Widgets.folderTap(context, WidgetKind.BOOKMARKS, id, up))
        }
        views.setOnClickPendingIntent(R.id.open_button, WidgetOpenActivity.pending(context, TryIt.BOOKMARKS))
        views.setPendingIntentTemplate(R.id.list_view, Widgets.rowTemplate(context, WidgetKind.BOOKMARKS, id))
        val rows = RemoteViews.RemoteCollectionItems.Builder()
        val budget = Widgets.PictureBudget()
        items(context, folder).take(Widgets.MAX_ROWS).forEachIndexed { index, item -> rows.addItem(index.toLong(), row(context, item, budget)) }
        views.setRemoteAdapter(R.id.list_view, rows.build())
        views.emptyText(context, R.id.list_view, R.string.no_bookmark)
        return views
    }

    private fun row(context: Context, item: ChildItem, budget: Widgets.PictureBudget): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_row)
        val path = item.path.orEmpty()
        val glyph = when {
            item.isDir -> R.drawable.outline_folder_black_24
            path == START_URL -> R.drawable.outline_home_black_24
            path.startsWith("file:///") -> R.drawable.outline_offline_pin_black_24
            else -> R.drawable.outline_public_black_24
        }
        val picture = if (item.isDir || path.startsWith("file:///")) null else budget.take { WidgetIcons.bookmark(context, item.id, path) }
        views.rowIcon(glyph, picture)
        views.setTextViewText(R.id.name_view, item.name)
        views.setOnClickFillInIntent(R.id.item_view, if (item.isDir) Widgets.row(folder = path) else Widgets.row(address = path))
        return views
    }

    /** [folder] as stored ("/a/b"), or the root when it is gone. */
    private fun existing(context: Context, folder: String): String {
        val path = TextFormat.trimSlashes(folder)
        if (path.isNullOrEmpty()) return WidgetFolders.ROOT
        val full = "/$path"
        val there = DbBookWeb.hasFolder(context, StreamUtil.uriDisplayName(null, full), FileNames.parentPathOf(null, full))
        return if (there) full else WidgetFolders.ROOT
    }

    /** The folders and links of [folder] in the bookmark list's order. */
    private fun items(context: Context, folder: String): List<ChildItem> {
        val own = ListSettings.bookWebUser.value
        val list = ArrayList<ChildItem?>()
        DbUtil.query(
            DbBookWeb.get(context).writableDatabase, "DbBookWeb_table", arrayOf("_id", "_isdir", "_path", "_title", "_time", "_rsv4"),
            "_secret=? AND _dir=?", arrayOf(Workspaces.sharedKey(), folder), null,
        )?.use { row ->
            while (row.moveToNext()) {
                val item = ChildItem()
                item.listType = ListKind.BOOKMARKS
                item.id = row.getLong(0)
                item.isDir = row.getInt(1) == 1
                item.dir = folder
                item.name = row.getString(3)
                item.path = if (item.isDir) folder.trimEnd('/') + "/" + item.name else row.getString(2)
                if (item.path.isNullOrEmpty()) continue
                if (own) item.order = row.getLong(5) else ListBookWeb.lowerTitle(item)
                list.add(item)
            }
        }
        list.sortWith(if (own) SortChildUser() else MainUtil.childComparator(0, ListSettings.bookWebItem.value, ListSettings.bookWebRvse.value))
        return list.filterNotNull()
    }
}
