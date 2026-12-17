package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.ui.components.DialogButton
import ch.opumlabs.opumbrowser.ui.components.DialogButtonRow
import ch.opumlabs.opumbrowser.ui.components.isStopLabel
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.down.DownStatus
import ch.opumlabs.opumbrowser.list.ListKind
import ch.opumlabs.opumbrowser.list.FileType
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainUri
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.Bitmap
import android.net.Uri
import android.provider.DocumentsContract
import android.view.View
import ch.opumlabs.opumbrowser.compress.Compress.Companion.isSubtitleExt
import ch.opumlabs.opumbrowser.data.DataUtil
import ch.opumlabs.opumbrowser.data.DataUtil.saveFile
import ch.opumlabs.opumbrowser.data.book.DataBookDown
import ch.opumlabs.opumbrowser.db.DbUtil.existsById
import ch.opumlabs.opumbrowser.db.DbUtil.updateById
import ch.opumlabs.opumbrowser.db.book.DbBookDown
import ch.opumlabs.opumbrowser.db.book.DbBookFilter.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookPage
import ch.opumlabs.opumbrowser.db.book.DbBookQuick.Companion.iconRes
import ch.opumlabs.opumbrowser.db.book.DbBookSearch.Companion.get
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.get
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.MainListLoader
import ch.opumlabs.opumbrowser.main.MainListLoader.ListLoadListener
import ch.opumlabs.opumbrowser.main.MainUri.UriItem
import ch.opumlabs.opumbrowser.main.MainUri.splitNumber
import ch.opumlabs.opumbrowser.main.MainUri.isMediaUri
import ch.opumlabs.opumbrowser.main.MainUriDoc.uriItemFor
import ch.opumlabs.opumbrowser.main.MainUriDoc.renameNumbered
import ch.opumlabs.opumbrowser.main.MainUriVol.createUriItem
import ch.opumlabs.opumbrowser.main.MainUriVol.createNumbered
import ch.opumlabs.opumbrowser.main.FileNames.archiveIconFor
import ch.opumlabs.opumbrowser.main.FileNames.extOf
import ch.opumlabs.opumbrowser.main.FileNames.replaceExt
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.ImageUtil.isBitmapOk
import ch.opumlabs.opumbrowser.main.FileNames.safeFileName
import ch.opumlabs.opumbrowser.main.FileNames.mimeForExt

import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import ch.opumlabs.opumbrowser.main.ImageUtil
import ch.opumlabs.opumbrowser.main.FileNames

/**
 * Rename a file (download list [listType] = 31, album 1, media lists): header with the file's thumbnail or type icon and its
 * name, a name field (focused; the whole name selected for albums / saved pages, otherwise the part before the
 * extension), Rename. Checks as before (empty, > 200 bytes, ".album" / ".mht" handling, same name); [renameFile]
 * renames the document / MediaStore item and updates the lists, then [FileRenameListener.onRenamed]. While it
 * runs the button is Cancel (then "Canceling"). Compose now (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogFileRename(
    activity: Activity?,
    listType: Int,
    childItem: ChildItem?,
    fileRenameListener: FileRenameListener?,
) : ComposeBottomDialog(activity) {
    var appContext: Context? = context
    var listType: Int = listType
    var renameItem: ChildItem? = childItem
    var wholeName: Boolean = listType == ListKind.ALBUM || (listType == ListKind.DOWNLOADS && childItem?.listType == FileType.SAVED_PAGE)
    var renameListener: FileRenameListener? = fileRenameListener
    private var renameJob: Job? = null
    var listLoader: MainListLoader? = null
    var renaming: Boolean = false

    private var field by androidx.compose.runtime.mutableStateOf(androidx.compose.ui.text.input.TextFieldValue(""))
    private var thumb by androidx.compose.runtime.mutableStateOf<Bitmap?>(null)
    private var busy by androidx.compose.runtime.mutableStateOf(false)
    private var canceling by androidx.compose.runtime.mutableStateOf(false)

    /** A finished rename: the file's new address and its list type afterwards. */
    private class Renamed(val path: String?, val listType: Int)

    /**
     * Renames [target] to [name] (MediaStore item: display name and mime type; other documents: renameDocument; when that
     * fails the item is looked up by its new name), then updates the download list and database rows (list 31) and the
     * media lists (`DataUtil.saveFile`). Null when the file could not be renamed.
     */
    private fun renameFile(target: ChildItem, name: String?): Renamed? {
        val oldPath = target.path
        val context = appContext
        if (oldPath.isNullOrEmpty() || name.isNullOrEmpty() || context == null) return null
        var item: UriItem? = null
        if (MainUri.isMediaUri(oldPath)) {
            var uri: Uri? = null
            var mime: String? = null
            try {
                val ext = extOf(name)
                mime = FileNames.mimeForExt(ext)
                if (mime.isNullOrEmpty() || isSubtitleExt(ext)) {
                    mime = "application/octet-stream"
                }
                uri = Uri.parse(oldPath)
                val values = ContentValues()
                values.put("_display_name", name)
                values.put("mime_type", mime)
                if (context.contentResolver.update(uri, values, null, null) > 0) {
                    item = createUriItem(context, uri, null, null, false)
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogFileRename.renameFile", e)
            }
            if (item == null) {
                item = createNumbered(context, uri, MainUri.splitNumber(name), mime)
            }
        } else {
            var renamed: Uri? = null
            try {
                renamed = DocumentsContract.renameDocument(context.contentResolver, Uri.parse(oldPath), name)
                if (renamed != null) {
                    item = uriItemFor(context, renamed, null, false)
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogFileRename.renameFile", e)
            }
            if (item == null) {
                item = renameNumbered(context, renamed, MainUri.splitNumber(name))
            }
        }
        if (item == null) return null
        val newPath = item.uriString
        val newName = item.name
        val id = target.id
        var type = target.listType
        if (listType == ListKind.DOWNLOADS) {
            if (type == 8) {
                DataBookDown.instance(context).updateItem(id, type, newPath, newName)
                updateRow(DbBookPage.get(context).writableDatabase, "DbBookPage_table", id, newPath, newName,
                    ContentValues().also { cv -> cv.put("_path", newPath); cv.put("_name", newName) })
            } else {
                type = archiveIconFor(newPath)
                DataBookDown.instance(context).updateItem(id, type, newPath, newName)
                val values = ContentValues()
                values.put("_type", type)
                values.put("_path", newPath)
                values.put("_name", newName)
                updateRow(DbBookDown.get(context).writableDatabase, "DbBookDown_table", id, newPath, newName, values)
                val oldKind = DataUtil.fileKind(target.name)
                val newKind = DataUtil.fileKind(newName)
                if ((oldKind >= 1 && oldKind <= 3) || (newKind >= 1 && newKind <= 3)) {
                    saveFile(context, oldKind, newKind, oldPath, newPath, item)
                }
            }
        } else {
            saveFile(context, listType, DataUtil.fileKind(newName), oldPath, newPath, item)
        }
        return Renamed(newPath, type)
    }

    /** Updates row [id] when it exists and the new path/name are set. */
    private fun updateRow(db: SQLiteDatabase?, table: String?, id: Long, newPath: String?, newName: String?, values: ContentValues?) {
        if (db == null || id <= 0 || newPath.isNullOrEmpty() || newName.isNullOrEmpty()) {
            return
        }
        if (existsById(db, table, id) == 1) {
            updateById(db, table, values, id)
        }
    }

    fun startRename() {
        if (renameItem == null) {
            return
        }
        var typedName: String? = field.text.trim { it <= ' ' }
        if (typedName.isNullOrEmpty()) {
            showToast(appContext, AppR.string.input_name)
            return
        }
        val bytes: ByteArray? = typedName.toByteArray()
        if (bytes != null && bytes.size > 200) {
            showToast(appContext, AppR.string.long_name)
            return
        }
        val target = renameItem ?: return
        var oldName = target.name
        if (wholeName) {
            val ext = if (listType == ListKind.ALBUM) ".album" else ".mht"
            typedName = replaceExt(typedName, ext)
            if (typedName.isNullOrEmpty()) {
                showToast(appContext, AppR.string.input_name)
                return
            }
            oldName = "${target.name}$ext"
        } else if ("mht".equals(extOf(typedName), ignoreCase = true)) {
            showToast(appContext, AppR.string.noti_invalid)
            return
        }
        if (typedName.equals(oldName, ignoreCase = true)) {
            showToast(appContext, AppR.string.same_name)
            return
        }
        val safeName = FileNames.safeFileName(typedName)
        renameJob?.cancel()
        applyBusy(true)
        renameJob = taskScope.launch {
            try {
                // a rename cannot be stopped half way (file and rows change together): it runs to its end, and a
                // Cancel meanwhile still reports the real result, so the list shows the new name
                val done = withContext(NonCancellable) { offMain(appContext, "DialogFileRename.rename") { renameFile(target, safeName) } }
                if (done == null) {
                    showToast(appContext, AppR.string.fail)
                    // cancelled meanwhile: close as asked
                    if (!isActive) {
                        if (isShowing) dismiss()
                        return@launch
                    }
                    applyBusy(false)
                    return@launch
                }
                showToast(appContext, AppR.string.success)
                renameListener?.onRenamed(target.id, done.path, done.listType)
                // the Compose list screens do not close it themselves (the old list did)
                dismiss()
            } catch (e: CancellationException) {
                // a failure while renaming closes the sheet
                if (isShowing) dismiss()
                throw e
            }
        }
    }

    interface FileRenameListener {
        fun onRenamed(id: Long, newPath: String?, listType: Int)
    }

    init {
        val item = childItem
        if (item == null || item.path.isNullOrEmpty()) {
            // nothing to rename (old: the dialog was never shown)
            appContext = null
        } else {
            val name = item.name ?: ""
            val end = if (wholeName) name.length else name.lastIndexOf('.').let { if (it > 0) it else name.length }
            field = androidx.compose.ui.text.input.TextFieldValue(name, androidx.compose.ui.text.TextRange(0, end))
            setSheet {
                val focus = androidx.compose.runtime.remember { androidx.compose.ui.focus.FocusRequester() }
                val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
                androidx.compose.foundation.layout.Row(
                    androidx.compose.ui.Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 8.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    val bmp = thumb
                    val mod = androidx.compose.ui.Modifier.size(40.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                    if (bmp != null) {
                        androidx.compose.foundation.Image(
                            bmp.asImageBitmap(), contentDescription = null, modifier = mod,
                            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                        )
                    } else if (item.iconRes != 0) {
                        androidx.compose.foundation.layout.Box(
                            mod.background(androidx.compose.material3.MaterialTheme.colorScheme.secondaryContainer),
                            contentAlignment = androidx.compose.ui.Alignment.Center,
                        ) {
                            androidx.compose.material3.Icon(
                                androidx.compose.ui.res.painterResource(item.iconRes), contentDescription = null,
                                modifier = androidx.compose.ui.Modifier.size(24.dp),
                            )
                        }
                    }
                    androidx.compose.material3.Text(
                        name, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                        style = androidx.compose.material3.MaterialTheme.typography.bodyLarge,
                        modifier = androidx.compose.ui.Modifier.padding(start = 16.dp),
                    )
                }
                androidx.compose.material3.OutlinedTextField(
                    value = field,
                    onValueChange = { field = it },
                    enabled = !busy,
                    singleLine = true,
                    keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = androidx.compose.ui.text.input.ImeAction.Done),
                    keyboardActions = androidx.compose.foundation.text.KeyboardActions(onDone = { rename() }),
                    modifier = androidx.compose.ui.Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp)
                        .focusRequester(focus),
                )
                val label = when {
                    canceling -> AppR.string.canceling
                    busy -> AppR.string.cancel
                    else -> AppR.string.rename
                }
                DialogButtonRow {
                    DialogButton(androidx.compose.ui.res.stringResource(label), { if (busy) cancelRename() else rename() }, enabled = !canceling, filled = !isStopLabel(label))
                }
                androidx.compose.runtime.LaunchedEffect(Unit) {
                    focus.requestFocus()
                    keyboard?.show()
                }
            }
            loadThumb(item)
            show()
        }
    }

    /** Thumbnail as before: images / videos / albums etc. (list types 1..6, 11; downloads only for media). */
    private fun loadThumb(source: ChildItem) {
        if (listType == ListKind.DOWNLOADS && source.status != DownStatus.DONE) return
        val itemType = source.itemType
        if (itemType !in 1..6 && itemType != 11) return
        var item = source
        if (itemType == 11) {
            val copy = ChildItem()
            copy.listType = listType
            copy.itemType = source.itemType
            copy.path = source.filePath
            copy.filePath = source.filePath
            copy.id = source.id
            copy.position = source.position
            copy.iconColor = source.iconColor
            copy.iconRes = source.iconRes
            item = copy
        }
        if (item.path.isNullOrEmpty()) return
        val cached = MainListLoader.cachedIconFor(item)
        if (ImageUtil.isBitmapOk(cached)) {
            thumb = cached
            return
        }
        val ctx = appContext ?: return
        val target = View(ctx)
        target.setTag(item.position)
        val loader = MainListLoader(ctx, false, object : ListLoadListener {
            override fun onFailed(childItem: ChildItem?, view: View?) {}
            override fun onLoaded(childItem: ChildItem?, view: View?, bitmap: Bitmap?) {
                if (ImageUtil.isBitmapOk(bitmap)) thumb = bitmap
            }
        })
        listLoader = loader
        loader.enqueue(item, target)
    }

    private fun rename() {
        if (renaming || busy) return
        renaming = true
        startRename()
        renaming = false
    }

    /** Cancel: a running rename is finished first ("Canceling") and its result reported, otherwise closes. */
    fun cancelRename() {
        if (!renameJob.running) {
            dismiss()
            return
        }
        canceling = true
        renameJob?.cancel()
    }

    /** Busy state while the rename runs. */
    fun applyBusy(newBusy: Boolean) {
        busy = newBusy
        if (!newBusy) canceling = false
        setCanceledOnTouchOutside(!newBusy)
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        renameJob?.cancel()
        listLoader?.release()
        listLoader = null
        renameListener = null
        super.dismiss()
    }

    companion object {
    }
}
