package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.ownerScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.dialog.ResultListener
import ch.opumlabs.opumbrowser.db.book.DbBookScript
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
import ch.opumlabs.opumbrowser.db.book.DbBookLocale.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPdf.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.saveScript
import ch.opumlabs.opumbrowser.db.book.DbBookUser.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbRecentLang.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.script.Script.Companion.parse
import ch.opumlabs.opumbrowser.script.UnicodeReader
import ch.opumlabs.opumbrowser.R
import java.io.InputStream
import java.util.Locale

class MainScriptSvc(var context: Context?, setDeskListener: ResultListener?) {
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
    var scriptLang: String? = null
    var scriptLocale: String? = null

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
                            DbBookScript.get(context).writableDatabase,
                            "DbBookScript_table",
                            arrayOf<String?>("_downurl", "_name"),
                            "_enabled=?",
                            arrayOf<String?>("1"),
                            null
                        )
                        if (cursor != null) {
                            try {
                                if (cursor.moveToFirst()) {
                                    val columnIndex = cursor.getColumnIndex("_downurl")
                                    val nameCol = cursor.getColumnIndex("_name")
                                    do {
                                        val path = cursor.getString(columnIndex)
                                        if (!path.isNullOrEmpty()) {
                                            val childItem = ChildItem()
                                            childItem.path = path
                                            childItem.name = cursor.getString(nameCol)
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
                                AppLog.skipped("MainScriptSvc.showNotificationTask", e)
                            }
                        }
                    } catch (_: Exception) {
                        cursor = null
                    }
                    cursor?.close()
                    if (this.context != null) {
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
                intentFilter.addAction(AppActions.SCRIPT_CANCEL)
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
            notifications?.cancel(2147483637)
        }
    }

    /** The update of the item at [index] of [allItems] (background part: [run]). */
    private class ItemUpdate(private val svc: MainScriptSvc, allItems: ArrayList<ChildItem?>?, index: Int) {
        val childItem: ChildItem? = allItems?.getOrNull(index)
        val index: Int = index
        val total: Int = if (childItem == null) 0 else allItems?.size ?: 0
        val source: String? = childItem?.path
        val namespace: String? = childItem?.name

        fun run() {
            if (childItem == null) {
                return
            }
            svc.notiBuilder?.let { builder ->
                val done = index + 1
                val total = this.total
                if (done < total) {
                    val now = System.currentTimeMillis()
                    if (now - svc.lastNotiTime >= 1000) {
                        svc.lastNotiTime = now
                        try {
                            val ctx = svc.context
                            val manager: NotificationManager? =
                                if (ctx == null) null else MainApp.notifications(ctx)
                            if (manager != null && ctx != null) {
                                builder.setContentTitle(namespace)
                                builder.setContentText(
                                    done.toString() + " / " + total)
                                builder.setProgress(total, done, false)
                                if (!svc.notiShown) {
                                    svc.notiShown = true
                                    val intent =
                                        Intent(AppActions.SCRIPT_CANCEL)
                                    intent.setPackage(ctx.packageName)
                                    val cancel =
                                        PendingIntent.getBroadcast(svc.context, 12, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                                    builder.addAction(
                                        NotificationCompat.Action(
                                            R.drawable.outline_close_black_24,
                                            ctx.getString(R.string.cancel), cancel
                                        )
                                    )
                                }
                                manager.notify(2147483637, builder.build())
                            }
                        } catch (e: Exception) {
                            AppLog.skipped("MainScriptSvc.ItemUpdate", e)
                        }
                    }
                }
            }
            val source = this.source ?: return
            if (source.startsWith("userscript://")) {
                svc.changed = true
                return
            }
            val context = svc.context
            var sourceText: String? = null
            if (URLUtil.isNetworkUrl(source)) {
                val conn = if (context == null) null else AppIntents.openBrowserConnection(context, source)
                if (conn != null) {
                    var `in`: InputStream? = null
                    var reader: UnicodeReader? = null
                    try {
                        conn.doInput = true
                        conn.connect()
                        `in` = conn.inputStream
                        reader = UnicodeReader(`in`, conn.contentEncoding)
                        val chars = CharArray(4096)
                        var sb: StringBuilder? = null
                        while (true) {
                            val read = reader.reader.read(chars, 0, 4096)
                            if (read == -1) break
                            if (read > 0) {
                                if (sb == null) {
                                    sb = StringBuilder()
                                }
                                sb.append(chars, 0, read)
                            }
                        }
                        sourceText = if (sb == null) null else sb.toString()
                    } catch (_: Exception) {
                        sourceText = null
                    }
                    try {
                        reader?.close()
                    } catch (_: Exception) {
                    }
                    try {
                        if (`in` != null) {
                            `in`.close()
                        }
                    } catch (e: Exception) {
                        AppLog.skipped("MainScriptSvc.ItemUpdate", e)
                    }
                    conn.disconnect()
                }
            } else {
                try {
                    sourceText = if (source.isNullOrEmpty()) null else FileNames.readTextFile(
                        context,
                        StreamUtil.openUriInput(context, source),
                        false
                    )
                } catch (_: Exception) {
                    sourceText = null
                }
            }
            if (sourceText.isNullOrEmpty()) {
                return
            }
            if (svc.scriptLang.isNullOrEmpty()) {
                val locale: Locale = MainApp.currentLocale()
                var language = locale.language
                if (!language.isNullOrEmpty()) {
                    language = language.lowercase()
                    val country = locale.country
                    svc.scriptLang = language
                    svc.scriptLocale =
                        if (country.isNullOrEmpty()) null else language + "-" + country.lowercase()
                }
            }
            val script = parse(context, this.source, namespace, sourceText, svc.scriptLang, svc.scriptLocale, false) ?: return
            if (DbBookScript.saveScript(context, script, childItem, svc.scriptLang, svc.scriptLocale) == null) {
                return
            }
            svc.changed = true
        }
    }

    inner class EventReceiver : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent != null) {
                val action = intent.action
                if (action == AppActions.SCRIPT_CANCEL) {
                    val mainScriptSvc = this@MainScriptSvc
                    if (mainScriptSvc.stopped) {
                        return
                    }
                    mainScriptSvc.stopped = true
                    mainScriptSvc.updateJob?.cancel()
                    MainUtil.showToast(mainScriptSvc.context, R.string.cancelled)
                    mainScriptSvc.finish()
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
                offMain(context, "MainScriptSvc.update") { update.run() }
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
        scriptLang = null
        scriptLocale = null
    }

    fun showNotification() {
        if (notiBuilder != null) return
        val context = this.context ?: return
        try {
            MainApp.notifications(context)?.let { notifications ->
                notiShown = false
                val builder = NotificationCompat.Builder(context, "UserScript")
                builder.setSmallIcon(R.drawable.outline_extension_dark_24)
                builder.setContentTitle(
                    context.getString(R.string.user_script_title) + " " + context.getString(
                        R.string.update
                    )
                )
                builder.priority = NotificationCompat.PRIORITY_HIGH
                builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
                builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_SCRIPT")
                notiBuilder = builder
                val notification = builder.build()
                notification.flags = (notification.flags or 32) and (-17)
                notifications.createNotificationChannel(
                    NotificationChannel(
                        "UserScript", context.getString(
                            R.string.ads_block
                        ), NotificationManager.IMPORTANCE_LOW
                    )
                )
                notifications.notify(2147483637, notification)
                lastNotiTime = System.currentTimeMillis()
            }
        } catch (e: Exception) {
            AppLog.skipped("MainScriptSvc.showNotification", e)
        }
    }
}
