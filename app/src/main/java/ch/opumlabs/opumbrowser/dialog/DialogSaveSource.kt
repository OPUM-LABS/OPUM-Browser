package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.async.offMain
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.dialog.DialogDownPage.DownPageListener
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.subtitle.Subtitle
import java.io.BufferedWriter
import java.io.OutputStreamWriter
import java.nio.charset.StandardCharsets
import java.util.Scanner
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Save text as a file (page source viewer, reader, text viewer): header with a note icon and title [pageTitle], the name
 * (title, ".txt" unless it already ends in a subtitle / text extension) and save location; Save writes [list] (lines)
 * or [sourceText] in the background (with a progress bar and Cancel), records the download and hands the file name to
 * [DownPageListener]; a failure shows "Fail" and Retry. Folder picker results come through [onPickResult]. Compose now (on
 * [SaveFolderDialog]); same constructor, shows itself.
 */
class DialogSaveSource(
    mainActivity: android.app.Activity?,
    pageTitle: String?,
    sourceText: String?,
    list: MutableList<String?>?,
    downPageListener: DownPageListener?,
) : SaveFolderDialog(mainActivity, null) {
    var pageListener: DownPageListener? = downPageListener
    private var saveJob: Job? = null
    var pageTitle: String? = pageTitle
    var sourceText: String? = sourceText
    var sourceLines: MutableList<String?>? = list

    init {
        start()
    }

    override fun prepare(): String? = FileNames.safeTitleFileName(186, pageTitle, "Source")

    override fun suggestedWithExt(cleaned: String?): String? {
        if (cleaned.isNullOrEmpty()) return FileNames.replaceExt(cleaned, ".txt")
        for (index in 0..9) {
            if (cleaned.endsWith(Subtitle.DOT_EXTENSIONS[index])) return cleaned
        }
        return FileNames.replaceExt(cleaned, ".txt")
    }

    @Composable
    override fun ColumnScope.Header() {
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                Icon(painterResource(AppR.drawable.outline_sticky_note_black_24), contentDescription = null, modifier = Modifier.size(24.dp))
            }
            Text(
                pageTitle ?: "", maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }

    internal fun working(on: Boolean) {
        busy = on
        mainRes = if (on) AppR.string.cancel else AppR.string.save
        mainEnabled = true
        setCanceledOnTouchOutside(!on)
    }

    internal fun failed() {
        mainRes = AppR.string.retry
    }

    override fun onSave(fileName: String) {
        saveJob?.cancel()
        working(true)
        val ctx = appContext
        saveJob = taskScope.launch {
            val path = try {
                offMain(ctx, "DialogSaveSource.save") { writeSource(fileName) }
            } catch (e: CancellationException) {
                showToast(ctx, AppR.string.cancelled)
                if (isShowing) dismiss()
                throw e
            }
            if (path != null) {
                pageListener?.onSave(null, path, null)
                dismiss()
                return@launch
            }
            if (appContext == null) return@launch
            showToast(appContext, AppR.string.fail)
            working(false)
            failed()
        }
    }

    override fun onCancelWork() {
        mainEnabled = false
        mainRes = AppR.string.canceling
        saveJob?.cancel()
    }

    /** Folder picker result (request code 19). */
    fun onPickResult(requestCode: Int, resultCode: Int, intent: Intent?): Boolean = onFolderResult(requestCode, resultCode, intent)

    override fun dismiss() {
        saveJob?.cancel()
        pageListener = null
        super.dismiss()
    }

    /** Writes the text to a new file [name] in the save folder and lists it; its address, or null when it failed or stopped. */
    private fun CoroutineScope.writeSource(name: String): String? {
        val ctx = appContext ?: return null
        val uriItem = MainUri.createUri(ctx, MainUri.storageVolume(), null, name) ?: return null
        val target = uriItem.uri ?: return null
        var complete = false
        try {
            ctx.contentResolver.openOutputStream(target)?.use { out ->
                BufferedWriter(OutputStreamWriter(out, StandardCharsets.UTF_8)).use { writer ->
                    complete = writeLines(writer)
                }
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogSaveSource.writeSource", e)
            complete = false
        }
        val uriString = uriItem.uriString
        if (!complete) {
            // no empty or cut-off file stays behind after a failure or cancel
            StreamUtil.deleteUri(ctx, uriString)
            return null
        }
        MainUri.createIn(ctx, uriString, MainUri.storageVolume())?.let { item ->
            DbBookDown.addFile(ctx, uriString, null, item)
        }
        return uriString
    }

    /** Writes [sourceLines] (inner empty lines kept) or the lines of [sourceText]; false when cancelled meanwhile. */
    private fun CoroutineScope.writeLines(writer: BufferedWriter): Boolean {
        val list = sourceLines
        if (!list.isNullOrEmpty()) {
            val last = list.size - 1
            for ((index, line) in list.withIndex()) {
                if (!isActive) return false
                if (!line.isNullOrEmpty()) {
                    writer.write(line)
                    writer.write("\n")
                } else if (index != 0 && index != last) {
                    writer.write("\n")
                }
            }
            return true
        }
        val text = sourceText ?: return false
        Scanner(text).use { scanner ->
            while (scanner.hasNextLine()) {
                if (!isActive) return false
                val line = scanner.nextLine()
                if (!line.isNullOrEmpty()) writer.write(line)
                writer.write("\n")
            }
        }
        return true
    }

    companion object {
    }
}
