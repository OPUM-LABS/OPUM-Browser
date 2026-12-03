package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.isStopLabel
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.ViewItemListener
import ch.opumlabs.opumbrowser.main.MainItem
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import ch.opumlabs.opumbrowser.data.DataUtil.removePath
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainItem.ViewItem
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.FileNames.isReadableFile
import ch.opumlabs.opumbrowser.main.TextFormat.countLabel
import ch.opumlabs.opumbrowser.main.TextFormat.durationTextLong


import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.main.StreamUtil
import ch.opumlabs.opumbrowser.main.TextFormat
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Deletes files (download list [listType] = 31, album / PDF / ZIP / other lists): header with the file's thumbnail or type
 * icon and name (or "n items"), Delete; while deleting: Total n / m with a progress bar, failures and the estimated
 * time left, Cancel / Canceling; with failures afterwards: Total / Fail / Success and OK. The delete loop ([startDelete],
 * one file after another, list data updated) is the old code; [FileDeleteListener] hears the start and the result.
 * Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogFileDelete(
    activity: Activity?,
    listType: Int,
    list: MutableList<ChildItem?>?,
    fileDeleteListener: FileDeleteListener?,
) : ComposeBottomDialog(activity) {
    var failCount: Int = 0
    var totalBytes: Long = 0
    var startTime: Long = 0
    var headPath: String? = null
    var lastPath: String? = null
    var headItem: ChildItem? = null
    var headFixed: Boolean = false
    var mainBusy: Boolean = false
    var appContext: Context? = null
    var listType: Int = listType
    var deleteItems: MutableList<MainItem.ChildItem?>? = null
    var headColor: Int = MainConst.ICON_LIGHT
    var headIconRes: Int = when (listType) {
        ListKind.ALBUM -> AppR.drawable.outline_local_library_black_24
        ListKind.PDF -> AppR.drawable.outline_picture_as_pdf_black_24
        ListKind.ARCHIVE -> AppR.drawable.outline_folder_zip_black_24
        else -> AppR.drawable.outline_draft_black_24
    }
    var deleteListener: FileDeleteListener? = null
    private var deleteJob: Job? = null
    var totalCount: Int = 0
    var doneCount: Int = 0

    private var headIcon by mutableIntStateOf(0)
    private var headBitmap by mutableStateOf<Bitmap?>(null)
    private var headName by mutableStateOf("")
    private var running by mutableStateOf(false)
    private var resultShown by mutableStateOf(false)
    private var countText by mutableStateOf("")
    private var progress by mutableFloatStateOf(0f)
    private var progressMax by mutableIntStateOf(1)
    private var failText by mutableStateOf("0")
    private var failRed by mutableStateOf(false)
    internal var etaText by mutableStateOf("0:00:00")
    private var resTotal by mutableStateOf("")
    private var resFail by mutableStateOf("")
    private var resOk by mutableStateOf("")
    private var mainRes by mutableIntStateOf(AppR.string.delete)
    private var mainEnabled by mutableStateOf(true)

    /**
     * Deletes the selected files one by one (a file that no longer exists counts as deleted), removing them from the
     * list data and showing the progress; [FileDeleteListener] hears the start and the result (a cancel counts as ok).
     */
    private fun startDelete() {
        val items = deleteItems?.let { ArrayList(it) }
        val context = appContext
        val type = listType
        totalCount = 0
        doneCount = 0
        failCount = 0
        totalBytes = 0L
        startTime = System.currentTimeMillis()
        lastPath = null
        deleteListener?.onCancelled()
        deleteJob = taskScope.launch {
            try {
                if (!items.isNullOrEmpty()) {
                    totalCount = items.size
                    totalBytes = items.size.toLong()
                    showCounts()
                    for (item in items) {
                        ensureActive()
                        val path = item?.path
                        if (path.isNullOrEmpty()) continue
                        showFile(path, item.name)
                        val deleted = offMain(context, "DialogFileDelete.delete") {
                            val gone = StreamUtil.deleteUri(context, path) || !FileNames.isReadableFile(context, path)
                            if (gone) removePath(context, type, path)
                            gone
                        }
                        doneCount++
                        if (!deleted) failCount++
                        showCounts()
                    }
                }
            } catch (e: CancellationException) {
                deleteListener?.onDeleted(true)
                throw e
            }
            etaText = "0:00:00"
            val ok = failCount == 0
            deleteListener?.onDeleted(ok)
            if (ok) {
                showToast(appContext, AppR.string.deleted)
                return@launch
            }
            if (appContext != null) showResult()
        }
    }

    /** Header follows the file being deleted (unless it shows the one file with its thumbnail). */
    private fun showFile(path: String, name: String?) {
        if (path != lastPath) {
            lastPath = path
            if (!headFixed && path != headPath) setHead(headIconRes, null, name)
        }
        tick()
    }

    /** Total, progress, failures and the time left. */
    private fun showCounts() {
        if (doneCount > totalCount) doneCount = totalCount
        if (failCount > totalCount) failCount = totalCount
        countText = TextFormat.countLabel(doneCount, totalCount)
        progressMax = totalCount
        tick()
        failText = failCount.toString()
        failRed = failCount > 0
        running = true
        setCanceledOnTouchOutside(false)
    }

    internal fun tick() {
        progress = doneCount.toFloat()
        if (doneCount > 0) {
            val elapsed = System.currentTimeMillis() - startTime
            val left = ((totalBytes - doneCount.toLong()) * elapsed) / doneCount.toLong()
            etaText = TextFormat.durationTextLong(if (left <= 0 || left >= 1000) left else 1000L)
        }
    }

    internal fun setHead(icon: Int, bitmap: Bitmap?, name: String?) {
        headIcon = icon
        headBitmap = bitmap
        headName = name ?: ""
    }

    internal fun showResult() {
        var fail = failCount
        if (fail > totalCount) {
            failCount = totalCount
            fail = totalCount
        }
        doneCount = totalCount - fail
        resTotal = totalCount.toString()
        resFail = failCount.toString()
        resOk = doneCount.toString()
        running = false
        resultShown = true
        mainRes = AppR.string.ok
        mainEnabled = true
        setCanceledOnTouchOutside(true)
    }

    interface FileDeleteListener {
        fun onCancelled()
        fun onDeleted(isOk: Boolean)
    }

    init {
        if (!list.isNullOrEmpty()) {
            appContext = context
            deleteItems = list
            deleteListener = fileDeleteListener
            setupHead(list)
            countText = TextFormat.countLabel(0, list.size)
            progressMax = list.size
        }
        setSheet {
            Row(
                Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val bmp = headBitmap
                val mod = Modifier.size(40.dp).clip(CircleShape)
                if (bmp != null) {
                    Image(bmp.asImageBitmap(), contentDescription = null, modifier = mod, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
                } else if (headIcon != 0) {
                    Box(mod.background(MaterialTheme.colorScheme.secondaryContainer), contentAlignment = Alignment.Center) {
                        Icon(painterResource(headIcon), contentDescription = null, modifier = Modifier.size(24.dp))
                    }
                }
                Text(
                    headName, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(start = 16.dp),
                )
            }
            if (running) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Pair(stringResource(AppR.string.total), countText)
                    LinearProgressIndicator(
                        progress = { (progress / progressMax.coerceAtLeast(1)).coerceIn(0f, 1f) },
                        modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                    )
                    Pair(stringResource(AppR.string.fail), failText, failRed)
                    Pair(stringResource(AppR.string.estimated), etaText)
                }
            } else if (resultShown) {
                Column(Modifier.fillMaxWidth().padding(horizontal = 24.dp)) {
                    Pair(stringResource(AppR.string.total), resTotal)
                    Pair(stringResource(AppR.string.fail), resFail, failCount > 0)
                    Pair(stringResource(AppR.string.success), resOk)
                }
            }
            DialogButtonRow {
                DialogButton(
                    stringResource(mainRes), { onMain() }, enabled = mainEnabled,
                    filled = !isStopLabel(mainRes), danger = mainRes == AppR.string.delete,
                )
            }
        }
        show()
    }

    @Composable
    private fun Pair(label: String, value: String, red: Boolean = false) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(
                value, style = MaterialTheme.typography.bodyLarge,
                color = if (red) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
        }
    }

    private fun onMain() {
        if (resultShown) {
            dismiss()
            return
        }
        if (deleteJob.running) {
            cancelDelete()
            return
        }
        if (mainBusy) return
        mainBusy = true
        running = true
        mainRes = AppR.string.cancel
        setCanceledOnTouchOutside(false)
        startDelete()
        mainBusy = false
    }

    /** Cancel: stops the running delete ("Canceling"), or closes. */
    fun cancelDelete() {
        if (!deleteJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        deleteJob?.cancel()
    }

    /** Header: one file (thumbnail through the image loader for media) or "n items". */
    fun setupHead(list: MutableList<ChildItem?>?) {
        if (headFixed) return
        var item = headItem
        if (item == null && list != null) {
            (list[0])?.let { first ->
                val head = ChildItem()
                headItem = head
                head.count = list.size
                head.itemType = first.itemType
                head.path = first.path
                head.id = first.id
                head.filePath = first.filePath
                if (head.count == 1) {
                    head.iconColor = first.iconColor
                    head.iconRes = first.iconRes
                    head.name = first.name
                } else {
                    head.iconColor = headColor
                    head.iconRes = headIconRes
                    val sb = StringBuilder()
                    sb.append(head.count)
                    head.name = sb.append(appContext?.getString(AppR.string.items).orEmpty()).toString()
                }
                item = head
            }
        }
        if (item == null) return
        setHead(item.iconRes, null, item.name)
        if (item.count != 1) return
        headFixed = true
        headPath = item.path
        val itemType = item.itemType
        if (itemType !in 1..6 && itemType != 11) return
        val viewItem = ViewItem()
        viewItem.itemType = item.itemType
        viewItem.url = item.path
        viewItem.filePath = item.filePath
        viewItem.cacheType = 2
        val name = item.name
        val icon = item.iconRes
        ch.opumlabs.opumbrowser.glide.ThumbLoader.loadFor(viewItem, android.widget.ImageView(context), object : ViewItemListener {
                override fun onFailed(viewItem: MainItem.ViewItem?, view: View?, failReason: Exception?) {}
                override fun onComplete(viewItem: MainItem.ViewItem?, view: View?, bitmap: Bitmap?) {
                    if (ImageUtil.isBitmapOk(bitmap)) setHead(icon, bitmap, name)
                }
            })
    }

    override fun cancel() {
        cancelDelete()
    }

    override fun canCancelFromScrim(): Boolean = !deleteJob.running

    override fun dismiss() {
        deleteJob?.cancel()
        appContext = null
        deleteItems = null
        deleteListener = null
        super.dismiss()
    }

    companion object {
    }
}
