package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.main.MainDownSvc.ImageItem
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownImageListener
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import androidx.core.app.NotificationCompat
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.down.DownSaveImage.saveImageAt
import java.io.File

/**
 * Joining saved images into one file in the download service: the queue of images, the counts for the notice and toast, and the lock that guards them. Held by [MainDownSvc.merge].
 */
class DownMerge(private val svc: MainDownSvc) {
    var mergeTotal: Int = 0
    var mergeDone: Int = 0
    var mergeFail: Int = 0
    var mergeDoneBase: Int = 0
    var mergeFailBase: Int = 0
    var mergeNotiTime: Long = 0
    var mergeToastTime: Long = 0
    var mergeNoti: NotificationCompat.Builder? = null
    var merging: Boolean = false
    var mergeQueue: ArrayList<ImageItem?>? = null
    var mergeDir: String? = null
    /** Guards the image merge state (merging, mergeQueue, mergeTotal). */
    val mergeLock: Any = Any()

    internal inner class CancelMergeStep : DownImageListener {
        override fun uiHandler(): Handler? {
            return svc.uiHandler
        }

        override fun onImagesSaved(imageItems: ArrayList<ImageItem?>?, isOk: Boolean) {
            if (imageItems == null) return
            val size = imageItems.size
            var finished = 0
            var failed = 0
            for (imageItem in imageItems) {
                if (!merging) {
                    return
                }
                if (imageItem != null) {
                    val state = imageItem.state
                    if (state == 3) {
                        finished++
                        continue
                    } else if (state != 4) {
                        continue
                    }
                }
                finished++
                failed++
            }
            mergeDone = mergeDoneBase + finished
            mergeFail = mergeFailBase + failed
            val total = imageItems.size
            if (finished >= total) {
                synchronized(mergeLock) {
                    if (merging) {
                        val mergeQueue = this@DownMerge.mergeQueue
                        if (mergeQueue.isNullOrEmpty()) {
                            cancelMerge()
                        } else {
                            val mergeQueueNow = this@DownMerge.mergeQueue
                            this@DownMerge.mergeQueue = null
                            startMerge(mergeQueueNow, isOk)
                        }
                        return
                    }
                    return
                }
            }
            val doneNow = if (merging) mergeDone else 0
            var index = mergeTotal
            val builder = mergeNoti
            if (merging && doneNow < index && builder != null && svc.appCtx != null) {
                if (index < 0) {
                    mergeTotal = 0
                    index = 0
                }
                if (doneNow > index) {
                    mergeDone = index
                }
                if (mergeFail > index) {
                    mergeFail = index
                }
                val now = System.currentTimeMillis()
                if (now - mergeNotiTime >= 500) {
                    mergeNotiTime = now
                    val sb = StringBuilder()
                    sb.append(svc.getString(AppR.string.success))
                    sb.append(" (")
                    sb.append(mergeDone - mergeFail)
                    sb.append(")  ")
                    sb.append(svc.getString(AppR.string.fail))
                    sb.append(" (")
                    sb.append(mergeFail)
                    sb.append(")")
                    builder.setProgress(mergeTotal, mergeDone, false)
                    builder.setContentTitle(
                        mergeDone.toString() + " / " + mergeTotal + " - " + svc.getString(
                            AppR.string.down_image
                        )
                    )
                    builder.setContentText(sb.toString())
                    val notification = builder.build()
                    MainDownSvc.setNotiFlags(notification, 1)
                    val notifications: NotificationManager? =
                        MainApp.notifications(svc.appCtx)
                    notifications?.notify(2147483644, notification)
                }
            }
            val now = System.currentTimeMillis()
            if (now - mergeToastTime > 2000) {
                mergeToastTime = now
                svc.notifyBusy(true)
            }
        }

        override val isRunning: Boolean
            get() = this@DownMerge.merging
    }

    internal fun saveImageAtTask(items: ArrayList<ImageItem?>, tmpPath: String?, count: Int, step: Int, offset: Int, isOk: Boolean, downImageListener: DownImageListener) {
        val context = svc.appCtx
        val sessionId = SecretSettings.secretDown.value
        val size = items.size
        for (index in 0..<count) {
            val cancelStep = downImageListener as CancelMergeStep?
            val imageIndex = if (!merging) 0 else ((step * index) + offset)
            if (!merging || imageIndex >= size) {
                return
            }
            try {
                saveImageAt(context, items, tmpPath, imageIndex, isOk, sessionId, 0, 0, downImageListener)
            } catch (_: OutOfMemoryError) {
                val imageItem = items[imageIndex]
                if (imageItem == null) {
                    return
                }
                imageItem.state = 4
                cancelStep?.onImagesSaved(items, isOk)
            }
        }
    }

    fun startMerge(imageItems: ArrayList<ImageItem?>?, isOk: Boolean) {
        if (imageItems.isNullOrEmpty() || svc.appCtx == null || svc.uiHandler == null) {
            return
        }
        var mergeDir = this.mergeDir
        if (mergeDir.isNullOrEmpty()) {
            mergeDir = FileNames.newCacheFilePath(svc.appCtx)
            if (mergeDir.isNullOrEmpty() || !File(mergeDir).mkdir()) {
                return
            } else {
                this.mergeDir = mergeDir
            }
        }
        val path = mergeDir
        merging = true
        val mergeDone = this.mergeDone
        mergeDoneBase = mergeDone
        mergeFailBase = mergeFail
        mergeToastTime = 0L
        val context: Context? = if (mergeDone == 0) svc.appCtx else null
        val notifications: NotificationManager? = if (mergeDone == 0 && context != null) MainApp.notifications(context) else null
        if (mergeDone == 0 && context != null && notifications != null) {
            if (mergeNoti != null) {
                notifications.cancel(2147483644)
            }
            var mergeTotal = this.mergeTotal
            if (mergeTotal < 0) {
                this.mergeTotal = 0
                mergeTotal = 0
            }
            if (this.mergeDone > mergeTotal) {
                this.mergeDone = mergeTotal
            }
            if (mergeFail > mergeTotal) {
                mergeFail = mergeTotal
            }
            val intent = Intent(svc.appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            val activity = PendingIntent.getActivity(svc.appCtx, MainDownSvc.nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val cancelIntent = Intent(AppActions.IMAGE_CANCEL)
            cancelIntent.setPackage(svc.getPackageName())
            val action = NotificationCompat.Action(
                AppR.drawable.outline_close_black_24,
                svc.getString(AppR.string.cancel),
                PendingIntent.getBroadcast(svc.appCtx, MainDownSvc.nextNotiId(), cancelIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            val sb = StringBuilder()
            sb.append(svc.getString(AppR.string.success))
            sb.append(" (")
            sb.append(this.mergeDone - mergeFail)
            sb.append(")  ")
            sb.append(svc.getString(AppR.string.fail))
            sb.append(" (")
            sb.append(mergeFail)
            sb.append(")")
            val builder = NotificationCompat.Builder(svc, "Download")
            builder.setSmallIcon(AppR.drawable.ic_download)
            builder.setContentTitle(
                this.mergeDone.toString() + " / " + this.mergeTotal + " - " + svc.getString(
                    AppR.string.down_image
                )
            )
            builder.setContentText(sb.toString())
            builder.setProgress(this.mergeTotal, this.mergeDone, false)
            builder.setContentIntent(activity)
            builder.priority = NotificationCompat.PRIORITY_HIGH
            builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
            builder.addAction(action)
            mergeNoti = builder
            val notification = builder.build()
            MainDownSvc.setNotiFlags(notification, 1)
            notifications.createNotificationChannel(
                NotificationChannel(
                    "Download", svc.getString(
                        AppR.string.download
                    ), NotificationManager.IMPORTANCE_LOW
                )
            )
            notifications.notify(2147483644, notification)
            mergeNotiTime = System.currentTimeMillis()
        }
        val size = imageItems.size
        val batch = if (10 > size) size else 10
        var perBatch = size / batch
        if (size % batch != 0) {
            perBatch++
        }
        val start = perBatch
        val cancelMergeStep: CancelMergeStep = CancelMergeStep()
        var index = 0
        while (index < batch && merging) {
            val batchIndex = index
            svc.runInBackground { saveImageAtTask(imageItems, path, start, batch, batchIndex, isOk, cancelMergeStep) }
            index++
        }
    }

    fun cancelMerge() {
        merging = false
        mergeQueue = null
        val mergeDir = this.mergeDir
        this.mergeDir = null
        MainUtil.noOp(mergeDir)
        if (svc.appCtx == null || mergeNoti == null) {
            return
        }
        mergeNoti = null
        var mergeTotal = this.mergeTotal
        if (mergeTotal < 0) {
            this.mergeTotal = 0
            mergeTotal = 0
        }
        if (mergeDone > mergeTotal) {
            mergeDone = mergeTotal
        }
        if (mergeFail > mergeTotal) {
            mergeFail = mergeTotal
        }
        val intent = Intent(svc.appCtx, ch.opumlabs.opumbrowser.ui.lists.DownloadListActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = PendingIntent.getActivity(svc.appCtx, MainDownSvc.nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        this.mergeTotal = 0
        mergeDone = 0
        mergeFail = 0
        mergeDoneBase = 0
        mergeFailBase = 0
        val builder = NotificationCompat.Builder(svc, "Download")
        builder.setSmallIcon(AppR.drawable.outline_download_done_white_24)
        builder.setContentTitle(svc.getString(AppR.string.down_image))
        builder.setContentText(
            svc.getString(AppR.string.success) + " (" + (mergeDone - mergeFail) + ")  " + svc.getString(
                AppR.string.fail
            ) + " (" + mergeFail + ")"
        )
        builder.setProgress(0, 0, false)
        builder.setContentIntent(activity)
        builder.priority = NotificationCompat.PRIORITY_HIGH
        builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
        val notification = builder.build()
        MainDownSvc.setNotiFlags(notification, 0)
        val notifications: NotificationManager? = MainApp.notifications(svc.appCtx)
        notifications?.notify(2147483644, notification)
        svc.notifyBusy(true)
        svc.stopIfIdle(false)
    }
}
