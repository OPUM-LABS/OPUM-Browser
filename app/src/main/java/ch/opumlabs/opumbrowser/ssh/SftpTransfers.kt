package ch.opumlabs.opumbrowser.ssh

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ch.opumlabs.opumbrowser.R
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.FileNames
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.pref.PrefPath
import com.jcraft.jsch.ChannelSftp
import com.jcraft.jsch.SftpException
import com.jcraft.jsch.SftpProgressMonitor
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import java.io.InputStream
import java.util.concurrent.atomic.AtomicLong

/**
 * Downloads and uploads of the SFTP file browser (2026-12-07). Each runs on its own thread and its own SFTP channel
 * on the session's connection (no new sign-in), so browsing stays quick meanwhile. Downloads go to the app's download
 * folder (the browser's, Android adds " (1)" to a name that is there already); uploads go to the folder shown. A
 * notification on the SSH channel shows the progress, with Cancel, and Open when a download is done. A transfer ends
 * with its session (the session's foreground service keeps the app running until then).
 */
object SftpTransfers {
    enum class State { RUNNING, DONE, FAILED, CANCELLED }

    class Transfer(
        val connection: SshConnection,
        val upload: Boolean,
        /** The file's name (on the phone once a download has its file). */
        @Volatile var name: String,
        /** The server folder an upload goes to, or the file a download comes from. */
        val remote: String,
    ) {
        val id = nextId.incrementAndGet()
        val done = MutableStateFlow(0L)
        @Volatile var total = -1L
        val state = MutableStateFlow(State.RUNNING)
        @Volatile var error: String? = null
        /** The downloaded file, for Open. */
        @Volatile var result: Uri? = null
        @Volatile internal var cancelled = false

        fun cancel() { cancelled = true }
    }

    /** Running and finished transfers of this run of the app, newest last; finished ones can be cleared. */
    val list = MutableStateFlow<List<Transfer>>(emptyList())

    /** A transfer finished (path of the server folder that changed, for the file list to reload). */
    val changedFolder = MutableStateFlow<Pair<Long, String>?>(null)

    private val nextId = AtomicLong(0)

    fun running(c: SshConnection): Boolean = list.value.any { it.connection === c && it.state.value == State.RUNNING }

    fun clearFinished() = list.update { l -> l.filter { it.state.value == State.RUNNING } }

    /** Ends the transfers of [c] (its session closed). */
    fun cancelAll(c: SshConnection) = list.value.filter { it.connection === c }.forEach { it.cancel() }

    /** Downloads [entry] of [c] into the app's download folder. */
    fun download(context: Context, c: SshConnection, entry: RemoteEntry) {
        val t = Transfer(c, false, entry.name, entry.path).also { it.total = entry.size }
        start(context, t) { ch, monitor ->
            val ctx = context.applicationContext
            val folder = PrefPath.downFolder(ctx) ?: MainUri.storageVolume()
            val item = MainUri.createUri(ctx, folder, null, entry.name) ?: throw java.io.IOException(ctx.getString(R.string.sftp_no_file))
            val uri = item.uri ?: throw java.io.IOException(ctx.getString(R.string.sftp_no_file))
            item.name?.let { t.name = it }
            t.result = uri
            var ok = false
            try {
                (ctx.contentResolver.openOutputStream(uri) ?: throw java.io.IOException(ctx.getString(R.string.sftp_no_file))).use { out ->
                    ch.get(entry.path, out, monitor)
                }
                ok = !t.cancelled
            } finally {
                if (!ok) { t.result = null; delete(ctx, uri) }
            }
        }
    }

    /**
     * Uploads the picked [uri] into the server folder [folder] as [name] (the name is free or meant to replace).
     * The data goes to a hidden part file first and takes the name only when complete, so a failed or cancelled
     * Replace leaves the file that was there.
     */
    fun upload(context: Context, c: SshConnection, uri: Uri, folder: String, name: String, size: Long) {
        val t = Transfer(c, true, name, folder).also { it.total = size }
        start(context, t) { ch, monitor ->
            // a name from another app must not climb out of the folder (callers clean it, this is the last guard)
            if (!SftpFiles.validName(name)) throw java.io.IOException(context.getString(R.string.sftp_no_file))
            val target = SftpFiles.join(folder, name)
            val part = SftpFiles.join(folder, SftpFiles.partName(name, t.id))
            val input: InputStream = context.contentResolver.openInputStream(uri)
                ?: throw java.io.IOException(context.getString(R.string.sftp_no_file))
            var ok = false
            try {
                input.use { ch.put(it, part, monitor, ChannelSftp.OVERWRITE) }
                if (!t.cancelled) {
                    // a replaced file keeps its permissions
                    try { ch.chmod(ch.stat(target).permissions and 0xfff, part) } catch (_: Exception) {}
                    moveOver(ch, part, target)
                    ok = true
                }
            } finally {
                // a cut-off upload is not left behind; only the part file is ever removed
                if (!ok) try { ch.rm(part) } catch (_: Exception) {}
            }
        }
    }

    /**
     * Renames [from] to [to], replacing [to]. JSch uses the atomic posix-rename when the server has it; a plain
     * SFTP rename refuses an existing name, so then the old file steps aside first and comes back if the move fails.
     */
    private fun moveOver(ch: ChannelSftp, from: String, to: String) {
        try {
            ch.rename(from, to)
            return
        } catch (e: SftpException) {
            // only an existing file steps aside, never a folder
            val old = try { ch.stat(to) } catch (_: Exception) { null }
            if (old == null || old.isDir) throw e
        }
        val aside = "$from.old"
        ch.rename(to, aside)
        try {
            ch.rename(from, to)
        } catch (e: Exception) {
            try { ch.rename(aside, to) } catch (_: Exception) {}
            throw e
        }
        try { ch.rm(aside) } catch (_: Exception) {}
    }

    private fun start(context: Context, t: Transfer, work: (ChannelSftp, SftpProgressMonitor) -> Unit) {
        val ctx = context.applicationContext
        list.update { it + t }
        Thread({
            val monitor = object : SftpProgressMonitor {
                private var last = 0L
                override fun init(op: Int, src: String?, dest: String?, max: Long) {
                    if (max > 0) t.total = max
                }
                override fun count(count: Long): Boolean {
                    t.done.value += count
                    val now = System.currentTimeMillis()
                    if (now - last > 500) { last = now; notify(ctx, t) }
                    return !t.cancelled
                }
                override fun end() = Unit
            }
            notify(ctx, t)
            try {
                val ch = t.connection.openSftp() ?: throw java.io.IOException(ctx.getString(R.string.sftp_not_connected))
                try {
                    work(ch, monitor)
                } finally {
                    try { ch.disconnect() } catch (_: Exception) {}
                }
                t.state.value = if (t.cancelled) State.CANCELLED else State.DONE
            } catch (e: Exception) {
                if (t.cancelled) {
                    t.state.value = State.CANCELLED
                } else {
                    t.error = reasonOf(ctx, e)
                    t.state.value = State.FAILED
                    AppLog.skipped("SftpTransfers", e)
                }
            }
            if (t.upload) changedFolder.value = t.id to t.remote
            notify(ctx, t)
        }, "sftp-${t.id}").start()
    }

    /** A plain sentence for what went wrong. */
    fun reasonOf(context: Context, e: Exception): String = when {
        e is SftpException && e.id == ChannelSftp.SSH_FX_PERMISSION_DENIED -> context.getString(R.string.sftp_denied)
        e is SftpException && e.id == ChannelSftp.SSH_FX_NO_SUCH_FILE -> context.getString(R.string.sftp_missing)
        e is SftpException && e.id == ChannelSftp.SSH_FX_FAILURE -> context.getString(R.string.sftp_failed_server)
        e is java.io.IOException && (e.message ?: "").contains("ENOSPC") -> context.getString(R.string.sftp_disk_full)
        e is com.jcraft.jsch.JSchException -> context.getString(R.string.sftp_not_connected)
        else -> e.message?.takeIf { it.isNotBlank() } ?: e.javaClass.simpleName
    }

    /**
     * Shows the app's download folder in Android's file manager (2026-12-07, owner: "open the local folder, not just
     * the file"): the picked folder (a storage tree) or Download on the chosen volume.
     */
    fun downloadFolderIntent(context: Context): Intent {
        val folder = PrefPath.downFolder(context) ?: MainUri.storageVolume()
        val doc: Uri? = try {
            if (folder != null && MainUri.isContentUri(folder)) {
                val tree = Uri.parse(folder)
                DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
            } else {
                // a MediaStore volume: "external_primary" is the phone's own storage, others are a card's id
                val volume = folder?.takeIf { it.isNotEmpty() && it != "external_primary" && it != "external" }?.uppercase() ?: "primary"
                DocumentsContract.buildDocumentUri(EXTERNAL_DOCS, "$volume:${android.os.Environment.DIRECTORY_DOWNLOADS}")
            }
        } catch (_: Exception) {
            null
        }
        return Intent(Intent.ACTION_VIEW).setDataAndType(doc, DocumentsContract.Document.MIME_TYPE_DIR)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    /** [downloadFolderIntent], or Android's downloads list where no file manager takes a folder. */
    fun openDownloadFolder(context: Context) {
        try {
            context.startActivity(downloadFolderIntent(context))
        } catch (_: android.content.ActivityNotFoundException) {
            try {
                context.startActivity(Intent(android.app.DownloadManager.ACTION_VIEW_DOWNLOADS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (e: Exception) {
                AppLog.skipped("SftpTransfers.openDownloadFolder", e)
            }
        }
    }

    private const val EXTERNAL_DOCS = "com.android.externalstorage.documents"

    private fun delete(context: Context, uri: Uri) {
        try {
            if (DocumentsContract.isDocumentUri(context, uri)) DocumentsContract.deleteDocument(context.contentResolver, uri)
            else context.contentResolver.delete(uri, null, null)
        } catch (_: Exception) {
        }
    }

    // ---- notification ----

    private const val CHANNEL = "Ssh"
    private const val BASE_ID = 0x55480100
    const val ACTION_CANCEL = "ch.opumlabs.opumbrowser.SFTP_CANCEL"
    const val EXTRA_ID = "id"

    /** Cancel from the notification (see [SshService]). */
    fun cancel(id: Long) = list.value.firstOrNull { it.id == id }?.cancel()

    private fun notify(context: Context, t: Transfer) {
        val nm = NotificationManagerCompat.from(context)
        if (!nm.areNotificationsEnabled()) return
        context.getSystemService(NotificationManager::class.java)?.createNotificationChannel(
            NotificationChannel(CHANNEL, context.getString(R.string.ssh_channel), NotificationManager.IMPORTANCE_LOW)
        )
        val nid = BASE_ID + (t.id % 0x100).toInt()
        val b = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(if (t.upload) android.R.drawable.stat_sys_upload else android.R.drawable.stat_sys_download)
            .setContentTitle(t.name)
            .setSilent(true)
        when (t.state.value) {
            State.RUNNING -> {
                val total = t.total
                val pct = if (total > 0) (t.done.value * 100 / total).toInt().coerceIn(0, 100) else 0
                b.setContentText(context.getString(if (t.upload) R.string.sftp_uploading else R.string.sftp_downloading))
                    .setProgress(100, pct, total <= 0)
                    .setOngoing(true)
                    .addAction(
                        0, context.getString(R.string.cancel),
                        PendingIntent.getService(
                            context, nid, Intent(context, SshService::class.java).setAction(ACTION_CANCEL).putExtra(EXTRA_ID, t.id),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
            }
            State.DONE -> {
                b.setContentText(context.getString(if (t.upload) R.string.sftp_uploaded else R.string.sftp_downloaded)).setAutoCancel(true)
                val uri = t.result
                if (uri != null) {
                    val open = Intent(Intent.ACTION_VIEW).setDataAndType(uri, FileNames.mimeForExt(FileNames.extOf(t.name)) ?: "*/*")
                        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    b.setContentIntent(
                        PendingIntent.getActivity(
                            context, nid, Intent.createChooser(open, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                    b.addAction(
                        0, context.getString(R.string.sftp_open_folder),
                        PendingIntent.getActivity(
                            context, nid + 0x80, downloadFolderIntent(context),
                            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                        ),
                    )
                }
            }
            State.FAILED -> b.setContentText(t.error ?: context.getString(R.string.sftp_failed)).setAutoCancel(true)
            State.CANCELLED -> { nm.cancel(nid); return }
        }
        try {
            nm.notify(nid, b.build())
        } catch (e: SecurityException) {
            AppLog.skipped("SftpTransfers.notify", e)
        }
    }
}
