package ch.opumlabs.opumbrowser.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.start.DbFavouriteStore
import ch.opumlabs.opumbrowser.start.Favourite
import ch.opumlabs.opumbrowser.widget.Widgets.emptyText

/** The favourites widget: the start page's favourites as icons. A folder opens inside the widget, after a "back" tile. */
internal object FavouritesWidget {
    fun views(context: Context, id: Int, chosen: String?): RemoteViews {
        val store = DbFavouriteStore(context)
        // a folder left by a new drawing (the app was used, the phone restarted) closes: the widget starts at the top
        val inside = chosen?.takeIf { it.isNotEmpty() }?.let { store.loadFolder(it) }.orEmpty()
        val views = RemoteViews(context.packageName, R.layout.widget_grid)
        views.setPendingIntentTemplate(R.id.grid_view, Widgets.rowTemplate(context, WidgetKind.FAVOURITES, id))
        val tiles = RemoteViews.RemoteCollectionItems.Builder()
        if (inside.isNotEmpty()) tiles.addItem(0, back(context))
        (inside.ifEmpty { store.load() }).take(Widgets.MAX_ROWS).forEachIndexed { index, favourite -> tiles.addItem(index + 1L, tile(context, favourite)) }
        views.setRemoteAdapter(R.id.grid_view, tiles.build())
        views.emptyText(context, R.id.grid_view, R.string.widget_fav_empty)
        return views
    }

    private fun tile(context: Context, favourite: Favourite): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_tile)
        // both every time: the launcher reuses a tile's view for another one
        views.setViewVisibility(R.id.glyph_view, View.GONE)
        views.setViewVisibility(R.id.icon_view, View.VISIBLE)
        views.setImageViewBitmap(R.id.icon_view, WidgetIcons.favourite(context, favourite))
        views.setTextViewText(R.id.name_view, favourite.label.ifEmpty { context.getString(R.string.group_title) })
        views.setOnClickFillInIntent(
            R.id.item_view, if (favourite.folder) Widgets.row(folder = favourite.path) else Widgets.row(address = favourite.path),
        )
        return views
    }

    private fun back(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_tile)
        views.setViewVisibility(R.id.glyph_view, View.VISIBLE)
        views.setViewVisibility(R.id.icon_view, View.GONE)
        views.setTextViewText(R.id.name_view, context.getString(R.string.ob_back))
        views.setOnClickFillInIntent(R.id.item_view, Widgets.row(folder = ""))
        return views
    }
}
