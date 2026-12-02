package ch.opumlabs.opumbrowser.widget

import ch.opumlabs.opumbrowser.main.Background
import ch.opumlabs.opumbrowser.main.AppActions
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.RemoteViews
import ch.opumlabs.opumbrowser.R

open class WidgetSearchProviderBody : AppWidgetProvider() {
    var darkTheme: Boolean = false
    var updateContext: Context? = null
    var widgetManager: AppWidgetManager? = null
    var widgetIds: IntArray? = null
    var widgetIndex: Int = 0
    var receiveContext: Context? = null

    private fun updateAllTask(): Runnable {
        return Runnable {
            val widgetSearchProviderBody = this
            val context = widgetSearchProviderBody.receiveContext
            widgetSearchProviderBody.receiveContext = null
            if (context == null) return@Runnable
            val appWidgetManager = AppWidgetManager.getInstance(context) ?: return@Runnable
            widgetSearchProviderBody.updateAll(
                context,
                appWidgetManager,
                appWidgetManager.getAppWidgetIds(
                    ComponentName(
                        context,
                        (if (widgetSearchProviderBody.darkTheme) WidgetSearchProviderDark::class.java else WidgetSearchProviderLight::class.java) as Class<*>
                    )
                )
            )
        }
    }

    private fun updateNextTask(): Runnable {
        return Runnable {
            updateNext()
        }
    }

    private fun updateNextStep(): Runnable {
        return Runnable {
            updateNext()
        }
    }

    fun updateAll(context: Context?, appWidgetManager: AppWidgetManager?, widgetIds: IntArray?) {
        if (context == null || widgetIds == null || widgetIds.isEmpty()) {
            updateContext = null
            widgetManager = null
            this.widgetIds = null
        } else {
            updateContext = context
            widgetManager = appWidgetManager
            this.widgetIds = widgetIds
            widgetIndex = 0
            Background.run(context, updateNextTask())
        }
    }

    fun updateNext() {
        try {
            val widgetIndex = this.widgetIndex
            val ids = widgetIds
            val widgetId = if (widgetIndex < 0 || ids == null || widgetIndex >= ids.size) -1234 else ids[widgetIndex]
            if (widgetId == -1234) {
                updateContext = null
                widgetManager = null
                widgetIds = null
                return
            }
            updateWidget(updateContext ?: return, widgetManager, widgetId)
            val newWidgetIndex = this.widgetIndex + 1
            this.widgetIndex = newWidgetIndex
            val nextIds = widgetIds
            if ((if (newWidgetIndex < 0 || nextIds == null || newWidgetIndex >= nextIds.size) -1234 else nextIds[newWidgetIndex]) != -1234) {
                Background.run(updateContext, updateNextStep())
                return
            }
            updateContext = null
            widgetManager = null
            widgetIds = null
        } catch (_: Exception) {
            updateContext = null
            widgetManager = null
            widgetIds = null
        }
    }

    fun updateWidget(context: Context, appWidgetManager: AppWidgetManager?, widgetId: Int) {
        if (appWidgetManager == null) {
            return
        }
        val intent = Intent(context, WidgetSearchActivity::class.java)
        intent.putExtra("EXTRA_VOICE", false)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.data = Uri.parse(intent.toUri(Intent.URI_INTENT_SCHEME))
        val activity = PendingIntent.getActivity(context, 8, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val voiceIntent = Intent(context, WidgetSearchActivity::class.java)
        voiceIntent.putExtra("EXTRA_VOICE", true)
        voiceIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        voiceIntent.data = Uri.parse(voiceIntent.toUri(Intent.URI_INTENT_SCHEME))
        val voicePending = PendingIntent.getActivity(context, 9, voiceIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val remoteViews = RemoteViews(
            context.packageName,
            if (darkTheme) R.layout.widget_search_layout_dark else R.layout.widget_search_layout_light
        )
        remoteViews.setOnClickPendingIntent(R.id.back_view, activity)
        remoteViews.setOnClickPendingIntent(R.id.icon_view, voicePending)
        appWidgetManager.updateAppWidget(widgetId, remoteViews)
    }

    override fun onReceive(context: Context?, intent: Intent) {
        super.onReceive(context, intent)
        val action = intent.action
        if (action == AppActions.SRCHGET_UPDATE) {
            receiveContext = context
            Background.run(context, updateAllTask())
        }
    }

    override fun onUpdate(context: Context?, appWidgetManager: AppWidgetManager?, appWidgetIds: IntArray?) {
        updateAll(context, appWidgetManager, appWidgetIds)
    }

    companion object {
    }
}
