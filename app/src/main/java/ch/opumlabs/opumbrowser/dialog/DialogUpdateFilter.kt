package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.MainItem
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.Context
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainFilterDown
import ch.opumlabs.opumbrowser.main.MainFilterDown.Hooks
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.countLabel
import ch.opumlabs.opumbrowser.main.FileNames.pairText
import ch.opumlabs.opumbrowser.main.TextFormat.sizeLabel
import java.io.InputStream
import java.io.OutputStream
import java.net.HttpURLConnection
import kotlin.math.max

import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Updates filter lists ([list], or the single [path] / [name] one): for each list the name and "n / total", the size
 * downloaded / total with a progress bar, then the next; a failed list shows "Update failed" with Retry and, with more
 * lists, Skip. Cancel stops the download ("Canceling"). The download ([downloadFilter] via `MainFilterDown`, stream handling in
 * [closeStreams]), the database update and the built-in filter refresh are the old code; [DialogApplyListener] hears it on close
 * when something was updated. Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogUpdateFilter(
    activity: Activity?,
    list: MutableList<ChildItem?>?,
    path: String?,
    name: String?,
    dialogApplyListener: DialogApplyListener?,
) : ComposeBottomDialog(activity) {
    var appContext: Context? = context
    var applyListener: DialogApplyListener? = dialogApplyListener
    var filterItems: MutableList<MainItem.ChildItem?>? = null
    var totalBytes: Long = 0
    var doneBytes: Long = 0
    private var updateJob: Job? = null
    var itemIndex: Int = 0
    var itemRunning: Boolean = false
    var mainBusy: Boolean = false
    var changed: Boolean = false
    var httpConn: HttpURLConnection? = null
    var inStream: InputStream? = null
    var outStream: OutputStream? = null
    var keepOut: Boolean = false

    internal val ui = Handler(Looper.getMainLooper())
    private var nameText by mutableStateOf<String?>(null)
    private var countText by mutableStateOf("")
    internal var sizeText by mutableStateOf("")
    internal var progress by mutableFloatStateOf(0f)
    private var failedShown by mutableStateOf(false)
    private var skipShown by mutableStateOf(false)
    private var mainRes by mutableIntStateOf(AppR.string.cancel)
    private var mainEnabled by mutableStateOf(true)


    internal fun startItem(name: String?, count: String) {
        nameText = name
        countText = count
        sizeText = ""
        progress = 0f
        failedShown = false
        skipShown = false
        itemRunning = false
        mainRes = AppR.string.cancel
        mainEnabled = true
        setCanceledOnTouchOutside(false)
    }

    internal fun failed(more: Boolean) {
        itemRunning = true
        failedShown = true
        skipShown = more
        mainRes = AppR.string.retry
        mainEnabled = true
        setCanceledOnTouchOutside(true)
    }

    private fun progressTick() {
        if (!updateJob.running) return
        val doneBytesNow = doneBytes
        if (doneBytesNow == 0L) return
        if (totalBytes < doneBytesNow) totalBytes = doneBytesNow
        sizeText = FileNames.pairText(TextFormat.sizeLabel(doneBytesNow), TextFormat.sizeLabel(totalBytes))
        progress = (doneBytes * 100.0f) / totalBytes
    }

    private fun progressTickTask(): Runnable {
        return Runnable { progressTick() }
    }

    private fun disconnectTask(connection: HttpURLConnection): Runnable {
        return Runnable { connection.disconnect() }
    }

    /** Downloads the list at [itemIndex] in the background, then the next one; a failure offers Retry (and Skip). */
    private fun startUpdate() {
        updateJob?.cancel()
        val list = filterItems
        val index = itemIndex
        val item = if (list == null || index >= list.size) null else list[index]
        if (list != null && item != null) {
            totalBytes = 0L
            doneBytes = 0L
            startItem(item.name, TextFormat.countLabel(index + 1, list.size))
        }
        val context = appContext
        updateJob = taskScope.launch {
            val ok = try {
                !list.isNullOrEmpty() && offMain(context, "DialogUpdateFilter.update") { updateFilter(context, item?.path, item?.name) }
            } catch (e: CancellationException) {
                showToast(appContext, AppR.string.cancelled)
                dismiss()
                throw e
            }
            if (list.isNullOrEmpty()) {
                dismiss()
                return@launch
            }
            if (ok) {
                val total = TextFormat.sizeLabel(totalBytes)
                sizeText = FileNames.pairText(total, total)
                progress = 100f
                ui.post { nextItem() }
                return@launch
            }
            failed(list.size > 1)
        }
    }

    /** Downloads (network address) and stores one filter list; false when the download failed or stopped. */
    private fun CoroutineScope.updateFilter(context: Context?, path: String?, title: String?): Boolean {
        if (URLUtil.isNetworkUrl(path)) {
            if (!downloadFilter(context, path, path)) return false
            val total = max(totalBytes, doneBytes)
            totalBytes = total
            doneBytes = total
        } else {
            totalBytes = 1L
            doneBytes = 1L
        }
        val childItem = DbBookFilter.addPathItem(context, path, title)
        val dataBookFilter = DataBookFilter.instance(context)
        if (!dataBookFilter.itemIds.isNullOrEmpty()) {
            dataBookFilter.putItem(childItem)
        }
        changed = true
        return true
    }
    init {
        var filterItems = list
        if (!path.isNullOrEmpty()) {
            val childItem = ChildItem()
            childItem.path = path
            childItem.name = name
            val filters: ArrayList<ChildItem?> = ArrayList()
            filters.add(childItem)
            filterItems = filters
        }
        this.filterItems = filterItems
        setSheet {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp)) {
                Text(
                    nameText ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                )
                Text(countText, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
            }
            if (failedShown) {
                Text(
                    stringResource(AppR.string.update_fail),
                    style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                )
            } else {
                Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 16.dp)) {
                    Text(stringResource(AppR.string.size), modifier = Modifier.weight(1f))
                    Text(sizeText)
                }
                LinearProgressIndicator(
                    progress = { (progress / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
                )
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                if (skipShown) {
                    TextButton(onClick = { if (!mainBusy) { mainBusy = true; nextItem(); mainBusy = false } }) { Text(stringResource(AppR.string.skip)) }
                }
                TextButton(onClick = { onMain() }, enabled = mainEnabled) { Text(stringResource(mainRes)) }
            }
        }
        show()
        ui.post {
            if (appContext != null) {
                startUpdate()
            }
        }
    }

    private fun onMain() {
        if (mainBusy) return
        mainBusy = true
        if (itemRunning) {
            itemRunning = false
            startUpdate()
        } else {
            cancelUpdate()
        }
        mainBusy = false
    }

    /** Cancel: stops the running download ("Canceling"), or closes. */
    fun cancelUpdate() {
        if (!updateJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        updateJob?.cancel()
        closeStreams(false)
    }

    fun nextItem() {
        if (appContext == null) {
            return
        }
        val itemIndex = this.itemIndex + 1
        this.itemIndex = itemIndex
        val list = filterItems
        if (list == null || itemIndex >= list.size) {
            showToast(appContext, AppR.string.success)
            dismiss()
            return
        }
        startUpdate()
    }

    /** Downloads filter list `str` for list `str2`, showing progress and honoring Cancel.  */
    private fun CoroutineScope.downloadFilter(context: Context?, url: String?, key: String?): Boolean {
        closeStreams(true)
        val ok = MainFilterDown(null).downloadWith(context, url, key, object : Hooks {
            private var lastPost: Long = 0

            override val isCancelled: Boolean
                get() = !this@downloadFilter.isActive

            override fun onStreams(
                connection: HttpURLConnection?,
                `in`: InputStream?,
                out: OutputStream?,
                total: Long
            ) {
                httpConn = connection
                inStream = `in`
                outStream = out
                totalBytes = total
                doneBytes = 0L
            }

            override fun onProgress(done: Long, total: Long) {
                doneBytes = done
                val now = System.currentTimeMillis()
                if (lastPost == 0L || now - lastPost > 500) {
                    ui.post(progressTickTask())
                    lastPost = now
                }
            }

            override fun onStreamsDone(keepOutput: Boolean) {
                keepOut = keepOutput
                closeStreams(true)
            }
        })
        closeStreams(true)
        return ok
    }

    fun closeStreams(disconnect: Boolean) {
        val outputStream: OutputStream? = if (!keepOut) outStream else null
        if (!keepOut && outputStream != null) {
            try {
                outputStream.close()
            } catch (_: Exception) {
            }
            outStream = null
        }
        inStream?.let { inputStream ->
            try {
                inputStream.close()
            } catch (_: Exception) {
            }
            inStream = null
        }
        val httpURLConnection = httpConn
        if (disconnect) {
            if (httpURLConnection != null) {
                httpURLConnection.disconnect()
                httpConn = null
                return
            }
            return
        }
        httpConn = null
        if (httpURLConnection == null) {
            return
        }
        runInBackground(disconnectTask(httpURLConnection))
    }

    override fun cancel() {
        cancelUpdate()
    }

    override fun canCancelFromScrim(): Boolean = itemRunning || !updateJob.running

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        closeStreams(false)
        updateJob?.cancel()
        val listener = applyListener
        applyListener = null
        if (listener != null && changed) listener.onApply()
        appContext = null
        filterItems = null
        super.dismiss()
    }

    companion object {
    }
}
