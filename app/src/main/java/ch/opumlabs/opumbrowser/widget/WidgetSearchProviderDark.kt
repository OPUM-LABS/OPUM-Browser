package ch.opumlabs.opumbrowser.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.os.Bundle

class WidgetSearchProviderDark : WidgetSearchProviderBody() {
    override fun onAppWidgetOptionsChanged(
        context: Context?,
        appWidgetManager: AppWidgetManager?,
        appWidgetId: Int,
        newOptions: Bundle?
    ) {
        darkTheme = true
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
    }

    override fun onDeleted(context: Context?, appWidgetIds: IntArray?) {
        darkTheme = true
        super.onDeleted(context, appWidgetIds)
    }

    override fun onDisabled(context: Context?) {
        darkTheme = true
        super.onDisabled(context)
    }

    override fun onEnabled(context: Context?) {
        darkTheme = true
        super.onEnabled(context)
    }

    override fun onReceive(context: Context?, intent: Intent) {
        darkTheme = true
        super.onReceive(context, intent)
    }

    override fun onRestored(context: Context?, oldWidgetIds: IntArray?, newWidgetIds: IntArray?) {
        darkTheme = true
        super.onRestored(context, oldWidgetIds, newWidgetIds)
    }

    override fun onUpdate(context: Context?, appWidgetManager: AppWidgetManager?, appWidgetIds: IntArray?) {
        darkTheme = true
        updateAll(context, appWidgetManager, appWidgetIds)
    }
}
