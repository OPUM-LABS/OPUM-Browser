package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.main.Extras
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.pref.store.SyncSettings
import ch.opumlabs.opumbrowser.pref.store.SecretSettings
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.webkit.WebView
import androidx.core.app.NotificationCompat
import ch.opumlabs.opumbrowser.data.DataUtil
import ch.opumlabs.opumbrowser.data.DataUtil.addUri
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.hasPath
import ch.opumlabs.opumbrowser.db.book.DbBookDown.Companion.insertItem
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainDownSvc
import ch.opumlabs.opumbrowser.main.MainDownSvc.DownItem
import ch.opumlabs.opumbrowser.main.MainLauncher
import ch.opumlabs.opumbrowser.main.JsAssets
import ch.opumlabs.opumbrowser.main.MainUri.NumItem
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUri.createUri
import ch.opumlabs.opumbrowser.main.MainUri.splitNumber
import ch.opumlabs.opumbrowser.main.PageScripts.evalJs
import ch.opumlabs.opumbrowser.main.FileNames.archiveIconFor
import ch.opumlabs.opumbrowser.main.FileNames.archiveKindOf
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.UrlUtil.mimeForUrl
import ch.opumlabs.opumbrowser.main.ImageUtil.resourceBitmap
import ch.opumlabs.opumbrowser.pref.PrefPath
import java.io.OutputStream

import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.UrlUtil
import ch.opumlabs.opumbrowser.main.ImageUtil

/**
 * Saves a `blob:` download ([downItem]) from the page [webView]: the page sends the data in up to 2 MB chunks through
 * the JS bridge ([onChunk]); a background runnable writes them in order and updates "Total n / m" with a progress bar; at the
 * end the download is registered (`DbBookDown`, media scan, a "download complete" notification) and
 * [DialogBlobListener] hears the id, path and mime type. Cancel aborts the transfer (deletes the partial file);
 * an existing file name gets a time suffix. The whole transfer code is the old one; only the views became Compose
 * state. Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogDownBlob(
    activity: Activity?,
    webView: WebView?,
    downItem: DownItem,
    dialogBlobListener: DialogBlobListener?,
) : ComposeBottomDialog(activity) {
    var appContext: Context? = context
    var blobListener: DialogBlobListener? = dialogBlobListener
    var webViewRef: WebView? = webView
    var downItemRef: DownItem? = downItem
    var filePath: String? = downItem.path
    var fileName: String? = downItem.uriItem?.name
    var downId: Long = 0
    var outStream: OutputStream? = null
    var blobChunks: Array<BlobItem?>? = null
    @Volatile var chunksReceived: Int = 0
    var chunkSize: Int = 0
    var totalSize: Long = 0
    var chunkCount: Int = 0
    var chunksWritten: Int = 0
    /** A writer is running; set by [onChunk] and cleared by the writer, both under [writerLock], so no chunk is left behind. */
    @Volatile var finished: Boolean = false
    @Volatile var stopped: Boolean = false
    /** The file could not be opened or written (storage full, folder gone): the download stops as failed. */
    @Volatile private var writeFailed: Boolean = false
    /** The file is complete and registered: closing the dialog must not delete it. */
    @Volatile private var saved: Boolean = false
    private val writerLock = Any()

    val mainHandler: Handler = Handler(Looper.getMainLooper())

    private var nameText by mutableStateOf(fileName ?: "")
    private var totalVisible by mutableStateOf(false)
    private var totalText by mutableStateOf("")
    private var progressMax by mutableIntStateOf(1)
    private var progressValue by mutableFloatStateOf(0f)
    private var canceling by mutableStateOf(false)

    private fun cancelledToast() {
        if (appContext == null) {
            return
        }
        showToast(appContext, AppR.string.cancelled)
        dismiss()
    }

    /** Write failure: aborts the page transfer, says "Fail" and closes. */
    private fun failedToast() {
        if (appContext == null) {
            return
        }
        stopped = true
        abortPage()
        showToast(appContext, AppR.string.fail)
        dismiss()
    }

    private fun showProgressTask(outer: DialogDownBlob, path: String?) {
        val dialogDownBlob = outer
        if (dialogDownBlob.blobListener == null) {
            return
        }
        dialogDownBlob.showProgress()
        dialogDownBlob.blobListener?.onSaved(dialogDownBlob.downId, dialogDownBlob.filePath, path)
        dialogDownBlob.dismiss()
    }

    private fun hasPathTask(): Runnable {
        fun existFileToastTask(): Runnable {
            return Runnable {
                if (appContext == null) {
                    return@Runnable
                }
                showToast(appContext, AppR.string.exist_file)
                dismiss()
            }
        }
        return Runnable {
            var target: UriItem?
            // taken now: dismiss() clears appContext, and a file made here must still be deleted after it
            val ctx = appContext
            // the renamed file created below; deleted again when the dialog closed meanwhile
            var madePath: String? = null
            val downItem = this.downItemRef
            val uriItem: UriItem? = if (downItem != null) downItem.uriItem else null
            if (downItem != null && uriItem != null && DbBookDown.hasPath(appContext, uriItem.uriString, SyncSettings.secretMode.value)) {
                val context = appContext
                val name = uriItem.name
                val secretMode = SyncSettings.secretMode.value
                val numItem: NumItem? = if (name.isNullOrEmpty()) null else MainUri.splitNumber(name)
                if (numItem == null) {
                    target = null
                } else {
                    target = MainUri.createUri(
                        context,
                        PrefPath.downFolder(context),
                        null,
                        numItem.base + "_" + System.currentTimeMillis() + numItem.suffix
                    )
                    if (target == null || DbBookDown.hasPath(context, target.uriString, secretMode)) {
                        target = null
                    }
                }
                if (target == null) {
                    val handler = mainHandler
                    handler.post(existFileToastTask())
                    return@Runnable
                }
                madePath = target.uriString
                val downItemRef = this.downItemRef
                if (downItemRef == null) {
                    StreamUtil.deleteUri(ctx, madePath)
                    return@Runnable
                }
                downItemRef.uriItem = target
                val uriString = target.uriString
                downItemRef.path = uriString
                filePath = uriString
                fileName = target.name
            }
            if (stopped || this.downItemRef == null) {
                // closed before the file was opened: nothing is written, the renamed file made above goes again
                if (madePath != null) StreamUtil.deleteUri(ctx, madePath)
                return@Runnable
            }
            if (this.downItemRef != null) {
                var opened: OutputStream? = null
                try {
                    opened = StreamUtil.openOutput(ctx, filePath, false)
                } catch (e: Exception) {
                    AppLog.skipped("DialogDownBlob.existFileToastTask", e)
                }
                // the dialog may have closed while the file was opened; dismiss() checks under the same lock,
                // so either it sees the stream and deletes the file, or this task does and the page is not asked
                val closedMeanwhile = synchronized(writerLock) {
                    if (!stopped) outStream = opened
                    stopped
                }
                if (closedMeanwhile) {
                    try { opened?.close() } catch (_: Exception) { }
                    StreamUtil.deleteUri(ctx, filePath)
                    return@Runnable
                }
                val webView = webViewRef
                val url = this.downItemRef?.url
                if (!url.isNullOrEmpty() && url.startsWith("blob:")) {
                    evalJs(webView, JsAssets.fill("blob", "url" to url), true)
                }
            }
        }
    }

    private fun deleteUriTask() {
        var downType: Int = 0
        var bytes: ByteArray?
        val dialogDownBlob = this
        // taken now: dismiss() clears appContext, and the partial file must still be deleted after it
        val ctx = dialogDownBlob.appContext
        while (true) {
            // this pass closed the file (cancelled, failed or complete): the writer ends
            var handled = false
            while (dialogDownBlob.chunksWritten < dialogDownBlob.chunksReceived) {
                val chunks: Array<BlobItem?>? = if (!dialogDownBlob.stopped) dialogDownBlob.blobChunks else null
                if (!dialogDownBlob.stopped && chunks != null) {
                    for (blobItem in chunks) {
                        if (blobItem != null && blobItem.index != -1) {
                            val dataNow = blobItem.data
                            if (dataNow.isNullOrEmpty()) {
                                break
                            }
                            try {
                                bytes = dataNow.toByteArray(charset("windows-1252"))
                            } catch (_: Exception) {
                                bytes = null
                            }
                            if (bytes == null) {
                                break
                            }
                            val index = blobItem.index
                            blobItem.index = -1
                            blobItem.data = null
                            // no stream (open failed) or a failed write: stop, or the loop would spin and the file be reported complete
                            val out = dialogDownBlob.outStream
                            if (out == null) {
                                dialogDownBlob.writeFailed = true
                                break
                            }
                            try {
                                out.write(bytes, 0, index)
                                dialogDownBlob.chunksWritten++
                            } catch (e: Exception) {
                                AppLog.skipped("DialogDownBlob.deleteUriTask", e)
                                dialogDownBlob.writeFailed = true
                                break
                            }
                            val handler = dialogDownBlob.mainHandler
                            handler.post { dialogDownBlob.showProgressNow() }
                        }
                    }
                }
                if (dialogDownBlob.stopped || dialogDownBlob.writeFailed) {
                    break
                }
            }
            if (dialogDownBlob.stopped || dialogDownBlob.writeFailed) {
                dialogDownBlob.outStream?.let { outputStream ->
                    try {
                        outputStream.close()
                    } catch (_: Exception) {
                    }
                    dialogDownBlob.outStream = null
                }
                val downItem = dialogDownBlob.downItemRef
                dialogDownBlob.downItemRef = null
                handled = true
                // also when the dialog was closed meanwhile (downItemRef already cleared): no partial file is left
                StreamUtil.deleteUri(ctx, dialogDownBlob.filePath)
                if (downItem != null) {
                    val handler = dialogDownBlob.mainHandler
                    if (dialogDownBlob.stopped) handler.post { dialogDownBlob.cancelledToast() } else handler.post { dialogDownBlob.failedToast() }
                }
            } else if (dialogDownBlob.chunksWritten >= dialogDownBlob.chunkCount) {
                dialogDownBlob.outStream?.let { outputStream ->
                    try {
                        outputStream.close()
                    } catch (_: Exception) {
                    }
                    dialogDownBlob.outStream = null
                }
                val downItem = dialogDownBlob.downItemRef
                dialogDownBlob.downItemRef = null
                dialogDownBlob.saved = true
                handled = true
                if (downItem != null) {
                    val uriItem = ImageUtil.gifUriFor(dialogDownBlob.appContext, downItem)
                    if (uriItem != null) {
                        downItem.uriItem = uriItem
                        val uriString = uriItem.uriString
                        downItem.path = uriString
                        dialogDownBlob.filePath = uriString
                        dialogDownBlob.fileName = uriItem.name
                    }
                    downItem.status = DownStatus.DONE
                    val archiveIcon = archiveIconFor(dialogDownBlob.fileName)
                    downItem.fileType = archiveIcon
                    val totalSize = dialogDownBlob.totalSize
                    downItem.totalSize = totalSize
                    downItem.readSize = totalSize
                    dialogDownBlob.downId = DbBookDown.insertItem(
                        dialogDownBlob.appContext,
                        downItem.status,
                        archiveIcon,
                        downItem.url,
                        downItem.referer,
                        downItem.uriItem,
                        totalSize,
                        totalSize,
                        false,
                        SyncSettings.secretMode.value,
                        SecretSettings.secretDown.value,
                        false
                    )
                    val fileType = downItem.fileType
                    downType = DataUtil.fileKind(dialogDownBlob.fileName)
                    if (fileType != 4 && fileType != 5 && fileType != 6 && (downType == 1 || downType == 2 || downType == 3)) {
                        addUri(dialogDownBlob.appContext, downType, downItem.uriItem)
                    }
                    val mime = UrlUtil.mimeForUrl(dialogDownBlob.fileName)
                    dialogDownBlob.appContext?.let { context ->
                        val sb = StringBuilder()
                        MainDownSvc.appendSize(sb, dialogDownBlob.totalSize)
                        sb.append("  ")
                        sb.append(dialogDownBlob.fileName)
                        val title = sb.toString()
                        val intent = Intent(context, MainLauncher::class.java)
                        intent.putExtra("EXTRA_NOTI", dialogDownBlob.filePath)
                        if (!mime.isNullOrEmpty()) {
                            intent.putExtra(Extras.MIME, mime)
                        }
                        intent.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        val activity =
                            PendingIntent.getActivity(context, MainDownSvc.nextNotiId(), intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
                        val builder = NotificationCompat.Builder(context, "Download")
                        builder.setSmallIcon(AppR.drawable.outline_download_done_white_24)
                        builder.setContentTitle(title)
                        builder.setContentText(
                            context.getString(AppR.string.down_complete))
                        builder.setProgress(0, 0, false)
                        builder.setContentIntent(activity)
                        builder.priority = NotificationCompat.PRIORITY_HIGH
                        builder.setGroup("ch.opumlabs.opumbrowser.NOTI_GROUP_DOWN")
                        val bitmap = ImageUtil.resourceBitmap(context, AppR.drawable.baseline_offline_pin_gray_20)
                        if (ImageUtil.isBitmapOk(bitmap)) {
                            builder.setLargeIcon(bitmap)
                        }
                        val notifyId = ((dialogDownBlob.downId % 2147483635).toInt()) + 1
                        val notification = builder.build()
                        notification.flags = (notification.flags and (-33)) or 16
                        val notifications = MainApp.notifications(context)
                        notifications?.notify(notifyId, notification)
                    }
                    val handler = dialogDownBlob.mainHandler
                    handler.post { showProgressTask(dialogDownBlob, mime) }
                }
            }
            // a chunk that came in after the inner loop ended, or a cancel, is still handled by this writer, not lost
            synchronized(dialogDownBlob.writerLock) {
                if (handled || (!dialogDownBlob.stopped && !dialogDownBlob.writeFailed &&
                        dialogDownBlob.chunksWritten >= dialogDownBlob.chunksReceived)
                ) {
                    dialogDownBlob.finished = false
                    return
                }
            }
        }
    }

    private fun showProgressNow() {
        showProgress()
    }

    class BlobItem {
        var data: String? = null
        var index: Int = 0
    }

    interface DialogBlobListener {
        fun onSaved(id: Long, path: String?, mimeType: String?)
    }

    init {
        var icon = archiveKindOf(fileName)
        if (icon == AppR.drawable.outline_draft_black_24) icon = AppR.drawable.outline_public_black_24
        val iconRes = icon
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.foundation.layout.Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(painterResource(iconRes), contentDescription = null, modifier = Modifier.size(24.dp))
                }
                Text(
                    nameText, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp),
                )
            }
            if (totalVisible) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Text(stringResource(AppR.string.total), modifier = Modifier.weight(1f))
                    Text(totalText)
                }
                LinearProgressIndicator(
                    progress = { (progressValue / progressMax.coerceAtLeast(1)).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                )
            } else {
                LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp))
            }
            // the only action stops the download: outlined
            DialogButtonRow {
                DialogButton(stringResource(if (canceling) AppR.string.canceling else AppR.string.cancel), { stopBlob() }, enabled = !canceling, filled = false)
            }
        }
        show()
        setCanceledOnTouchOutside(false)
        mainHandler.post { if (appContext != null) runInBackground(hasPathTask()) }
    }

    /** Cancel: aborts the page transfer; while writing, waits for the writer ("Canceling"), otherwise closes. */
    fun stopBlob() {
        if (!stopped) {
            stopped = true
            abortPage()
        }
        if (appContext == null || !finished) {
            dismiss()
            return
        }
        canceling = true
    }

    /** Stops the page's transfer of the blob. */
    private fun abortPage() {
        evalJs(
            webViewRef,
            "var sbblb=document.getElementById('sb_down_blob');if(sbblb){document.body.removeChild(sbblb);}if(xhr){xhr.abort();xhr=null;}",
            true
        )
    }

    fun onChunk(index: Int, dataLength: Int, chunkIndex: Int, chunkData: String?) {
        if (appContext != null) {
            if (blobChunks == null) {
                val chunkSize = if (2097152 > dataLength) dataLength else 2097152
                var newChunkCount = dataLength / chunkSize
                if (dataLength % chunkSize != 0) {
                    newChunkCount++
                }
                this.chunkSize = chunkSize
                totalSize = dataLength.toLong()
                chunkCount = newChunkCount
                val chunks = arrayOfNulls<BlobItem>(newChunkCount)
                blobChunks = chunks
                for (chunk in 0..<newChunkCount) {
                    chunks[chunk] = BlobItem()
                }
                mainHandler.post {
                    totalText = "0 / " + totalSize
                    progressMax = chunkCount
                    totalVisible = true
                }
            }
            val blobItem = blobChunks?.get(chunkIndex) ?: return
            synchronized(writerLock) {
                blobItem.data = chunkData
                blobItem.index = index
                // counted once the data is in place, so the writer never waits on an empty chunk
                chunksReceived++
                if (finished || stopped) {
                    return
                }
                finished = true
            }
            runInBackground { deleteUriTask() }
        }
    }

    /** Progress text and bar from the written chunk count. */
    fun showProgress() {
        if (appContext == null) return
        var chunksWrittenNow = chunksWritten
        if (chunksWrittenNow > chunkCount) {
            chunksWritten = chunkCount
            chunksWrittenNow = chunkCount
        }
        var written = (chunksWrittenNow * chunkSize).toLong()
        if (written > totalSize) written = totalSize
        val sb = StringBuilder()
        MainDownSvc.appendSize(sb, written)
        sb.append(" / ")
        MainDownSvc.appendSize(sb, totalSize)
        totalText = sb.toString()
        progressValue = chunksWritten.toFloat()
    }

    override fun cancel() {
        stopBlob()
    }

    override fun canCancelFromScrim(): Boolean = false

    override fun dismiss() {
        // stops a running writer (it deletes the partial file); with no writer running, the file is deleted here.
        // The stream is taken under the lock, so a file the open task makes after this is deleted by that task.
        var out: OutputStream?
        val writerRunning = synchronized(writerLock) {
            stopped = true
            out = outStream
            outStream = null
            finished
        }
        try { out?.close() } catch (_: Exception) { }
        val ctx = appContext
        val path = filePath
        if (!saved && !writerRunning && out != null && ctx != null) {
            runInBackground { StreamUtil.deleteUri(ctx, path) }
        }
        appContext = null
        blobListener = null
        webViewRef = null
        downItemRef = null
        blobChunks = null
        super.dismiss()
    }

    companion object {
    }
}
