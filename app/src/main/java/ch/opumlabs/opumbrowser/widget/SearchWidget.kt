package ch.opumlabs.opumbrowser.widget

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.SizeF
import android.view.View
import android.widget.RemoteViews
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppActions
import ch.opumlabs.opumbrowser.web.TryIt
import ch.opumlabs.opumbrowser.web.WebShortTab

/** The search widget: a search field with the microphone, and with room also an incognito tab and the QR scanner. */
internal object SearchWidget {
    /** From this width on all buttons fit beside the hint text. */
    private const val WIDE_DP = 300f

    fun views(context: Context): RemoteViews = RemoteViews(
        mapOf(SizeF(110f, 40f) to layout(context, wide = false), SizeF(WIDE_DP, 40f) to layout(context, wide = true)),
    )

    private fun layout(context: Context, wide: Boolean) = RemoteViews(context.packageName, R.layout.widget_search).apply {
        setOnClickPendingIntent(R.id.search_field, search(context, voice = false))
        setOnClickPendingIntent(R.id.voice_button, search(context, voice = true))
        val extra = if (wide) View.VISIBLE else View.GONE
        setViewVisibility(R.id.private_button, extra)
        setViewVisibility(R.id.qr_button, extra)
        setOnClickPendingIntent(R.id.private_button, privateTab(context))
        setOnClickPendingIntent(R.id.qr_button, WidgetOpenActivity.pending(context, TryIt.QR_SCAN))
    }

    private fun search(context: Context, voice: Boolean) = activity(
        context, Intent(context, WidgetSearchActivity::class.java).putExtra("EXTRA_VOICE", voice).setData(Uri.parse("widget:search/$voice")),
    )

    private fun privateTab(context: Context) =
        activity(context, Intent(context, WebShortTab::class.java).setAction(AppActions.TAB_SECRET))

    private fun activity(context: Context, intent: Intent): PendingIntent = PendingIntent.getActivity(
        context, 0, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
