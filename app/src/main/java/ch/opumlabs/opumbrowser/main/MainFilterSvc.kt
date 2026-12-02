package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.MainUtil.LoopCancelListener
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import java.util.ArrayList
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.Cursor
import android.os.Handler
import android.os.Looper
import android.webkit.URLUtil
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import ch.opumlabs.opumbrowser.db.DbUtil
import ch.opumlabs.opumbrowser.db.book.DbBookAlbum.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookCmp.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.addPathItem
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.R

class MainFilterSvc(var context: Context?, setDeskListener: ResultListener?) {
    var deskListener: ResultListener?
    var mainHandler: Handler?
    private var updateJob: Job? = null
    private val scope = ownerScope()
    var stopped: Boolean = false
    var changed: Boolean = false
    var notiBuilder: NotificationCompat.Builder? = null
    var lastNotiTime: Long = 0
    var notiShown: Boolean = false
    var stopReceiver: EventReceiver? = null
    var filterDown: MainFilterDown? = null

    private fun showListTask(): Runnable {
        fun showNotificationTask(): Runnable {
            return Runnable {
                var cursor: Cursor?
                showNotification()
                val context = this.context
                if (context != null) {
                    var childItems: ArrayList<ChildItem?>? = null
                    try {
                        cursor = DbUtil.query(
                            DbBookFilter.get(context).writableDatabase,
                            "DbBookFilter_table",
                            arrayOf<String?>("_path", "_title"),
                            "_use=?",
                            arrayOf<String?>("1"),
                            null
                        )
                        if (cursor != null) {
                            try {
                                if (cursor.moveToFirst()) {
                                    val columnIndex = cursor.getColumnIndex("_path")
                                    val titleCol = cursor.getColumnIndex("_title")
                                    do {
                                        val path = cursor.getString(columnIndex)
                                        if (!path.isNullOrEmpty()) {
                                            val childItem = ChildItem()
                                            childItem.path = path
                                            childItem.name = cursor.getString(titleCol)
                                            if (childItems == null) {
                                                childItems = ArrayList<ChildItem?>()
                                            }
                                            childItems.add(childItem)
                                        }
                                        if (stopped) {
                                            break
                                        }
                                    } while (cursor.moveToNext())
                                }
                            } catch (e: Exception) {
                                AppLog.skipped("MainFilterSvc.showNotificationTask", e)
                            }
                        }
                    } catch (_: Exception) {
                        cursor = null
                    }
                    cursor?.close()
                    if (this.context != null) {
                        filterDown = MainFilterDown(FilterDownCancel())
                        updateNext(0, childItems)
                    }
                }
            }
        }
        return Runnable {
            val ctx = this.context
            if (ctx != null && stopReceiver == null) {
                stopReceiver = EventReceiver()
                val intentFilter = IntentFilter()
                intentFilter.addAction(AppActions.FILTER_CANCEL)
                ContextCompat.registerReceiver(ctx, stopReceiver, intentFilter, ContextCompat.RECEIVER_NOT_EXPORTED)
            }
            Background.run(this.context, showNotificationTask())
        }
    }

    private fun changedTask(): Runnable {
        return Runnable {
            val setDeskListener: ResultListener? = deskListener
            deskListener = null
            if (setDeskListener == null) {
                return@Runnable
            }
            setDeskListener.onChanged(changed && !stopped)
        }
    }

    private fun notificationsTask(context: Context?): Runnable {
        return Runnable {
            val notifications: NotificationManager? = MainApp.notifications(context)
            notifications?.cancel(2147483639)
        }
    }

    internal inner class FilterDownCancel : LoopCancelListener {
        override val isCancelled: Boolean
            get() {
                val mainFilterSvc = this@MainFilterSvc
                return mainFilterSvc.context == null || mainFilterSvc.stopped || mainFilterSvc.updateJob?.isCancelled == true
            }
    }

    /** The update of the item at [index] of [allItems] (background part: [run]). */
    private class ItemUpdate(private val mainFilterSvc: MainFilterSvc, allItems: ArrayList<ChildItem?>?, index: Int) {
        private val childItem: ChildItem? = allItems?.getOrNull(index)
        val index: Int = index
        val total: Int = if (childItem == null) 0 else allItems?.size ?: 0
        val path: String? = childItem?.path
        val name: String? = childItem?.name

        fun run() {
            var downloaded: Boolean
            var progressValue: Int
            val builder = mainFilterSvc.notiBuilder
            val indexNow = this.index
            val name = this.name
            val index = if (builder != null) (indexNow + 1) else 0
            progressValue = total
            if (builder != null && index < progressValue) {
                try {
                    val now = System.currentTimeMillis()
                    if (now - mainFilterSvc.lastNotiTime >= 1000) {
                        mainFilterSvc.lastNotiTime = now
                        val context = mainFilterSvc.context
                        val notifications: NotificationManager? = if (context != null) MainApp.notifications(context) else null
                        if (context != null && notifications != null) {
                            builder.setContentTitle(name)
                            builder.setContentText(index.toString() + " / " + progressValue)
                            builder.setProgress(progressValue, index, false)
                            if (!mainFilterSvc.notiShown) {
                                mainFilterSvc.notiShown = true
                                val intent =
                                    Intent(AppActions.FILTER_CANCEL)
                                intent.setPackage(context.packageName)
                                builder.addAction(
                                    NotificationCompat.Action(
                                        R.drawable.outline_close_black_24,
                                        context.getString(
                                            R.string.cancel
                                        ),
                                        PendingIntent.getBroadcast(
                                            mainFilterSvc.context,
                                            11,
                                            intent,
                                            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
                                        )
                                    )
                                )
                            }
                            notifications.notify(2147483639, builder.build())
                        }
                    }
                } catch (e: Exception) {
                    AppLog.skipped("MainFilterSvc.ItemUpdate", e)
                }
            }
            val path = this.path
            if (URLUtil.isNetworkUrl(path)) {
                val context = mainFilterSvc.context
                val mainFilterDown = mainFilterSvc.filterDown
                if (mainFilterDown == null) {
                    downloaded = false
                } else {
                    val repoUrl = UrlSites.githubRawToRepo(path)
                    downloaded = if (!repoUrl.isNullOrEmpty()) mainFilterDown.download(
                        context,
                        repoUrl,
                        path
                    ) else false
                    if (!downloaded) {
                        downloaded = mainFilterDown.download(context, path, path)
                    }
                }
            } else {
                downloaded = true
            }
            if (downloaded) {
                DbBookFilter.addPathItem(mainFilterSvc.context, path, name)
                mainFilterSvc.changed = true
            }
        }
    }

    inner class EventReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) {
                val action = intent.action
                if (action == AppActions.FILTER_CANCEL) {
                    val mainFilterSvc = this@MainFilterSvc
                    if (mainFilterSvc.stopped) {
                        return
                    }
                    mainFilterSvc.stopped = true
                    mainFilterSvc.updateJob?.cancel()
                    MainUtil.showToast(mainFilterSvc.context, R.string.cancelled)
                    mainFilterSvc.finish()
                }
            }
        }
    }

    init {
        this.deskListener = setDeskListener
        val handler = Handler(Looper.getMainLooper())
        this.mainHandler = handler
        handler.post(showListTask())
    }

    fun updateNext(index: Int, items: ArrayList<ChildItem?>?) {
        if (context == null) {
            return
        }
        if (stopped || items == null || index >= items.size) {
            finish()
            return
        }
        updateJob?.cancel()
        val update = ItemUpdate(this, items, index)
        updateJob = scope.launch {
            try {
                offMain(context, "MainFilterSvc.update") { update.run() }
            } catch (e: CancellationException) {
                // the Cancel action already said so; a failure ends the update the same way
                if (!stopped) {
                    MainUtil.showToast(context, R.string.cancelled)
                    finish()
                }
                throw e
            }
            if (stopped) {
                MainUtil.showToast(context, R.string.cancelled)
                finish()
            } else {
                mainHandler?.post { updateNext(index + 1, items) }
            }
        }
    }

    fun finish() {
        if (deskListener == null) return
        val handler = mainHandler ?: return
        handler.post(changedTask())
    }

    fun release() {
        val context = this.context ?: return
        stopReceiver?.let { eventReceiver ->
            context.unregisterReceiver(eventReceiver)
            stopReceiver = null
        }
        updateJob?.cancel()
        notiBuilder = null
        this.context?.let { contextNow ->
            Background.run(contextNow, notificationsTask(contextNow))
        }
        this.context = null
        deskListener = null
        WebData.clearHandler(mainHandler)
        mainHandler = null
        filterDown = null
    }

    fun showNotification() {
        if (notiBuilder != null) return
        val context = this.context ?: return
        try {
            MainApp.notifications(context)?.let { notifications ->
                notiShown = false
                val builder = NotificationCompat.Builder(context, "AdBlockFilter")
                builder.setSmallIcon(R.drawable.outline_verified_user_white_24)
                builder.setContentTitle(
                    context.getString(R.string.ads_filter) + " " + context.getString(
                        R.string.update
                    )
                )
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_FILTER")
                notiBuilder = builder
                val notification = builder.build()
                notification.flags = (notification.flags or 32) and (-17)
                notifications.createNotificationChannel(
                    NotificationChannel(
                        "AdBlockFilter", context.getString(
                            R.string.ads_block
                        ), NotificationManager.IMPORTANCE_LOW
                    )
                )
                notifications.notify(2147483639, notification)
                lastNotiTime = System.currentTimeMillis()
            }
        } catch (e: Exception) {
            AppLog.skipped("MainFilterSvc.showNotification", e)
        }
    }
}
