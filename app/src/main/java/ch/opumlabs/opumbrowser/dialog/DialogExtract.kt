package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.isStopLabel
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainItem
import android.content.Context
import android.database.Cursor
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import android.widget.ImageView.ScaleType
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.R as AppR
import ch.opumlabs.opumbrowser.compress.Compress
import ch.opumlabs.opumbrowser.compress.CompressUtil.CompressListener
import ch.opumlabs.opumbrowser.dialog.DialogSetFull.DialogApplyListener
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.main.MainUriDoc
import ch.opumlabs.opumbrowser.main.MainUriVol
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.view.MyRoundImage
import java.util.Locale
import ch.opumlabs.opumbrowser.main.ScreenUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Extract archives ([list], list type [itemType]) into folder [targetFolder] (album / PDF / archive list > Extract): one row per archive
 * with its icon and name and a "Sub folder" name field (unique within the folder: "name (2)"…); Extract runs them one
 * after another ([extractArchive], `Compress`): Current file + % with a bar, Total n / m with a bar, Fail, Estimated; then
 * per archive Total / Fail / Success. All OK closes with "Success", otherwise OK. Cancel / Canceling while working.
 * [DialogApplyListener] hears the start (to refresh the list). Compose now (on [ComposeBottomDialog]).
 */
class DialogExtract(
    mainListAlbum: android.app.Activity?,
    itemType: Int,
    list: MutableList<ChildItem?>?,
    targetFolder: String?,
    dialogApplyListener: DialogApplyListener?,
) : ComposeBottomDialog(mainListAlbum) {
    /** Entries in the current archive / done / failed. */
    var totalFiles: Int = 0
    var doneFiles: Int = 0
    var archiveIndex: Int = 0
    /** True once any archive of this run failed (archiveIndex only counts the current one). */
    var anyFailed: Boolean = false
    var progressRow: Int = 0
    var progressBase: Int = 0
    var startTime: Long = 0
    var currentEntry: String? = null
    var rowsFolder: String? = null
    var takenNames: ArrayList<String?>? = null
    var progressPosted: Boolean = false
    var listLoader: MainListLoader? = null
    var mainBusy: Boolean = false
    var appContext: Context? = null
    var itemType: Int = 0
    var compressListener: CompressListener? = null
    var items: MutableList<MainItem.ChildItem?>? = null
    var targetFolder: String? = null
    var applyListener: DialogApplyListener? = null
    var targetNames: Array<String?>? = null
    private var extractJob: Job? = null
    /** Archive being extracted. */
    var rowIndex: Int = 0

    /** One archive row. */
    class Row(val name: String) {
        var icon by mutableStateOf<Bitmap?>(null)
        var title by mutableStateOf(name)
        var field by mutableStateOf("")
        var phase by mutableIntStateOf(0) // 0 name, 1 working, 2 result
        var current by mutableStateOf("")
        var currentPct by mutableStateOf("0.00%")
        var currentBar by mutableFloatStateOf(0f)
        var totalText by mutableStateOf("")
        var totalBar by mutableFloatStateOf(0f)
        var failText by mutableStateOf("0")
        var estText by mutableStateOf("")
        var rTotal by mutableStateOf("")
        var rFail by mutableStateOf("")
        var rOk by mutableStateOf("")
        var failed by mutableStateOf(false)
        var image: MyRoundImage? = null
    }

    private val rows = mutableStateListOf<Row>()
    private var loading by mutableStateOf(true)
    private var running by mutableStateOf(false)
    private var mainRes by mutableIntStateOf(AppR.string.extract)
    private var mainEnabled by mutableStateOf(true)
    private var finished = false

    private val ui = android.os.Handler(android.os.Looper.getMainLooper())

    init {
        compressListener = object : CompressListener {
            override fun onDone(path: String?, isOk: Boolean) {
                if (!extractJob.running) return
                doneFiles++
                if (!isOk) archiveIndex++
                val index = rowIndex
                val name = FileNames.parentPathOf(appContext, path)
                ui.post { showProgress(name, true, index) }
            }

            override fun onEntry(entryName: String?) {
                if (!extractJob.running || entryName.isNullOrEmpty()) return
                val name = FileNames.parentPathOf(appContext, entryName)
                ui.post {
                    val row = rows.getOrNull(rowIndex) ?: return@post
                    currentEntry = entryName
                    progressRow = rowIndex
                    progressBase = doneFiles
                    row.current = name ?: ""
                    row.currentPct = "0.00%"
                    row.currentBar = 0f
                }
            }

            override fun onProgress(entryName: String?, total: Long, done: Long) {
                if (!extractJob.running || entryName.isNullOrEmpty()) {
                    progressPosted = false
                    return
                }
                if (progressPosted) return
                progressPosted = true
                ui.post {
                    val row0 = rows.getOrNull(rowIndex)
                    if (row0 == null) {
                        progressPosted = false
                        return@post
                    }
                    if (currentEntry.isNullOrEmpty() || currentEntry != entryName) {
                        currentEntry = entryName
                        progressRow = rowIndex
                        progressBase = doneFiles
                        row0.current = FileNames.parentPathOf(appContext, entryName) ?: ""
                    }
                    var pct = if (total > 0) (done.toFloat() / total) * 100.0f else 0.0f
                    if (pct > 100.0f) pct = 100.0f
                    val row = rows.getOrNull(progressRow) ?: row0
                    row.currentPct = String.format(Locale.US, "%.2f", pct) + "%"
                    row.currentBar = pct / 100f
                    val filesDone = pct / 100.0f + progressBase
                    if (totalFiles > 0) row.totalBar = (filesDone / totalFiles).coerceIn(0f, 1f)
                    if (filesDone > 0f && totalFiles > 0) {
                        var left = (((totalFiles - filesDone) * (System.currentTimeMillis() - startTime)) / filesDone).toLong()
                        if (left in 1..999) left = 1000
                        row.estText = TextFormat.durationTextLong(left)
                    }
                    progressPosted = false
                }
            }

            override val isCancelled: Boolean
                get() = !extractJob.running
        }
        if (!targetFolder.isNullOrEmpty() && !list.isNullOrEmpty()) {
            appContext = context
            this.itemType = itemType
            items = list
            this.targetFolder = targetFolder
            applyListener = dialogApplyListener
            targetNames = arrayOfNulls(list.size)
            listLoader = MainListLoader(context, false, object : ListLoadListener {
                override fun onFailed(childItem: ChildItem?, view: View?) {}
                override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                    if (view !is MyRoundImage) return
                    if (childItem == null) {
                        return
                    }
                    if (childItem.itemType == 4) view.setBackColor(MainConst.ICON_LIGHT)
                    view.usePath(null, true)
                    view.setImageBitmap(bitmap)
                    rows.firstOrNull { it.image === view }?.let { refreshIcon(it) }
                }
            })
            setSheet {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
                    rows.forEachIndexed { index, row ->
                        if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 24.dp))
                        RowView(row)
                    }
                }
                if (loading) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 16.dp))
                }
                DialogButtonRow {
                    DialogButton(stringResource(mainRes), { onMain() }, enabled = mainEnabled && !loading, filled = !isStopLabel(mainRes))
                }
            }
            show()
            runInBackground(Runnable { buildRows() })
        }
    }

    @Composable
    private fun RowView(row: Row) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp)) {
            androidx.compose.foundation.layout.Row(verticalAlignment = Alignment.CenterVertically) {
                val bmp = row.icon
                if (bmp != null) Image(bmp.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp))
                Text(
                    row.title, maxLines = 2, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
                    modifier = Modifier.padding(start = 16.dp),
                )
            }
            when (row.phase) {
                0 -> OutlinedTextField(
                    value = row.field,
                    onValueChange = { row.field = it },
                    label = { Text(stringResource(AppR.string.sub_dir)) },
                    singleLine = true,
                    enabled = !running,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                )
                1 -> {
                    Line(stringResource(AppR.string.current), row.current)
                    Line("", row.currentPct)
                    LinearProgressIndicator(progress = { row.currentBar }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    Line(stringResource(AppR.string.total), row.totalText)
                    LinearProgressIndicator(progress = { row.totalBar }, modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp))
                    Line(stringResource(AppR.string.fail), row.failText, red = row.failText != "0")
                    Line(stringResource(AppR.string.estimated), row.estText)
                }
                else -> {
                    Line(stringResource(AppR.string.total), row.rTotal)
                    Line(stringResource(AppR.string.fail), row.rFail, red = row.failed)
                    Line(stringResource(AppR.string.success), row.rOk)
                }
            }
        }
    }

    @Composable
    private fun Line(label: String, value: String, red: Boolean = false) {
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            Text(
                value, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium,
                color = if (red) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    /** Suggested sub-folder names, unique in the target folder (old naming rules). */
    private fun buildRows() {
        val list = items ?: return
        val names = ArrayList<String>()
        for (idx in list.indices) {
            val child = itemAt(idx)
            var name = FileNames.safeFileName(FileNames.stripExtension(child?.name)) ?: ""
            val folder = targetFolder
            if (!folder.isNullOrEmpty() && !name.isNullOrEmpty()) {
                if (folder != rowsFolder) {
                    rowsFolder = folder
                    val existing = listNames(appContext, folder)
                    takenNames = if (existing.isNullOrEmpty()) null else ArrayList<String?>(existing.mapNotNull { it?.lowercase() })
                }
                val taken = takenNames
                if (taken != null && taken.contains(name.lowercase())) {
                    var base = name
                    var n = 1
                    val open = name.lastIndexOf(" (")
                    if (name.endsWith(")") && open != -1 && open < name.length - 3) {
                        try {
                            n = name.substring(open + 2, name.length - 1).toInt()
                            base = name.substring(0, open)
                        } catch (_: NumberFormatException) {
                            n = 1
                        }
                    }
                    var cand: String
                    do {
                        n++
                        cand = "$base ($n)"
                    } while (taken.contains(cand.lowercase()))
                    taken.add(cand.lowercase())
                    name = cand
                }
            }
            names.add(name)
        }
        ui.post {
            if (appContext == null) return@post
            for (idx in list.indices) {
                val child = itemAt(idx)
                val row = Row(child?.name ?: "")
                row.field = names[idx]
                targetNames?.set(idx, names[idx])
                val size = MainApp.dp40
                val image = MyRoundImage(context)
                image.setScaleType(ScaleType.CENTER_CROP)
                image.setCircleRadius(size / 2.0f)
                image.measure(View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(size, View.MeasureSpec.EXACTLY))
                image.layout(0, 0, size, size)
                row.image = image
                rows.add(row)
                loadIcon(image, idx)
                refreshIcon(row)
            }
            loading = false
        }
    }

    private fun refreshIcon(row: Row) {
        row.icon = ScreenUtil.viewSnapshot(row.image, 1.0f)
    }

    private fun listNames(context: Context?, tree: String?): ArrayList<String?>? {
        if (context == null || tree.isNullOrEmpty()) return null
        var cursor: Cursor? = null
        var names: ArrayList<String?>? = null
        try {
            val uri = Uri.parse(tree)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri))
            cursor = context.contentResolver.query(children, arrayOf<String?>("_display_name"), null, null, null)
            if (cursor != null && cursor.moveToFirst()) {
                val col = cursor.getColumnIndex("_display_name")
                names = ArrayList<String?>()
                do {
                    val name = cursor.getString(col)
                    if (!name.isNullOrEmpty()) names.add(name)
                } while (cursor.moveToNext())
            }
        } catch (e: Exception) {
            AppLog.skipped("DialogExtract.listNames", e)
        }
        cursor?.close()
        return names
    }

    private fun onMain() {
        if (finished) {
            dismiss()
            return
        }
        if (extractJob.running) {
            cancelExtract()
            return
        }
        if (mainBusy) return
        mainBusy = true
        startExtract()
        mainBusy = false
    }

    fun itemAt(pos: Int): ChildItem? {
        val list = items ?: return null
        if (pos < 0 || pos >= list.size) return null
        val child = list[pos] ?: return null
        return if (child.path.isNullOrEmpty()) null else child
    }

    /** Extract: checks the sub-folder names, then starts with the first archive. */
    fun startExtract() {
        val names = targetNames ?: return
        for (idx in rows.indices) {
            val name = rows[idx].field.trim { it <= ' ' }
            names[idx] = name
            if (name.isNullOrEmpty()) {
                showToast(appContext, AppR.string.input_name)
                return
            }
        }
        applyListener?.onApply()
        running = true
        rowIndex = 0
        anyFailed = false
        val child = itemAt(0) ?: return
        extractJob?.cancel()
        ui.post { start(child.path, child.name) }
    }

    private fun start(path: String?, title: String?) {
        extractJob?.cancel()
        totalFiles = 0
        doneFiles = 0
        archiveIndex = 0
        startTime = System.currentTimeMillis()
        currentEntry = null
        working(rowIndex)
        extractJob = taskScope.launch {
            val extracted = try {
                offMain(appContext, "DialogExtract.extract") { extractArchive(path) }
            } catch (e: CancellationException) {
                dismiss()
                throw e
            }
            showArchiveResult(title, extracted)
        }
    }

    /** Cancel: stops ("Canceling"), or closes. */
    fun cancelExtract() {
        if (!extractJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        extractJob?.cancel()
    }

    /** Progress of archive [index]: [done] = an entry finished ([str] its name). */
    fun showProgress(current: String?, done: Boolean, index: Int) {
        val row = rows.getOrNull(index) ?: return
        if (done) {
            row.current = current ?: ""
            row.currentPct = "100.00%"
            row.currentBar = 1f
        }
        row.totalText = "$doneFiles / $totalFiles"
        if (totalFiles > 0) row.totalBar = (doneFiles.toFloat() / totalFiles).coerceIn(0f, 1f)
        if (doneFiles > 0 && totalFiles > 0) {
            var left = (((totalFiles - doneFiles).toFloat() * (System.currentTimeMillis() - startTime)) / doneFiles).toLong()
            if (left in 1..999) left = 1000
            row.estText = TextFormat.durationTextLong(left)
        }
        row.failText = archiveIndex.toString()
    }

    /** Icon of archive [idx] (old rules: thumbnail via the list loader, else its type icon). */
    fun loadIcon(myRoundImage: MyRoundImage?, idx: Int) {
        if (myRoundImage == null) return
        val list = items
        if (list == null || idx < 0 || idx >= list.size) {
            myRoundImage.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_local_library_black_24)
            return
        }
        var child = list[idx]
        if (child == null) {
            myRoundImage.showIcon(MainConst.ICON_LIGHT, AppR.drawable.outline_local_library_black_24)
            return
        }
        val itemTypeNow = child.itemType
        if (itemTypeNow != 1 && itemTypeNow != 2 && itemTypeNow != 3 && itemTypeNow != 4 && itemTypeNow != 5 && itemTypeNow != 6 && itemTypeNow != 11) {
            myRoundImage.showIcon(child.iconColor, child.iconRes)
            return
        }
        if (itemTypeNow == 11) {
            val copy = ChildItem()
            copy.listType = itemType
            copy.itemType = itemTypeNow
            copy.path = child.filePath
            copy.filePath = child.filePath
            copy.id = child.id
            copy.position = child.position
            copy.iconColor = child.iconColor
            copy.iconRes = child.iconRes
            child = copy
        }
        if (child.path.isNullOrEmpty()) {
            myRoundImage.showIcon(child.iconColor, child.iconRes)
            return
        }
        val cached = MainListLoader.cachedIconFor(child)
        if (ImageUtil.isBitmapOk(cached)) {
            if (child.itemType == 4) myRoundImage.setBackColor(MainConst.ICON_LIGHT)
            myRoundImage.setImageBitmap(cached)
        } else {
            val loader = listLoader ?: return
            myRoundImage.showIcon(child.iconColor, child.iconRes)
            myRoundImage.setTag(child.position)
            loader.enqueue(child, myRoundImage)
        }
    }

    internal fun working(index: Int) {
        val row = rows.getOrNull(index) ?: return
        row.phase = 1
        row.totalText = "0 / 0"
        row.totalBar = 0f
        row.currentBar = 0f
        row.failText = "0"
        row.estText = ""
        mainRes = AppR.string.cancel
        mainEnabled = true
        setCanceledOnTouchOutside(false)
    }

    internal fun result(index: Int, title: String?, total: Int, fail: Int, ok: Int) {
        val row = rows.getOrNull(index) ?: return
        if (title != null) row.title = title
        row.rTotal = total.toString()
        row.rFail = fail.toString()
        row.rOk = ok.toString()
        row.failed = fail > 0
        row.phase = 2
    }

    internal fun done() {
        running = false
        finished = true
        mainRes = AppR.string.ok
        mainEnabled = true
        setCanceledOnTouchOutside(true)
    }

    override fun cancel() {
        cancelExtract()
    }

    override fun canCancelFromScrim(): Boolean = !extractJob.running

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        extractJob?.cancel()
        listLoader?.release()
        listLoader = null
        rows.forEach { it.image?.release(); it.image = null }
        appContext = null
        applyListener = null
        items = null
        super.dismiss()
    }

    /** Extracts archive [path] into its sub-folder of [targetFolder]; false when it could not be opened or was empty. */
    private fun extractArchive(path: String?): Boolean {
        if (path.isNullOrEmpty() || targetFolder.isNullOrEmpty()) return false
        val compress = Compress.create(appContext, 3, path, null)
        try {
            compress.charsetName = MainConst.defaultCharset
            compress.password = "debug_logger_tag"
            if (!compress.open()) {
                archiveIndex = 1
                return false
            }
            val count = compress.entryCount()
            totalFiles = count
            if (count == 0) {
                archiveIndex = 1
                return false
            }
            val row = rowIndex
            ui.post { if (extractJob.running) showProgress(null, false, row) }
            val ctx = appContext
            val dir = targetFolder
            val sub = targetNames?.get(row) ?: return false
            val target = if (MainUri.isContentUri(dir)) MainUriDoc.findChild(ctx, dir, sub) else MainUriVol.findMediaUri(ctx, dir, sub)
            if (target.isNullOrEmpty()) return false
            return compress.extractTo(target, compressListener)
        } finally {
            compress.release()
        }
    }

    /** Shows the result of the archive at [rowIndex], then goes on with the next one or finishes. */
    private fun showArchiveResult(title: String?, extracted: Boolean) {
        val index = rowIndex
        val total = totalFiles
        if (total == 0) {
            result(index, title, 1, 1, 0)
        } else {
            if (!extracted) {
                if (doneFiles > total) doneFiles = total
                archiveIndex = (total - doneFiles) + archiveIndex
            }
            if (archiveIndex > total) archiveIndex = total
            result(index, title, total, archiveIndex, total - archiveIndex)
        }
        if (total == 0 || archiveIndex > 0) anyFailed = true
        val next = index + 1
        rowIndex = next
        val child = itemAt(next)
        if (child != null && !child.path.isNullOrEmpty()) {
            ui.post { start(child.path, child.name) }
            return
        }
        if (!anyFailed) {
            showToast(appContext, AppR.string.success)
            dismiss()
            return
        }
        done()
    }

    companion object {
    }
}
