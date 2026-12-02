package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.pref.store.TtsSettings
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.widget.RemoteViews
import androidx.core.app.NotificationCompat
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefMain.Companion.get
import ch.opumlabs.opumbrowser.pref.PrefSet.putBoolNow
import ch.opumlabs.opumbrowser.R
import kotlin.Boolean
import kotlin.Exception
import kotlin.Int
import kotlin.String
import kotlin.plus
import kotlin.times
import ch.opumlabs.opumbrowser.main.AppIntents.browserIntent
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.ScreenUtil.isRtl

// Notification tasks: the secret-mode, history and zone notifications and their cancelling.

internal class ShowSecretNotiTask(val context: Context) : Runnable {
    // Tapping the notification, like its button, sends ACTION_SECRET_EXIT to the browser's own receiver, which only
    // switches secret mode off (no activity is started from it), so the broadcast content intent is intended.
    @android.annotation.SuppressLint("LaunchActivityFromNotification")
    override fun run() {
        val context = this.context
        val notifications: NotificationManager = MainApp.notifications(context) ?: return
        val intent = Intent(AppActions.SECRET_EXIT)
        intent.setPackage(context.packageName)
        val broadcast = PendingIntent.getBroadcast(context, 5, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val action = NotificationCompat.Action(
            R.drawable.outline_close_black_24, context.getString(
                R.string.secret_exit
            ), broadcast
        )
        val builder = NotificationCompat.Builder(context, "SecretMode")
        builder.setSmallIcon(R.drawable.outline_secret_mode_white_24)
        builder.setContentTitle(context.getString(R.string.secret_exit))
        builder.setContentIntent(broadcast)
        builder.priority = NotificationCompat.PRIORITY_HIGH
        builder.setVisibility(NotificationCompat.VISIBILITY_SECRET)
        builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_SECRET")
        builder.addAction(action)
        val notification = builder.build()
        notification.flags = notification.flags or 48
        notifications.createNotificationChannel(
            NotificationChannel(
                "SecretMode", context.getString(
                    R.string.secret_mode
                ), NotificationManager.IMPORTANCE_LOW
            )
        )
        notifications.notify(2147483642, notification)
    }
}

internal class NotificationsTask(val context: Context,
                                 val title: String?,
                                 val playing: Boolean,
                                 val paused: Boolean,
                                 val bitmap: Bitmap?
) : Runnable {
    override fun run() {
        val notificationManager: NotificationManager?
        val builder: NotificationCompat.Builder
        val manager: NotificationManager?
        val rewindIcon: Int
        val forwardIcon: Int
        val context = this.context
        val notificationManagerP: NotificationManager = MainApp.notifications(context) ?: return
        var title = this.title
        val titleEmpty = title.isNullOrEmpty()
        val playing = this.playing
        var subTitle: String? = null
        if (titleEmpty) {
            title = context.getString(R.string.back_play)
        } else if (!playing) {
            subTitle = context.getString(R.string.back_play)
        }
        val openIntent = browserIntent(context)
        openIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        val activity = PendingIntent.getActivity(context, 6, openIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val packageName = context.packageName
        if (playing) {
            val playIcon =
                if (paused) R.drawable.baseline_play_arrow_white_24 else R.drawable.baseline_pause_white_24
            if (isRtl(context)) {
                rewindIcon = R.drawable.baseline_fast_forward_white_24
                forwardIcon = R.drawable.baseline_fast_rewind_white_24
            } else {
                rewindIcon = R.drawable.baseline_fast_rewind_white_24
                forwardIcon = R.drawable.baseline_fast_forward_white_24
            }
            val outlineCloseWhite = R.drawable.outline_close_white_24
            val intent = Intent(AppActions.PIP_FRWD)
            intent.setPackage(packageName)
            val broadcast = PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val playIntent = Intent(AppActions.PIP_PLAY)
            playIntent.setPackage(packageName)
            notificationManager = notificationManagerP
            val playBroadcast = PendingIntent.getBroadcast(context, 1, playIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val ffwdIntent = Intent(AppActions.PIP_FFWD)
            ffwdIntent.setPackage(packageName)
            val ffwdBroadcast = PendingIntent.getBroadcast(context, 2, ffwdIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val stopIntent = Intent(AppActions.BACK_STOP)
            stopIntent.setPackage(packageName)
            val stopBroadcast = PendingIntent.getBroadcast(context, 3, stopIntent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val remoteViews = RemoteViews(packageName, R.layout.noti_player)
            remoteViews.setTextViewText(R.id.noti_title, title)
            remoteViews.setImageViewResource(R.id.icon_frwd, rewindIcon)
            remoteViews.setImageViewResource(R.id.icon_play, playIcon)
            remoteViews.setContentDescription(R.id.icon_play, context.getString(if (paused) R.string.play else R.string.pause))
            remoteViews.setImageViewResource(R.id.icon_ffwd, forwardIcon)
            remoteViews.setImageViewResource(R.id.icon_stop, outlineCloseWhite)
            remoteViews.setOnClickPendingIntent(R.id.icon_frwd, broadcast)
            remoteViews.setOnClickPendingIntent(R.id.icon_play, playBroadcast)
            remoteViews.setOnClickPendingIntent(R.id.icon_ffwd, ffwdBroadcast)
            remoteViews.setOnClickPendingIntent(R.id.icon_stop, stopBroadcast)
            builder = NotificationCompat.Builder(context, "BackPlayMode")
            builder.setSmallIcon(R.drawable.baseline_play_arrow_white_24)
            builder.setContentTitle(title)
            builder.setContentIntent(activity)
            builder.priority = NotificationCompat.PRIORITY_HIGH
            builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_BACKPLAY")
            builder.setContent(remoteViews)
            builder.setStyle(NotificationCompat.DecoratedCustomViewStyle())
        } else {
            notificationManager = notificationManagerP
            val intent = Intent(AppActions.BACK_STOP)
            intent.setPackage(packageName)
            val action = NotificationCompat.Action(
                R.drawable.outline_close_white_24, context.getString(
                    R.string.stop
                ), PendingIntent.getBroadcast(context, 3, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            )
            builder = NotificationCompat.Builder(context, "BackPlayMode")
            builder.setSmallIcon(R.drawable.baseline_play_arrow_white_24)
            builder.setContentTitle(title)
            builder.setContentIntent(activity)
            builder.priority = NotificationCompat.PRIORITY_HIGH
            builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_BACKPLAY")
            builder.addAction(action)
            if (!subTitle.isNullOrEmpty()) {
                builder.setContentText(subTitle)
            }
        }
        val bitmap = this.bitmap
        if (isBitmapOk(bitmap)) {
            builder.setLargeIcon(bitmap)
        }
        val notification = builder.build()
        notification.flags = notification.flags or 48
        manager = notificationManager
        manager.createNotificationChannel(
            NotificationChannel(
                "BackPlayMode", context.getString(
                    R.string.back_play
                ), NotificationManager.IMPORTANCE_LOW
            )
        )
        manager.notify(2147483641, notification)
        if (TtsSettings.checkBack.value) {
            return
        }
        TtsSettings.editLocal { set(TtsSettings.checkBack, true) }
        putBoolNow(12, context, "mCheckBack", true)
    }
}

internal class ClearHistoryNotiTask(val context: Context?) : Runnable {
    override fun run() {
        val context = this.context
        val notifications: NotificationManager? = MainApp.notifications(context)
        notifications?.cancel(2147483641)
        if (TtsSettings.checkBack.value) {
            TtsSettings.editLocal { set(TtsSettings.checkBack, false) }
            putBoolNow(12, context, "mCheckBack", false)
        }
    }
}

internal class RefreshZoneNotiTask(val context: Context?) : Runnable {
    override fun run() {
        val context = this.context ?: return
        if (MainUtil.isAudioPlaying(context)) {
            val notifications: NotificationManager? = MainApp.notifications(context)
            notifications?.cancel(2147483641)
            if (TtsSettings.checkBack.value) {
                TtsSettings.editLocal { set(TtsSettings.checkBack, false) }
                putBoolNow(12, context, "mCheckBack", false)
            }
            try {
                val intent = Intent(AppActions.BACK_STOP)
                intent.setPackage(context.packageName)
                context.sendBroadcast(intent)
            } catch (e: Exception) {
                AppLog.skipped("MainUtil.run", e)
            }
        }
    }
}

internal class CancelNotificationsTask(val context: Context?) : Runnable {
    override fun run() {
        val notifications: NotificationManager? = MainApp.notifications(context)
        notifications?.cancel(2147483642)
    }
}
