package ch.opumlabs.opumbrowser.watch

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.lists.PageWatchActivity
import ch.opumlabs.opumbrowser.web.WorkspaceSwitch

/** "This page changed" notifications of the page watcher, one per page, grouped. */
object PageWatchNotify {
    private const val CHANNEL = "PageWatch"
    private const val GROUP = "ch.opumlabs.opumbrowser.PAGE_WATCH"
    private const val ID_BASE = 0x50000000
    private const val SUMMARY_ID = ID_BASE - 1

    private fun id(item: Long): Int = ID_BASE + (item % 0x0FFFFFFF).toInt()

    fun changed(context: Context, item: PageWatchItem, summary: String) {
        try {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, context.getString(R.string.page_watch_channel), NotificationManager.IMPORTANCE_DEFAULT)
            )
            val open = PendingIntent.getActivity(
                context, id(item.id),
                Intent(context, PageWatchOpen::class.java).putExtra(PageWatchOpen.EXTRA_ID, item.id).putExtra("EXTRA_PATH", item.url)
                    .putExtra(WorkspaceSwitch.EXTRA_SPACE, item.secret.toIntOrNull() ?: -1),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            // "What changed": the list with this page's changes open
            val show = PendingIntent.getActivity(
                context, id(item.id) xor 0x0F000000,
                Intent(context, PageWatchActivity::class.java).putExtra(PageWatchActivity.EXTRA_SHOW, item.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val text = summary.ifBlank { context.getString(R.string.page_watch_changed) }
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.outline_page_watch_black_24)
                .setContentTitle(item.title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setSubText(PageWatchText.site(item.url))
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .setGroup(GROUP)
                .setAutoCancel(true)
                .setContentIntent(open)
                .addAction(0, context.getString(R.string.page_watch_what_changed), show)
                .build()
            manager.notify(id(item.id), notification)
            // several changed pages fold into one group
            val summaryNote = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(R.drawable.outline_page_watch_black_24)
                .setContentTitle(context.getString(R.string.page_watch_list))
                .setGroup(GROUP)
                .setGroupSummary(true)
                .setAutoCancel(true)
                .build()
            manager.notify(SUMMARY_ID, summaryNote)
        } catch (e: Exception) {
            AppLog.skipped("PageWatchNotify.changed", e)
        }
    }

    /** The page's notification goes once its change was looked at in the app. */
    fun cancel(context: Context, item: Long) {
        try {
            context.getSystemService(NotificationManager::class.java)?.cancel(id(item))
        } catch (e: Exception) {
            AppLog.skipped("PageWatchNotify.cancel", e)
        }
    }
}
