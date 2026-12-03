package ch.opumlabs.opumbrowser.dialog

import ch.opumlabs.opumbrowser.web.START_URL
import ch.opumlabs.opumbrowser.async.offMain
import ch.opumlabs.opumbrowser.async.running
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import ch.opumlabs.opumbrowser.main.AppLog
import ch.opumlabs.opumbrowser.main.MainConst
import ch.opumlabs.opumbrowser.main.MainUtil
import ch.opumlabs.opumbrowser.data.book.DataBookLink
import ch.opumlabs.opumbrowser.db.DbUtil
import java.util.ArrayList
import ch.opumlabs.opumbrowser.R as AppR
import android.app.Activity
import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.webkit.URLUtil
import ch.opumlabs.opumbrowser.data.book.DataBookAds
import ch.opumlabs.opumbrowser.data.book.DataBookBlock
import ch.opumlabs.opumbrowser.data.book.DataBookFilter
import ch.opumlabs.opumbrowser.data.book.DataBookJava
import ch.opumlabs.opumbrowser.data.book.DataBookLink.Companion.instance
import ch.opumlabs.opumbrowser.data.book.DataBookOver
import ch.opumlabs.opumbrowser.data.book.DataBookPop
import ch.opumlabs.opumbrowser.data.book.DataBookScript
import ch.opumlabs.opumbrowser.data.book.DataBookTmem
import ch.opumlabs.opumbrowser.data.book.DataBookTrans
import ch.opumlabs.opumbrowser.db.DbSite.addPath
import ch.opumlabs.opumbrowser.db.DbUtil.updateById
import ch.opumlabs.opumbrowser.db.book.DbBookAds
import ch.opumlabs.opumbrowser.db.book.DbBookBlock
import ch.opumlabs.opumbrowser.db.book.DbBookFilter
import ch.opumlabs.opumbrowser.db.book.DbBookJava
import ch.opumlabs.opumbrowser.db.book.DbBookLink
import ch.opumlabs.opumbrowser.db.book.DbBookOver
import ch.opumlabs.opumbrowser.db.book.DbBookPop
import ch.opumlabs.opumbrowser.db.book.DbBookTmem
import ch.opumlabs.opumbrowser.db.book.DbBookTrans
import ch.opumlabs.opumbrowser.db.book.DbBookWeb.Companion.editItem
import ch.opumlabs.opumbrowser.main.MainApp
import ch.opumlabs.opumbrowser.main.MainItem.ChildItem
import ch.opumlabs.opumbrowser.main.UrlUtil.pathOfUrl
import ch.opumlabs.opumbrowser.main.TextFormat.trimTrailingSlash
import ch.opumlabs.opumbrowser.main.FileNames.filterFilePath
import ch.opumlabs.opumbrowser.main.MainUtil.showToast
import ch.opumlabs.opumbrowser.main.TextFormat.sizeLabel
import ch.opumlabs.opumbrowser.main.MainUtil.sameObject
import ch.opumlabs.opumbrowser.web.WebClean
import java.io.File

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import ch.opumlabs.opumbrowser.ui.browser.ComposeBottomDialog
import ch.opumlabs.opumbrowser.main.TextFormat

/**
 * Add / edit one entry of a site list ([urlTypeParam]: 19 ads, 20 overlay, 21 popups, 22 links, 23 blocked images (page + image
 * URL), 24 filters (name + URL, with the filter icon), 26 scripts (only hands the URL back), 27 JavaScript, 28 tab
 * memory, 29 translation) from [childItem] (row id -1 = new). Domain / URL field, Apply (Cancel / Canceling while
 * saving). Checks (empty, unsupported page, network URL, already in the list) and the save ([EntrySave]: list DB +
 * in-memory list, filter file, blocked-image map) are the old code; [EditUrlListener] hears the result. Compose now
 * (on [ComposeBottomDialog]); same constructor, shows itself.
 */
class DialogEditUrl(
    activity: Activity?,
    urlTypeParam: Int,
    childItem: ChildItem?,
    editUrlListener: EditUrlListener?,
) : ComposeBottomDialog(activity) {
    var appContext: Context? = context
    var urlType: Int = urlTypeParam
    var editListener: EditUrlListener? = editUrlListener
    var editItem: ChildItem? = childItem
    private var saveJob: Job? = null
    var applying: Boolean = false
    var webClean: WebClean? = if (urlTypeParam == 23) MainApp.webClean(context, false) else null

    private var nameField by mutableStateOf(TextFieldValue(childItem?.name ?: ""))
    private var mainField by mutableStateOf(TextFieldValue(childItem?.path ?: "", TextRange(0, (childItem?.path ?: "").length)))
    private var imageField by mutableStateOf(TextFieldValue(childItem?.name ?: ""))
    internal var busy by mutableStateOf(false)
    internal var mainRes by mutableIntStateOf(AppR.string.apply)
    private var mainEnabled by mutableStateOf(true)

    /** One save of an entry ([item]: the row being edited, id -1 for a new one) and what the listener hears afterwards. */
    private class EntrySave(var item: ChildItem?, val dbPath: String?, val dbExtra: String?) {
        var savedPath: String? = null
        var savedExtra: String? = null

        /**
         * Saves the edited entry: updates the row in place, or (for a new entry, id -1) inserts it.
         * The first field is the URL/path, the second the image URL for blocked images or the title for filters.
         * Also keeps each list's in-memory path index and the ad blocker's image map in sync.
         */
        fun run(dialog: DialogEditUrl) {
            val context = dialog.appContext
            val type = dialog.urlType
            val extra = dbExtra
            val path = dbPath ?: return
            val isNew = this.item?.id == -1L
            try {
                when (type) {
                    19 -> if (isNew) {
                        DataBookAds.instance(context).addSite(path)
                        this.item = DbBookAds.addPath(context, path)
                        DataBookAds.instance(context).putItem(this.item)
                    } else {
                        updatePath(DbBookAds.get(context).writableDatabase, "DbBookAds_table")
                        renamePath(DataBookAds.instance(context).sites, path)
                    }

                    20 -> if (isNew) {
                        addPath(DataBookOver.instance(context), path)
                        this.item = addPath(
                            DbBookOver.get(context).writableDatabase,
                            "DbBookOver_table",
                            path
                        )
                        DataBookOver.instance(context).putItem(this.item)
                    } else {
                        updatePath(DbBookOver.get(context).writableDatabase, "DbBookOver_table")
                        renamePath(DataBookOver.instance(context).paths, path)
                    }

                    21 -> if (isNew) {
                        DataBookPop.instance(context).addSite(path)
                        this.item = DbBookPop.addPath(context, path)
                        DataBookPop.instance(context).putItem(this.item)
                    } else {
                        updatePath(DbBookPop.get(context).writableDatabase, "DbBookPop_table")
                        renamePath(DataBookPop.instance(context).sites, path)
                    }

                    22 -> if (isNew) {
                        DataBookLink.instance(context).addLink(path)
                        this.item = DbBookLink.addPath(context, path)
                        DataBookLink.instance(context).putItem(this.item)
                    } else {
                        updatePath(DbBookLink.get(context).writableDatabase, "DbBookLink_table")
                        renamePath(DataBookLink.instance(context).links, path)
                    }

                    23 -> saveBlockedImage(dialog, context, path, extra, isNew)
                    24 -> if (isNew) {
                        this.item = DbBookFilter.addPathItem(context, path, extra)
                        DataBookFilter.instance(context).putItem(this.item)
                        savedPath = path
                        savedExtra = extra
                    } else {
                        val values = ContentValues()
                        values.put("_path", path)
                        values.put("_title", extra)
                        DbUtil.updateById(
                            DbBookFilter.get(context).writableDatabase,
                            "DbBookFilter_table",
                            values,
                            (this.item ?: return).id
                        )
                        if (!MainUtil.sameObject(this.item?.path, path)) {
                            savedPath = path
                            savedExtra = extra
                        }
                    }

                    27 -> if (isNew) {
                        DataBookJava.instance(context).addSite(path)
                        this.item = DbBookJava.addPath(context, path)
                        DataBookJava.instance(context).putItem(this.item)
                    } else {
                        updatePath(DbBookJava.get(context).writableDatabase, "DbBookJava_table")
                        renamePath(DataBookJava.instance(context).sites, path)
                    }

                    28 -> if (isNew) {
                        DataBookTmem.instance(context).addSite(path)
                        this.item = DbBookTmem.addPath(context, path)
                        DataBookTmem.instance(context).putItem(this.item)
                    } else {
                        updatePath(DbBookTmem.get(context).writableDatabase, "DbBookTmem_table")
                        renamePath(DataBookTmem.instance(context).sites, path)
                    }

                    29 -> if (isNew) {
                        DataBookTrans.instance(context).addSite(path)
                        this.item = DbBookTrans.addPath(context, path)
                        DataBookTrans.instance(context).putItem(this.item)
                    } else {
                        updatePath(
                            DbBookTrans.get(context).writableDatabase,
                            "DbBookTrans_table"
                        )
                        renamePath(DataBookTrans.instance(context).sites, path)
                    }

                    else -> {}
                }
            } catch (e: Exception) {
                AppLog.skipped("DialogEditUrl.EntrySave", e)
            }
            val item = this.item ?: return
            item.path = path
            if (type == 23) {
                item.name = extra
                item.subText = path
            } else if (type != 24) {
                item.name = path
                item.subText = pathOfUrl(path, false)
            } else {
                item.name = extra
                val oldFile = item.filePath
                val filePath = filterFilePath(context, path)
                item.filePath = filePath
                try {
                    if (!filePath.isNullOrEmpty()) {
                        item.size = File(filePath).length()
                        item.subText = TextFormat.sizeLabel(item.size)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DialogEditUrl.EntrySave", e)
                }
                if (!oldFile.isNullOrEmpty() && oldFile != item.filePath) {
                    try {
                        File(oldFile).delete()
                    } catch (e: Exception) {
                        AppLog.skipped("DialogEditUrl.EntrySave", e)
                    }
                }
            }
        }

        /** Updates the edited row's path (the old path is still in the item).  */
        fun updatePath(db: SQLiteDatabase?, table: String?) {
            val values = ContentValues()
            values.put("_path", dbPath)
            DbUtil.updateById(db, table, values, (item ?: return).id)
        }

        /** Replaces the old path with `path` in a list's in-memory path index.  */
        fun renamePath(paths: MutableList<String?>?, path: String?) {
            val old = item?.path
            if (MainUtil.sameObject(
                    old,
                    path
                ) || paths.isNullOrEmpty() || old.isNullOrEmpty() || path.isNullOrEmpty()
            ) {
                return
            }
            val index = paths.indexOf(old)
            if (index >= 0 && index < paths.size) {
                paths.set(index, path)
            }
        }

        /** Blocked image: `path` is the page, `image` the image URL.  */
        fun saveBlockedImage(
            dialog: DialogEditUrl,
            context: Context?,
            path: String?,
            image: String?,
            isNew: Boolean
        ) {
            val clean = dialog.webClean
            if (isNew) {
                clean?.addUserBlock(path, image)
                item = DbBookBlock.addPath(context, path, image)
                DataBookBlock.instance(context).putItem(item)
                return
            }
            val values = ContentValues()
            values.put("_path", path)
            values.put("_image", image)
            DbUtil.updateById(DbBookBlock.get(context).writableDatabase, "DbBookBlock_table", values, (item ?: return).id)
            val oldPath = item?.path
            val oldImage = item?.name
            if (clean == null || (MainUtil.sameObject(oldPath, path) && MainUtil.sameObject(oldImage, image))) {
                return
            }
            val map = clean.userBlocks
            if (map.isNullOrEmpty()) {
                return
            }
            if (!MainUtil.sameObject(oldPath, path)) {
                clean.removeUserBlock(oldPath, oldImage)
                clean.addUserBlock(path, image)
            } else if (!oldPath.isNullOrEmpty() && !oldImage.isNullOrEmpty()) {
                val images = map[oldPath]
                if (!images.isNullOrEmpty()) {
                    images.remove(oldImage)
                    images.add(image)
                }
            }
        }

        companion object {
            private fun addPath(data: DataBookOver, path: String?) {
                if (path.isNullOrEmpty()) {
                    return
                }
                try {
                    val paths = data.paths ?: ArrayList<String?>().also { data.paths = it }
                    if (!paths.contains(path)) {
                        paths.add(path)
                    }
                } catch (e: Exception) {
                    AppLog.skipped("DialogEditUrl.addPath", e)
                }
            }
        }
    }

    interface EditUrlListener {
        fun onSaved(id: Long, path: String?, extra: String?)
    }

    init {
        childItem?.let { item ->
            setSheet {
                val mode = urlType
                if (mode == 24) {
                    Row(
                        Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val res = if (item.iconRes != 0) item.iconRes else AppR.drawable.outline_public_black_24
                        val bg = if (item.iconRes != 0) item.iconColor else MainConst.ICON_LIGHT
                        Box(Modifier.size(40.dp).clip(CircleShape).background(Color(bg)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(res), contentDescription = null, tint = Color.Unspecified, modifier = Modifier.size(24.dp))
                        }
                        OutlinedTextField(
                            value = nameField,
                            onValueChange = { nameField = it },
                            placeholder = { Text(stringResource(AppR.string.name)) },
                            singleLine = true,
                            enabled = !busy,
                            modifier = Modifier.weight(1f).padding(start = 16.dp),
                        )
                    }
                }
                OutlinedTextField(
                    value = mainField,
                    onValueChange = { mainField = it },
                    label = { Text(stringResource(if (mode == 24 || mode == 26) AppR.string.url else AppR.string.domain_url)) },
                    placeholder = { if (mode == 24 || mode == 26) Text("https://...") },
                    singleLine = true,
                    enabled = !busy,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = if (mode == 23) ImeAction.Next else ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { apply() }),
                    modifier = Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = if (mode == 24) 8.dp else 20.dp, bottom = 8.dp),
                )
                if (mode == 23) {
                    OutlinedTextField(
                        value = imageField,
                        onValueChange = { imageField = it },
                        label = { Text(stringResource(AppR.string.image)) },
                        placeholder = { Text("https://...") },
                        singleLine = true,
                        enabled = !busy,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { apply() }),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp),
                    )
                }
                if (busy) {
                    LinearProgressIndicator(Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 8.dp))
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = { if (saveJob.running) cancelSave() else apply() }, enabled = mainEnabled) { Text(stringResource(mainRes)) }
                }
            }
            show()
        }
    }

    private fun apply() {
        if (applying || busy) return
        applying = true
        save(editItem)
        applying = false
    }

    /** Cancel: stops the running save ("Canceling"), or closes. */
    fun cancelSave() {
        if (!saveJob.running) {
            dismiss()
            return
        }
        mainEnabled = false
        mainRes = AppR.string.canceling
        saveJob?.cancel()
    }

    /** Apply: checks the fields, then saves in the background (scripts: hands the URL back). */
    fun save(childItem: ChildItem?) {
        val urlTypeNow = urlType
        var second: String? = null
        if (urlTypeNow == 24) {
            second = nameField.text.trim { it <= ' ' }
            if (second.isNullOrEmpty()) {
                showToast(appContext, AppR.string.input_name)
                return
            }
        }
        val main = mainField.text.trim { it <= ' ' }
        if (main.isNullOrEmpty()) {
            showToast(appContext, if (urlTypeNow == 24 || urlTypeNow == 26) AppR.string.input_url else AppR.string.empty)
            return
        }
        val url = trimTrailingSlash(main)
        if (urlTypeNow == 22) {
            if (START_URL == url || "about:blank" == url) {
                showToast(appContext, AppR.string.not_supported_page)
                return
            }
        } else if ((urlTypeNow == 24 || urlTypeNow == 26) && !URLUtil.isNetworkUrl(url)) {
            showToast(appContext, AppR.string.invalid_url)
            return
        }
        if (urlTypeNow == 23) {
            second = imageField.text.trim { it <= ' ' }
            if (second.isNullOrEmpty()) {
                showToast(appContext, AppR.string.input_url)
                return
            } else if (!URLUtil.isNetworkUrl(second)) {
                showToast(appContext, AppR.string.invalid_url)
                return
            }
        }
        if (!url.isNullOrEmpty()) {
            val list: MutableList<ChildItem?>? = when (urlTypeNow) {
                19 -> DataBookAds.instance(appContext).items
                20 -> DataBookOver.instance(appContext).items
                21 -> DataBookPop.instance(appContext).items
                22 -> DataBookLink.instance(appContext).items
                23 -> DataBookBlock.instance(appContext).items
                24 -> DataBookFilter.instance(appContext).items
                26 -> DataBookScript.instance(appContext).items
                27 -> DataBookJava.instance(appContext).items
                28 -> DataBookTmem.instance(appContext).items
                29 -> DataBookTrans.instance(appContext).items
                else -> null
            }
            if (!list.isNullOrEmpty()) {
                for (any in list) {
                    val other = any ?: continue
                    if (childItem != null && childItem.id == other.id) continue
                    val same = if (urlTypeNow != 23) url.equals(other.path, ignoreCase = true)
                    else !second.isNullOrEmpty() && url.equals(other.path, ignoreCase = true) && second.equals(other.name, ignoreCase = true)
                    if (same) {
                        showToast(appContext, if (urlTypeNow == 24 || urlTypeNow == 26) AppR.string.exist_url else AppR.string.already_added)
                        return
                    }
                }
            }
        }
        if (urlTypeNow == 26) {
            editListener?.onSaved(0L, url, null)
            return
        }
        val entry = EntrySave(childItem, url, second)
        saveJob?.cancel()
        setCanceledOnTouchOutside(false)
        busy = true
        mainRes = AppR.string.cancel
        saveJob = taskScope.launch {
            try {
                offMain(appContext, "DialogEditUrl.save") { entry.run(this@DialogEditUrl) }
            } catch (e: CancellationException) {
                dismiss()
                throw e
            }
            editListener?.onSaved(entry.item?.id ?: 0L, entry.savedPath, entry.savedExtra)
        }
    }

    override fun cancel() {
        cancelSave()
    }

    override fun canCancelFromScrim(): Boolean = !busy

    override fun dismiss() {
        if (appContext == null) {
            super.dismiss()
            return
        }
        saveJob?.cancel()
        appContext = null
        editListener = null
        editItem = null
        super.dismiss()
    }

    companion object {
    }
}
