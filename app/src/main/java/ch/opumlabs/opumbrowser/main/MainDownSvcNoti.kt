package ch.opumlabs.opumbrowser.main

import ch.opumlabs.opumbrowser.pref.store.ZoneSettings
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.R as AppR
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import androidx.core.app.NotificationCompat
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.get
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem

internal fun MainDownSvc.pauseBusyToast() {
    MainUtil.showToast(appCtx, AppR.string.wait_retry)
}

internal fun MainDownSvc.cancelBusyToast() {
    MainUtil.showToast(appCtx, AppR.string.wait_retry)
}

internal fun MainDownSvc.existFileToastTask(): Runnable {
    return Runnable {
        MainUtil.showToast(appCtx, AppR.string.exist_file)
    }
}

internal fun MainDownSvc.registeredToast() {
    MainUtil.showToast(appCtx, AppR.string.registered)
}

internal fun MainDownSvc.downStartToast() {
    MainUtil.showToast(appCtx, AppR.string.down_start)
}

internal fun MainDownSvc.notifyComplete(downItem: DownItem?, type: String?) {
    if (downItem != null) {
        val status = downItem.status
        if (status != DownStatus.PAUSED && (ZoneSettings.notiDown.value || status != DownStatus.DONE)) {
            val intent = Intent(AppActions.DOWN_COMPLETE)
            intent.putExtra("EXTRA_ID", downItem.id)
            intent.putExtra("EXTRA_STATUS", downItem.status)
            intent.putExtra(Extras.MIME, type)
            intent.putExtra("secretMode", downItem.isSecret)
            intent.setPackage(getPackageName())
            sendBroadcast(intent)
        }
        listListener?.onAdded(downItem)
    }
}

internal fun MainDownSvc.notifyItemChanged(downItem: DownItem?) {
    val downListListener = listListener
    if (downListListener == null || downItem == null) {
        return
    }
    downListListener.onChanged(downItem)
}

internal fun MainDownSvc.notifyProgress(done: Int, total: Long) {
    val downListListener = listListener ?: return
    downListListener.onProgress(done, total)
}

internal fun MainDownSvc.notifyBusy(isAdded: Boolean) {
    val downListListener = listListener ?: return
    downListListener.onListChanged(isAdded)
}

internal fun MainDownSvc.showDoneNoti() {
    val context = appCtx
    if (context == null) return
    val notifications = MainApp.notifications(context) ?: return
    val intent = AppIntents.browserIntent(appCtx)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val activity = PendingIntent.getActivity(appCtx, 4, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    val action = NotificationCompat.Action(
        AppR.drawable.baseline_play_arrow_black_24,
        getString(AppR.string.resume),
        activity
    )
    val builder = NotificationCompat.Builder(this, "Download")
    builder.setSmallIcon(AppR.drawable.baseline_file_download_white_24)
    builder.setContentTitle(getString(AppR.string.down_timeout))
    builder.setContentIntent(activity)
    builder.priority = NotificationCompat.PRIORITY_HIGH
    builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
    builder.addAction(action)
    val notification = builder.build()
    notification.flags = notification.flags or 48
    notifications.createNotificationChannel(
        NotificationChannel(
            "Download", getString(
                AppR.string.download
            ), NotificationManager.IMPORTANCE_LOW
        )
    )
    notifications.notify(2147483643, notification)
}
