package ch.opumlabs.opumbrowser.widget

import android.content.Context
import android.view.View
import android.widget.RemoteViews
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.readlater.ReadLater
import ch.opumlabs.opumbrowser.readlater.ReadLaterItem
import ch.opumlabs.opumbrowser.web.TryIt
import ch.opumlabs.opumbrowser.widget.Widgets.emptyText
import ch.opumlabs.opumbrowser.widget.Widgets.rowIcon

/** The read-later widget: the unread articles, which open in the reader. */
internal object ReadLaterWidget {
    fun views(context: Context): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_list)
        views.setTextViewText(R.id.title_view, context.getString(R.string.read_later))
        views.setOnClickPendingIntent(R.id.open_button, WidgetOpenActivity.pending(context, TryIt.READ_LATER_LIST))
        views.setPendingIntentTemplate(R.id.list_view, WidgetOpenActivity.articleTemplate(context))
        val rows = RemoteViews.RemoteCollectionItems.Builder()
        val budget = Widgets.PictureBudget()
        ReadLater.list(context).filter { it.read == 0L }.take(Widgets.MAX_ROWS).forEach { rows.addItem(it.id, row(context, it, budget)) }
        views.setRemoteAdapter(R.id.list_view, rows.build())
        views.emptyText(context, R.id.list_view, R.string.widget_read_empty)
        return views
    }

    private fun row(context: Context, item: ReadLaterItem, budget: Widgets.PictureBudget): RemoteViews {
        val views = RemoteViews(context.packageName, R.layout.widget_row)
        views.rowIcon(R.drawable.outline_article_black_24, budget.take { WidgetIcons.site(context, item.url) })
        views.setTextViewText(R.id.name_view, item.title)
        views.setViewVisibility(R.id.note_view, View.VISIBLE)
        views.setTextViewText(R.id.note_view, if (item.progress > 0) "${item.site} · ${item.progress} %" else item.site)
        views.setOnClickFillInIntent(R.id.item_view, WidgetOpenActivity.article(item.id))
        return views
    }
}
