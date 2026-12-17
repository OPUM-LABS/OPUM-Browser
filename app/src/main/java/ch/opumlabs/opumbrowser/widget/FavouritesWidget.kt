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
        // up to 200 pictures could pass the size a widget may send: past the budget, tiles show the glyph
        val budget = Widgets.PictureBudget()
        (inside.ifEmpty { store.load() }).take(Widgets.MAX_ROWS).forEachIndexed { index, favourite -> tiles.addItem(index + 1L, tile(context, favourite, budget)) }
        views.setRemoteAdapter(R.id.grid_view, tiles.build())
        views.emptyText(context, R.id.grid_view, R.string.widget_fav_empty)
        return views
    }

    private fun tile(context: Context, favourite: Favourite, budget: Widgets.PictureBudget): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_tile)
        val picture = budget.take { WidgetIcons.favourite(context, favourite) }
        // both every time: the launcher reuses a tile's view for another one
        views.setViewVisibility(R.id.glyph_view, if (picture == null) View.VISIBLE else View.GONE)
        views.setViewVisibility(R.id.icon_view, if (picture == null) View.GONE else View.VISIBLE)
        if (picture != null) views.setImageViewBitmap(R.id.icon_view, picture)
        else views.setImageViewResource(R.id.glyph_view, if (favourite.folder) R.drawable.outline_folder_black_24 else R.drawable.outline_public_black_24)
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
        views.setImageViewResource(R.id.glyph_view, R.drawable.widget_up_24)
        views.setTextViewText(R.id.name_view, context.getString(R.string.ob_back))
        views.setOnClickFillInIntent(R.id.item_view, Widgets.row(folder = ""))
        return views
    }
}
