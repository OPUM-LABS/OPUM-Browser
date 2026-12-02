package ch.opumlabs.opumbrowser.widget

import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import android.widget.RemoteViewsService
import ch.opumlabs.opumbrowser.db.book.DbBookHistory.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem

open class WidgetBookServiceBody : RemoteViewsService() {
    var darkTheme: Boolean = false

    inner class RemoteFactory(var context: Context?, intent: Intent) : RemoteViewsFactory {
        var widgetId: Int = 0
        var items: MutableList<ChildItem?>? = null

        init {
            this.widgetId = intent.getIntExtra("appWidgetId", 0)
        }

        override fun getCount(): Int {
            val list = items ?: return 0
            return list.size
        }

        override fun getItemId(position: Int): Long {
            return position.toLong()
        }

        override fun getLoadingView(): RemoteViews? {
            return null
        }

        override fun getViewAt(position: Int): RemoteViews? {
            var childItem: ChildItem? = null
            if (context == null) {
                return null
            }
            val list = items
            if (list != null && position >= 0 && position < list.size) {
                childItem = list[position]
            }
            return WidgetBookProviderBody.itemViews(
                context,
                childItem,
                darkTheme
            )
        }

        override fun getViewTypeCount(): Int {
            return 1
        }

        override fun hasStableIds(): Boolean {
            return true
        }

        override fun onCreate() {
            val widgetBookData: WidgetBookData = WidgetBookData.instance()
            val sparseArray = widgetBookData.widgetItems
            var list: MutableList<ChildItem?>? = null
            val index = if (sparseArray != null && sparseArray.size() != 0) widgetId else 0
            if (sparseArray != null && sparseArray.size() != 0 && index != 0) {
                try {
                    list = sparseArray[index]
                } catch (e: Exception) {
                    AppLog.skipped("WidgetBookServiceBody.onCreate", e)
                }
            }
            items = list
        }

        override fun onDataSetChanged() {
            val widgetBookData: WidgetBookData = WidgetBookData.instance()
            val sparseArray = widgetBookData.widgetItems
            var list: MutableList<ChildItem?>? = null
            val index = if (sparseArray != null && sparseArray.size() != 0) widgetId else 0
            if (sparseArray != null && sparseArray.size() != 0 && index != 0) {
                try {
                    list = sparseArray[index]
                } catch (e: Exception) {
                    AppLog.skipped("WidgetBookServiceBody.onDataSetChanged", e)
                }
            }
            items = list
        }

        override fun onDestroy() {
            context = null
            items = null
        }
    }

    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory? {
        return RemoteFactory(getApplicationContext(), intent)
    }
}
