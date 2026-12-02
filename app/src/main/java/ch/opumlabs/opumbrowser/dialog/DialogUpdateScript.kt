package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.MainItem
import ch.opumlabs.opumbrowser.db.book.DbBookScript
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.Context
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.data.book.DataBookAds.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookJava.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookPop.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.data.book.DataBookTmem.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookTrans.Companion.instance
import ch.opumlabs.opumbrowser.db.book.DbBookScript.Companion.saveScript
import ch.opumlabs.opumbrowser.dialog.DialogEditUrl.EditUrlListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.FileNames.scriptNameFor
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.countLabel
import ch.opumlabs.opumbrowser.main.FileNames.pairText
import ch.opumlabs.opumbrowser.main.TextFormat.sizeLabel
import ch.opumlabs.opumbrowser.main.AppIntents.openBrowserConnection
import ch.opumlabs.opumbrowser.main.FileNames.readTextFile
import ch.opumlabs.opumbrowser.script.Script
import ch.opumlabs.opumbrowser.script.Script.Companion.parse
import ch.opumlabs.opumbrowser.script.UnicodeReader
import java.io.InputStream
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
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.AppIntents
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Installs or updates user scripts ([list], or one [childItem], or a new one from [path]): for each script its name and
 * "n / total", the size downloaded with a progress bar, then the next; a failure shows the parser / install message
 * with Retry (and Skip with more scripts). Cancel stops the download ("Canceling"). Fetching ("userscript://" ids,
 * network with progress, local files), parsing (`Script.parse`) and saving (`DbBookScript`, `DataBookScript`) are the old
 * code; [EditUrlListener] hears the last saved id on close. Compose now (on [ComposeBottomDialog]); same constructor,
 * shows itself.
 */
class DialogUpdateScript(
    activity: Activity?,
    list: MutableList<ChildItem?>?,
    childItem: ChildItem?,
    path: String?,
    editUrlListener: EditUrlListener?,
) : ComposeBottomDialog(activity) {
    var scriptLocale: String? = null
    var appContext: Context? = context
    var editListener: EditUrlListener? = editUrlListener
    var installFailed: Boolean = false
    var scriptItems: MutableList<MainItem.ChildItem?>? = null
    var totalBytes: Long = 0
    var doneBytes: Long = 0
    private var updateJob: Job? = null
    var itemIndex: Int = 0
    var itemRunning: Boolean = false
    var mainBusy: Boolean = false
    var connection: HttpURLConnection? = null
    var inStream: InputStream? = null
    var reader: UnicodeReader? = null
    var scriptId: Long = 0
    var scriptLang: String? = null

    internal val ui = Handler(Looper.getMainLooper())
    private var nameText by mutableStateOf<String?>(null)
    private var countText by mutableStateOf("")
    internal var sizeText by mutableStateOf("")
    internal var progress by mutableFloatStateOf(0f)
    private var failText by mutableStateOf<String?>(null)
    private var skipShown by mutableStateOf(false)
    private var mainRes by mutableIntStateOf(AppR.string.cancel)
    private var mainEnabled by mutableStateOf(true)


    internal fun startItem(name: String?, count: String) {
        nameText = name
        countText = count
        sizeText = ""
        progress = 0f
        failText = null
        skipShown = false
        itemRunning = false
        mainRes = AppR.string.cancel
        mainEnabled = true
        setCanceledOnTouchOutside(false)
    }

    internal fun failed(message: String, more: Boolean) {
        itemRunning = true
        failText = message
        skipShown = more
        mainRes = AppR.string.retry
        mainEnabled = true
        setCanceledOnTouchOutside(true)
    }

    private fun progressTickTask(): Runnable {
        return Runnable {
            if (!updateJob.running) return@Runnable
            val doneBytesNow = doneBytes
            if (doneBytesNow == 0L) return@Runnable
            if (totalBytes < doneBytesNow) totalBytes = doneBytesNow
            sizeText = FileNames.pairText(TextFormat.sizeLabel(doneBytesNow), TextFormat.sizeLabel(totalBytes))
            progress = (doneBytes * 100.0f) / totalBytes
        }
    }

    private fun disconnectTask(connection: HttpURLConnection): Runnable {
        return Runnable { connection.disconnect() }
    }

    /** One item's result: updated, or the message to show (a string id or the parser's text). */
    private class ItemResult(val updated: Boolean, val errorRes: Int = 0, val parserText: String? = null)

    /** Updates the script at [itemIndex] in the background, then the next one; a failure offers Retry (and Skip). */
    private fun startUpdate() {
        updateJob?.cancel()
        val list = scriptItems
        val index = itemIndex
        val item = if (list != null && index < list.size) list[index] else null
        if (list != null && item != null) {
            totalBytes = 0L
            doneBytes = 0L
            startItem(item.name, TextFormat.countLabel(index + 1, list.size))
        }
        val ctx = appContext
        updateJob = taskScope.launch {
            val result = try {
                if (item == null) ItemResult(false) else offMain(ctx, "DialogUpdateScript.update") { updateScript(ctx, item) }
            } catch (e: CancellationException) {
                showToast(appContext, AppR.string.cancelled)
                dismiss()
                throw e
            }
            if (list.isNullOrEmpty()) {
                dismiss()
                return@launch
            }
            if (result.updated) {
                val total = TextFormat.sizeLabel(totalBytes)
                sizeText = FileNames.pairText(total, total)
                progress = 100f
                ui.post { nextItem() }
                return@launch
            }
            val message = when {
                result.errorRes != 0 -> context.getString(result.errorRes)
                !result.parserText.isNullOrEmpty() -> result.parserText
                installFailed -> context.getString(AppR.string.install_fail)
                else -> context.getString(AppR.string.update_fail)
            }
            failed(message, list.size > 1)
        }
    }

    /**
     * Fetches the script source ("userscript://" ids are local-only and just finish; network urls are downloaded with
     * progress; anything else is read as a local uri), parses it with the app language and saves it over [item].
     */
    private fun CoroutineScope.updateScript(context: Context?, item: ChildItem): ItemResult {
        val source = item.path ?: return ItemResult(false)
        if (source.startsWith("userscript://")) {
            totalBytes = 1
            doneBytes = 1
            scriptId = item.id
            return ItemResult(true)
        }
        val sourceText: String?
        if (URLUtil.isNetworkUrl(source)) {
            sourceText = downloadSource(context, source)
            if (sourceText.isNullOrEmpty()) return ItemResult(false)
            val size = max(totalBytes, doneBytes)
            totalBytes = size
            doneBytes = size
        } else {
            sourceText = try {
                FileNames.readTextFile(context, StreamUtil.openUriInput(context, source), false)
            } catch (_: Exception) {
                null
            }
            if (sourceText.isNullOrEmpty()) return ItemResult(false, errorRes = AppR.string.invalid_path)
            totalBytes = 1
            doneBytes = 1
        }
        if (scriptLang.isNullOrEmpty()) {
            val locale = MainApp.currentLocale()
            val language = locale.language
            if (!language.isNullOrEmpty()) {
                val lower = language.lowercase()
                val country = locale.country
                scriptLang = lower
                scriptLocale = if (country.isNullOrEmpty()) null else lower + "-" + country.lowercase()
            }
        }
        val script = Script.parse(context, source, item.name, sourceText, scriptLang, scriptLocale, true)
        val parserText = Script.pendingText
        Script.pendingText = null
        if (script == null) return ItemResult(false, parserText = parserText)
        val saved = DbBookScript.saveScript(context, script, item, scriptLang, scriptLocale)
            ?: return ItemResult(false, parserText = parserText)
        val data = DataBookScript.instance(context)
        if (!data.itemIds.isNullOrEmpty()) {
            data.putItem(saved)
        }
        scriptId = saved.id
        return ItemResult(true)
    }

    /** Downloads [url] as text with progress; null when it failed or was cancelled. */
    private fun CoroutineScope.downloadSource(context: Context?, url: String): String? {
        closeStreams(true)
        if (context == null) return null
        val conn = AppIntents.openBrowserConnection(context, url) ?: return null
        connection = conn
        var text: String? = null
        try {
            conn.doInput = true
            conn.connect()
            totalBytes = conn.contentLengthLong.coerceAtLeast(0)
            doneBytes = 0
            inStream = conn.inputStream
            reader = UnicodeReader(inStream, conn.contentEncoding)
            val chars = CharArray(4096)
            var sb: StringBuilder? = null
            var lastPost: Long = 0
            while (isActive) {
                val n = reader?.reader?.read(chars, 0, 4096) ?: -1
                if (n == -1 || !isActive) break
                if (n > 0) {
                    if (sb == null) sb = StringBuilder()
                    sb.append(chars, 0, n)
                }
                doneBytes += n.toLong()
                val now = System.currentTimeMillis()
                if (lastPost == 0L || now - lastPost > 500) {
                    if (appContext == null) break
                    ui.post(progressTickTask())
                    lastPost = now
                }
            }
            text = sb?.toString()
        } catch (_: Exception) {
            text = null
        }
        closeStreams(true)
        return text
    }
    init {
        var scriptItems = list
        var item = childItem
        if (scriptItems == null) {
            if (item == null && !path.isNullOrEmpty()) {
                item = ChildItem()
                item.path = path
                item.name = scriptNameFor(this.appContext, path)
                this.installFailed = true
            }
            if (item != null) {
                scriptItems = ArrayList<ChildItem?>()
                scriptItems.add(item)
            }
        }
        this.scriptItems = scriptItems
        setSheet {
            Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp)) {
                Text(
                    nameText ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f),
                )
                Text(countText, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp))
            }
            val fail = failText
            if (fail != null) {
                Text(fail, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth().padding(24.dp))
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
        val list = scriptItems
        if (list == null || itemIndex >= list.size) {
            showToast(appContext, AppR.string.success)
            dismiss()
            return
        }
        startUpdate()
    }

    fun closeStreams(disconnect: Boolean) {
        reader?.let { unicodeReader ->
            try {
                unicodeReader.close()
            } catch (_: Exception) {
            }
            reader = null
        }
        inStream?.let { inputStream ->
            try {
                inputStream.close()
            } catch (_: Exception) {
            }
            inStream = null
        }
        val httpURLConnection = connection
        if (disconnect) {
            if (httpURLConnection != null) {
                httpURLConnection.disconnect()
                connection = null
                return
            }
            return
        }
        connection = null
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
        val listener = editListener
        editListener = null
        if (listener != null && scriptId > 0) listener.onSaved(scriptId, null, null)
        appContext = null
        scriptItems = null
        super.dismiss()
    }

    companion object {
    }
}
