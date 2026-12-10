package ch.opumlabs.opumbrowser.ssh

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.ui.ssh.SshActivity

/**
 * Keeps open SSH sessions alive while the app is in the background (2026-12-06): a foreground service with the
 * notification "SSH: n sessions open" and Disconnect all. It runs only while a session is open ([update]).
 */
class SshService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        starting = false
        // Cancel in a transfer's notification (SftpTransfers); the service runs anyway while its session is open
        if (intent?.action == SftpTransfers.ACTION_CANCEL) {
            SftpTransfers.cancel(intent.getLongExtra(SftpTransfers.EXTRA_ID, -1))
            if (SshSessions.liveCount() == 0) stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_DISCONNECT_ALL) {
            SshSessions.closeAll(this)
            stopSelf()
            return START_NOT_STICKY
        }
        // startForeground first, always: a start through startForegroundService must reach it even when the last
        // session closed meanwhile
        val count = SshSessions.liveCount()
        try {
            ServiceCompat.startForeground(
                this, NOTIFICATION_ID, notification(count.coerceAtLeast(1)),
                // the special-use type exists from Android 14; before, the manifest's type stands
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                else ServiceInfo.FOREGROUND_SERVICE_TYPE_MANIFEST,
            )
        } catch (e: Exception) {
            // not allowed from the background on newer Androids: the sessions then live only while the app is open
            AppLog.skipped("SshService.start", e)
        }
        if (count == 0) {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun notification(count: Int): android.app.Notification {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.ssh_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, SshActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val disconnect = PendingIntent.getService(
            this, 1, Intent(this, SshService::class.java).setAction(ACTION_DISCONNECT_ALL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.outline_terminal_black_24)
            .setContentTitle(resources.getQuantityString(R.plurals.ssh_sessions_open, count, count))
            .setContentText(SshSessions.list.value.filter { it.state.value != SshConnection.State.CLOSED }.joinToString(", ") { it.host.title })
            .setOngoing(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(open)
            .addAction(0, getString(R.string.ssh_disconnect_all), disconnect)
            .build()
    }

    companion object {
        private const val CHANNEL = "Ssh"
        private const val NOTIFICATION_ID = 0x55480001
        private const val ACTION_DISCONNECT_ALL = "ch.opumlabs.opumbrowser.SSH_DISCONNECT_ALL"

        /**
         * Asked to start and not in [onStartCommand] yet. Stopping it then makes Android end the app ("did not call
         * startForeground in time"), e.g. when a refused connection closes its session at once: it is left to stop itself.
         */
        @Volatile
        private var starting = false

        /** Starts, updates or stops the service to match the open sessions. */
        fun update(context: Context) {
            val app = context.applicationContext
            try {
                if (SshSessions.liveCount() > 0) {
                    starting = true
                    app.startForegroundService(Intent(app, SshService::class.java))
                } else if (!starting) {
                    app.stopService(Intent(app, SshService::class.java))
                }
            } catch (e: Exception) {
                // not started (e.g. from the background): nothing on its way
                starting = false
                AppLog.skipped("SshService.update", e)
            }
        }
    }
}
